package com.oliveconnect.importation.entity;

public class ImportErreur {

    private int ligne;
    private String champ;
    private String motif;

    public ImportErreur() {
    }

    public ImportErreur(int ligne, String champ, String motif) {
        this.ligne = ligne;
        this.champ = champ;
        this.motif = motif;
    }

    public int getLigne() {
        return ligne;
    }

    public void setLigne(int ligne) {
        this.ligne = ligne;
    }

    public String getChamp() {
        return champ;
    }

    public void setChamp(String champ) {
        this.champ = champ;
    }

    public String getMotif() {
        return motif;
    }

    public void setMotif(String motif) {
        this.motif = motif;
    }
}
