package com.omoluabidotcom.ratelimiterservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import com.omoluabidotcom.ratelimiterservice.metrics.RateLimitMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RateLimitEventPublisherTest {

    @Test
    void publishesApprovedEventToConfiguredTopic() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate = Mockito.mock(KafkaTemplate.class);
        when(kafkaTemplate.send(Mockito.anyString(), Mockito.anyString(), Mockito.any(ApprovedRequestEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        RateLimitEventPublisher publisher = new RateLimitEventPublisher(kafkaTemplate, "approved-requests-test");
        ApprovedRequestEvent event = new ApprovedRequestEvent(
                "client-a",
                "request-1",
                "2026-07-18T12:00:00Z",
                4,
                99
        );

        publisher.publishApprovedRequest(event);

        verify(kafkaTemplate).send("approved-requests-test", "client-a", event);
    }

    @Test
    void publishesUpdatedApprovedEventAfterRefreshLikeUpdate() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate = Mockito.mock(KafkaTemplate.class);
        when(kafkaTemplate.send(Mockito.anyString(), Mockito.anyString(), Mockito.any(ApprovedRequestEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        RateLimitEventPublisher publisher = new RateLimitEventPublisher(kafkaTemplate, "approved-requests-test");
        ApprovedRequestEvent original = new ApprovedRequestEvent(
                "client-a",
                "request-1",
                "2026-07-18T12:00:00Z",
                4,
                1
        );
        ApprovedRequestEvent updated = new ApprovedRequestEvent(
                "client-a",
                "request-2",
                "2026-07-18T12:00:01Z",
                3,
                0
        );

        publisher.publishApprovedRequest(original);
        publisher.publishApprovedRequest(updated);

        verify(kafkaTemplate, times(1)).send("approved-requests-test", "client-a", original);
        verify(kafkaTemplate, times(1)).send("approved-requests-test", "client-a", updated);
    }

    @Test
    void serializesApprovedEventAsJsonPayload() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
        ApprovedRequestEvent event = new ApprovedRequestEvent(
                "client-a",
                "request-1",
                "2026-07-18T12:00:00Z",
                7,
                12
        );

        String json = objectMapper.writeValueAsString(event);
        ApprovedRequestEvent restored = objectMapper.readValue(json, ApprovedRequestEvent.class);

        assertThat(restored).isEqualTo(event);
    }

    @Test
    void recordsKafkaFailureMetricWhenFutureCompletesExceptionally() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate = Mockito.mock(KafkaTemplate.class);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimitMetrics metrics = new RateLimitMetrics(registry);

        when(kafkaTemplate.send(Mockito.anyString(), Mockito.anyString(), Mockito.any(ApprovedRequestEvent.class)))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("send failed")));

        RateLimitEventPublisher publisher = new RateLimitEventPublisher(kafkaTemplate, "approved-requests-test", metrics);
        publisher.publishApprovedRequest(new ApprovedRequestEvent("client-a", "request-1", "2026-07-20T00:00:00Z", 5, 3));

        assertThat(registry.get("rate_limit_kafka_failures_total").counter().count()).isEqualTo(1.0);
        assertThat(metrics.getKafkaPublishTimer().count()).isEqualTo(1);
    }

    @Test
    void recordsKafkaFailureMetricWhenSendThrowsSynchronously() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate = Mockito.mock(KafkaTemplate.class);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        RateLimitMetrics metrics = new RateLimitMetrics(registry);

        when(kafkaTemplate.send(Mockito.anyString(), Mockito.anyString(), Mockito.any(ApprovedRequestEvent.class)))
                .thenThrow(new RuntimeException("kafka unavailable"));

        RateLimitEventPublisher publisher = new RateLimitEventPublisher(kafkaTemplate, "approved-requests-test", metrics);

        assertThatThrownBy(() -> publisher.publishApprovedRequest(
                new ApprovedRequestEvent("client-a", "request-2", "2026-07-20T00:00:00Z", 2, 1)
        )).isInstanceOf(RuntimeException.class);

        assertThat(registry.get("rate_limit_kafka_failures_total").counter().count()).isEqualTo(1.0);
        assertThat(metrics.getKafkaPublishTimer().count()).isEqualTo(1);
    }
}


