"""Idempotent single-broker pilot topic provisioning; no implicit topic creation."""
import re
from config import compose

TOPICS = (
    ('CCADRO_KAFKA_PAYMENT_EVIDENCE_TOPIC', 'ccadro.payment.evidence.v1'),
    ('CCADRO_KAFKA_EMERGENCY_TOPIC', 'ccadro.emergency.notifications'),
    ('CCADRO_KAFKA_PAYMENT_EMAIL_STATUS_TOPIC', 'ccadro.payment.email.status.v1'),
    ('CCADRO_CONTRACT_MAIL_TOPIC', 'ccadro.contract.mail.v1'),
    ('CCADRO_BUSINESS_EMAIL_TOPIC', 'ccadro.business.email.v1'),
    ('CCADRO_KAFKA_PAYMENT_EVIDENCE_DLQ_TOPIC', 'ccadro.payment.evidence.dlq'),
)


def topic_names(env):
    primary = [env.get(key, default) for key, default in TOPICS]
    names = primary + [name + '.DLT' for name in primary[1:5]]
    if len(set(names)) != len(names) or any(
        not re.fullmatch(r'[a-zA-Z0-9][a-zA-Z0-9._-]{0,248}', name) or name in ('.', '..')
        for name in names
    ):
        raise ValueError('Kafka topic names must be valid and unique')
    return names


def provision_topics(env, run=None):
    # Three partitions provide modest consumer concurrency. RF=1 matches this pilot's one broker.
    # Existing layouts are checked rather than silently repartitioned during a release.
    names = topic_names(env)
    if run is None:
        run = lambda *args, **kwargs: compose(env, *args, **kwargs)
    prefix = ('exec', '-T', 'kafka', '/opt/kafka/bin/kafka-topics.sh', '--bootstrap-server', 'kafka:9092')
    for name in names:
        run(*prefix, '--create', '--if-not-exists', '--topic', name, '--partitions', '3',
            '--replication-factor', '1', timeout=45, capture_output=True, text=True)
        result = run(*prefix, '--describe', '--topic', name, timeout=45, capture_output=True, text=True)
        if not re.search(r'PartitionCount:\s*3\b', result.stdout) or not re.search(r'ReplicationFactor:\s*1\b', result.stdout):
            raise ValueError('Kafka topic layout differs from the reviewed single-broker pilot layout')
    return names
