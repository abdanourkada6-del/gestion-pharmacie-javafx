package com.pharmacie.dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Gestionnaire de connexion JDBC (singleton).
 * Les paramètres de connexion sont regroupés en constantes en haut de classe
 * pour être facilement modifiables.
 */
public final class Database {

    /* ==== Paramètres de connexion - À ADAPTER SI BESOIN ==================== */
    private static final String URL =
            "jdbc:mysql://localhost:3306/pharmacie_db?serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true";
    private static final String USER = "root";
    private static final String PASSWORD = "";   // mot de passe vide par défaut
    /* ====================================================================== */

    private static Connection connection;

    /** Classe utilitaire : pas d'instanciation. */
    private Database() {
    }

    /**
     * Retourne une connexion JDBC partagée (ouverte à la demande).
     *
     * @return la connexion active
     * @throws SQLException si la connexion ne peut être établie
     */
    public static Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            try {
                // Chargement explicite du pilote (utile selon les environnements)
                Class.forName("com.mysql.cj.jdbc.Driver");
            } catch (ClassNotFoundException e) {
                throw new SQLException("Pilote MySQL introuvable dans le classpath.", e);
            }
            connection = DriverManager.getConnection(URL, USER, PASSWORD);
        }
        return connection;
    }

    /**
     * Teste la disponibilité de la base.
     *
     * @return true si la connexion réussit, false sinon
     */
    public static boolean testConnection() {
        try {
            getConnection();
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    /** Ferme proprement la connexion partagée. */
    public static void close() {
        if (connection != null) {
            try {
                if (!connection.isClosed()) {
                    connection.close();
                }
            } catch (SQLException e) {
                System.err.println("Erreur lors de la fermeture de la connexion : " + e.getMessage());
            }
        }
    }
}
