package com.omoluabidotcom.ratelimiterservice.config;

import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class KafkaConfiguration {

    @Bean
    ProducerFactory<String, ApprovedRequestEvent> producerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {

        Map<String, Object> props = new HashMap<>();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, org.apache.kafka.common.serialization.StringSerializer.class);
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);

        return new DefaultKafkaProducerFactory<>(props);
    }

    @Bean
    KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate(
            ProducerFactory<String, ApprovedRequestEvent> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }

    @Bean
    public CommandLineRunner initializeKafkaTemplate(KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate) {
        return args -> {
            // Warm up KafkaTemplate at app startup (not during first request)
//            LOG.info("KafkaTemplate initialized at startup");
        };
    }
}