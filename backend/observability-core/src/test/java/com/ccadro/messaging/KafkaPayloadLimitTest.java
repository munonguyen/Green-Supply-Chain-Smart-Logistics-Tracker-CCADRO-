package com.ccadro.messaging;

import static org.junit.jupiter.api.Assertions.*;

import com.ccadro.observability.PermanentMessageException;
import org.junit.jupiter.api.Test;

class KafkaPayloadLimitTest {
  @Test
  void checksUtf8BytesAndRejectsOversizeBeforeBrokerRetry() {
    KafkaPayloadLimit.verify("x".repeat(KafkaPayloadLimit.MAX_BYTES));
    assertThrows(
        PermanentMessageException.class,
        () -> KafkaPayloadLimit.verify("x".repeat(KafkaPayloadLimit.MAX_BYTES + 1)));
    assertThrows(
        PermanentMessageException.class,
        () -> KafkaPayloadLimit.verify("á".repeat(KafkaPayloadLimit.MAX_BYTES / 2 + 1)));
  }
}
