package com.tivnox.server.session.domain;

public enum SessionState {
    LOCKED,
    STARTING,
    RUNNING,
    GRACE,
    EXPIRED
}
