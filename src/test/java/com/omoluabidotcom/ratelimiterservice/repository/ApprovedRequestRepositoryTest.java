package com.omoluabidotcom.ratelimiterservice.repository;

import com.omoluabidotcom.ratelimiterservice.domain.ApprovedRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class ApprovedRequestRepositoryTest {

    @Autowired
    private ApprovedRequestRepository approvedRequestRepository;

    @Test
    void savesApprovedRequest() {
        String requestId = "request-repo-" + UUID.randomUUID();
        ApprovedRequest approvedRequest = approvedRequestRepository.save(approvedRequest(requestId));

        ApprovedRequest loaded = approvedRequestRepository.findById(approvedRequest.getId()).orElseThrow();

        assertThat(loaded.getClientId()).isEqualTo("client-a");
        assertThat(loaded.getRequestId()).isEqualTo(requestId);
        assertThat(loaded.getLatency()).isEqualTo(6L);
        assertThat(loaded.getRemainingTokens()).isEqualTo(40L);
        assertThat(loaded.getCreatedDate()).isNotNull();
    }

    @Test
    void enforcesUniqueRequestIdForDuplicateProtection() {
        String requestId = "request-repo-dup-" + UUID.randomUUID();
        approvedRequestRepository.saveAndFlush(approvedRequest(requestId));

        assertThatThrownBy(() -> approvedRequestRepository.saveAndFlush(approvedRequest(requestId)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static ApprovedRequest approvedRequest(String requestId) {
        ApprovedRequest approvedRequest = new ApprovedRequest();
        approvedRequest.setClientId("client-a");
        approvedRequest.setRequestId(requestId);
        approvedRequest.setTimestamp(Instant.parse("2026-07-19T10:00:00Z"));
        approvedRequest.setLatency(6L);
        approvedRequest.setRemainingTokens(40L);
        return approvedRequest;
    }
}
