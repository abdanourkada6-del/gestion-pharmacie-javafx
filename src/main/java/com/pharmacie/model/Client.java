package com.pharmacie.model;

/**
 * Modèle représentant un client de la pharmacie (gestion du crédit / carnet).
 *
 * <p>Le champ {@code solde} (montant dû) n'est pas stocké en base : il est
 * calculé par le DAO comme la différence entre le total des ventes à crédit
 * non réglées et la somme des règlements du client.</p>
 */
public class Client {

    private int id;
    private String nom;
    private String telephone;
    private String adresse;
    private double plafondCredit;   // 0 = pas de limite
    private double solde;           // montant dû courant (calculé, non persisté)

    /** Constructeur vide. */
    public Client() {
    }

    /** Constructeur sans identifiant (avant insertion en base). */
    public Client(String nom, String telephone, String adresse, double plafondCredit) {
        this.nom = nom;
        this.telephone = telephone;
        this.adresse = adresse;
        this.plafondCredit = plafondCredit;
    }

    /** Constructeur complet avec identifiant et solde (lecture depuis la base). */
    public Client(int id, String nom, String telephone, String adresse,
                  double plafondCredit, double solde) {
        this.id = id;
        this.nom = nom;
        this.telephone = telephone;
        this.adresse = adresse;
        this.plafondCredit = plafondCredit;
        this.solde = solde;
    }

    /** @return true si le client dépasse son plafond de crédit (plafond > 0). */
    public boolean isEnDepassement() {
        return plafondCredit > 0 && solde > plafondCredit;
    }

    /**
     * @return la jauge d'endettement (0..1) = solde / plafond.
     *         Vaut 1 si pas de plafond et solde positif, 0 si rien dû.
     */
    public double tauxEndettement() {
        if (plafondCredit > 0) {
            return Math.min(1.0, solde / plafondCredit);
        }
        return solde > 0 ? 1.0 : 0.0;
    }

    // --- Getters / Setters ---------------------------------------------------

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }

    public String getTelephone() { return telephone; }
    public void setTelephone(String telephone) { this.telephone = telephone; }

    public String getAdresse() { return adresse; }
    public void setAdresse(String adresse) { this.adresse = adresse; }

    public double getPlafondCredit() { return plafondCredit; }
    public void setPlafondCredit(double plafondCredit) { this.plafondCredit = plafondCredit; }

    public double getSolde() { return solde; }
    public void setSolde(double solde) { this.solde = solde; }

    /** Affichage par défaut (utilisé dans la ListView et la ComboBox de la caisse). */
    @Override
    public String toString() {
        return nom;
    }
}
