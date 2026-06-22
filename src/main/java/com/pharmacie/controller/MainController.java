package com.pharmacie.controller;

import com.pharmacie.util.AlertUtil;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.paint.Color;

/**
 * Contrôleur principal : gère la MenuBar globale, l'onglet Paramètres
 * (ColorPicker de couleur d'accent) et la coordination entre les onglets.
 *
 * Les contrôleurs des vues incluses sont injectés automatiquement par JavaFX
 * sous la forme {@code <fx:id de l'include> + "Controller"}.
 */
public class MainController {

    @FXML private BorderPane rootPane;
    @FXML private ColorPicker accentPicker;
    @FXML private TabPane mainTabPane;

    // Contrôleurs des vues incluses (injection automatique via fx:include)
    @FXML private MedicamentController medicamentTabController;
    @FXML private VenteController venteTabController;
    @FXML private DashboardController dashboardTabController;
    @FXML private ClientsController clientsTabController;

    /** Couleur d'accent par défaut (doit correspondre à -accent dans styles.css). */
    private static final Color ACCENT_DEFAULT = Color.web("#0B8A7A");

    @FXML
    private void initialize() {
        // Câblage des contrôleurs d'onglets pour la synchronisation des données
        if (medicamentTabController != null) {
            medicamentTabController.setMainController(this);
        }
        if (venteTabController != null) {
            venteTabController.setMainController(this);
        }
        if (clientsTabController != null) {
            clientsTabController.setMainController(this);
        }

        // Initialisation du sélecteur de couleur d'accent
        if (accentPicker != null) {
            accentPicker.setValue(ACCENT_DEFAULT);
        }

        // Onglet « Tableau de bord » sélectionné par défaut au démarrage
        if (mainTabPane != null) {
            mainTabPane.getSelectionModel().select(0);
        }

        // Rafraîchissement initial du tableau de bord après chargement complet
        Platform.runLater(this::onDataChanged);
    }

    /**
     * Notifie tous les onglets qu'une donnée a changé afin de rafraîchir
     * les tableaux, listes et statistiques.
     */
    public void onDataChanged() {
        if (medicamentTabController != null) {
            medicamentTabController.refresh();
        }
        if (venteTabController != null) {
            venteTabController.refresh();
        }
        if (clientsTabController != null) {
            clientsTabController.refresh();
        }
        if (dashboardTabController != null) {
            dashboardTabController.refresh();
        }
    }

    // --- Actions de la MenuBar ----------------------------------------------

    /** Menu Fichier → Exporter CSV (délègue à l'onglet Médicaments). */
    @FXML
    private void handleMenuExport() {
        if (medicamentTabController != null) {
            medicamentTabController.handleExport();
        }
    }

    /** Menu Fichier → Quitter. */
    @FXML
    private void handleQuitter() {
        Platform.exit();
    }

    /** Menu Édition → Rafraîchir. */
    @FXML
    private void handleRefreshAll() {
        onDataChanged();
        AlertUtil.info("Rafraîchissement", "Les données ont été rechargées depuis la base.");
    }

    /** Menu Aide → À propos. */
    @FXML
    private void handleAbout() {
        AlertUtil.about();
    }

    // --- Onglet Paramètres : couleur d'accent dynamique ----------------------

    /**
     * Applique en direct la couleur choisie comme couleur d'accent de l'interface,
     * en surchargeant la variable CSS « -accent » sur la racine de la scène.
     */
    @FXML
    private void handleAccentChange() {
        Color c = accentPicker.getValue();
        String hex = toHex(c);
        if (rootPane.getScene() != null) {
            rootPane.getScene().getRoot().setStyle("-accent: " + hex + ";");
        }
    }

    /** Réinitialise la couleur d'accent par défaut. */
    @FXML
    private void handleResetAccent() {
        accentPicker.setValue(ACCENT_DEFAULT);
        handleAccentChange();
    }

    /** Convertit une couleur JavaFX en chaîne hexadécimale #RRGGBB. */
    private String toHex(Color c) {
        return String.format("#%02X%02X%02X",
                (int) Math.round(c.getRed() * 255),
                (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }
}
