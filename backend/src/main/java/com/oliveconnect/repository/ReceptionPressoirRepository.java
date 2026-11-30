package com.oliveconnect.repository;

import com.oliveconnect.entity.ReceptionPressoir;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ReceptionPressoirRepository extends MongoRepository<ReceptionPressoir, String> {

    Optional<ReceptionPressoir> findByTourneeId(String tourneeId);

    boolean existsByTourneeId(String tourneeId);

    Optional<ReceptionPressoir> findByIdempotencyKey(String idempotencyKey);

    Optional<ReceptionPressoir> findByReference(String reference);
}
