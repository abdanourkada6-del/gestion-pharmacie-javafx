package com.pharmacie.controller;

import com.pharmacie.dao.MedicamentDAO;
import com.pharmacie.model.Medicament;
import com.pharmacie.util.AlertUtil;
import com.pharmacie.util.CSVExporter;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;

import java.io.File;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;

/**
 * Contrôleur de l'onglet « Médicaments » : CRUD complet, recherche/filtrage,
 * liste d'alerte stock faible et export CSV.
 */
public class MedicamentController {

    /** Catégories métier proposées dans les ComboBox. */
    public static final List<String> CATEGORIES = List.of(
            "Antibiotique", "Antalgique", "Anti-inflammatoire", "Vitamine",
            "Sirop", "Dermatologie", "Cardiologie", "Autre");

    // --- Barre de recherche / filtres ---
    @FXML private TextField searchField;
    @FXML private ComboBox<String> filterCategorie;
    @FXML private CheckBox filterStockFaible;

    // --- Tableau et liste d'alerte ---
    @FXML private TableView<Medicament> table;
    @FXML private TableColumn<Medicament, Integer> colId;
    @FXML private TableColumn<Medicament, String> colNom;
    @FXML private TableColumn<Medicament, String> colCategorie;
    @FXML private TableColumn<Medicament, String> colPrix;
    @FXML private TableColumn<Medicament, Integer> colStock;
    @FXML private TableColumn<Medicament, Integer> colSeuil;
    @FXML private TableColumn<Medicament, String> colExpiration;
    @FXML private TableColumn<Medicament, Medicament> colStockBar;
    @FXML private TableColumn<Medicament, String> colOrdonnance;
    @FXML private TableColumn<Medicament, String> colDispo;
    @FXML private TableColumn<Medicament, String> colFournisseur;
    @FXML private ListView<Medicament> stockFaibleList;

    // --- Formulaire ---
    @FXML private TextField nomField;
    @FXML private TextArea descriptionArea;
    @FXML private ComboBox<String> categorieCombo;
    @FXML private Spinner<Double> prixSpinner;
    @FXML private Spinner<Integer> stockSpinner;
    @FXML private Spinner<Integer> seuilSpinner;
    @FXML private DatePicker expirationPicker;
    @FXML private RadioButton ordOuiRadio;
    @FXML private RadioButton ordNonRadio;
    @FXML private CheckBox disponibleCheck;
    @FXML private TextField fournisseurField;

    // --- Divers ---
    @FXML private Accordion formAccordion;
    @FXML private TitledPane infoPane;
    @FXML private ProgressIndicator exportProgress;
    @FXML private Label statusLabel;

    private final MedicamentDAO dao = new MedicamentDAO();
    private final ObservableList<Medicament> master = FXCollections.observableArrayList();
    private FilteredList<Medicament> filtered;
    private ToggleGroup ordGroup;
    private Medicament selected;          // médicament sélectionné/édité
    private MainController mainController; // pour synchroniser les autres onglets

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    @FXML
    private void initialize() {
        configurerFormulaire();
        configurerTable();
        configurerFiltres();
        formAccordion.setExpandedPane(infoPane); // ouvre la 1re section par défaut
        refresh();
    }

    // --- Configuration ------------------------------------------------------

    private void configurerFormulaire() {
        categorieCombo.getItems().setAll(CATEGORIES);
        filterCategorie.getItems().add("Toutes les catégories");
        filterCategorie.getItems().addAll(CATEGORIES);
        filterCategorie.getSelectionModel().selectFirst();

        // Spinners (éditables, avec validation des bornes)
        prixSpinner.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, 100000, 0, 0.5));
        stockSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 1000000, 0, 1));
        seuilSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 100000, 10, 1));
        rendreEditable(prixSpinner);
        rendreEditable(stockSpinner);
        rendreEditable(seuilSpinner);

        // Groupe de boutons radio (sur ordonnance Oui/Non)
        ordGroup = new ToggleGroup();
        ordOuiRadio.setToggleGroup(ordGroup);
        ordNonRadio.setToggleGroup(ordGroup);
        ordNonRadio.setSelected(true);
        disponibleCheck.setSelected(true);

        // Tooltips d'aide sur les champs de saisie
        nomField.setTooltip(new Tooltip("Nom commercial du médicament"));
        descriptionArea.setTooltip(new Tooltip("Description / posologie du médicament"));
        categorieCombo.setTooltip(new Tooltip("Catégorie thérapeutique"));
        prixSpinner.setTooltip(new Tooltip("Prix de vente unitaire (DH)"));
        stockSpinner.setTooltip(new Tooltip("Quantité actuellement en stock"));
        seuilSpinner.setTooltip(new Tooltip("Seuil déclenchant l'alerte de stock faible"));
        expirationPicker.setTooltip(new Tooltip("Date de péremption"));
        fournisseurField.setTooltip(new Tooltip("Nom du fournisseur / laboratoire"));
        searchField.setTooltip(new Tooltip("Rechercher par nom ou fournisseur"));
    }

    private void configurerTable() {
        colId.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getId()).asObject());
        colNom.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNom()));
        colCategorie.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCategorie()));
        colPrix.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.2f DH", c.getValue().getPrix())));
        colStock.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getQuantiteStock()).asObject());
        colSeuil.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getSeuilAlerte()).asObject());
        colExpiration.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getDateExpiration() != null ? c.getValue().getDateExpiration().toString() : "-"));
        colOrdonnance.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().isSurOrdonnance() ? "Oui" : "Non"));
        colDispo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().isDisponible() ? "✓" : "✗"));
        colFournisseur.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getFournisseur()));

        // Colonne ProgressBar : niveau de stock (rouge si sous le seuil)
        colStockBar.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colStockBar.setCellFactory(col -> new TableCell<>() {
            private final ProgressBar bar = new ProgressBar(0);
            {
                bar.setPrefWidth(90);
            }
            @Override
            protected void updateItem(Medicament m, boolean empty) {
                super.updateItem(m, empty);
                if (empty || m == null) {
                    setGraphic(null);
                } else {
                    double capacite = Math.max(m.getQuantiteStock(), Math.max(1, m.getSeuilAlerte() * 3));
                    bar.setProgress(m.getQuantiteStock() / capacite);
                    bar.getStyleClass().removeAll("bar-low", "bar-ok");
                    bar.getStyleClass().add(m.isStockFaible() ? "bar-low" : "bar-ok");
                    setGraphic(bar);
                }
            }
        });

        // Clic sur une ligne : pré-remplissage du formulaire
        table.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                remplirFormulaire(newV);
            }
        });

        // Liste latérale des stocks faibles : affichage personnalisé
        stockFaibleList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Medicament m, boolean empty) {
                super.updateItem(m, empty);
                if (empty || m == null) {
                    setText(null);
                } else {
                    setText("⚠ " + m.getNom() + "  (" + m.getQuantiteStock() + "/" + m.getSeuilAlerte() + ")");
                }
            }
        });
    }

    private void configurerFiltres() {
        filtered = new FilteredList<>(master, p -> true);
        SortedList<Medicament> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);

        searchField.textProperty().addListener((o, a, b) -> appliquerFiltres());
        filterCategorie.valueProperty().addListener((o, a, b) -> appliquerFiltres());
        filterStockFaible.selectedProperty().addListener((o, a, b) -> appliquerFiltres());
    }

    /** Combine recherche texte + filtre catégorie + filtre stock faible. */
    private void appliquerFiltres() {
        String texte = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        String cat = filterCategorie.getValue();
        boolean stockFaibleOnly = filterStockFaible.isSelected();

        Predicate<Medicament> p = m -> {
            boolean matchTexte = texte.isEmpty()
                    || (m.getNom() != null && m.getNom().toLowerCase().contains(texte))
                    || (m.getFournisseur() != null && m.getFournisseur().toLowerCase().contains(texte));
            boolean matchCat = cat == null || cat.startsWith("Toutes") || cat.equals(m.getCategorie());
            boolean matchStock = !stockFaibleOnly || m.isStockFaible();
            return matchTexte && matchCat && matchStock;
        };
        filtered.setPredicate(p);
    }

    // --- Chargement / rafraîchissement --------------------------------------

    /** Recharge le tableau et la liste d'alerte depuis la base. */
    public void refresh() {
        try {
            master.setAll(dao.getAll());
            stockFaibleList.getItems().setAll(dao.getStockFaible());
            appliquerFiltres();
            if (statusLabel != null) {
                statusLabel.setText(master.size() + " médicament(s)");
            }
        } catch (SQLException e) {
            AlertUtil.error("Erreur de chargement", "Impossible de charger les médicaments :\n" + e.getMessage());
        }
    }

    // --- Actions CRUD -------------------------------------------------------

    @FXML
    private void handleAjouter() {
        Medicament m = lireFormulaire();
        if (m == null) {
            return; // validation échouée
        }
        try {
            if (dao.insert(m)) {
                AlertUtil.info("Succès", "Médicament « " + m.getNom() + " » ajouté avec succès.");
                handleReset();
                notifierChangement();
            }
        } catch (SQLException e) {
            AlertUtil.error("Erreur d'ajout", "L'ajout a échoué :\n" + e.getMessage());
        }
    }

    @FXML
    private void handleModifier() {
        if (selected == null) {
            AlertUtil.warning("Aucune sélection", "Sélectionnez d'abord un médicament dans le tableau.");
            return;
        }
        Medicament m = lireFormulaire();
        if (m == null) {
            return;
        }
        m.setId(selected.getId());
        try {
            if (dao.update(m)) {
                AlertUtil.info("Succès", "Médicament « " + m.getNom() + " » modifié avec succès.");
                handleReset();
                notifierChangement();
            }
        } catch (SQLException e) {
            AlertUtil.error("Erreur de modification", "La modification a échoué :\n" + e.getMessage());
        }
    }

    @FXML
    private void handleSupprimer() {
        if (selected == null) {
            AlertUtil.warning("Aucune sélection", "Sélectionnez d'abord un médicament dans le tableau.");
            return;
        }
        boolean ok = AlertUtil.confirm("Confirmation de suppression",
                "Voulez-vous vraiment supprimer « " + selected.getNom() + " » ?");
        if (!ok) {
            return;
        }
        try {
            dao.delete(selected.getId());
            AlertUtil.info("Succès", "Médicament supprimé.");
            handleReset();
            notifierChangement();
        } catch (SQLException e) {
            // Cas typique : médicament référencé par une vente (FK ON DELETE RESTRICT)
            AlertUtil.error("Suppression impossible",
                    "Ce médicament ne peut pas être supprimé car il est lié à une ou plusieurs ventes.\n\n"
                            + "Détail technique : " + e.getMessage());
        }
    }

    @FXML
    private void handleReset() {
        selected = null;
        table.getSelectionModel().clearSelection();
        nomField.clear();
        descriptionArea.clear();
        categorieCombo.getSelectionModel().clearSelection();
        prixSpinner.getValueFactory().setValue(0.0);
        stockSpinner.getValueFactory().setValue(0);
        seuilSpinner.getValueFactory().setValue(10);
        expirationPicker.setValue(null);
        ordNonRadio.setSelected(true);
        disponibleCheck.setSelected(true);
        fournisseurField.clear();
    }

    // --- Export CSV ---------------------------------------------------------

    /** Exporte le tableau (vue filtrée) vers un fichier CSV choisi par l'utilisateur. */
    @FXML
    public void handleExport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exporter les médicaments en CSV");
        chooser.setInitialFileName("medicaments.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Fichiers CSV", "*.csv"));
        File file = chooser.showSaveDialog(table.getScene().getWindow());
        if (file == null) {
            return;
        }

        List<Medicament> donnees = List.copyOf(table.getItems());
        exportProgress.setVisible(true);

        // Export dans une tâche d'arrière-plan + ProgressIndicator
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                CSVExporter.exportMedicaments(donnees, file);
                Thread.sleep(400); // rend le ProgressIndicator visible (jeu de données petit)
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
        new Thread(task, "export-medicaments").start();
    }

    // --- Helpers ------------------------------------------------------------

    private void remplirFormulaire(Medicament m) {
        selected = m;
        nomField.setText(m.getNom());
        descriptionArea.setText(m.getDescription());
        categorieCombo.setValue(m.getCategorie());
        prixSpinner.getValueFactory().setValue(m.getPrix());
        stockSpinner.getValueFactory().setValue(m.getQuantiteStock());
        seuilSpinner.getValueFactory().setValue(m.getSeuilAlerte());
        expirationPicker.setValue(m.getDateExpiration());
        ordOuiRadio.setSelected(m.isSurOrdonnance());
        ordNonRadio.setSelected(!m.isSurOrdonnance());
        disponibleCheck.setSelected(m.isDisponible());
        fournisseurField.setText(m.getFournisseur());
    }

    /**
     * Lit et valide le formulaire.
     *
     * @return un Medicament valide, ou {@code null} si la validation échoue
     */
    private Medicament lireFormulaire() {
        commit(prixSpinner);
        commit(stockSpinner);
        commit(seuilSpinner);

        String nom = nomField.getText() == null ? "" : nomField.getText().trim();
        String categorie = categorieCombo.getValue();

        // Validation des entrées
        if (nom.isEmpty()) {
            AlertUtil.warning("Champ requis", "Le nom du médicament est obligatoire.");
            return null;
        }
        if (categorie == null || categorie.isEmpty()) {
            AlertUtil.warning("Champ requis", "Veuillez choisir une catégorie.");
            return null;
        }
        double prix = prixSpinner.getValue();
        int stock = stockSpinner.getValue();
        int seuil = seuilSpinner.getValue();
        if (prix < 0 || stock < 0 || seuil < 0) {
            AlertUtil.warning("Valeur invalide", "Le prix, le stock et le seuil ne peuvent pas être négatifs.");
            return null;
        }
        LocalDate exp = expirationPicker.getValue();
        if (exp != null && exp.isBefore(LocalDate.now())) {
            AlertUtil.warning("Date invalide", "La date d'expiration ne peut pas être dans le passé.");
            return null;
        }

        Medicament m = new Medicament();
        m.setNom(nom);
        m.setDescription(descriptionArea.getText());
        m.setCategorie(categorie);
        m.setPrix(prix);
        m.setQuantiteStock(stock);
        m.setSeuilAlerte(seuil);
        m.setDateExpiration(exp);
        m.setSurOrdonnance(ordOuiRadio.isSelected());
        m.setDisponible(disponibleCheck.isSelected());
        m.setFournisseur(fournisseurField.getText() == null ? "" : fournisseurField.getText().trim());
        return m;
    }

    private void notifierChangement() {
        if (mainController != null) {
            mainController.onDataChanged();
        } else {
            refresh();
        }
    }

    /** Rend un Spinner éditable et valide la saisie clavier à la perte de focus. */
    private void rendreEditable(Spinner<?> spinner) {
        spinner.setEditable(true);
        spinner.focusedProperty().addListener((o, was, is) -> {
            if (!is) {
                commit(spinner);
            }
        });
    }

    /** Force la prise en compte de la valeur tapée au clavier dans un Spinner. */
    private void commit(Spinner<?> spinner) {
        if (!spinner.isEditable()) {
            return;
        }
        SpinnerValueFactory<?> vf = spinner.getValueFactory();
        String text = spinner.getEditor().getText();
        if (vf == null || vf.getConverter() == null || text == null) {
            return;
        }
        try {
            setFromString(vf, text);
        } catch (Exception ignored) {
            // saisie non numérique : on restaure l'affichage de la valeur courante
            spinner.getEditor().setText(toDisplay(vf));
        }
    }

    /** Affecte une valeur depuis sa représentation texte (capture de type unique). */
    private <T> void setFromString(SpinnerValueFactory<T> vf, String text) {
        vf.setValue(vf.getConverter().fromString(text));
    }

    /** @return la représentation texte de la valeur courante d'un value factory. */
    private <T> String toDisplay(SpinnerValueFactory<T> vf) {
        return vf.getConverter().toString(vf.getValue());
    }
}
