package com.pharmacie.util;

import com.pharmacie.model.Client;
import com.pharmacie.model.Medicament;
import com.pharmacie.model.Vente;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Export des données vers des fichiers CSV (séparateur « ; » compatible Excel FR).
 * Un BOM UTF-8 est écrit en tête pour un affichage correct des accents.
 */
public final class CSVExporter {

    private static final String SEP = ";";
    private static final char BOM = '﻿';
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private CSVExporter() {
    }

    /**
     * Exporte une liste de médicaments vers un fichier CSV.
     *
     * @param medicaments données à exporter
     * @param file        fichier de destination
     * @throws IOException en cas d'erreur d'écriture
     */
    public static void exportMedicaments(List<Medicament> medicaments, File file) throws IOException {
        try (BufferedWriter w = newWriter(file)) {
            w.write(BOM);
            w.write(String.join(SEP,
                    "ID", "Nom", "Description", "Catégorie", "Prix", "Stock",
                    "Seuil", "Expiration", "Sur ordonnance", "Disponible", "Fournisseur"));
            w.newLine();
            for (Medicament m : medicaments) {
                w.write(String.join(SEP,
                        String.valueOf(m.getId()),
                        esc(m.getNom()),
                        esc(m.getDescription()),
                        esc(m.getCategorie()),
                        String.format("%.2f", m.getPrix()),
                        String.valueOf(m.getQuantiteStock()),
                        String.valueOf(m.getSeuilAlerte()),
                        m.getDateExpiration() != null ? m.getDateExpiration().toString() : "",
                        m.isSurOrdonnance() ? "Oui" : "Non",
                        m.isDisponible() ? "Oui" : "Non",
                        esc(m.getFournisseur())));
                w.newLine();
            }
        }
    }

    /**
     * Exporte l'historique des ventes (tickets de caisse) vers un fichier CSV.
     * En-têtes : ID;Date;Mode;Remise;Total;Payé.
     *
     * @param ventes données à exporter
     * @param file   fichier de destination
     * @throws IOException en cas d'erreur d'écriture
     */
    public static void exportVentes(List<Vente> ventes, File file) throws IOException {
        try (BufferedWriter w = newWriter(file)) {
            w.write(BOM);
            w.write(String.join(SEP,
                    "ID", "Date", "Mode", "Remise (%)", "Total (DH)", "Payé"));
            w.newLine();
            for (Vente v : ventes) {
                w.write(String.join(SEP,
                        String.valueOf(v.getId()),
                        v.getDateVente() != null ? v.getDateVente().format(DATE_FMT) : "",
                        esc(v.getModePaiement()),
                        String.format("%.2f", v.getRemise()),
                        String.format("%.2f", v.getTotal()),
                        v.isPaye() ? "Oui" : "Non"));
                w.newLine();
            }
        }
    }

    /**
     * Exporte la liste des clients et leur solde dû vers un fichier CSV.
     * En-têtes : ID;Nom;Téléphone;Adresse;Plafond;Solde dû.
     *
     * @param clients données à exporter
     * @param file    fichier de destination
     * @throws IOException en cas d'erreur d'écriture
     */
    public static void exportClients(List<Client> clients, File file) throws IOException {
        try (BufferedWriter w = newWriter(file)) {
            w.write(BOM);
            w.write(String.join(SEP,
                    "ID", "Nom", "Téléphone", "Adresse", "Plafond (DH)", "Solde dû (DH)"));
            w.newLine();
            for (Client c : clients) {
                w.write(String.join(SEP,
                        String.valueOf(c.getId()),
                        esc(c.getNom()),
                        esc(c.getTelephone()),
                        esc(c.getAdresse()),
                        String.format("%.2f", c.getPlafondCredit()),
                        String.format("%.2f", c.getSolde())));
                w.newLine();
            }
        }
    }

    private static BufferedWriter newWriter(File file) throws IOException {
        return new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8));
    }

    /** Échappe un champ CSV (gère valeurs nulles, séparateurs, guillemets et retours ligne). */
    private static String esc(String value) {
        if (value == null) {
            return "";
        }
        String v = value;
        if (v.contains(SEP) || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
