package com.oj.platform.module.judge.sandbox;

import lombok.Data;

import java.time.Instant;

@Data
public class PooledContainer {
    public enum Status { IDLE, BUSY, UNHEALTHY }

    private String containerId;
    private String language;
    private String image;
    private Status status = Status.IDLE;
    private Instant lastUsedAt = Instant.now();
    private int useCount;

    public boolean isIdle() { return status == Status.IDLE; }
    public boolean isBusy() { return status == Status.BUSY; }

    public void markBusy() {
        this.status = Status.BUSY;
        this.lastUsedAt = Instant.now();
        this.useCount++;
    }

    public void markIdle() {
        this.status = Status.IDLE;
        this.lastUsedAt = Instant.now();
    }

    public void markUnhealthy() {
        this.status = Status.UNHEALTHY;
    }
}
