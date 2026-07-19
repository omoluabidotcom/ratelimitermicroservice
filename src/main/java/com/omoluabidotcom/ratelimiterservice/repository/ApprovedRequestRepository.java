package com.omoluabidotcom.ratelimiterservice.repository;

import com.omoluabidotcom.ratelimiterservice.domain.ApprovedRequest;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovedRequestRepository extends JpaRepository<ApprovedRequest, Long> {

    boolean existsByRequestId(String requestId);
}

