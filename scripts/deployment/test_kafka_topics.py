import unittest
from types import SimpleNamespace
from unittest.mock import Mock
from kafka_topics import provision_topics, topic_names


class KafkaTopicTest(unittest.TestCase):
    def test_creates_and_verifies_every_topic_on_each_release(self):
        run = Mock(return_value=SimpleNamespace(stdout='Topic: checked PartitionCount: 3 ReplicationFactor: 1'))
        names = provision_topics({}, run)
        self.assertEqual(10, len(names))
        self.assertEqual(20, run.call_count)
        for create, describe in zip(run.call_args_list[::2], run.call_args_list[1::2]):
            self.assertIn('--if-not-exists', create.args)
            self.assertIn('--describe', describe.args)
            self.assertEqual(45, create.kwargs['timeout'])
        provision_topics({}, run)
        self.assertEqual(40, run.call_count)

    def test_invalid_duplicate_or_wrong_layout_blocks_startup(self):
        for value in ['..', '-bad', 'bad space', 'a' * 250, 'ccadro.contract.mail.v1']:
            with self.subTest(value=value), self.assertRaises(ValueError):
                topic_names({'CCADRO_KAFKA_EMERGENCY_TOPIC': value})
        run = Mock(return_value=SimpleNamespace(stdout='PartitionCount: 1 ReplicationFactor: 1'))
        with self.assertRaises(ValueError):
            provision_topics({}, run)
        self.assertEqual(2, run.call_count)

    def test_custom_names_derive_matching_dead_letter_names(self):
        names = topic_names({'CCADRO_CONTRACT_MAIL_TOPIC': 'pilot.contracts'})
        self.assertIn('pilot.contracts', names)
        self.assertIn('pilot.contracts.DLT', names)
