package com.schemathesis.model.domain;

public enum RunStatus {
    QUEUED,
    RUNNING,
    PASSED,
    FAILED,
    ERROR,
    CANCELLED
}
