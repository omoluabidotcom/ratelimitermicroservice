package com.omoluabidotcom.ratelimiterservice.exception;

public class ClientDisabledException extends RuntimeException {

    public ClientDisabledException(String clientId) {
        super("Client is disabled: " + clientId);
    }
}

