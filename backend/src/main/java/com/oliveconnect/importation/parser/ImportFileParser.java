package com.oliveconnect.importation.parser;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parseur robuste JSON et CSV (IMP-01, IMP-02, IMP-13).
 * Gère BOM UTF-8, repli ISO-8859-1, séparateur ';' ou ',', virgule décimale et dates ISO 8601.
 */
@Component
public class ImportFileParser {

    private final ObjectMapper objectMapper;

    public ImportFileParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<ParsedRow> parse(String filename, byte[] rawContent) {
        if (rawContent == null || rawContent.length == 0) {
            throw new StructuralImportException("Fichier vide.", 1);
        }

        String text = decodeBytes(rawContent).trim();
        if (text.isEmpty()) {
            throw new StructuralImportException("Fichier vide.", 1);
        }

        boolean isJson = (filename != null && filename.toLowerCase().endsWith(".json"))
                || text.startsWith("[")
                || text.startsWith("{");

        if (isJson) {
            return parseJson(text);
        }
        return parseCsv(text);
    }

    public String decodeBytes(byte[] raw) {
        int offset = 0;
        if (raw.length >= 3
                && (raw[0] & 0xFF) == 0xEF
                && (raw[1] & 0xFF) == 0xBB
                && (raw[2] & 0xFF) == 0xBF) {
            offset = 3;
        }
        ByteBuffer buffer = ByteBuffer.wrap(raw, offset, raw.length - offset);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(buffer)
                    .toString();
        } catch (CharacterCodingException ex) {
            return new String(raw, offset, raw.length - offset, StandardCharsets.ISO_8859_1);
        }
    }

    private List<ParsedRow> parseJson(String text) {
        JsonNode root;
        try {
            root = objectMapper.readTree(text);
        } catch (JsonProcessingException ex) {
            int line = ex.getLocation() != null ? Math.max(1, ex.getLocation().getLineNr()) : 1;
            throw new StructuralImportException("JSON mal formé ou tronqué : " + ex.getOriginalMessage(), line);
        }
        if (root == null || root.isNull()) {
            throw new StructuralImportException("JSON vide.", 1);
        }
        JsonNode arrayNode = root.isArray() ? root : (root.has("items") && root.get("items").isArray() ? root.get("items") : null);
        if (arrayNode == null) {
            throw new StructuralImportException("Le document JSON doit être un tableau d'objets.", 1);
        }
        if (arrayNode.isEmpty()) {
            throw new StructuralImportException("Le tableau JSON ne contient aucun enregistrement.", 1);
        }

        List<ParsedRow> rows = new ArrayList<>(arrayNode.size());
        int idx = 1;
        for (JsonNode item : arrayNode) {
            if (!item.isObject()) {
                throw new StructuralImportException("Chaque élément JSON doit être un objet.", idx);
            }
            Map<String, String> fields = new LinkedHashMap<>();
            item.fields().forEachRemaining(entry -> {
                JsonNode val = entry.getValue();
                fields.put(entry.getKey().trim(), val == null || val.isNull() ? null : val.asText());
            });
            rows.add(new ParsedRow(idx, fields, false));
            idx++;
        }
        return rows;
    }

    private List<ParsedRow> parseCsv(String text) {
        List<String> lines = splitCsvLines(text);
        if (lines.isEmpty()) {
            throw new StructuralImportException("Fichier CSV vide.", 1);
        }

        String headerLine = lines.get(0);
        char separator = detectSeparator(headerLine);
        boolean commaDecimal = separator == ';';
        List<String> headers = parseCsvLine(headerLine, separator);
        if (headers.isEmpty() || headers.stream().allMatch(String::isBlank)) {
            throw new StructuralImportException("En-tête CSV invalide ou vide.", 1);
        }
        for (int i = 0; i < headers.size(); i++) {
            String h = headers.get(i).trim();
            if (h.isEmpty()) {
                throw new StructuralImportException("Nom de colonne vide dans l'en-tête CSV.", 1);
            }
            headers.set(i, h);
        }

        List<ParsedRow> rows = new ArrayList<>();
        for (int lineIdx = 1; lineIdx < lines.size(); lineIdx++) {
            String rawLine = lines.get(lineIdx);
            if (rawLine.isBlank()) {
                continue;
            }
            List<String> values = parseCsvLine(rawLine, separator);
            Map<String, String> fields = new LinkedHashMap<>();
            for (int col = 0; col < headers.size(); col++) {
                String val = col < values.size() ? values.get(col).trim() : null;
                fields.put(headers.get(col), (val == null || val.isEmpty()) ? null : val);
            }
            rows.add(new ParsedRow(lineIdx + 1, fields, commaDecimal));
        }

        if (rows.isEmpty()) {
            throw new StructuralImportException("Aucune ligne de données dans le fichier CSV.", 1);
        }
        return rows;
    }

    private char detectSeparator(String headerLine) {
        int semicolons = 0;
        int commas = 0;
        boolean inQuotes = false;
        for (int i = 0; i < headerLine.length(); i++) {
            char c = headerLine.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                if (c == ';') semicolons++;
                else if (c == ',') commas++;
            }
        }
        return semicolons >= commas && semicolons > 0 ? ';' : ',';
    }

    private List<String> splitCsvLines(String text) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
                current.append(c);
            } else if ((c == '\n' || c == '\r') && !inQuotes) {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                lines.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        return lines;
    }

    private List<String> parseCsvLine(String line, char separator) {
        List<String> cols = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    sb.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == separator && !inQuotes) {
                cols.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        cols.add(sb.toString());
        return cols;
    }

    public static Double parseDouble(ParsedRow row, String key) {
        String raw = row.fields().get(key);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim();
        if (row.commaDecimal()) {
            normalized = normalized.replace(',', '.');
        }
        double val = Double.parseDouble(normalized);
        if (!Double.isFinite(val)) {
            throw new IllegalArgumentException("Nombre non fini");
        }
        return val;
    }

    public static Integer parseInteger(ParsedRow row, String key) {
        String raw = row.fields().get(key);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return Integer.parseInt(raw.trim());
    }

    public static Boolean parseBoolean(ParsedRow row, String key, boolean defaultValue) {
        String raw = row.fields().get(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        String lower = raw.trim().toLowerCase();
        if ("true".equals(lower) || "1".equals(lower) || "oui".equals(lower)) {
            return true;
        }
        if ("false".equals(lower) || "0".equals(lower) || "non".equals(lower)) {
            return false;
        }
        throw new IllegalArgumentException("Booléen invalide : " + raw);
    }

    public static Instant parseIsoInstant(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Horodatage manquant");
        }
        String trimmed = raw.trim();
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            try {
                return OffsetDateTime.parse(trimmed).toInstant();
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Format de date ISO 8601 UTC/offset attendu : " + trimmed);
            }
        }
    }
}
