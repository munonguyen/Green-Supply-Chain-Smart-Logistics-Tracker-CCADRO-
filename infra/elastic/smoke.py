#!/usr/bin/env python3
"""Synthetic ingestion/permissions/restart probe. Does not print events or credentials."""
import argparse
import base64
from datetime import datetime, timezone
import json
from pathlib import Path
import secrets
import time
import urllib.error
import urllib.request

from manage import HERE, ROOT, STREAM, Stack


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--state', default=str(ROOT / '.local/elastic'))
    parser.add_argument('--with-kibana', action='store_true')
    parser.add_argument('--evidence', default='elastic-smoke-results.json')
    args = parser.parse_args()
    stack = Stack(args.state)
    checks = []
    completed = False

    def check(name, condition):
        checks.append({'check': name, 'passed': bool(condition)})
        if not condition:
            raise AssertionError(name)
        print('PASS ' + name, flush=True)

    def wait_for(fn, seconds=120):
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            try:
                value = fn()
                if value:
                    return value
            except (RuntimeError, OSError):
                pass
            time.sleep(2)
        raise AssertionError('Timed out waiting for a synthetic event')

    def forbidden(method, path, body=None):
        try:
            stack.api(method, path, body, key=writer)
            return False
        except RuntimeError as error:
            return 'HTTP 403' in str(error)

    try:
        stack.wait()
        writer = (stack.state / 'filebeat_api_key').read_text().strip()
        check('publisher cannot read logs', forbidden('GET', '/' + STREAM + '/_search'))
        check('publisher cannot change pipeline', forbidden('PUT', '/_ingest/pipeline/forbidden', {'processors': []}))
        check('publisher cannot write another index', forbidden('POST', '/unrelated/_create/test', {'message': 'synthetic'}))
        check('lifecycle exists', 'verdant-logs-7d' in stack.api('GET', '/_ilm/policy/verdant-logs-7d'))
        mapping = stack.api('GET', '/_index_template/verdant-logs-v1')['index_templates'][0]['index_template']
        check('mapping is strict', mapping['template']['mappings']['dynamic'] == 'strict')
        settings = stack.api('GET', '/' + STREAM + '/_settings')
        check('backing index uses the intended lifecycle and single-node shard settings', all(
            index['settings']['index']['lifecycle']['name'] == 'verdant-logs-7d'
            and index['settings']['index']['number_of_shards'] == '1'
            and index['settings']['index']['number_of_replicas'] == '0'
            for index in settings.values()))

        fixture = ROOT / 'backend/observability-core/target/ecs-fixture.json'
        event = json.loads(fixture.read_text())
        check('real Java encoder removed fixture secrets', 'PRIVATE_FIXTURE' not in fixture.read_text())
        event['trace'] = {'id': secrets.token_hex(16)}
        event['@timestamp'] = datetime.now(timezone.utc).isoformat()
        event['ignored_payload'] = 'PRIVATE_FIXTURE_UNAPPROVED_FIELD'
        trace = event['trace']['id']
        check('fixture is an approved service', event['service']['name'] == 'payment-service')
        invalid = dict(event, service={'name': 'unknown-service'})
        simulated = stack.api('POST', '/_ingest/pipeline/verdant-logs-v1/_simulate',
            {'docs': [{'_source': {'app': event}}, {'_source': {'app': invalid}}]})['docs']
        if not (simulated[0] or {}).get('doc'):
            diagnostic = json.loads((HERE / 'pipeline.json').read_text())
            diagnostic['on_failure'] = [{'set': {'field': 'diagnostic',
                'value': '{{{_ingest.on_failure_message}}}'}}]
            result = stack.api('POST', '/_ingest/pipeline/_simulate',
                {'pipeline': diagnostic, 'docs': [{'_source': {'app': event}}]})
            reason = (result['docs'][0] or {}).get('doc', {}).get('_source', {}).get('diagnostic', 'unknown')
            raise AssertionError('Synthetic encoder pipeline validation failed: ' + str(reason)[:600])
        check('pipeline accepts the encoder schema and drops unknown service',
              simulated[0].get('doc', {}).get('_source', {}).get('trace', {}).get('id') == trace
              and (simulated[1] is None or simulated[1].get('doc') is None))

        path = stack.state / 'logs' / ('synthetic-' + secrets.token_hex(4) + '.json')
        path.write_text(json.dumps(event) + '\n' + 'not a JSON log\n' + json.dumps(invalid) + '\n')
        def search():
            result = stack.api('POST', '/' + STREAM + '/_search',
                {'query': {'term': {'trace.id': trace}}, 'size': 10})
            return result['hits']['hits']
        docs = wait_for(search)
        check('Filebeat indexes the valid event only', len(docs) == 1)
        stored = docs[0]['_source']
        check('trace/http/duration survive collection', stored['trace']['id'] == trace
              and stored['http']['response']['status_code'] == 409
              and stored['event']['duration'] == 2500000)
        check('raw envelope and fixture credentials are absent', 'app' not in stored
              and 'PRIVATE_FIXTURE' not in json.dumps(stored))
        stack.compose('restart', 'filebeat')
        # Registry ACKs may replay at the crash boundary; clean restart should resume new data.
        second = dict(event, trace={'id': secrets.token_hex(16)})
        with path.open('a') as file:
            file.write(json.dumps(second) + '\n')
        def resumed():
            return stack.api('POST', '/' + STREAM + '/_count',
                {'query': {'term': {'trace.id': second['trace']['id']}}})['count']
        check('shipper resumes after restart with persisted registry', wait_for(resumed) >= 1)
        delayed = dict(event, trace={'id': secrets.token_hex(16)})
        stack.compose('stop', 'elasticsearch')
        try:
            with path.open('a') as file:
                file.write(json.dumps(delayed) + '\n')
            time.sleep(12)
            stack.compose('restart', 'filebeat')
        finally:
            stack.compose('start', 'elasticsearch')
        stack.wait()
        def recovered():
            return stack.api('POST', '/' + STREAM + '/_count',
                {'query': {'term': {'trace.id': delayed['trace']['id']}}})['count']
        check('shipper delivers buffered logs after Elasticsearch recovers', wait_for(recovered) >= 1)
        if args.with_kibana:
            credentials = base64.b64encode(('verdant_log_reader:' +
                (stack.state / 'kibana_user_password').read_text().strip()).encode()).decode()
            def kibana_ready():
                request = urllib.request.Request('http://127.0.0.1:15601/api/status',
                    headers={'Authorization': 'Basic ' + credentials})
                with urllib.request.urlopen(request, timeout=10) as response:
                    return json.load(response)['status']['overall']['level'] == 'available'
            check('Kibana is ready with the separate log reader account', wait_for(kibana_ready, 240))
            request = urllib.request.Request('http://127.0.0.1:15601/api/data_views/data_view',
                method='POST', headers={'Authorization': 'Basic ' + credentials,
                    'kbn-xsrf': 'verdant-smoke', 'Content-Type': 'application/json'},
                data=json.dumps({'data_view': {'id': 'verdant-logs', 'title': 'logs-verdant.app-*',
                    'timeFieldName': '@timestamp'}, 'override': True}).encode())
            with urllib.request.urlopen(request, timeout=30) as response:
                check('Kibana creates the log data view', response.status == 200)
        completed = True
    finally:
        Path(args.evidence).write_text(json.dumps({'scope': 'Synthetic Elastic log ingestion',
            'checks': checks, 'passed': completed and all(c['passed'] for c in checks)}, indent=2) + '\n')


if __name__ == '__main__':
    main()
