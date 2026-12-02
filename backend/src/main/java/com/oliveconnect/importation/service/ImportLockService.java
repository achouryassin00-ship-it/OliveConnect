package com.oliveconnect.importation.service;

import com.oliveconnect.entity.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Verrou distribué atomique MongoDB (scheduler_locks) garantissant qu'un seul import
 * (manuel ou planifié) s'exécute à la fois (IMP-08 / CON-08).
 */
@Service
public class ImportLockService {

    public static final String LOCK_ID = "import-job";

    private final MongoTemplate mongoTemplate;
    private final long lockTtlSeconds;

    public ImportLockService(
            MongoTemplate mongoTemplate,
            @Value("${oliveconnect.import.lock-ttl-secondes:300}") long lockTtlSeconds) {
        this.mongoTemplate = mongoTemplate;
        this.lockTtlSeconds = lockTtlSeconds;
    }

    /**
     * Tente d'acquérir le verrou distribué atomiquement. Retourne un jeton de propriétaire si acquis, null sinon.
     */
    public String tryAcquire() {
        Instant now = Instant.now();
        Instant until = now.plusSeconds(Math.max(10L, lockTtlSeconds));
        String owner = "import-" + UUID.randomUUID();

        Query query = new Query(new Criteria().andOperator(
                Criteria.where("_id").is(LOCK_ID),
                new Criteria().orOperator(
                        Criteria.where("lockedUntil").lte(now),
                        Criteria.where("lockedUntil").is(null)
                )
        ));
        Update update = new Update()
                .set("owner", owner)
                .set("lockedAt", now)
                .set("lockedUntil", until);

        try {
            SchedulerLock lock = mongoTemplate.findAndModify(
                    query,
                    update,
                    FindAndModifyOptions.options().returnNew(true).upsert(true),
                    SchedulerLock.class
            );
            if (lock != null && owner.equals(lock.getOwner())) {
                return owner;
            }
            return null;
        } catch (DuplicateKeyException ex) {
            return null;
        }
    }

    public void release(String owner) {
        if (owner == null) {
            return;
        }
        Query query = new Query(Criteria.where("_id").is(LOCK_ID).and("owner").is(owner));
        Update update = new Update().set("lockedUntil", Instant.EPOCH);
        mongoTemplate.updateFirst(query, update, SchedulerLock.class);
    }
}
