package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
public class BillingConsumer {

    private final ApprovedRequestPersistenceService approvedRequestPersistenceService;

    public BillingConsumer(ApprovedRequestPersistenceService approvedRequestPersistenceService) {
        this.approvedRequestPersistenceService = approvedRequestPersistenceService;
    }

    @KafkaListener(
        topics = "${app.kafka.topics.approved-requests}",
        groupId = "${app.kafka.consumer.group-id:billing-consumer}",
        containerFactory = "approvedRequestKafkaListenerContainerFactory"
    )
    public void consume(ApprovedRequestEvent event) {
        approvedRequestPersistenceService.persist(event);
    }
}

