package com.pharmacie.model;

/**
 * Ligne d'un ticket de vente : un médicament vendu en une certaine quantité,
 * à un prix unitaire figé au moment de la vente.
 *
 * <p>Le champ {@code medicamentNom} n'est pas stocké en base : il est rempli
 * pour l'affichage (panier et historique) à partir d'une jointure ou du
 * médicament choisi dans l'interface.</p>
 */
public class LigneVente {

    private int id;
    private int venteId;
    private int medicamentId;
    private String medicamentNom;   // affichage uniquement (non persisté)
    private int quantite;
    private double prixUnitaire;

    /** Constructeur vide. */
    public LigneVente() {
    }

    /** Constructeur pratique utilisé lors de l'ajout au panier (avant insertion). */
    public LigneVente(int medicamentId, String medicamentNom, int quantite, double prixUnitaire) {
        this.medicamentId = medicamentId;
        this.medicamentNom = medicamentNom;
        this.quantite = quantite;
        this.prixUnitaire = prixUnitaire;
    }

    /** @return le sous-total de la ligne (quantité × prix unitaire). */
    public double sousTotal() {
        return quantite * prixUnitaire;
    }

    // --- Getters / Setters ---------------------------------------------------

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getVenteId() { return venteId; }
    public void setVenteId(int venteId) { this.venteId = venteId; }

    public int getMedicamentId() { return medicamentId; }
    public void setMedicamentId(int medicamentId) { this.medicamentId = medicamentId; }

    public String getMedicamentNom() { return medicamentNom; }
    public void setMedicamentNom(String medicamentNom) { this.medicamentNom = medicamentNom; }

    public int getQuantite() { return quantite; }
    public void setQuantite(int quantite) { this.quantite = quantite; }

    public double getPrixUnitaire() { return prixUnitaire; }
    public void setPrixUnitaire(double prixUnitaire) { this.prixUnitaire = prixUnitaire; }

    @Override
    public String toString() {
        return medicamentNom + " x" + quantite;
    }
}
