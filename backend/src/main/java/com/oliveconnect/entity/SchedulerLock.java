package com.oliveconnect.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Verrou distribué léger en base MongoDB pour garantir l'exclusion mutuelle des tâches planifiées.
 */
@Document(collection = "scheduler_locks")
public class SchedulerLock {

    @Id
    private String id;

    private String owner;

    private Instant lockedAt;

    private Instant lockedUntil;

    public SchedulerLock() {
    }

    public SchedulerLock(String id, String owner, Instant lockedAt, Instant lockedUntil) {
        this.id = id;
        this.owner = owner;
        this.lockedAt = lockedAt;
        this.lockedUntil = lockedUntil;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getOwner() {
        return owner;
    }

    public void setOwner(String owner) {
        this.owner = owner;
    }

    public Instant getLockedAt() {
        return lockedAt;
    }

    public void setLockedAt(Instant lockedAt) {
        this.lockedAt = lockedAt;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public void setLockedUntil(Instant lockedUntil) {
        this.lockedUntil = lockedUntil;
    }
}
