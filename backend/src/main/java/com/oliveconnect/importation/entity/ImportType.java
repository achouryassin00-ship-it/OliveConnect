package com.oliveconnect.importation.entity;

/**
 * Types de fichiers d'importation supportés (référentiels et données dynamiques).
 */
public enum ImportType {
    VARIETES,
    VERGERS,
    PARCELLES,
    RESSOURCES,
    PRESSOIRS,
    RELEVES_MATURITE,
    METEO,
    CAPACITE_PRESSOIRS;

    public static ImportType fromStringOrFilename(String rawType, String filename) {
        if (rawType != null && !rawType.isBlank()) {
            try {
                return ImportType.valueOf(rawType.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        if (filename == null || filename.isBlank()) {
            return null;
        }
        String lower = filename.trim().toLowerCase();
        for (ImportType t : values()) {
            String prefix = t.name().toLowerCase() + "_";
            if (lower.startsWith(prefix) || lower.equals(t.name().toLowerCase() + ".csv")
                    || lower.equals(t.name().toLowerCase() + ".json")) {
                return t;
            }
        }
        return null;
    }
}
