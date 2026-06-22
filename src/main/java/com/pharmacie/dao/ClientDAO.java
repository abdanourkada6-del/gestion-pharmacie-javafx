package com.pharmacie.dao;

import com.pharmacie.model.Client;
import com.pharmacie.model.Reglement;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO pour l'entité {@link Client} et ses {@link Reglement}.
 *
 * <p>Le solde dû de chaque client est calculé directement en SQL :
 * <pre>solde = SOMME(total des ventes à crédit non réglées) − SOMME(règlements)</pre>
 * Toutes les requêtes utilisent des {@link PreparedStatement} (anti-injection SQL).</p>
 */
public class ClientDAO {

    /**
     * Sous-requêtes corrélées calculant le solde dû :
     *   - total des ventes à crédit du client (client_id = c.id ET paye = FALSE)
     *   - moins la somme de ses règlements
     */
    private static final String SOLDE_EXPR =
            "(COALESCE((SELECT SUM(v.total) FROM vente v " +
            "           WHERE v.client_id = c.id AND v.paye = FALSE), 0) " +
            " - COALESCE((SELECT SUM(r.montant) FROM reglement r " +
            "           WHERE r.client_id = c.id), 0)) AS solde";

    /** Construit un {@link Client} (avec solde) à partir d'une ligne de résultat. */
    private Client map(ResultSet rs) throws SQLException {
        return new Client(
                rs.getInt("id"),
                rs.getString("nom"),
                rs.getString("telephone"),
                rs.getString("adresse"),
                rs.getDouble("plafond_credit"),
                rs.getDouble("solde")
        );
    }

    // --- Lecture ------------------------------------------------------------

    /** @return tous les clients avec leur solde dû, triés par nom. */
    public List<Client> getAll() throws SQLException {
        String sql = "SELECT c.*, " + SOLDE_EXPR + " FROM client c ORDER BY c.nom";
        List<Client> list = new ArrayList<>();
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        }
        return list;
    }

    /**
     * Récupère un client (avec solde) par son identifiant.
     *
     * @param id identifiant recherché
     * @return le client ou {@code null} s'il n'existe pas
     */
    public Client getById(int id) throws SQLException {
        String sql = "SELECT c.*, " + SOLDE_EXPR + " FROM client c WHERE c.id = ?";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return map(rs);
                }
            }
        }
        return null;
    }

    // --- Écriture (CRUD) ----------------------------------------------------

    /**
     * Insère un nouveau client et renseigne son identifiant généré.
     *
     * @param c client à insérer
     * @return true si l'insertion a réussi
     */
    public boolean ajouter(Client c) throws SQLException {
        String sql = "INSERT INTO client (nom, telephone, adresse, plafond_credit) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, c);
            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        c.setId(keys.getInt(1));
                    }
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Met à jour un client existant.
     *
     * @param c client modifié (doit posséder un id valide)
     * @return true si la mise à jour a réussi
     */
    public boolean modifier(Client c) throws SQLException {
        String sql = "UPDATE client SET nom = ?, telephone = ?, adresse = ?, plafond_credit = ? WHERE id = ?";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql)) {
            bind(ps, c);
            ps.setInt(5, c.getId());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Supprime un client. Ses règlements sont supprimés automatiquement
     * (ON DELETE CASCADE) et ses éventuelles ventes sont détachées
     * (vente.client_id → NULL, ON DELETE SET NULL) : la suppression ne
     * peut donc plus être bloquée par une contrainte FK.
     *
     * @param id identifiant du client
     * @return true si la suppression a réussi
     */
    public boolean supprimer(int id) throws SQLException {
        String sql = "DELETE FROM client WHERE id = ?";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    // --- Règlements ---------------------------------------------------------

    /**
     * Enregistre un règlement (paiement) d'un client.
     *
     * @param r règlement à enregistrer
     * @return true si l'insertion a réussi
     */
    public boolean enregistrerReglement(Reglement r) throws SQLException {
        String sql = "INSERT INTO reglement (client_id, date_reglement, montant) VALUES (?, ?, ?)";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, r.getClientId());
            LocalDateTime date = r.getDateReglement() != null ? r.getDateReglement() : LocalDateTime.now();
            ps.setTimestamp(2, Timestamp.valueOf(date));
            ps.setDouble(3, r.getMontant());
            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        r.setId(keys.getInt(1));
                    }
                }
                return true;
            }
        }
        return false;
    }

    /**
     * @param clientId identifiant du client
     * @return l'historique de ses règlements, du plus récent au plus ancien
     */
    public List<Reglement> historiqueReglements(int clientId) throws SQLException {
        String sql = "SELECT * FROM reglement WHERE client_id = ? ORDER BY date_reglement DESC, id DESC";
        List<Reglement> list = new ArrayList<>();
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql)) {
            ps.setInt(1, clientId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("date_reglement");
                    list.add(new Reglement(
                            rs.getInt("id"),
                            rs.getInt("client_id"),
                            ts != null ? ts.toLocalDateTime() : null,
                            rs.getDouble("montant")));
                }
            }
        }
        return list;
    }

    /** @return le nombre total de clients. */
    public int count() throws SQLException {
        try (PreparedStatement ps = Database.getConnection().prepareStatement("SELECT COUNT(*) FROM client");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /** Renseigne les 4 premiers paramètres d'un PreparedStatement à partir d'un client. */
    private void bind(PreparedStatement ps, Client c) throws SQLException {
        ps.setString(1, c.getNom());
        ps.setString(2, c.getTelephone());
        ps.setString(3, c.getAdresse());
        ps.setDouble(4, c.getPlafondCredit());
    }
}
