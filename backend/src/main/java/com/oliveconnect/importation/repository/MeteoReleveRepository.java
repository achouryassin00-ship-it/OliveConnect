package com.oliveconnect.importation.repository;

import com.oliveconnect.importation.entity.MeteoReleve;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.Optional;

public interface MeteoReleveRepository extends MongoRepository<MeteoReleve, String> {

    Optional<MeteoReleve> findByZoneAndHorodatage(String zone, Instant horodatage);
}
