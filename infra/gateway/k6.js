import http from 'k6/http';
import { check, sleep } from 'k6';
export const options = {
  vus: 1, duration: '20s',
  summaryTrendStats: ['min', 'avg', 'med', 'p(95)', 'p(99)', 'max'],
  thresholds: { http_req_failed: ['rate<0.05'] }
};
export default function () {
  const response = http.get('https://localhost:8443/api/v1/shipments', {
    headers: { Authorization: 'Bearer demo-token' },
    tags: { name: 'shipment_fixture' }
  });
  check(response, { 'fixture responds 200': (r) => r.status === 200 });
  sleep(0.5);
}
