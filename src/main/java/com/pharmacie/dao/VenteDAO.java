package com.pharmacie.dao;

import com.pharmacie.model.LigneVente;
import com.pharmacie.model.Vente;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DAO pour l'entité {@link Vente} (ticket de caisse) et ses {@link LigneVente}.
 *
 * <p>L'enregistrement d'une vente est <b>transactionnel</b> : insertion de
 * l'en-tête, insertion des lignes et décrémentation du stock des médicaments
 * se font dans une seule transaction (rollback complet en cas d'erreur, par
 * exemple un stock insuffisant). Toutes les requêtes utilisent des
 * {@link PreparedStatement} (protection anti-injection SQL).</p>
 */
public class VenteDAO {

    /** Construit l'en-tête d'une {@link Vente} à partir d'une ligne de résultat. */
    private Vente map(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("date_vente");
        Vente v = new Vente(
                rs.getInt("id"),
                ts != null ? ts.toLocalDateTime() : null,
                rs.getString("mode_paiement"),
                rs.getDouble("remise"),
                rs.getDouble("total"),
                rs.getBoolean("paye")
        );
        int clientId = rs.getInt("client_id");   // 0 si NULL (vente réglée)
        v.setClientId(rs.wasNull() ? 0 : clientId);
        return v;
    }

    // --- Lecture ------------------------------------------------------------

    /** @return toutes les ventes (en-têtes seuls), triées par date décroissante. */
    public List<Vente> listerVentes() throws SQLException {
        String sql = "SELECT * FROM vente ORDER BY date_vente DESC, id DESC";
        List<Vente> list = new ArrayList<>();
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        }
        return list;
    }

    /**
     * Charge les lignes (détail) d'une vente, avec le nom du médicament (jointure).
     *
     * @param venteId identifiant de la vente
     * @return la liste des lignes de cette vente
     */
    public List<LigneVente> getLignes(int venteId) throws SQLException {
        String sql = "SELECT lv.*, m.nom AS medicament_nom " +
                "FROM ligne_vente lv JOIN medicament m ON lv.medicament_id = m.id " +
                "WHERE lv.vente_id = ? ORDER BY lv.id";
        List<LigneVente> list = new ArrayList<>();
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql)) {
            ps.setInt(1, venteId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LigneVente l = new LigneVente(
                            rs.getInt("medicament_id"),
                            rs.getString("medicament_nom"),
                            rs.getInt("quantite"),
                            rs.getDouble("prix_unitaire"));
                    l.setId(rs.getInt("id"));
                    l.setVenteId(rs.getInt("vente_id"));
                    list.add(l);
                }
            }
        }
        return list;
    }

    // --- Écriture (transaction de validation) -------------------------------

    /**
     * Enregistre une vente complète dans une transaction :
     * <ol>
     *   <li>vérifie le stock disponible de chaque médicament (verrou {@code FOR UPDATE}) ;</li>
     *   <li>insère l'en-tête de vente puis ses lignes ;</li>
     *   <li>décrémente le stock de chaque médicament vendu.</li>
     * </ol>
     * En cas d'erreur (stock insuffisant, problème SQL), la transaction est
     * annulée (rollback) et aucune donnée n'est modifiée.
     *
     * @param v vente à enregistrer (doit contenir au moins une ligne)
     * @return true si la vente a été enregistrée ; l'id généré est renseigné dans {@code v}
     * @throws SQLException si le panier est vide, le stock insuffisant, ou en cas d'erreur SQL
     */
    public boolean enregistrerVente(Vente v) throws SQLException {
        if (v.getLignes() == null || v.getLignes().isEmpty()) {
            throw new SQLException("Le panier est vide : impossible d'enregistrer la vente.");
        }

        Connection conn = Database.getConnection();
        boolean previousAutoCommit = conn.getAutoCommit();
        try {
            conn.setAutoCommit(false);

            // 1) Vérification du stock disponible pour chaque ligne (verrouillage)
            String checkSql = "SELECT nom, quantite_stock FROM medicament WHERE id = ? FOR UPDATE";
            try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
                for (LigneVente l : v.getLignes()) {
                    ps.setInt(1, l.getMedicamentId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new SQLException("Médicament introuvable (id = " + l.getMedicamentId() + ").");
                        }
                        int stock = rs.getInt("quantite_stock");
                        if (stock < l.getQuantite()) {
                            throw new SQLException("Stock insuffisant pour « " + rs.getString("nom")
                                    + " » : disponible = " + stock + ", demandé = " + l.getQuantite() + ".");
                        }
                    }
                }
            }

            // 2) Insertion de l'en-tête de vente (client_id renseigné si vente à crédit)
            String insertVente = "INSERT INTO vente (date_vente, mode_paiement, remise, total, paye, client_id) " +
                    "VALUES (?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(insertVente, Statement.RETURN_GENERATED_KEYS)) {
                LocalDateTime date = v.getDateVente() != null ? v.getDateVente() : LocalDateTime.now();
                ps.setTimestamp(1, Timestamp.valueOf(date));
                ps.setString(2, v.getModePaiement());
                ps.setDouble(3, v.getRemise());
                ps.setDouble(4, v.getTotal());
                ps.setBoolean(5, v.isPaye());
                if (v.getClientId() > 0) {
                    ps.setInt(6, v.getClientId());
                } else {
                    ps.setNull(6, java.sql.Types.INTEGER);
                }
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        v.setId(keys.getInt(1));
                    }
                }
            }

            // 3) Insertion des lignes + décrémentation du stock
            String insertLigne = "INSERT INTO ligne_vente (vente_id, medicament_id, quantite, prix_unitaire) " +
                    "VALUES (?, ?, ?, ?)";
            String updateStock = "UPDATE medicament SET quantite_stock = quantite_stock - ? WHERE id = ?";
            try (PreparedStatement psLigne = conn.prepareStatement(insertLigne);
                 PreparedStatement psStock = conn.prepareStatement(updateStock)) {
                for (LigneVente l : v.getLignes()) {
                    psLigne.setInt(1, v.getId());
                    psLigne.setInt(2, l.getMedicamentId());
                    psLigne.setInt(3, l.getQuantite());
                    psLigne.setDouble(4, l.getPrixUnitaire());
                    psLigne.executeUpdate();

                    psStock.setInt(1, l.getQuantite());
                    psStock.setInt(2, l.getMedicamentId());
                    psStock.executeUpdate();
                }
            }

            conn.commit();
            return true;
        } catch (SQLException e) {
            conn.rollback();   // annulation complète : ni vente, ni lignes, ni stock modifié
            throw e;
        } finally {
            conn.setAutoCommit(previousAutoCommit);
        }
    }

    /**
     * Supprime une vente et restitue le stock des médicaments concernés,
     * dans une transaction. Les lignes sont supprimées automatiquement
     * (contrainte {@code ON DELETE CASCADE}).
     *
     * @param id identifiant de la vente
     * @return true si la suppression a réussi
     */
    public boolean supprimerVente(int id) throws SQLException {
        Connection conn = Database.getConnection();
        boolean previousAutoCommit = conn.getAutoCommit();
        try {
            conn.setAutoCommit(false);

            // 1) Restitution du stock à partir des lignes de la vente
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE medicament m " +
                            "JOIN ligne_vente lv ON lv.medicament_id = m.id " +
                            "SET m.quantite_stock = m.quantite_stock + lv.quantite " +
                            "WHERE lv.vente_id = ?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }

            // 2) Suppression de la vente (les lignes partent en cascade)
            int rows;
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM vente WHERE id = ?")) {
                ps.setInt(1, id);
                rows = ps.executeUpdate();
            }

            conn.commit();
            return rows > 0;
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(previousAutoCommit);
        }
    }

    // --- Statistiques (utilisées par le tableau de bord) --------------------

    /** @return le nombre total de ventes (tickets). */
    public int count() throws SQLException {
        try (PreparedStatement ps = Database.getConnection().prepareStatement("SELECT COUNT(*) FROM vente");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /** @return le chiffre d'affaires total (somme des totaux de toutes les ventes). */
    public double chiffreAffaires() throws SQLException {
        try (PreparedStatement ps = Database.getConnection().prepareStatement(
                "SELECT COALESCE(SUM(total), 0) FROM vente");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getDouble(1) : 0;
        }
    }

    /** @return le chiffre d'affaires réalisé aujourd'hui (ventes du jour courant). */
    public double chiffreAffairesDuJour() throws SQLException {
        try (PreparedStatement ps = Database.getConnection().prepareStatement(
                "SELECT COALESCE(SUM(total), 0) FROM vente WHERE DATE(date_vente) = CURDATE()");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getDouble(1) : 0;
        }
    }

    /**
     * @param limit nombre de médicaments à retourner
     * @return les médicaments les plus vendus (nom → quantité totale vendue),
     *         agrégés sur les lignes de vente, pour le BarChart du tableau de bord
     */
    public Map<String, Integer> topMedicaments(int limit) throws SQLException {
        String sql = "SELECT m.nom AS nom, SUM(lv.quantite) AS total " +
                "FROM ligne_vente lv JOIN medicament m ON lv.medicament_id = m.id " +
                "GROUP BY m.nom ORDER BY total DESC LIMIT ?";
        Map<String, Integer> map = new LinkedHashMap<>();
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put(rs.getString("nom"), rs.getInt("total"));
                }
            }
        }
        return map;
    }
}
