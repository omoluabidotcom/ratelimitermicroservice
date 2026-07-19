package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.ApprovedRequest;
import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import com.omoluabidotcom.ratelimiterservice.repository.ApprovedRequestRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.dao.TransientDataAccessResourceException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApprovedRequestPersistenceServiceTest {

    private final ApprovedRequestRepository approvedRequestRepository = Mockito.mock(ApprovedRequestRepository.class);
    private final ApprovedRequestPersistenceService persistenceService =
            new ApprovedRequestPersistenceService(approvedRequestRepository);

    @Test
    void persistsApprovedRequestEvent() {
        ApprovedRequestEvent event = event("request-100");

        persistenceService.persist(event);

        ArgumentCaptor<ApprovedRequest> captor = ArgumentCaptor.forClass(ApprovedRequest.class);
        Mockito.verify(approvedRequestRepository).saveAndFlush(captor.capture());
        ApprovedRequest saved = captor.getValue();
        assertThat(saved.getClientId()).isEqualTo("client-a");
        assertThat(saved.getRequestId()).isEqualTo("request-100");
        assertThat(saved.getLatency()).isEqualTo(4);
        assertThat(saved.getRemainingTokens()).isEqualTo(20);
    }

    @Test
    void retriesOnTransientPersistenceFailure() {
        ApprovedRequestEvent event = event("request-retry");
        Mockito.when(approvedRequestRepository.existsByRequestId("request-retry")).thenReturn(false);
        Mockito.when(approvedRequestRepository.saveAndFlush(Mockito.any(ApprovedRequest.class)))
                .thenThrow(new TransientDataAccessResourceException("db busy"))
                .thenThrow(new TransientDataAccessResourceException("db still busy"))
                .thenAnswer(invocation -> invocation.getArgument(0));

        persistenceService.persist(event);

        Mockito.verify(approvedRequestRepository, Mockito.times(3)).saveAndFlush(Mockito.any(ApprovedRequest.class));
    }

    @Test
    void throwsWhenTransientFailureExceedsRetryAttempts() {
        ApprovedRequestEvent event = event("request-fail");
        Mockito.when(approvedRequestRepository.existsByRequestId("request-fail")).thenReturn(false);
        Mockito.when(approvedRequestRepository.saveAndFlush(Mockito.any(ApprovedRequest.class)))
                .thenThrow(new TransientDataAccessResourceException("db unavailable"));

        assertThatThrownBy(() -> persistenceService.persist(event))
                .isInstanceOf(TransientDataAccessResourceException.class)
                .hasMessageContaining("db unavailable");

        Mockito.verify(approvedRequestRepository, Mockito.times(3)).saveAndFlush(Mockito.any(ApprovedRequest.class));
    }

    @Test
    void ignoresDuplicateRequestEventBeforeSave() {
        ApprovedRequestEvent event = event("request-dup");
        Mockito.when(approvedRequestRepository.existsByRequestId("request-dup")).thenReturn(true);

        persistenceService.persist(event);

        Mockito.verify(approvedRequestRepository).existsByRequestId("request-dup");
        Mockito.verify(approvedRequestRepository, Mockito.never()).saveAndFlush(Mockito.any(ApprovedRequest.class));
    }

    @Test
    void doesNotPersistWhenDuplicateAlreadyExists() {
        ApprovedRequestEvent event = event("request-existing");
        Mockito.when(approvedRequestRepository.existsByRequestId("request-existing")).thenReturn(true);

        persistenceService.persist(event);

        Mockito.verify(approvedRequestRepository).existsByRequestId("request-existing");
        Mockito.verify(approvedRequestRepository, Mockito.never()).saveAndFlush(Mockito.any(ApprovedRequest.class));
    }

    private static ApprovedRequestEvent event(String requestId) {
        return new ApprovedRequestEvent(
                "client-a",
                requestId,
                "2026-07-19T10:00:00Z",
                4,
                20
        );
    }
}

