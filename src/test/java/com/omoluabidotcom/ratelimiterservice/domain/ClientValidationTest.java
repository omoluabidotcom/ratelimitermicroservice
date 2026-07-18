package com.omoluabidotcom.ratelimiterservice.domain;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ClientValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        validatorFactory.close();
    }

    @Test
    void validClientHasNoViolations() {
        Client client = validClient();

        Set<ConstraintViolation<Client>> violations = validator.validate(client);

        assertThat(violations).isEmpty();
    }

    @Test
    void blankClientIdIsRejected() {
        Client client = validClient();
        client.setClientId(" ");

        assertThat(validator.validate(client)).extracting(ConstraintViolation::getPropertyPath)
                .anyMatch(path -> path.toString().equals("clientId"));
    }

    @Test
    void invalidQuotaValuesAreRejected() {
        Client client = validClient();
        client.setRequestsPerMinute(0);
        client.setBurstCapacity(0);

        Set<ConstraintViolation<Client>> violations = validator.validate(client);

        assertThat(violations).extracting(v -> v.getPropertyPath().toString())
                .contains("requestsPerMinute", "burstCapacity");
    }

    private static Client validClient() {
        Client client = new Client();
        client.setClientId("client-1");
        client.setClientName("Client One");
        client.setRequestsPerMinute(60);
        client.setBurstCapacity(100);
        client.setEnabled(Boolean.TRUE);
        return client;
    }
}

