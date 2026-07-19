package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.mockito.Mockito.verify;

class BillingConsumerTest {

    private final ApprovedRequestPersistenceService persistenceService = Mockito.mock(ApprovedRequestPersistenceService.class);
    private final BillingConsumer billingConsumer = new BillingConsumer(persistenceService);

    @Test
    void delegatesApprovedRequestEventPersistence() {
        ApprovedRequestEvent event = new ApprovedRequestEvent(
                "client-a",
                "request-1",
                "2026-07-19T10:00:00Z",
                8,
                16
        );

        billingConsumer.consume(event);

        verify(persistenceService).persist(event);
    }
}

