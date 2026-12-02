package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.config.MongoIndexConfig;
import com.oliveconnect.dto.LoginRequest;
import com.oliveconnect.dto.RegisterRequest;
import com.oliveconnect.entity.Role;
import com.oliveconnect.entity.SourcePosition;
import com.oliveconnect.entity.User;
import com.oliveconnect.entity.Verger;
import com.oliveconnect.repository.UserRepository;
import com.oliveconnect.repository.VergerRepository;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.service.AuthService;
import com.oliveconnect.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Tag("integration")
class P0SecurityAndAccountTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private MongoIndexConfig mongoIndexConfig;
    @Autowired private UserRepository userRepository;
    @Autowired private VergerRepository vergerRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private AuthService authService;
    @Autowired private UserService userService;

    private User agriculteurA;
    private User agriculteurB;
    private User chefEquipe;
    private User admin;
    private Verger vergerB;

    @BeforeEach
    void setup() {
        vergerRepository.deleteAll();
        userRepository.deleteAll();
        mongoIndexConfig.initIndexes();

        agriculteurA = userRepository.save(new User(null, "Ali A", "ali.a@sfax.tn",
                passwordEncoder.encode("Secret123!"), Set.of(Role.AGRICULTEUR), true));
        agriculteurB = userRepository.save(new User(null, "Sami B", "sami.b@sfax.tn",
                passwordEncoder.encode("Secret123!"), Set.of(Role.AGRICULTEUR), true));
        chefEquipe = userRepository.save(new User(null, "Chef", "chef@sfax.tn",
                passwordEncoder.encode("Secret123!"), Set.of(Role.CHEF_EQUIPE), true));
        admin = userRepository.save(new User(null, "Admin", "admin@sfax.tn",
                passwordEncoder.encode("Secret123!"), Set.of(Role.ADMINISTRATEUR), true));

        vergerB = vergerRepository.save(new Verger(null, "VRG-B-01", "Verger B", agriculteurB.getId(), "Sfax",
                new GeoJsonPoint(10.75, 34.74), 5.0, SourcePosition.AUTO, 10.0, 120, 2010, true));
    }

    @Test
    void AUT01_agriculteurAConsulteVergerB_retourne404AntiIdor() throws Exception {
        String tokenA = jwtService.generateToken(agriculteurA.getId(), agriculteurA.getEmail(), List.of("AGRICULTEUR"));
        mockMvc.perform(get("/api/vergers/" + vergerB.getId())
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());
    }

    @Test
    void AUT05_chefEquipeAppelleEndpointAdmin_retourne403() throws Exception {
        String tokenChef = jwtService.generateToken(chefEquipe.getId(), chefEquipe.getEmail(), List.of("CHEF_EQUIPE"));
        mockMvc.perform(get("/api/admin/imports")
                        .header("Authorization", "Bearer " + tokenChef))
                .andExpect(status().isForbidden());
    }

    @Test
    void AUT09_motDePasseBCryptEtAbsentDesReponsesJson() throws Exception {
        assertTrue(agriculteurA.getPassword().startsWith("$2a$") || agriculteurA.getPassword().startsWith("$2b$"));

        String tokenA = jwtService.generateToken(agriculteurA.getId(), agriculteurA.getEmail(), List.of("AGRICULTEUR"));
        String meJson = mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(meJson.contains("Secret123!"));
        assertFalse(meJson.contains("$2a$"));

        String loginJson = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("ali.a@sfax.tn", "Secret123!"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(loginJson.contains("Secret123!"));
        assertFalse(loginJson.contains("password"));
    }

    @Test
    void CPT01_emailNormaliseTrimEtMinuscules_doublonRetourne409() throws Exception {
        RegisterRequest first = new RegisterRequest("Ali Test", "Ali.Test@x.tn", "Password123!", null);
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(first)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email").value("ali.test@x.tn"));

        RegisterRequest second = new RegisterRequest("Ali Bis", "ali.test@x.tn", "Password123!", null);
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(second)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));

        var trimmed = authService.register(new RegisterRequest("Trim Test", "  Trim.User@x.tn ", "Password123!", null));
        assertEquals("trim.user@x.tn", trimmed.getUser().getEmail());
    }

    @Test
    void CPT07_desactiverDernierAdministrateurActif_estRefuse() {
        assertThrows(IllegalStateException.class, () -> userService.deactivateUser(admin.getId()));
    }
}
