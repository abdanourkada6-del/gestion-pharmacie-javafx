package com.pharmacie.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Modèle représentant une vente (ticket de caisse).
 *
 * <p>Une vente est l'en-tête d'un ticket : date, mode de paiement, remise
 * globale (en %), total après remise et statut payé. Le détail des médicaments
 * vendus est porté par la liste de {@link LigneVente}.</p>
 */
public class Vente {

    private int id;
    private LocalDateTime dateVente;
    private String modePaiement;          // "Espèces" | "Carte" | "Ordonnance"
    private double remise;                // pourcentage 0..100
    private double total;                 // montant après remise
    private boolean paye;
    private int clientId;                 // 0 = aucun client (vente réglée) ; >0 = vente à crédit
    private List<LigneVente> lignes = new ArrayList<>();

    /** Constructeur vide. */
    public Vente() {
    }

    /** Constructeur sans identifiant (avant insertion en base). */
    public Vente(LocalDateTime dateVente, String modePaiement, double remise,
                 double total, boolean paye, List<LigneVente> lignes) {
        this.dateVente = dateVente;
        this.modePaiement = modePaiement;
        this.remise = remise;
        this.total = total;
        this.paye = paye;
        if (lignes != null) {
            this.lignes = lignes;
        }
    }

    /** Constructeur complet avec identifiant (lecture depuis la base). */
    public Vente(int id, LocalDateTime dateVente, String modePaiement, double remise,
                 double total, boolean paye) {
        this.id = id;
        this.dateVente = dateVente;
        this.modePaiement = modePaiement;
        this.remise = remise;
        this.total = total;
        this.paye = paye;
    }

    /** @return le total brut (somme des sous-totaux des lignes, avant remise). */
    public double totalBrut() {
        return lignes.stream().mapToDouble(LigneVente::sousTotal).sum();
    }

    /** @return le nombre total d'articles (somme des quantités de toutes les lignes). */
    public int nombreArticles() {
        return lignes.stream().mapToInt(LigneVente::getQuantite).sum();
    }

    // --- Getters / Setters ---------------------------------------------------

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public LocalDateTime getDateVente() { return dateVente; }
    public void setDateVente(LocalDateTime dateVente) { this.dateVente = dateVente; }

    public String getModePaiement() { return modePaiement; }
    public void setModePaiement(String modePaiement) { this.modePaiement = modePaiement; }

    public double getRemise() { return remise; }
    public void setRemise(double remise) { this.remise = remise; }

    public double getTotal() { return total; }
    public void setTotal(double total) { this.total = total; }

    public boolean isPaye() { return paye; }
    public void setPaye(boolean paye) { this.paye = paye; }

    public int getClientId() { return clientId; }
    public void setClientId(int clientId) { this.clientId = clientId; }

    /** @return true s'il s'agit d'une vente à crédit (un client est rattaché). */
    public boolean isACredit() { return clientId > 0; }

    public List<LigneVente> getLignes() { return lignes; }
    public void setLignes(List<LigneVente> lignes) {
        this.lignes = (lignes != null) ? lignes : new ArrayList<>();
    }

    @Override
    public String toString() {
        return "Vente #" + id + " - " + String.format("%.2f DH", total);
    }
}
