package com.eventflow.messaging;

public class DispatchUnavailableException extends RuntimeException {
    public DispatchUnavailableException() {
        super("The delivery queue is full or shutting down. Retry the request later.");
    }
}
