package com.oliveconnect;

import com.oliveconnect.entity.StatutTournee;
import com.oliveconnect.entity.Tournee;
import com.oliveconnect.exception.BusinessConflictException;
import com.oliveconnect.repository.TourneeRepository;
import com.oliveconnect.service.TerrainService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@WithMockUser(username = "chef-terrain", roles = "CHEF_EQUIPE")
class TerrainIntegrationTest {
    @Autowired TerrainService terrain;
    @Autowired TourneeRepository tournees;

    private Tournee save(String chef, StatutTournee statut) {
        Tournee t = new Tournee();
        t.setCode("J07-" + UUID.randomUUID());
        t.setChefEquipeId(chef);
        t.setStatut(statut);
        return tournees.save(t);
    }

    @Test
    void refuseLectureEtEcritureHorsAffectation() {
        Tournee autre = save("autre-chef", StatutTournee.PLANIFIEE);
        assertFalse(terrain.list(0).getItems().stream().anyMatch(t -> autre.getId().equals(t.id())));
        assertThrows(AccessDeniedException.class, () -> terrain.detail(autre.getId()));
        assertThrows(AccessDeniedException.class, () -> terrain.transition(autre.getId(), autre.getVersion(), StatutTournee.EN_COURS));
    }

    @Test
    void interruptionPersisteEtProtegeLaVersion() {
        Tournee t = save("chef-terrain", StatutTournee.PLANIFIEE);
        var debut = terrain.transition(t.getId(), t.getVersion(), StatutTournee.EN_COURS);
        assertThrows(BusinessConflictException.class, () -> terrain.transition(t.getId(), t.getVersion(), StatutTournee.INTERROMPUE));
        terrain.transition(t.getId(), debut.version(), StatutTournee.INTERROMPUE);
        var persisted = tournees.findById(t.getId()).orElseThrow();
        assertEquals(StatutTournee.INTERROMPUE, persisted.getStatut());
        assertEquals(2, persisted.getOperations().size());
        assertThrows(BusinessConflictException.class, () -> terrain.transition(t.getId(), persisted.getVersion(), StatutTournee.EN_COURS));
    }

    @Test
    void refuseDemarrageApresAnnulation() {
        Tournee t = save("chef-terrain", StatutTournee.ANNULEE);
        assertThrows(BusinessConflictException.class, () -> terrain.transition(t.getId(), t.getVersion(), StatutTournee.EN_COURS));
        assertTrue(tournees.findById(t.getId()).orElseThrow().getOperations().isEmpty());
    }
}
