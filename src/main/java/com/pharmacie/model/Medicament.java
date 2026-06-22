package com.pharmacie.model;

import java.time.LocalDate;

/**
 * Modèle représentant un médicament de la pharmacie.
 * Simple POJO (Plain Old Java Object) utilisé par la couche DAO et les vues.
 */
public class Medicament {

    private int id;
    private String nom;
    private String description;
    private String categorie;
    private double prix;
    private int quantiteStock;
    private int seuilAlerte;
    private LocalDate dateExpiration;
    private boolean surOrdonnance;
    private boolean disponible;
    private String fournisseur;

    /** Constructeur vide (requis pour la construction progressive). */
    public Medicament() {
    }

    /** Constructeur complet sans identifiant (avant insertion en base). */
    public Medicament(String nom, String description, String categorie, double prix,
                      int quantiteStock, int seuilAlerte, LocalDate dateExpiration,
                      boolean surOrdonnance, boolean disponible, String fournisseur) {
        this.nom = nom;
        this.description = description;
        this.categorie = categorie;
        this.prix = prix;
        this.quantiteStock = quantiteStock;
        this.seuilAlerte = seuilAlerte;
        this.dateExpiration = dateExpiration;
        this.surOrdonnance = surOrdonnance;
        this.disponible = disponible;
        this.fournisseur = fournisseur;
    }

    /** Constructeur complet avec identifiant (lecture depuis la base). */
    public Medicament(int id, String nom, String description, String categorie, double prix,
                      int quantiteStock, int seuilAlerte, LocalDate dateExpiration,
                      boolean surOrdonnance, boolean disponible, String fournisseur) {
        this(nom, description, categorie, prix, quantiteStock, seuilAlerte,
                dateExpiration, surOrdonnance, disponible, fournisseur);
        this.id = id;
    }

    /** @return true si le stock actuel est inférieur ou égal au seuil d'alerte. */
    public boolean isStockFaible() {
        return quantiteStock <= seuilAlerte;
    }

    // --- Getters / Setters ---------------------------------------------------

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategorie() { return categorie; }
    public void setCategorie(String categorie) { this.categorie = categorie; }

    public double getPrix() { return prix; }
    public void setPrix(double prix) { this.prix = prix; }

    public int getQuantiteStock() { return quantiteStock; }
    public void setQuantiteStock(int quantiteStock) { this.quantiteStock = quantiteStock; }

    public int getSeuilAlerte() { return seuilAlerte; }
    public void setSeuilAlerte(int seuilAlerte) { this.seuilAlerte = seuilAlerte; }

    public LocalDate getDateExpiration() { return dateExpiration; }
    public void setDateExpiration(LocalDate dateExpiration) { this.dateExpiration = dateExpiration; }

    public boolean isSurOrdonnance() { return surOrdonnance; }
    public void setSurOrdonnance(boolean surOrdonnance) { this.surOrdonnance = surOrdonnance; }

    public boolean isDisponible() { return disponible; }
    public void setDisponible(boolean disponible) { this.disponible = disponible; }

    public String getFournisseur() { return fournisseur; }
    public void setFournisseur(String fournisseur) { this.fournisseur = fournisseur; }

    /** Représentation utilisée par défaut dans les listes/combos. */
    @Override
    public String toString() {
        return nom;
    }
}
