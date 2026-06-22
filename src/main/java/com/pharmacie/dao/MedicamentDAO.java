package com.pharmacie.dao;

import com.pharmacie.model.Medicament;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DAO (Data Access Object) pour l'entité {@link Medicament}.
 * Toutes les requêtes utilisent des {@link PreparedStatement} (anti-injection SQL).
 */
public class MedicamentDAO {

    /** Construit un objet {@link Medicament} à partir d'une ligne de résultat. */
    private Medicament map(ResultSet rs) throws SQLException {
        Date exp = rs.getDate("date_expiration");
        return new Medicament(
                rs.getInt("id"),
                rs.getString("nom"),
                rs.getString("description"),
                rs.getString("categorie"),
                rs.getDouble("prix"),
                rs.getInt("quantite_stock"),
                rs.getInt("seuil_alerte"),
                exp != null ? exp.toLocalDate() : null,
                rs.getBoolean("sur_ordonnance"),
                rs.getBoolean("disponible"),
                rs.getString("fournisseur")
        );
    }

    /**
     * @return la liste de tous les médicaments triés par nom
     * @throws SQLException en cas d'erreur d'accès à la base
     */
    public List<Medicament> getAll() throws SQLException {
        String sql = "SELECT * FROM medicament ORDER BY nom";
        List<Medicament> list = new ArrayList<>();
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        }
        return list;
    }

    /**
     * Récupère un médicament par son identifiant.
     *
     * @param id identifiant recherché
     * @return le médicament ou {@code null} s'il n'existe pas
     */
    public Medicament getById(int id) throws SQLException {
        String sql = "SELECT * FROM medicament WHERE id = ?";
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

    /** @return uniquement les médicaments disponibles et en stock (pour les ventes). */
    public List<Medicament> getDisponibles() throws SQLException {
        String sql = "SELECT * FROM medicament WHERE disponible = TRUE AND quantite_stock > 0 ORDER BY nom";
        List<Medicament> list = new ArrayList<>();
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        }
        return list;
    }

    /** @return les médicaments dont le stock est inférieur ou égal au seuil d'alerte. */
    public List<Medicament> getStockFaible() throws SQLException {
        String sql = "SELECT * FROM medicament WHERE quantite_stock <= seuil_alerte ORDER BY quantite_stock";
        List<Medicament> list = new ArrayList<>();
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        }
        return list;
    }

    /**
     * Insère un nouveau médicament et renseigne son identifiant généré.
     *
     * @param m médicament à insérer
     * @return true si l'insertion a réussi
     */
    public boolean insert(Medicament m) throws SQLException {
        String sql = "INSERT INTO medicament " +
                "(nom, description, categorie, prix, quantite_stock, seuil_alerte, date_expiration, sur_ordonnance, disponible, fournisseur) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, m);
            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        m.setId(keys.getInt(1));
                    }
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Met à jour un médicament existant.
     *
     * @param m médicament modifié (doit posséder un id valide)
     * @return true si la mise à jour a réussi
     */
    public boolean update(Medicament m) throws SQLException {
        String sql = "UPDATE medicament SET nom = ?, description = ?, categorie = ?, prix = ?, " +
                "quantite_stock = ?, seuil_alerte = ?, date_expiration = ?, sur_ordonnance = ?, " +
                "disponible = ?, fournisseur = ? WHERE id = ?";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql)) {
            bind(ps, m);
            ps.setInt(11, m.getId());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Supprime un médicament.
     * Une {@link SQLException} est levée si le médicament est référencé par une vente
     * (contrainte FK ON DELETE RESTRICT) — à gérer côté contrôleur.
     *
     * @param id identifiant du médicament
     * @return true si la suppression a réussi
     */
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM medicament WHERE id = ?";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /** @return le nombre total de médicaments. */
    public int count() throws SQLException {
        String sql = "SELECT COUNT(*) FROM medicament";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /** @return le nombre de médicaments en alerte de stock. */
    public int countAlertes() throws SQLException {
        String sql = "SELECT COUNT(*) FROM medicament WHERE quantite_stock <= seuil_alerte";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /** @return la proportion (0..1) de médicaments marqués disponibles. */
    public double tauxDisponibilite() throws SQLException {
        String sql = "SELECT " +
                "SUM(CASE WHEN disponible = TRUE THEN 1 ELSE 0 END) AS dispo, COUNT(*) AS total FROM medicament";
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                int total = rs.getInt("total");
                int dispo = rs.getInt("dispo");
                return total == 0 ? 0 : (double) dispo / total;
            }
        }
        return 0;
    }

    /** @return la répartition (catégorie → nombre de médicaments) pour le PieChart. */
    public Map<String, Integer> countByCategorie() throws SQLException {
        String sql = "SELECT categorie, COUNT(*) AS nb FROM medicament GROUP BY categorie ORDER BY categorie";
        Map<String, Integer> map = new LinkedHashMap<>();
        try (PreparedStatement ps = Database.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getString("categorie"), rs.getInt("nb"));
            }
        }
        return map;
    }

    /** Renseigne les 10 premiers paramètres d'un PreparedStatement à partir d'un médicament. */
    private void bind(PreparedStatement ps, Medicament m) throws SQLException {
        ps.setString(1, m.getNom());
        ps.setString(2, m.getDescription());
        ps.setString(3, m.getCategorie());
        ps.setDouble(4, m.getPrix());
        ps.setInt(5, m.getQuantiteStock());
        ps.setInt(6, m.getSeuilAlerte());
        if (m.getDateExpiration() != null) {
            ps.setDate(7, Date.valueOf(m.getDateExpiration()));
        } else {
            ps.setNull(7, java.sql.Types.DATE);
        }
        ps.setBoolean(8, m.isSurOrdonnance());
        ps.setBoolean(9, m.isDisponible());
        ps.setString(10, m.getFournisseur());
    }
}
