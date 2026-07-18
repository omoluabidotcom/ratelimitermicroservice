package com.omoluabidotcom.ratelimiterservice.exception;

public class InvalidClientRequestException extends RuntimeException {

    public InvalidClientRequestException(String message) {
        super(message);
    }
}

