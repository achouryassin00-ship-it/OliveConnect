package com.oliveconnect.repository;

import com.oliveconnect.entity.Pesee;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PeseeRepository extends MongoRepository<Pesee, String> {

    Optional<Pesee> findByReceptionIdAndRecolteId(String receptionId, String recolteId);

    boolean existsByReceptionIdAndRecolteId(String receptionId, String recolteId);

    List<Pesee> findByReceptionId(String receptionId);

    Optional<Pesee> findByIdempotencyKey(String idempotencyKey);

    Optional<Pesee> findByReference(String reference);
}
