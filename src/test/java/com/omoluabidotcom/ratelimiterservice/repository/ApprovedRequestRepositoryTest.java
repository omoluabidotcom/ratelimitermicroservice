package com.omoluabidotcom.ratelimiterservice.repository;

import com.omoluabidotcom.ratelimiterservice.domain.ApprovedRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class ApprovedRequestRepositoryTest {

    @Autowired
    private ApprovedRequestRepository approvedRequestRepository;

    @Test
    void savesApprovedRequest() {
        ApprovedRequest approvedRequest = approvedRequestRepository.save(approvedRequest("request-repo-1"));

        ApprovedRequest loaded = approvedRequestRepository.findById(approvedRequest.getId()).orElseThrow();

        assertThat(loaded.getClientId()).isEqualTo("client-a");
        assertThat(loaded.getRequestId()).isEqualTo("request-repo-1");
        assertThat(loaded.getLatency()).isEqualTo(6);
        assertThat(loaded.getRemainingTokens()).isEqualTo(40);
        assertThat(loaded.getCreatedDate()).isNotNull();
    }

    @Test
    void enforcesUniqueRequestIdForDuplicateProtection() {
        approvedRequestRepository.saveAndFlush(approvedRequest("request-repo-dup"));

        assertThatThrownBy(() -> approvedRequestRepository.saveAndFlush(approvedRequest("request-repo-dup")))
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

