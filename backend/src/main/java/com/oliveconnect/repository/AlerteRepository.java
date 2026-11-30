package com.oliveconnect.repository;

import com.oliveconnect.entity.Alerte;
import com.oliveconnect.entity.CategorieAlerte;
import com.oliveconnect.entity.StatutAlerte;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AlerteRepository extends MongoRepository<Alerte, String> {

    boolean existsByParcelleIdAndCategorieAndStatut(String parcelleId, CategorieAlerte categorie, StatutAlerte statut);

    Optional<Alerte> findTopByParcelleIdAndCategorieOrderByHorodatageDetectionDesc(String parcelleId, CategorieAlerte categorie);

    List<Alerte> findByStatutOrderByHorodatageDetectionDesc(StatutAlerte statut);
}
