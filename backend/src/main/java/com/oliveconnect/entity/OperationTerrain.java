package com.oliveconnect.entity;

import java.time.Instant;

public record OperationTerrain(StatutTournee statut, String recolteId, Double quantiteKg,
                              String acteur, Instant horodatage) {}
