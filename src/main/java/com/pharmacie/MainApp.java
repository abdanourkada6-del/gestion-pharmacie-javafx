package com.pharmacie;

import com.pharmacie.dao.Database;
import com.pharmacie.util.AlertUtil;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.Objects;

/**
 * Point d'entrée de l'application JavaFX de gestion de pharmacie.
 * Charge la vue principale {@code main.fxml} et applique la feuille de style.
 */
public class MainApp extends Application {

    @Override
    public void start(Stage stage) throws Exception {
        // Vérification de la connexion à la base avant de démarrer l'interface
        if (!Database.testConnection()) {
            AlertUtil.error("Connexion à la base de données",
                    "Impossible de se connecter à la base MySQL « pharmacie_db ».\n\n"
                            + "Vérifiez que :\n"
                            + "• le serveur MySQL est démarré ;\n"
                            + "• la base a été créée (mysql -u root -p < init_db.sql) ;\n"
                            + "• les identifiants dans Database.java sont corrects.\n\n"
                            + "L'application va se fermer.");
            return;
        }

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/pharmacie/main.fxml"));
        Parent root = loader.load();

        Scene scene = new Scene(root, 1280, 800);
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("/com/pharmacie/styles.css")).toExternalForm());

        stage.setTitle("💊 Gestion de Pharmacie");
        stage.setScene(scene);
        stage.setMinWidth(1100);
        stage.setMinHeight(700);
        stage.show();
    }

    @Override
    public void stop() {
        // Fermeture propre de la connexion à la fermeture de l'application
        Database.close();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
