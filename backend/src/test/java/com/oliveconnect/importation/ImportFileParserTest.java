package com.oliveconnect.importation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.importation.parser.CsvSanitizer;
import com.oliveconnect.importation.parser.ImportFileParser;
import com.oliveconnect.importation.parser.ParsedRow;
import com.oliveconnect.importation.parser.StructuralImportException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ImportFileParserTest {

    private final ImportFileParser parser = new ImportFileParser(new ObjectMapper());

    @Test
    void IMP01_fichierVideOuJsonTronque_rejetComplet() {
        assertThrows(StructuralImportException.class, () -> parser.parse("varietes_20261202-0800.csv", new byte[0]));
        assertThrows(StructuralImportException.class, () -> parser.parse("ressources_20261202-0800.json", "[{\"code\":\"A\"".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void IMP02_csvSemicolonBomIso88591_parseAvecSucces() {
        byte[] bom = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] content = "code;nom;seuilMaturite;rendementMoyenTHa\nZAL;Zalmati;0,78;2,10\n".getBytes(StandardCharsets.UTF_8);
        byte[] full = new byte[bom.length + content.length];
        System.arraycopy(bom, 0, full, 0, bom.length);
        System.arraycopy(content, 0, full, bom.length, content.length);

        List<ParsedRow> rows = parser.parse("varietes_20261202-0800.csv", full);
        assertEquals(1, rows.size());
        assertEquals("ZAL", rows.get(0).fields().get("code"));
        assertEquals(0.78, ImportFileParser.parseDouble(rows.get(0), "seuilMaturite"));

        byte[] isoBytes = "code;nom\nCH;Chétoui\n".getBytes(StandardCharsets.ISO_8859_1);
        List<ParsedRow> isoRows = parser.parse("varietes_20261202-0800.csv", isoBytes);
        assertEquals("Chétoui", isoRows.get(0).fields().get("nom"));
    }

    @Test
    void IMP12_formuleCsv_neutralisee() {
        assertEquals("'=CMD()", CsvSanitizer.neutralize("=CMD()"));
        assertEquals("'+1+1", CsvSanitizer.neutralize("+1+1"));
        assertEquals("'-2", CsvSanitizer.neutralize("-2"));
        assertEquals("'@SUM", CsvSanitizer.neutralize("@SUM"));
        assertEquals("Normal", CsvSanitizer.neutralize("Normal"));
    }

    @Test
    void IMP13_dateFormatAmbigu_rejet() {
        assertEquals(Instant.parse("2026-12-02T08:30:00Z"), ImportFileParser.parseIsoInstant("2026-12-02T08:30:00Z"));
        assertThrows(IllegalArgumentException.class, () -> ImportFileParser.parseIsoInstant("02/12/2026 08:30"));
    }
}
