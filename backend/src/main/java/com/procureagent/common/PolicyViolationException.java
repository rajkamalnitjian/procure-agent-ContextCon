package com.procureagent.common;

/** Thrown when a service refuses an action because policy does not allow it. */
public class PolicyViolationException extends RuntimeException {
    public PolicyViolationException(String message) {
        super(message);
    }
}
