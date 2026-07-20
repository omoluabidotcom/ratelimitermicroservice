package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class RateLimitEventPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(RateLimitEventPublisher.class);

    private final KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate;
    private final String approvedRequestsTopic;

    @Autowired
    public RateLimitEventPublisher(
            KafkaTemplate<String, ApprovedRequestEvent> kafkaTemplate,
            @Value("${app.kafka.topics.approved-requests}") String approvedRequestsTopic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.approvedRequestsTopic = approvedRequestsTopic;
    }

    @Async("approvedRequestPublisherExecutor")
    public void publishApprovedRequest(ApprovedRequestEvent event) {
        try {
            kafkaTemplate.send(approvedRequestsTopic, event.clientId(), event);
        } catch (RuntimeException ex) {
            LOG.debug("Failed to publish approved request event for clientId={} requestId={}",
                    event.clientId(), event.requestId(), ex);
        }
    }
}
