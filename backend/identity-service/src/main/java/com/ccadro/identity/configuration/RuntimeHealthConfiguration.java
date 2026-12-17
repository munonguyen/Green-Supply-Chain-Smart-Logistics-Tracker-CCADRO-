package com.ccadro.identity.configuration;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;

import io.netty.channel.ChannelOption;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

@Configuration(proxyBeanMethods = false)
public class RuntimeHealthConfiguration {
    @Bean(destroyMethod = "dispose")
    ConnectionProvider runtimeHealthConnections() {
        return ConnectionProvider.builder("runtime-health")
                .maxConnections(24)
                .pendingAcquireMaxCount(48)
                .pendingAcquireTimeout(Duration.ofMillis(300))
                .maxIdleTime(Duration.ofSeconds(30))
                .evictInBackground(Duration.ofSeconds(30))
                .build();
    }

    @Bean
    WebClient runtimeHealthWebClient(
            WebClient.Builder builder, @Qualifier("runtimeHealthConnections") ConnectionProvider connections) {
        var client = HttpClient.create(connections)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 700)
                .responseTimeout(Duration.ofMillis(1200))
                .followRedirect(false);
        return builder.clone()
                .clientConnector(new ReactorClientHttpConnector(client))
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(64 * 1024))
                .build();
    }

    /** DiscoveryClient is blocking; only this adapter is scheduled away from the HTTP event loop. */
    @Bean(destroyMethod = "dispose")
    Scheduler runtimeDiscoveryScheduler() {
        return Schedulers.newBoundedElastic(4, 48, "runtime-discovery");
    }
}
