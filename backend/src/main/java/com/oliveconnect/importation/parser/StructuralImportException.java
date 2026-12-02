package com.oliveconnect.importation.parser;

/**
 * Exception levée lors d'une erreur structurelle d'un fichier d'import (IMP-01).
 */
public class StructuralImportException extends RuntimeException {

    private final int lineNumber;

    public StructuralImportException(String message) {
        this(message, 1);
    }

    public StructuralImportException(String message, int lineNumber) {
        super(message);
        this.lineNumber = lineNumber;
    }

    public int getLineNumber() {
        return lineNumber;
    }
}
