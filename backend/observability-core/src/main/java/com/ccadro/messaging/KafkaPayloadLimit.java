package com.ccadro.messaging;

import com.ccadro.observability.PermanentMessageException;
import java.nio.charset.StandardCharsets;

/** Leave space for Kafka record and DLT headers under the default 1 MiB request budget. */
public final class KafkaPayloadLimit {
  public static final int MAX_BYTES = 768 * 1024;

  private KafkaPayloadLimit() {}

  public static void verify(String payload) {
    if (payload.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
      throw new PermanentMessageException(
          "Event exceeds 768 KiB payload budget; use a document reference", null);
  }
}
