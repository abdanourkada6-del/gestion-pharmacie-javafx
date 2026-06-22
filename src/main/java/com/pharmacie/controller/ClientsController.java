package com.pharmacie.controller;

import com.pharmacie.dao.ClientDAO;
import com.pharmacie.model.Client;
import com.pharmacie.model.Reglement;
import com.pharmacie.util.AlertUtil;
import com.pharmacie.util.CSVExporter;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;

import java.io.File;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Contrôleur de l'onglet « Clients & Crédit ».
 *
 * <p>Gère le CRUD des clients, l'affichage du solde dû (calculé par le DAO),
 * la jauge d'endettement (solde / plafond) et l'enregistrement des règlements
 * qui réduisent l'ardoise d'un client.</p>
 */
public class ClientsController {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // --- Liste latérale + recherche ---
    @FXML private TextField clientSearchField;
    @FXML private ListView<Client> clientsListView;

    // --- Tableau des clients ---
    @FXML private TableView<Client> clientsTable;
    @FXML private TableColumn<Client, String> colNom;
    @FXML private TableColumn<Client, String> colTel;
    @FXML private TableColumn<Client, String> colPlafond;
    @FXML private TableColumn<Client, String> colSolde;
    @FXML private TableColumn<Client, Double> colJauge;
    @FXML private Label clientStatusLabel;
    @FXML private ProgressIndicator exportProgress;

    // --- Fiche client ---
    @FXML private TextField nomField;
    @FXML private TextField telField;
    @FXML private TextField adresseField;
    @FXML private TextField plafondField;
    @FXML private TextArea remarquesArea;
    @FXML private CheckBox creditCheck;

    // --- Règlement ---
    @FXML private Label soldeLabel;
    @FXML private TextField montantField;
    @FXML private DatePicker dateReglementPicker;

    // --- Historique des règlements ---
    @FXML private Label reglementTitleLabel;
    @FXML private TableView<Reglement> reglementTable;
    @FXML private TableColumn<Reglement, String> rColDate;
    @FXML private TableColumn<Reglement, String> rColMontant;

    private final ClientDAO clientDAO = new ClientDAO();
    private final ObservableList<Client> master = FXCollections.observableArrayList();
    private final ObservableList<Reglement> reglements = FXCollections.observableArrayList();
    private FilteredList<Client> filtered;

    private Client selected;
    private boolean syncing = false;   // évite les boucles de synchronisation liste <-> tableau
    private MainController mainController;

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    @FXML
    private void initialize() {
        configurerListe();
        configurerTable();
        configurerReglements();
        dateReglementPicker.setValue(LocalDate.now());
        refresh();
    }

    // --- Configuration ------------------------------------------------------

    private void configurerListe() {
        filtered = new FilteredList<>(master, c -> true);

        // La ListView affiche le nom + le solde, en rouge si dépassement de plafond
        clientsListView.setItems(filtered);
        clientsListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Client c, boolean empty) {
                super.updateItem(c, empty);
                if (empty || c == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(c.getNom() + "  —  " + String.format("%.2f DH", c.getSolde()));
                    setStyle(c.isEnDepassement() ? "-fx-text-fill: -danger;" : "");
                }
            }
        });

        clientsListView.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (!syncing && b != null) {
                syncing = true;
                clientsTable.getSelectionModel().select(b);
                syncing = false;
                selectionner(b);
            }
        });

        clientSearchField.textProperty().addListener((o, a, b) -> appliquerFiltre());
    }

    private void configurerTable() {
        clientsTable.setItems(filtered);
        colNom.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNom()));
        colTel.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getTelephone()));
        colPlafond.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getPlafondCredit() > 0
                        ? String.format("%.2f DH", c.getValue().getPlafondCredit())
                        : "—"));
        colSolde.setCellValueFactory(c -> new SimpleStringProperty(
                String.format("%.2f DH", c.getValue().getSolde())));

        // Colonne jauge d'endettement : ProgressBar rouge si dépassement
        colJauge.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().tauxEndettement()));
        colJauge.setCellFactory(col -> new TableCell<>() {
            private final ProgressBar bar = new ProgressBar(0);
            {
                bar.setMaxWidth(Double.MAX_VALUE);
            }
            @Override
            protected void updateItem(Double taux, boolean empty) {
                super.updateItem(taux, empty);
                if (empty || taux == null) {
                    setGraphic(null);
                } else {
                    Client c = getTableRow() != null ? getTableRow().getItem() : null;
                    bar.setProgress(taux);
                    bar.getStyleClass().removeAll("bar-ok", "bar-low");
                    bar.getStyleClass().add(c != null && c.isEnDepassement() ? "bar-low" : "bar-ok");
                    setGraphic(bar);
                }
            }
        });

        clientsTable.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (!syncing) {
                syncing = true;
                clientsListView.getSelectionModel().select(b);
                syncing = false;
                if (b != null) {
                    selectionner(b);
                }
            }
        });
    }

    private void configurerReglements() {
        reglementTable.setItems(reglements);
        rColDate.setCellValueFactory(r -> new SimpleStringProperty(
                r.getValue().getDateReglement() != null ? r.getValue().getDateReglement().format(DATE_FMT) : "-"));
        rColMontant.setCellValueFactory(r -> new SimpleStringProperty(
                String.format("%.2f DH", r.getValue().getMontant())));
    }

    private void appliquerFiltre() {
        String texte = clientSearchField.getText() == null ? "" : clientSearchField.getText().trim().toLowerCase();
        filtered.setPredicate(c -> texte.isEmpty()
                || (c.getNom() != null && c.getNom().toLowerCase().contains(texte)));
    }

    // --- Chargement / rafraîchissement -------------------------------------

    /** Recharge les clients (avec solde) et restaure la sélection courante. */
    public void refresh() {
        try {
            int selId = selected != null ? selected.getId() : -1;
            master.setAll(clientDAO.getAll());
            appliquerFiltre();
            clientStatusLabel.setText(master.size() + " client(s)");

            // Restaure la sélection et rafraîchit la fiche/le solde/l'historique
            Client retrouve = master.stream().filter(c -> c.getId() == selId).findFirst().orElse(null);
            if (retrouve != null) {
                syncing = true;
                clientsTable.getSelectionModel().select(retrouve);
                clientsListView.getSelectionModel().select(retrouve);
                syncing = false;
                selectionner(retrouve);
            } else {
                selected = null;
                soldeLabel.setText("0.00 DH");
                reglements.clear();
                reglementTitleLabel.setText("Sélectionnez un client");
            }
        } catch (SQLException e) {
            AlertUtil.error("Erreur de chargement", "Impossible de charger les clients :\n" + e.getMessage());
        }
    }

    /** Sélectionne un client : remplit la fiche, le solde et l'historique des règlements. */
    private void selectionner(Client c) {
        selected = c;
        nomField.setText(c.getNom());
        telField.setText(c.getTelephone());
        adresseField.setText(c.getAdresse());
        plafondField.setText(String.format("%.2f", c.getPlafondCredit()));
        soldeLabel.setText(String.format("%.2f DH", c.getSolde()));
        reglementTitleLabel.setText("Règlements de « " + c.getNom() + " »");
        try {
            reglements.setAll(clientDAO.historiqueReglements(c.getId()));
        } catch (SQLException e) {
            AlertUtil.error("Erreur", "Impossible de charger l'historique des règlements :\n" + e.getMessage());
        }
    }

    // --- CRUD client --------------------------------------------------------

    @FXML
    private void handleAjouterClient() {
        Client c = lireFiche(null);
        if (c == null) {
            return;
        }
        try {
            if (clientDAO.ajouter(c)) {
                AlertUtil.info("Succès", "Client « " + c.getNom() + " » ajouté.");
                selected = c;
                notifierChangement();
            }
        } catch (SQLException e) {
            AlertUtil.error("Erreur d'ajout", "L'ajout a échoué :\n" + e.getMessage());
        }
    }

    @FXML
    private void handleModifierClient() {
        if (selected == null) {
            AlertUtil.warning("Aucune sélection", "Sélectionnez d'abord un client à modifier.");
            return;
        }
        Client c = lireFiche(selected.getId());
        if (c == null) {
            return;
        }
        try {
            if (clientDAO.modifier(c)) {
                AlertUtil.info("Succès", "Client modifié.");
                notifierChangement();
            }
        } catch (SQLException e) {
            AlertUtil.error("Erreur de modification", "La modification a échoué :\n" + e.getMessage());
        }
    }

    @FXML
    private void handleSupprimerClient() {
        if (selected == null) {
            AlertUtil.warning("Aucune sélection", "Sélectionnez d'abord un client à supprimer.");
            return;
        }
        // Règle métier : refus si le client a un solde dû
        if (selected.getSolde() > 0.0001) {
            AlertUtil.error("Suppression impossible",
                    "Le client « " + selected.getNom() + " » a un solde dû de "
                            + String.format("%.2f DH", selected.getSolde())
                            + ".\nIl doit d'abord régler son ardoise.");
            return;
        }
        boolean ok = AlertUtil.confirm("Confirmation de suppression",
                "Supprimer définitivement le client « " + selected.getNom() + " » ?");
        if (!ok) {
            return;
        }
        try {
            clientDAO.supprimer(selected.getId());
            AlertUtil.info("Succès", "Client supprimé.");
            selected = null;
            handleResetClient();
            notifierChangement();
        } catch (SQLException e) {
            AlertUtil.error("Suppression impossible",
                    "La suppression du client a échoué.\n\nDétail : " + e.getMessage());
        }
    }

    @FXML
    private void handleResetClient() {
        selected = null;
        clientsTable.getSelectionModel().clearSelection();
        clientsListView.getSelectionModel().clearSelection();
        nomField.clear();
        telField.clear();
        adresseField.clear();
        plafondField.clear();
        remarquesArea.clear();
        creditCheck.setSelected(true);
        montantField.clear();
        dateReglementPicker.setValue(LocalDate.now());
        soldeLabel.setText("0.00 DH");
        reglements.clear();
        reglementTitleLabel.setText("Sélectionnez un client");
    }

    // --- Règlement ----------------------------------------------------------

    @FXML
    private void handleEnregistrerReglement() {
        if (selected == null) {
            AlertUtil.warning("Aucun client", "Sélectionnez d'abord un client.");
            return;
        }
        Double montant = parseMontant(montantField.getText());
        if (montant == null || montant <= 0) {
            AlertUtil.warning("Montant invalide", "Saisissez un montant strictement positif.");
            return;
        }
        if (montant > selected.getSolde() + 0.0001) {
            AlertUtil.error("Montant trop élevé",
                    "Le montant (" + String.format("%.2f DH", montant) + ") dépasse le solde dû ("
                            + String.format("%.2f DH", selected.getSolde()) + ").");
            return;
        }
        LocalDate jour = dateReglementPicker.getValue() != null ? dateReglementPicker.getValue() : LocalDate.now();

        boolean ok = AlertUtil.confirm("Confirmation du règlement",
                "Enregistrer un règlement de " + String.format("%.2f DH", montant)
                        + " pour « " + selected.getNom() + " » ?\n"
                        + "Nouveau solde : " + String.format("%.2f DH", selected.getSolde() - montant));
        if (!ok) {
            return;
        }

        Reglement r = new Reglement(selected.getId(),
                LocalDateTime.of(jour, LocalTime.now().withNano(0)), montant);
        try {
            if (clientDAO.enregistrerReglement(r)) {
                AlertUtil.info("Règlement enregistré",
                        "Règlement de " + String.format("%.2f DH", montant) + " enregistré.");
                montantField.clear();
                notifierChangement();
            }
        } catch (SQLException e) {
            AlertUtil.error("Erreur", "Le règlement n'a pas pu être enregistré :\n" + e.getMessage());
        }
    }

    // --- Export CSV ---------------------------------------------------------

    @FXML
    private void handleExportClients() {
        if (master.isEmpty()) {
            AlertUtil.warning("Aucune donnée", "Il n'y a aucun client à exporter.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exporter les clients en CSV");
        chooser.setInitialFileName("clients.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Fichiers CSV", "*.csv"));
        File file = chooser.showSaveDialog(clientsTable.getScene().getWindow());
        if (file == null) {
            return;
        }

        List<Client> donnees = List.copyOf(clientsTable.getItems());
        exportProgress.setVisible(true);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                CSVExporter.exportClients(donnees, file);
                Thread.sleep(300);
                return null;
            }
        };
        task.setOnSucceeded(e -> {
            exportProgress.setVisible(false);
            AlertUtil.info("Export réussi", "Fichier enregistré :\n" + file.getAbsolutePath());
        });
        task.setOnFailed(e -> {
            exportProgress.setVisible(false);
            AlertUtil.error("Export échoué", "Une erreur est survenue :\n" + task.getException().getMessage());
        });
        new Thread(task, "export-clients").start();
    }

    // --- Helpers ------------------------------------------------------------

    /**
     * Lit et valide la fiche client.
     *
     * @param id identifiant à conserver (modification) ou {@code null} (ajout)
     * @return un Client valide, ou {@code null} si la saisie est invalide
     */
    private Client lireFiche(Integer id) {
        String nom = nomField.getText() == null ? "" : nomField.getText().trim();
        if (nom.isEmpty()) {
            AlertUtil.warning("Champ requis", "Le nom du client est obligatoire.");
            return null;
        }
        Double plafond = parseMontant(plafondField.getText());
        if (plafond == null || plafond < 0) {
            AlertUtil.warning("Plafond invalide", "Le plafond doit être un nombre positif ou nul (0 = pas de limite).");
            return null;
        }
        Client c = new Client(nom,
                telField.getText() == null ? "" : telField.getText().trim(),
                adresseField.getText() == null ? "" : adresseField.getText().trim(),
                plafond);
        if (id != null) {
            c.setId(id);
        }
        return c;
    }

    /** Convertit une chaîne en montant (accepte la virgule), ou {@code null} si invalide. */
    private Double parseMontant(String s) {
        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void notifierChangement() {
        if (mainController != null) {
            mainController.onDataChanged();
        } else {
            refresh();
        }
    }
}
