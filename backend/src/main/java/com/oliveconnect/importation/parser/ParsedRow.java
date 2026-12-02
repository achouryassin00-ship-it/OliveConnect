package com.oliveconnect.importation.parser;

import java.util.Map;

public record ParsedRow(int lineNumber, Map<String, String> fields, boolean commaDecimal) {
}
