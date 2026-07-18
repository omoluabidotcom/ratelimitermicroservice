package com.omoluabidotcom.ratelimiterservice.exception;

public class ClientAlreadyExistsException extends RuntimeException {

    public ClientAlreadyExistsException(String clientId) {
        super("Client already exists: " + clientId);
    }
}

