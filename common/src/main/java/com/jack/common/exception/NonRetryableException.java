package com.jack.common.exception;

/** A failure that another attempt cannot fix. The inbox gives up on the event straight away. */
public class NonRetryableException extends RuntimeException {

    public NonRetryableException(String message) {
        super(message);
    }

    public NonRetryableException(String message, Throwable cause) {
        super(message, cause);
    }
}
