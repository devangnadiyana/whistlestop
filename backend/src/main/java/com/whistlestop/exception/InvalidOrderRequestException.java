package com.whistlestop.exception;

/** An order request that cannot be accepted as sent, such as an unknown size or a pickup time outside opening hours. Mapped to 400. */
public class InvalidOrderRequestException extends RuntimeException {

    public InvalidOrderRequestException(String message) {
        super(message);
    }
}
