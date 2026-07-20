package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import com.omoluabidotcom.ratelimiterservice.metrics.RateLimitMetrics;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class RateLimitEventPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(RateLimitEventPublisher.class);

    private final KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate;
    private final String approvedRequestsTopic;
    private final RateLimitMetrics metrics;

    @Autowired
    public RateLimitEventPublisher(
            KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate,
            @Value("${app.kafka.topics.approved-requests}") String approvedRequestsTopic,
            RateLimitMetrics metrics
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.approvedRequestsTopic = approvedRequestsTopic;
        this.metrics = metrics;
    }

    /** Package-private convenience constructor for unit tests (uses a no-op metrics registry). */
    RateLimitEventPublisher(
            KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate,
            String approvedRequestsTopic
    ) {
        this(kafkaTemplate, approvedRequestsTopic, new RateLimitMetrics(new SimpleMeterRegistry()));
    }

    public void publishApprovedRequest(ApprovedRequestEvent event) {
        Timer.Sample sample = Timer.start();
        try {
            kafkaTemplate.send(approvedRequestsTopic, event.clientId(), event)
                    .whenComplete((result, ex) -> {
                        sample.stop(metrics.getKafkaPublishTimer());
                        if (ex != null) {
                            metrics.recordKafkaFailure();
                            LOG.warn("Failed to publish approved request event for clientId={} requestId={}",
                                    event.clientId(), event.requestId(), ex);
                        }
                    });
        } catch (RuntimeException ex) {
            sample.stop(metrics.getKafkaPublishTimer());
            metrics.recordKafkaFailure();
            LOG.warn("Kafka publish threw before callback for clientId={} requestId={}",
                    event.clientId(), event.requestId(), ex);
            throw ex;
        }
    }
}

