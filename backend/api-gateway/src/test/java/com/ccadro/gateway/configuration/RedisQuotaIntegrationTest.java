package com.ccadro.gateway.configuration;
import static org.junit.jupiter.api.Assertions.*;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import reactor.core.publisher.Flux;

@EnabledIfEnvironmentVariable(named="GATEWAY_REDIS_TEST_PORT",matches="[0-9]+")
class RedisQuotaIntegrationTest {
 @Test void twoGatewaysShareAtomicQuotaAndRecoverAfterWindow() throws Exception {
  var factory=new LettuceConnectionFactory("127.0.0.1",Integer.parseInt(System.getenv("GATEWAY_REDIS_TEST_PORT")));
  factory.afterPropertiesSet();factory.start();
  try {
   var policy=new GatewayPolicy();policy.setQuotaWindow(Duration.ofSeconds(1));
   var redis=new ReactiveStringRedisTemplate(factory);
   var a=new QuotaService(redis,policy);var b=new QuotaService(redis,policy);String user=UUID.randomUUID().toString();
   var values=Flux.range(0,30).flatMap(i -> (i%2==0?a:b).allow("integration",user,5)).collectList().block(Duration.ofSeconds(5));
   assertEquals(5,values.stream().filter(Boolean::booleanValue).count());
   reactor.core.publisher.Mono.delay(Duration.ofMillis(1100)).block();
   assertTrue(a.allow("integration",user,5).block(Duration.ofSeconds(3)));
  } finally {factory.destroy();}
 }
}
