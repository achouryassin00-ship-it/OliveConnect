package com.oliveconnect.importation.parser;

/**
 * Neutralise les formules CSV potentiellement dangereuses à l'export (IMP-12).
 */
public final class CsvSanitizer {

    private CsvSanitizer() {
    }

    public static String neutralize(String cell) {
        if (cell == null || cell.isEmpty()) {
            return cell;
        }
        char first = cell.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@') {
            return "'" + cell;
        }
        return cell;
    }
}
