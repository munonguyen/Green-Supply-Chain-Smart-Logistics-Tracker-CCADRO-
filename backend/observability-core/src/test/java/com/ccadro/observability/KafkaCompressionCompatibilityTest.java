package com.ccadro.observability;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import org.apache.kafka.common.compress.Compression;
import org.apache.kafka.common.record.CompressionType;
import org.apache.kafka.common.utils.BufferSupplier;
import org.apache.kafka.common.utils.ByteBufferOutputStream;
import org.junit.jupiter.api.Test;

/** Exercise Kafka's actual LZ4 adapter after replacing the retired org.lz4 artifact. */
class KafkaCompressionCompatibilityTest {
  @Test
  void financialEventRoundTripsThroughKafkaLz4Framing() throws Exception {
    byte[] event = "{\"event\":\"payment.confirmed\",\"description\":\"Vận chuyển\"}"
        .getBytes(StandardCharsets.UTF_8);
    var compression = Compression.of(CompressionType.LZ4).build();
    var buffer = new ByteBufferOutputStream(256);
    try (var output = compression.wrapForOutput(buffer, (byte) 2)) {
      output.write(event);
    }
    ByteBuffer encoded = buffer.buffer();
    encoded.flip();
    try (var input = compression.wrapForInput(encoded, (byte) 2, BufferSupplier.NO_CACHING)) {
      assertThat(input.readAllBytes()).isEqualTo(event);
    }
  }
}
