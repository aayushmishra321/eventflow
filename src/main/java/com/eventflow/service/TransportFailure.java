package com.eventflow.service;

public class TransportFailure extends RuntimeException {
    private final boolean permanent;

    public TransportFailure(String reason, boolean permanent) {
        super(reason);
        this.permanent = permanent;
    }

    public boolean permanent() {
        return permanent;
    }
}
