package com.oliveconnect.service;

import com.oliveconnect.dto.PageResponse;
import com.oliveconnect.entity.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import com.oliveconnect.exception.*;
import com.oliveconnect.repository.*;
import com.oliveconnect.security.SecurityService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Service
public class TerrainService {
    private final TourneeRepository tournees;
    private final RecolteRepository recoltes;
    private final VergerRepository vergers;
    private final RessourceRepository ressources;
    private final UserRepository users;
    private final SecurityService security;
    private final Clock clock;

    public TerrainService(TourneeRepository tournees, RecolteRepository recoltes, VergerRepository vergers,
                          RessourceRepository ressources, UserRepository users, SecurityService security, Clock clock) {
        this.tournees = tournees;
        this.recoltes = recoltes;
        this.vergers = vergers;
        this.ressources = ressources;
        this.users = users;
        this.security = security;
        this.clock = clock;
    }

    public record Etape(String id, String reference, String verger, Double estimationKg) {}
    public record Detail(String id, String code, Instant debut, Instant fin, StatutTournee statut,
                         Long version, String chef, List<String> equipe, List<String> tracteurs,
                         List<String> bennes, List<Etape> etapes, List<OperationTerrain> operations) {}

    private Tournee assigned(String id) {
        Tournee t = tournees.findByIdAndActifTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tournée introuvable."));
        if (!security.isOwner(t.getChefEquipeId())) throw new AccessDeniedException("Tournée non affectée.");
        return t;
    }

    public PageResponse<Detail> list(int page) {
        var request = PageRequest.of(Math.max(0, page), 10, Sort.by("debut", "id"));
        var result = tournees.findByActifTrueAndChefEquipeId(security.getCurrentUserId(), request);
        return new PageResponse<>(result.map(this::describe).getContent(), result.getNumber(),
                result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    public Detail detail(String id) {
        return describe(assigned(id));
    }

    private List<String> labels(List<String> ids) {
        return ids.stream().map(id -> ressources.findById(id)
                .map(r -> r.getCode() + " · " + r.getLibelle()).orElse(id)).toList();
    }

    private Detail describe(Tournee t) {
        List<Etape> etapes = t.getRecolteIds().stream().map(id -> {
            Recolte r = recoltes.findById(id).orElseThrow(() -> new BusinessConflictException("Récolte associée introuvable."));
            String verger = vergers.findById(r.getVergerId()).map(Verger::getNom).orElse(r.getVergerId());
            return new Etape(id, r.getReference(), verger, r.getQuantiteEstimeeKg());
        }).toList();
        return new Detail(t.getId(), t.getCode(), t.getDebut(), t.getFin(), t.getStatut(), t.getVersion(),
                actor(t), labels(t.getOuvrierIds()), labels(t.getTracteurIds()), labels(t.getBenneIds()),
                etapes, t.getOperations());
    }

    private String actor(Tournee t) {
        return users.findById(t.getChefEquipeId()).map(User::getName).orElse(t.getChefEquipeId());
    }

    private void checkVersion(Tournee t, Long version) {
        if (!Objects.equals(t.getVersion(), version)) throw new BusinessConflictException("Version périmée.");
    }

    public Detail transition(String id, Long version, StatutTournee cible) {
        Tournee t = assigned(id);
        checkVersion(t, version);
        if (!(cible == StatutTournee.EN_COURS || cible == StatutTournee.TERMINEE || cible == StatutTournee.INTERROMPUE)
                || !t.getStatut().peutPasserA(cible)) throw new BusinessConflictException("Transition interdite.");
        if (cible == StatutTournee.TERMINEE && !t.getRecolteIds().stream().allMatch(r -> recorded(t, r)))
            throw new BusinessConflictException("Quantité manquante pour une récolte.");
        t.setStatut(cible);
        t.getOperations().add(new OperationTerrain(cible, null, null, actor(t), clock.instant()));
        return describe(tournees.save(t));
    }

    private boolean recorded(Tournee t, String recolteId) {
        return t.getOperations().stream().anyMatch(op -> recolteId.equals(op.recolteId()));
    }

    public Detail quantity(String id, String recolteId, Long version, double kg) {
        Tournee t = assigned(id);
        if (!Double.isFinite(kg) || kg <= 0) throw new ValidationException("Quantité positive requise.");
        if (!t.getRecolteIds().contains(recolteId)) throw new ResourceNotFoundException("Récolte hors tournée.");
        checkVersion(t, version);
        if (t.getStatut() != StatutTournee.EN_COURS || recorded(t, recolteId))
            throw new BusinessConflictException("Saisie déjà effectuée ou tournée fermée.");
        double capacite = ressources.findAllById(t.getBenneIds()).stream()
                .map(Ressource::getCapaciteKg).filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum();
        double dejaCollecte = t.getOperations().stream().map(OperationTerrain::quantiteKg)
                .filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum();
        if (dejaCollecte + kg > capacite) {
            throw new ValidationException("Capacité des bennes dépassée.", java.util.Map.of("capaciteKg", "Capacité dépassée."));
        }
        t.getOperations().add(new OperationTerrain(t.getStatut(), recolteId, kg, actor(t), clock.instant()));
        return describe(tournees.save(t));
    }
}
