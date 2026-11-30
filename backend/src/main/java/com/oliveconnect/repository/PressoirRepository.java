package com.oliveconnect.repository;

import com.oliveconnect.entity.Pressoir;
import com.oliveconnect.entity.StatutPressoir;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PressoirRepository extends MongoRepository<Pressoir, String> {

    Optional<Pressoir> findByCode(String code);

    Optional<Pressoir> findByIdAndActifTrue(String id);

    List<Pressoir> findByActifTrueOrderByCodeAsc();

    List<Pressoir> findByActifTrueAndStatutOrderByCodeAsc(StatutPressoir statut);
}
