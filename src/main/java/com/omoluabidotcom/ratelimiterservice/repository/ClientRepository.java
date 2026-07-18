package com.omoluabidotcom.ratelimiterservice.repository;

import com.omoluabidotcom.ratelimiterservice.domain.Client;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClientRepository extends JpaRepository<Client, String> {
}

