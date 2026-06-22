package com.pharmacie.model;

import java.time.LocalDateTime;

/**
 * Modèle représentant un règlement (paiement) effectué par un client
 * pour réduire son ardoise (solde dû).
 */
public class Reglement {

    private int id;
    private int clientId;
    private LocalDateTime dateReglement;
    private double montant;

    /** Constructeur vide. */
    public Reglement() {
    }

    /** Constructeur sans identifiant (avant insertion en base). */
    public Reglement(int clientId, LocalDateTime dateReglement, double montant) {
        this.clientId = clientId;
        this.dateReglement = dateReglement;
        this.montant = montant;
    }

    /** Constructeur complet avec identifiant (lecture depuis la base). */
    public Reglement(int id, int clientId, LocalDateTime dateReglement, double montant) {
        this(clientId, dateReglement, montant);
        this.id = id;
    }

    // --- Getters / Setters ---------------------------------------------------

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getClientId() { return clientId; }
    public void setClientId(int clientId) { this.clientId = clientId; }

    public LocalDateTime getDateReglement() { return dateReglement; }
    public void setDateReglement(LocalDateTime dateReglement) { this.dateReglement = dateReglement; }

    public double getMontant() { return montant; }
    public void setMontant(double montant) { this.montant = montant; }

    @Override
    public String toString() {
        return "Règlement #" + id + " - " + String.format("%.2f DH", montant);
    }
}
