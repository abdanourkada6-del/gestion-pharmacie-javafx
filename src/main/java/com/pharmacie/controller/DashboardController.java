package com.pharmacie.controller;

import com.pharmacie.dao.MedicamentDAO;
import com.pharmacie.dao.VenteDAO;
import com.pharmacie.util.AlertUtil;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;

import java.sql.SQLException;
import java.util.Map;

/**
 * Contrôleur de l'onglet « Tableau de bord » : cartes de statistiques,
 * PieChart de répartition par catégorie, BarChart des médicaments les plus
 * vendus et ProgressBar du taux de disponibilité.
 */
public class DashboardController {

    @FXML private Label totalMedicamentsLabel;
    @FXML private Label totalVentesLabel;
    @FXML private Label chiffreAffairesLabel;
    @FXML private Label alertesLabel;

    @FXML private PieChart categoriePie;
    @FXML private BarChart<String, Number> topBar;
    @FXML private ProgressBar disponibiliteBar;
    @FXML private Label disponibiliteLabel;

    private final MedicamentDAO medicamentDAO = new MedicamentDAO();
    private final VenteDAO venteDAO = new VenteDAO();

    @FXML
    private void initialize() {
        refresh();
    }

    @FXML
    private void handleRefresh() {
        refresh();
    }

    /** Recalcule toutes les statistiques et graphiques depuis la base. */
    public void refresh() {
        try {
            // --- Cartes ---
            totalMedicamentsLabel.setText(String.valueOf(medicamentDAO.count()));
            totalVentesLabel.setText(String.valueOf(venteDAO.count()));
            chiffreAffairesLabel.setText(String.format("%.2f DH", venteDAO.chiffreAffaires()));
            alertesLabel.setText(String.valueOf(medicamentDAO.countAlertes()));

            // --- PieChart : répartition par catégorie ---
            categoriePie.getData().clear();
            Map<String, Integer> parCategorie = medicamentDAO.countByCategorie();
            for (Map.Entry<String, Integer> e : parCategorie.entrySet()) {
                categoriePie.getData().add(new PieChart.Data(e.getKey() + " (" + e.getValue() + ")", e.getValue()));
            }

            // --- BarChart : top 5 des médicaments les plus vendus ---
            topBar.getData().clear();
            XYChart.Series<String, Number> serie = new XYChart.Series<>();
            serie.setName("Quantité vendue");
            Map<String, Integer> top = venteDAO.topMedicaments(5);
            for (Map.Entry<String, Integer> e : top.entrySet()) {
                serie.getData().add(new XYChart.Data<>(e.getKey(), e.getValue()));
            }
            topBar.setData(FXCollections.observableArrayList(serie));

            // --- ProgressBar : taux de disponibilité ---
            double taux = medicamentDAO.tauxDisponibilite();
            disponibiliteBar.setProgress(taux);
            disponibiliteLabel.setText(String.format("%.0f %% des médicaments disponibles", taux * 100));

        } catch (SQLException e) {
            AlertUtil.error("Erreur du tableau de bord", "Impossible de calculer les statistiques :\n" + e.getMessage());
        }
    }
}
