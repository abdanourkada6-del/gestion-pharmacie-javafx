package com.pharmacie.util;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

import java.util.Optional;

/**
 * Méthodes utilitaires pour afficher des boîtes de dialogue (Alert)
 * de manière homogène dans toute l'application.
 */
public final class AlertUtil {

    private AlertUtil() {
    }

    /** Affiche un message d'information / de succès. */
    public static void info(String titre, String message) {
        show(Alert.AlertType.INFORMATION, titre, message);
    }

    /** Affiche un message d'erreur. */
    public static void error(String titre, String message) {
        show(Alert.AlertType.ERROR, titre, message);
    }

    /** Affiche un avertissement. */
    public static void warning(String titre, String message) {
        show(Alert.AlertType.WARNING, titre, message);
    }

    /**
     * Affiche une boîte de confirmation (OK / Annuler).
     *
     * @return true si l'utilisateur a cliqué sur OK
     */
    public static boolean confirm(String titre, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(titre);
        alert.setHeaderText(null);
        alert.setContentText(message);
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }

    /** Affiche la boîte « À propos » de l'application. */
    public static void about() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("À propos");
        alert.setHeaderText("💊 Gestion de Pharmacie");
        alert.setContentText("""
                Application de bureau JavaFX de gestion de pharmacie.

                • Architecture MVC + pattern DAO
                • Base de données MySQL via JDBC
                • Projet académique - ENSAO, Génie Informatique

                Version 1.0.0""");
        alert.showAndWait();
    }

    private static void show(Alert.AlertType type, String titre, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(titre);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
