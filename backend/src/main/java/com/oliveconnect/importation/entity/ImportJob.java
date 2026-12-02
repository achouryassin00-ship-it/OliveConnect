package com.oliveconnect.importation.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Journal d'exécution des imports JSON/CSV (collection import_jobs).
 */
@Document(collection = "import_jobs")
public class ImportJob {

    @Id
    private String id;

    private String nomFichier;
    private ImportType type;
    private String sha256;
    private ImportStatut statut;
    private Instant debutUtc;
    private Instant finUtc;
    private int totalLues;
    private int totalCreees;
    private int totalMisesAJour;
    private int totalRejetees;
    private int totalErreurs;
    private List<ImportErreur> erreurs = new ArrayList<>();
    private String declencheur;
    private String acteurId;
    private String message;

    @Version
    private Long version;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getNomFichier() {
        return nomFichier;
    }

    public void setNomFichier(String nomFichier) {
        this.nomFichier = nomFichier;
    }

    public ImportType getType() {
        return type;
    }

    public void setType(ImportType type) {
        this.type = type;
    }

    public String getSha256() {
        return sha256;
    }

    public void setSha256(String sha256) {
        this.sha256 = sha256;
    }

    public ImportStatut getStatut() {
        return statut;
    }

    public void setStatut(ImportStatut statut) {
        this.statut = statut;
    }

    public Instant getDebutUtc() {
        return debutUtc;
    }

    public void setDebutUtc(Instant debutUtc) {
        this.debutUtc = debutUtc;
    }

    public Instant getFinUtc() {
        return finUtc;
    }

    public void setFinUtc(Instant finUtc) {
        this.finUtc = finUtc;
    }

    public int getTotalLues() {
        return totalLues;
    }

    public void setTotalLues(int totalLues) {
        this.totalLues = totalLues;
    }

    public int getTotalCreees() {
        return totalCreees;
    }

    public void setTotalCreees(int totalCreees) {
        this.totalCreees = totalCreees;
    }

    public int getTotalMisesAJour() {
        return totalMisesAJour;
    }

    public void setTotalMisesAJour(int totalMisesAJour) {
        this.totalMisesAJour = totalMisesAJour;
    }

    public int getTotalRejetees() {
        return totalRejetees;
    }

    public void setTotalRejetees(int totalRejetees) {
        this.totalRejetees = totalRejetees;
    }

    public int getTotalErreurs() {
        return totalErreurs;
    }

    public void setTotalErreurs(int totalErreurs) {
        this.totalErreurs = totalErreurs;
    }

    public List<ImportErreur> getErreurs() {
        return erreurs;
    }

    public void setErreurs(List<ImportErreur> erreurs) {
        this.erreurs = erreurs;
    }

    public String getDeclencheur() {
        return declencheur;
    }

    public void setDeclencheur(String declencheur) {
        this.declencheur = declencheur;
    }

    public String getActeurId() {
        return acteurId;
    }

    public void setActeurId(String acteurId) {
        this.acteurId = acteurId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
