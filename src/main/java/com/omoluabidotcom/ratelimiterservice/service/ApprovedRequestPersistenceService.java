package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.ApprovedRequest;
import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import com.omoluabidotcom.ratelimiterservice.repository.ApprovedRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class ApprovedRequestPersistenceService {

    private static final Logger LOG = LoggerFactory.getLogger(ApprovedRequestPersistenceService.class);
    private static final int MAX_RETRY_ATTEMPTS = 3;

    private final ApprovedRequestRepository approvedRequestRepository;

    public ApprovedRequestPersistenceService(ApprovedRequestRepository approvedRequestRepository) {
        this.approvedRequestRepository = approvedRequestRepository;
    }

    @Transactional
    public void persist(ApprovedRequestEvent event) {
        if (approvedRequestRepository.existsByRequestId(event.requestId())) {
            LOG.debug("Skipping duplicate approved request event requestId={}", event.requestId());
            return;
        }

        ApprovedRequest approvedRequest = toEntity(event);

        int attempt = 1;
        while (true) {
            try {
                approvedRequestRepository.saveAndFlush(approvedRequest);
                return;
            } catch (TransientDataAccessException ex) {
                if (attempt >= MAX_RETRY_ATTEMPTS) {
                    throw ex;
                }
                LOG.warn("Transient failure while persisting requestId={}, retry attempt {}", event.requestId(), attempt + 1, ex);
                attempt++;
            }
        }
    }

    private ApprovedRequest toEntity(ApprovedRequestEvent event) {
        ApprovedRequest approvedRequest = new ApprovedRequest();
        approvedRequest.setClientId(event.clientId());
        approvedRequest.setRequestId(event.requestId());
        approvedRequest.setTimestamp(Instant.parse(event.timestamp()));
        approvedRequest.setLatency(event.responseTime());
        approvedRequest.setRemainingTokens(event.remainingTokens());
        return approvedRequest;
    }
}

