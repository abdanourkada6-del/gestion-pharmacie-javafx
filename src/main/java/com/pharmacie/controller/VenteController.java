package com.pharmacie.controller;

import com.pharmacie.dao.ClientDAO;
import com.pharmacie.dao.MedicamentDAO;
import com.pharmacie.dao.VenteDAO;
import com.pharmacie.model.Client;
import com.pharmacie.model.LigneVente;
import com.pharmacie.model.Medicament;
import com.pharmacie.model.Vente;
import com.pharmacie.util.AlertUtil;
import com.pharmacie.util.CSVExporter;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

import java.io.File;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Contrôleur de l'onglet « Ventes » (caisse / point de vente).
 *
 * <p>Workflow : l'utilisateur recherche un médicament, règle une quantité et
 * l'ajoute au panier (vente en cours). Le total se recalcule en direct, une
 * remise peut être appliquée au curseur. La validation enregistre la vente et
 * ses lignes en base (transaction) et décrémente le stock. L'historique des
 * ventes est consultable et exportable en CSV.</p>
 */
public class VenteController {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String TOUTES_CATEGORIES = "Toutes les catégories";

    // --- Sélection ---
    @FXML private TextField searchField;
    @FXML private ComboBox<String> categorieFilterCombo;
    @FXML private ComboBox<Medicament> medicamentCombo;
    @FXML private Spinner<Integer> quantiteSpinner;
    @FXML private ProgressBar stockBar;
    @FXML private Label stockInfoLabel;

    // --- Panier (vente en cours) ---
    @FXML private TableView<LigneVente> panierTable;
    @FXML private TableColumn<LigneVente, String> colMed;
    @FXML private TableColumn<LigneVente, Integer> colQte;
    @FXML private TableColumn<LigneVente, String> colPrix;
    @FXML private TableColumn<LigneVente, String> colSousTotal;
    @FXML private Label panierInfoLabel;

    // --- Récapitulatif & paiement ---
    @FXML private DatePicker dateVentePicker;
    @FXML private RadioButton especesRadio;
    @FXML private RadioButton carteRadio;
    @FXML private RadioButton ordonnanceRadio;
    @FXML private RadioButton creditRadio;
    @FXML private ComboBox<Client> clientCombo;
    @FXML private Slider remiseSlider;
    @FXML private Label remiseValueLabel;
    @FXML private CheckBox payeCheck;
    @FXML private Label totalBrutLabel;
    @FXML private Label totalNetLabel;
    @FXML private Button validerBtn;

    // --- Historique ---
    @FXML private TableView<Vente> historiqueTable;
    @FXML private TableColumn<Vente, Integer> hColId;
    @FXML private TableColumn<Vente, String> hColDate;
    @FXML private TableColumn<Vente, String> hColMode;
    @FXML private TableColumn<Vente, String> hColTotal;
    @FXML private Label statusVenteLabel;
    @FXML private ProgressIndicator exportProgress;

    private final VenteDAO venteDAO = new VenteDAO();
    private final MedicamentDAO medicamentDAO = new MedicamentDAO();
    private final ClientDAO clientDAO = new ClientDAO();

    /** Médicaments disponibles (source de la ComboBox, filtrée par recherche/catégorie). */
    private final ObservableList<Medicament> medicamentsDispo = FXCollections.observableArrayList();
    private FilteredList<Medicament> medicamentsFiltres;

    /** Lignes de la vente en cours (panier). */
    private final ObservableList<LigneVente> panier = FXCollections.observableArrayList();

    /** Historique des ventes (en-têtes). */
    private final ObservableList<Vente> historique = FXCollections.observableArrayList();

    private ToggleGroup paiementGroup;
    private MainController mainController;

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    @FXML
    private void initialize() {
        configurerSelection();
        configurerPanier();
        configurerRecap();
        configurerHistorique();
        refresh();
        recomputeTotaux();
    }

    // --- Configuration ------------------------------------------------------

    private void configurerSelection() {
        // ComboBox des catégories (filtre)
        categorieFilterCombo.valueProperty().addListener((o, a, b) -> appliquerFiltreCombo());

        // Liste filtrée alimentant la ComboBox des médicaments
        medicamentsFiltres = new FilteredList<>(medicamentsDispo, m -> true);
        medicamentCombo.setItems(medicamentsFiltres);
        medicamentCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Medicament m) {
                return m == null ? "" : m.getNom() + " — "
                        + String.format("%.2f DH", m.getPrix()) + " (stock " + m.getQuantiteStock() + ")";
            }
            @Override
            public Medicament fromString(String s) {
                return null;
            }
        });
        medicamentCombo.valueProperty().addListener((o, a, b) -> updateStockIndicator());

        // Recherche en direct par nom
        searchField.textProperty().addListener((o, a, b) -> appliquerFiltreCombo());

        // Spinner de quantité (min 1 ; max ajusté selon le stock disponible)
        quantiteSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 1, 1, 1));
        quantiteSpinner.setEditable(true);
        quantiteSpinner.focusedProperty().addListener((o, was, is) -> {
            if (!is) {
                commitQuantite();
            }
        });

        updateStockIndicator();
    }

    private void configurerPanier() {
        panierTable.setItems(panier);
        colMed.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getMedicamentNom()));
        colQte.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getQuantite()).asObject());
        colPrix.setCellValueFactory(c ->
                new SimpleStringProperty(String.format("%.2f DH", c.getValue().getPrixUnitaire())));
        colSousTotal.setCellValueFactory(c ->
                new SimpleStringProperty(String.format("%.2f DH", c.getValue().sousTotal())));
    }

    private void configurerRecap() {
        paiementGroup = new ToggleGroup();
        especesRadio.setToggleGroup(paiementGroup);
        carteRadio.setToggleGroup(paiementGroup);
        ordonnanceRadio.setToggleGroup(paiementGroup);
        creditRadio.setToggleGroup(paiementGroup);
        especesRadio.setSelected(true);

        // ComboBox client : affichage du nom + solde dû ; activée seulement en mode crédit
        clientCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Client c) {
                return c == null ? "" : c.getNom() + " (dû : " + String.format("%.2f DH", c.getSolde()) + ")";
            }
            @Override
            public Client fromString(String s) {
                return null;
            }
        });

        // Le mode de paiement pilote l'activation du client et l'état « Payé »
        paiementGroup.selectedToggleProperty().addListener((o, a, b) -> updateModePaiement());
        // payeCheck reflète le mode : il est piloté automatiquement (non éditable)
        payeCheck.setDisable(true);

        dateVentePicker.setValue(LocalDate.now());
        dateVentePicker.setTooltip(new Tooltip("Date de la vente (par défaut aujourd'hui)"));

        // Remise : recalcul du total après remise en temps réel
        remiseSlider.valueProperty().addListener((o, a, b) -> {
            remiseValueLabel.setText(String.format("%.0f %%", remiseSlider.getValue()));
            recomputeTotaux();
        });
        remiseValueLabel.setText("0 %");

        // « Valider » désactivé tant que le panier est vide
        validerBtn.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(panier));

        updateModePaiement();
    }

    /**
     * Synchronise l'interface avec le mode de paiement choisi :
     * la ComboBox client n'est active qu'en mode « À crédit », et la case
     * « Payé » reflète le mode (décochée pour une vente à crédit, cochée sinon).
     */
    private void updateModePaiement() {
        boolean credit = creditRadio.isSelected();
        clientCombo.setDisable(!credit);
        if (!credit) {
            clientCombo.setValue(null);
        }
        payeCheck.setSelected(!credit);
    }

    private void configurerHistorique() {
        historiqueTable.setItems(historique);
        hColId.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getId()).asObject());
        hColDate.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getDateVente() != null ? c.getValue().getDateVente().format(DATE_FMT) : "-"));
        hColMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getModePaiement()));
        hColTotal.setCellValueFactory(c ->
                new SimpleStringProperty(String.format("%.2f DH", c.getValue().getTotal())));

        // Double-clic sur une vente → afficher le détail de ses lignes
        historiqueTable.setRowFactory(tv -> {
            TableRow<Vente> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    afficherDetailVente(row.getItem());
                }
            });
            return row;
        });
    }

    // --- Filtrage de la ComboBox -------------------------------------------

    private void appliquerFiltreCombo() {
        String texte = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        String categorie = categorieFilterCombo.getValue();
        boolean toutesCat = categorie == null || TOUTES_CATEGORIES.equals(categorie);

        Predicate<Medicament> p = m -> {
            boolean matchTexte = texte.isEmpty()
                    || (m.getNom() != null && m.getNom().toLowerCase().contains(texte));
            boolean matchCat = toutesCat || categorie.equals(m.getCategorie());
            return matchTexte && matchCat;
        };
        medicamentsFiltres.setPredicate(p);
    }

    // --- Chargement / rafraîchissement -------------------------------------

    /**
     * Recharge la liste des médicaments disponibles (pour la sélection) et
     * l'historique des ventes. Le panier en cours n'est pas affecté.
     */
    public void refresh() {
        try {
            // Sauvegarde de la sélection courante pour la restaurer après rechargement
            Medicament courant = medicamentCombo.getValue();
            int courantId = courant != null ? courant.getId() : -1;

            medicamentsDispo.setAll(medicamentDAO.getDisponibles());

            // Reconstruction du filtre par catégorie en conservant la sélection
            String catSelectionnee = categorieFilterCombo.getValue();
            List<String> categories = medicamentsDispo.stream()
                    .map(Medicament::getCategorie)
                    .distinct()
                    .sorted()
                    .collect(Collectors.toList());
            ObservableList<String> items = FXCollections.observableArrayList();
            items.add(TOUTES_CATEGORIES);
            items.addAll(categories);
            categorieFilterCombo.setItems(items);
            categorieFilterCombo.setValue(
                    (catSelectionnee != null && items.contains(catSelectionnee)) ? catSelectionnee : TOUTES_CATEGORIES);

            appliquerFiltreCombo();

            // Restaure le médicament sélectionné s'il est toujours disponible
            if (courantId != -1) {
                medicamentsFiltres.stream()
                        .filter(m -> m.getId() == courantId)
                        .findFirst()
                        .ifPresentOrElse(medicamentCombo::setValue, () -> medicamentCombo.setValue(null));
            }

            // Clients (pour la vente à crédit) — conserve la sélection courante
            Client clientCourant = clientCombo.getValue();
            int clientId = clientCourant != null ? clientCourant.getId() : -1;
            clientCombo.getItems().setAll(clientDAO.getAll());
            if (clientId != -1) {
                clientCombo.getItems().stream()
                        .filter(c -> c.getId() == clientId)
                        .findFirst()
                        .ifPresent(clientCombo::setValue);
            }

            // Historique
            historique.setAll(venteDAO.listerVentes());
            statusVenteLabel.setText(historique.size() + " vente(s)");

            updateStockIndicator();
        } catch (SQLException e) {
            AlertUtil.error("Erreur de chargement",
                    "Impossible de charger les médicaments ou les ventes :\n" + e.getMessage());
        }
    }

    // --- Panier -------------------------------------------------------------

    @FXML
    private void handleAjouterPanier() {
        Medicament m = medicamentCombo.getValue();
        if (m == null) {
            AlertUtil.warning("Aucun médicament", "Veuillez sélectionner un médicament à ajouter.");
            return;
        }
        commitQuantite();
        int qte = quantiteSpinner.getValue() == null ? 0 : quantiteSpinner.getValue();
        if (qte <= 0) {
            AlertUtil.warning("Quantité invalide", "La quantité doit être supérieure à 0.");
            return;
        }

        int dejaPanier = quantiteDansPanier(m.getId());
        if (dejaPanier + qte > m.getQuantiteStock()) {
            AlertUtil.error("Stock insuffisant",
                    "Stock de « " + m.getNom() + " » : " + m.getQuantiteStock()
                            + ".\nDéjà dans le panier : " + dejaPanier
                            + ".\nImpossible d'ajouter " + qte + " unité(s) de plus.");
            return;
        }

        // Cumul si le médicament est déjà présent, sinon nouvelle ligne
        LigneVente existante = panier.stream()
                .filter(l -> l.getMedicamentId() == m.getId())
                .findFirst()
                .orElse(null);
        if (existante != null) {
            existante.setQuantite(existante.getQuantite() + qte);
            panierTable.refresh();
        } else {
            panier.add(new LigneVente(m.getId(), m.getNom(), qte, m.getPrix()));
        }

        quantiteSpinner.getValueFactory().setValue(1);
        recomputeTotaux();
        updateStockIndicator();
    }

    @FXML
    private void handleRetirerLigne() {
        LigneVente sel = panierTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            AlertUtil.warning("Aucune ligne", "Sélectionnez d'abord une ligne du panier à retirer.");
            return;
        }
        panier.remove(sel);
        recomputeTotaux();
        updateStockIndicator();
    }

    // --- Validation ---------------------------------------------------------

    @FXML
    private void handleValiderVente() {
        if (panier.isEmpty()) {
            AlertUtil.warning("Panier vide", "Ajoutez au moins un médicament avant de valider.");
            return;
        }

        double brut = totalBrut();
        double remise = remiseSlider.getValue();
        double net = brut * (1 - remise / 100.0);
        String mode = modePaiementSelectionne();
        boolean credit = creditRadio.isSelected();

        // --- Vente à crédit : client obligatoire + contrôle du plafond ---
        Client client = null;
        if (credit) {
            client = clientCombo.getValue();
            if (client == null) {
                AlertUtil.error("Client manquant",
                        "Une vente à crédit doit être rattachée à un client.\nSélectionnez un client.");
                return;
            }
            double soldeApres = client.getSolde() + net;
            if (client.getPlafondCredit() > 0 && soldeApres > client.getPlafondCredit()) {
                boolean forcer = AlertUtil.confirm("Plafond de crédit dépassé",
                        "Cette vente porterait le solde de « " + client.getNom() + " » à "
                                + String.format("%.2f DH", soldeApres)
                                + ", au-delà de son plafond (" + String.format("%.2f DH", client.getPlafondCredit())
                                + ").\n\nValider quand même ?");
                if (!forcer) {
                    return;
                }
            }
        }

        boolean ok = AlertUtil.confirm("Confirmation de la vente",
                "Total à payer : " + String.format("%.2f DH", net)
                        + "\nRemise : " + String.format("%.0f %%", remise)
                        + "\nMode de paiement : " + mode
                        + (credit ? "\nClient (crédit) : " + client.getNom() : "")
                        + "\nArticles : " + panier.size() + " ligne(s)"
                        + "\n\nConfirmer l'enregistrement de la vente ?");
        if (!ok) {
            return;
        }

        // Construction de la vente (copie des lignes du panier)
        LocalDate jour = dateVentePicker.getValue() != null ? dateVentePicker.getValue() : LocalDate.now();
        LocalDateTime date = LocalDateTime.of(jour, LocalTime.now().withNano(0));
        List<LigneVente> lignes = new ArrayList<>();
        for (LigneVente l : panier) {
            lignes.add(new LigneVente(l.getMedicamentId(), l.getMedicamentNom(),
                    l.getQuantite(), l.getPrixUnitaire()));
        }
        // À crédit : paye = FALSE et client rattaché. Sinon : paye = TRUE, client_id = NULL.
        Vente v = new Vente(date, mode, remise, net, !credit, lignes);
        if (credit) {
            v.setClientId(client.getId());
        }

        try {
            if (venteDAO.enregistrerVente(v)) {
                AlertUtil.info("Vente enregistrée",
                        "Vente #" + v.getId() + (credit ? " (à crédit)" : "") + " enregistrée avec succès.\n"
                                + "Total : " + String.format("%.2f DH", net) + "\n"
                                + "Le stock des médicaments a été mis à jour."
                                + (credit ? "\nLe solde du client a été augmenté." : ""));
                viderPanier();
                notifierChangement();
            }
        } catch (SQLException e) {
            // La transaction a été annulée côté DAO (rollback) : aucun stock modifié
            AlertUtil.error("Vente impossible",
                    "La vente n'a pas pu être enregistrée :\n" + e.getMessage());
        }
    }

    @FXML
    private void handleAnnuler() {
        if (!panier.isEmpty()) {
            boolean ok = AlertUtil.confirm("Annuler la vente",
                    "Vider le panier et réinitialiser le formulaire ?");
            if (!ok) {
                return;
            }
        }
        viderPanier();
    }

    /** Vide le panier et réinitialise le formulaire de paiement. */
    private void viderPanier() {
        panier.clear();
        remiseSlider.setValue(0);
        especesRadio.setSelected(true);
        payeCheck.setSelected(true);
        dateVentePicker.setValue(LocalDate.now());
        quantiteSpinner.getValueFactory().setValue(1);
        recomputeTotaux();
        updateStockIndicator();
    }

    // --- Export CSV ---------------------------------------------------------

    @FXML
    public void handleExportVente() {
        if (historique.isEmpty()) {
            AlertUtil.warning("Aucune donnée", "Il n'y a aucune vente à exporter.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Exporter l'historique des ventes en CSV");
        chooser.setInitialFileName("ventes.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Fichiers CSV", "*.csv"));
        File file = chooser.showSaveDialog(historiqueTable.getScene().getWindow());
        if (file == null) {
            return;
        }

        List<Vente> donnees = List.copyOf(historique);
        exportProgress.setVisible(true);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                CSVExporter.exportVentes(donnees, file);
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
        new Thread(task, "export-ventes").start();
    }

    // --- Menu local ---------------------------------------------------------

    @FXML
    private void handleQuitter() {
        Platform.exit();
    }

    @FXML
    private void handleAbout() {
        AlertUtil.about();
    }

    // --- Helpers ------------------------------------------------------------

    /** @return le total brut du panier (avant remise). */
    private double totalBrut() {
        return panier.stream().mapToDouble(LigneVente::sousTotal).sum();
    }

    /** Recalcule et affiche le total brut et le total après remise. */
    private void recomputeTotaux() {
        double brut = totalBrut();
        double remise = remiseSlider.getValue();
        double net = brut * (1 - remise / 100.0);
        totalBrutLabel.setText(String.format("%.2f DH", brut));
        totalNetLabel.setText(String.format("%.2f DH", net));
        int articles = panier.stream().mapToInt(LigneVente::getQuantite).sum();
        panierInfoLabel.setText(panier.size() + " ligne(s) — " + articles + " article(s)");
    }

    /** @return la quantité d'un médicament déjà présente dans le panier. */
    private int quantiteDansPanier(int medicamentId) {
        return panier.stream()
                .filter(l -> l.getMedicamentId() == medicamentId)
                .mapToInt(LigneVente::getQuantite)
                .sum();
    }

    /** @return le libellé du mode de paiement coché. */
    private String modePaiementSelectionne() {
        if (carteRadio.isSelected()) {
            return "Carte";
        }
        if (ordonnanceRadio.isSelected()) {
            return "Ordonnance";
        }
        if (creditRadio.isSelected()) {
            return "À crédit";
        }
        return "Espèces";
    }

    /**
     * Met à jour la ProgressBar et le libellé de stock restant du médicament
     * sélectionné, en tenant compte de ce qui est déjà dans le panier, et
     * ajuste la borne maximale du Spinner de quantité.
     */
    private void updateStockIndicator() {
        Medicament m = medicamentCombo.getValue();
        SpinnerValueFactory.IntegerSpinnerValueFactory vf =
                (SpinnerValueFactory.IntegerSpinnerValueFactory) quantiteSpinner.getValueFactory();

        stockBar.getStyleClass().removeAll("bar-ok", "bar-low");

        if (m == null) {
            stockBar.setProgress(0);
            stockInfoLabel.setText("—");
            vf.setMax(1);
            if (vf.getValue() == null || vf.getValue() < 1) {
                vf.setValue(1);
            }
            return;
        }

        int stock = m.getQuantiteStock();
        int dispo = Math.max(0, stock - quantiteDansPanier(m.getId()));
        vf.setMax(Math.max(1, dispo));
        if (vf.getValue() != null && vf.getValue() > Math.max(1, dispo)) {
            vf.setValue(Math.max(1, dispo));
        }

        stockBar.setProgress(stock > 0 ? (double) dispo / stock : 0);
        stockBar.getStyleClass().add(dispo <= m.getSeuilAlerte() ? "bar-low" : "bar-ok");
        stockInfoLabel.setText(dispo + " disponible(s) / " + stock + " en stock");
    }

    /** Affiche le détail (lignes) d'une vente de l'historique. */
    private void afficherDetailVente(Vente v) {
        try {
            List<LigneVente> lignes = venteDAO.getLignes(v.getId());
            StringBuilder sb = new StringBuilder();
            sb.append("Vente #").append(v.getId())
                    .append("  —  ").append(v.getDateVente() != null ? v.getDateVente().format(DATE_FMT) : "")
                    .append("\nMode : ").append(v.getModePaiement())
                    .append("   Remise : ").append(String.format("%.0f %%", v.getRemise()))
                    .append("\n\n");
            for (LigneVente l : lignes) {
                sb.append("• ").append(l.getMedicamentNom())
                        .append("  x").append(l.getQuantite())
                        .append("  @ ").append(String.format("%.2f DH", l.getPrixUnitaire()))
                        .append("  = ").append(String.format("%.2f DH", l.sousTotal()))
                        .append("\n");
            }
            sb.append("\nTotal payé : ").append(String.format("%.2f DH", v.getTotal()));
            AlertUtil.info("Détail de la vente", sb.toString());
        } catch (SQLException e) {
            AlertUtil.error("Erreur", "Impossible de charger le détail de la vente :\n" + e.getMessage());
        }
    }

    private void notifierChangement() {
        if (mainController != null) {
            mainController.onDataChanged();
        } else {
            refresh();
        }
    }

    /** Valide la saisie clavier du Spinner quantité. */
    @SuppressWarnings("unchecked")
    private void commitQuantite() {
        if (quantiteSpinner.isEditable()) {
            String text = quantiteSpinner.getEditor().getText();
            SpinnerValueFactory<Integer> vf =
                    (SpinnerValueFactory<Integer>) quantiteSpinner.getValueFactory();
            try {
                vf.setValue(vf.getConverter().fromString(text));
            } catch (Exception ignored) {
                quantiteSpinner.getEditor().setText(String.valueOf(vf.getValue()));
            }
        }
    }
}
