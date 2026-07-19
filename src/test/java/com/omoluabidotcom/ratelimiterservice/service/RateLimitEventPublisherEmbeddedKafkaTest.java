package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringJUnitConfig(classes = RateLimitEventPublisherEmbeddedKafkaTest.TestConfig.class)
@DirtiesContext
@EmbeddedKafka(partitions = 1, topics = {"approved-requests-test"})
class RateLimitEventPublisherEmbeddedKafkaTest {

    @Configuration
    static class TestConfig {
    }

    @Autowired
    private EmbeddedKafkaBroker embeddedKafka;

    private DefaultKafkaProducerFactory<String, ApprovedRequestEvent> producerFactory;
    private KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate;
    private Consumer<String, ApprovedRequestEvent> consumer;

    @BeforeEach
    void setUp() {
        Map<String, Object> producerProps = KafkaTestUtils.producerProps(embeddedKafka);
        producerProps.put(org.apache.kafka.clients.producer.ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        producerProps.put(org.apache.kafka.clients.producer.ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        producerProps.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);

        producerFactory = new DefaultKafkaProducerFactory<>(producerProps);
        kafkaTemplate = new KafkaTemplate<>(producerFactory);

        Map<String, Object> consumerProps = KafkaTestUtils.consumerProps("milestone7-group", "true", embeddedKafka);
        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        consumerProps.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        consumerProps.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JsonDeserializer.class);
        consumerProps.put(JsonDeserializer.VALUE_DEFAULT_TYPE, ApprovedRequestEvent.class.getName());
        consumerProps.put(JsonDeserializer.TRUSTED_PACKAGES, "*");

        consumer = new DefaultKafkaConsumerFactory<String, ApprovedRequestEvent>(consumerProps).createConsumer();
        embeddedKafka.consumeFromAnEmbeddedTopic(consumer, "approved-requests-test");
    }

    @AfterEach
    void tearDown() {
        if (consumer != null) {
            consumer.close(Duration.ofSeconds(2));
        }
        if (producerFactory != null) {
            producerFactory.destroy();
        }
    }

    @Test
    void publishesApprovedRequestEventToEmbeddedKafka() {
        RateLimitEventPublisher publisher = new RateLimitEventPublisher(kafkaTemplate, "approved-requests-test");
        ApprovedRequestEvent event = new ApprovedRequestEvent(
                "client-embedded",
                "request-embedded",
                "2026-07-18T12:00:00Z",
                5,
                50
        );

        publisher.publishApprovedRequest(event);

        ConsumerRecord<String, ApprovedRequestEvent> record = KafkaTestUtils.getSingleRecord(
                consumer,
                "approved-requests-test",
                Duration.ofSeconds(10)
        );

        assertThat(record.key()).isEqualTo("client-embedded");
        assertThat(record.value()).isEqualTo(event);
    }
}



