package com.omoluabidotcom.ratelimiterservice.config;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.api.StatefulConnection;
import io.lettuce.core.protocol.ProtocolVersion;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettucePoolingClientConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

@Configuration
public class RedisConfiguration {

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
        StringRedisTemplate template = new StringRedisTemplate();
        template.setConnectionFactory(connectionFactory);

        // Use direct byte serialization for better performance
        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        template.setKeySerializer(stringSerializer);
        template.setValueSerializer(stringSerializer);
        template.setHashKeySerializer(stringSerializer);
        template.setHashValueSerializer(stringSerializer);

        template.afterPropertiesSet();
        return template;
    }

    /**
     * Pooled Lettuce client configuration.
     *
     * <p>Lettuce's default "shared connection" model multiplexes all threads through
     * a single Netty I/O thread.  Under high concurrency that I/O thread saturates
     * quickly.  Switching to a connection pool gives each worker thread its own
     * dedicated connection (and its own I/O event loop), dramatically increasing
     * Redis throughput.
     *
     * <p>Requires {@code commons-pool2} on the classpath (added to pom.xml).
     */
    @Bean
    public LettuceClientConfiguration lettuceClientConfiguration() {
        GenericObjectPoolConfig<StatefulConnection<?, ?>> poolConfig = new GenericObjectPoolConfig<>();
        // Size the pool to match (or exceed) Tomcat's worker-thread count so
        // threads never queue for a connection.
        poolConfig.setMaxTotal(600);
        poolConfig.setMaxIdle(100);
        poolConfig.setMinIdle(20);
        poolConfig.setMaxWait(Duration.ofMillis(500));
        // Avoid blocking pool-borrow calls from testing connections under load.
        poolConfig.setTestOnBorrow(false);
        poolConfig.setTestOnReturn(false);
        poolConfig.setTestWhileIdle(false);

        return LettucePoolingClientConfiguration.builder()
                .poolConfig(poolConfig)
                .clientOptions(ClientOptions.builder()
                        .protocolVersion(ProtocolVersion.RESP3)
                        .autoReconnect(true)
                        .disconnectedBehavior(ClientOptions.DisconnectedBehavior.DEFAULT)
                        .socketOptions(SocketOptions.builder()
                                .connectTimeout(Duration.ofMillis(1000))
                                .tcpNoDelay(true)  // Disable Nagle – critical for low latency
                                .build())
                        .build())
                .commandTimeout(Duration.ofMillis(500))   // Tighter timeout under load
                .shutdownTimeout(Duration.ofMillis(100))
                .build();
    }
}
