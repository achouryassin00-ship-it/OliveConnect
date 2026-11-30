package com.oliveconnect.entity;

public enum GradeQualite {
    EXTRA_VIERGE("A"),
    VIERGE("B"),
    COURANTE("C"),
    LAMPANTE("D");

    private final String code;

    GradeQualite(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
