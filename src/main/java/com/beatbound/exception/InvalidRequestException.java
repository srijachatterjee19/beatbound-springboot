package com.beatbound.exception;

/** A query parameter is out of range or malformed. Becomes a 400 with the message as the error. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
