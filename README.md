# 💊 Gestion de Pharmacie — Application JavaFX

Application de bureau **JavaFX** de gestion de pharmacie, connectée à une base de
données **MySQL** via **JDBC**. Le projet suit une architecture **MVC + pattern DAO**.

> Projet académique — **ENSAO, Génie Informatique**.

---

## 🧱 Stack technique

| Élément | Version / Outil |
|---|---|
| Langage | Java **21** |
| Interface | JavaFX **21** (`javafx-controls`, `javafx-fxml`) |
| Build | Maven (`org.openjfx:javafx-maven-plugin`) |
| Base de données | MySQL **8** + `mysql-connector-j` |
| Architecture | MVC + DAO, vues **FXML**, une feuille **CSS** unique |

---

## ✅ Prérequis

- **JDK 21** installé et configuré (`java -version` → 21).
- **Maven 3.8+** (`mvn -version`).
- **MySQL 8** démarré, accessible sur `localhost:3306`.

### Installation des outils (Windows 11)

#### Option A — winget (intégré à Windows 11, le plus simple)

```powershell
winget install Microsoft.OpenJDK.21   # JDK 21 (configure JAVA_HOME + PATH)
winget install Oracle.MySQL           # MySQL 8 Server
```

Puis **fermer et rouvrir le terminal**, et vérifier :

```powershell
java -version    # doit afficher 21
mvn -version     # doit afficher Maven + Java 21
```

> Si `mvn` est introuvable après l'installation, ajoutez le dossier `...\Apache\Maven\bin`
> à la variable d'environnement `PATH`.

#### Option B — installeurs officiels

| Outil | Lien |
|---|---|
| JDK 21 | https://learn.microsoft.com/java/openjdk/download — ou Temurin : https://adoptium.net/temurin/releases/?version=21 |
| Maven | https://maven.apache.org/download.cgi (prendre l'archive binaire `.zip`, la décompresser dans un dossier fixe, puis ajouter `...\apache-maven-<version>\bin` au `PATH`) |
| MySQL 8 | https://dev.mysql.com/downloads/installer/ (assistant graphique : installer *MySQL Server 8.x*, garder le port 3306, **définir et noter le mot de passe root**) |

Pour vérifier Maven après installation :

```powershell
where.exe mvn
mvn -version
```

> 🔑 **Important** : si vous définissez un mot de passe root pour MySQL (imposé par défaut en
> MySQL 8), reportez-le dans `src/main/java/com/pharmacie/dao/Database.java` :
> ```java
> private static final String PASSWORD = "votre_mot_de_passe";
> ```
> L'application utilise un mot de passe **vide** par défaut.

---

## 🗄️ Installation de la base de données

Le script `init_db.sql` crée la base `pharmacie_db`, les tables `medicament` et
`vente` (avec clé étrangère `vente.medicament_id → medicament.id`,
`ON DELETE RESTRICT`) et insère des **données d'exemple** (12 médicaments, 8 ventes).

```bash
   mysql -u root -p < init_db.sql
```

> ⚙️ Les identifiants de connexion sont définis en constantes en haut de
> `src/main/java/com/pharmacie/dao/Database.java` :
> ```java
> URL      = jdbc:mysql://localhost:3306/pharmacie_db
> USER     = root
> PASSWORD = (vide)
> ```
> Modifiez-les si votre configuration MySQL est différente.

---

## ▶️ Lancement de l'application

Depuis le dossier du projet (celui qui contient `pom.xml`) :

```bash
mvn clean javafx:run
```

La fenêtre principale s'ouvre (taille minimale 1100×700, redimensionnable).
Si la connexion MySQL échoue, une boîte de dialogue claire l'indique.

---

## 🧭 Fonctionnalités

### Médicaments
- **CRUD complet** (ajouter, modifier, supprimer avec confirmation) via formulaire en
  **Accordion** (Infos générales / Stock & alertes / Disponibilité).
- Clic sur une ligne du tableau → pré-remplissage du formulaire.
- **Recherche** en direct (nom / fournisseur), **filtre** par catégorie et
  filtre **« stock faible seulement »**.
- Panneau latéral **ListView** des médicaments sous le seuil d'alerte.
- Colonne **ProgressBar** par ligne (rouge si stock sous le seuil).

### Ventes
- **CRUD complet**, liées à un médicament existant.
- **Calcul du montant en temps réel** :
  `montant = prix × quantité × (1 − remise/100)`.
- À la validation : **décrémentation automatique du stock** (refus si stock insuffisant)
  via une transaction JDBC. La suppression d'une vente **restitue** le stock.
- Recherche (client / médicament) et **filtre par période** (deux DatePicker).

### Tableau de bord
- Cartes : total médicaments, total ventes, chiffre d'affaires, alertes de stock.
- **PieChart** : répartition des médicaments par catégorie.
- **BarChart** : top 5 des médicaments les plus vendus.
- **ProgressBar** globale du taux de médicaments disponibles.

### Paramètres
- **ColorPicker** modifiant en direct la couleur d'accent de toute l'interface.

### Transversal
- **Export CSV** (médicaments et ventes) via **FileChooser**, avec **ProgressIndicator**.
- **MenuBar** : Fichier (Exporter CSV, Quitter), Édition (Rafraîchir), Aide (À propos).
- **Tooltips** d'aide sur les champs et boutons, **Alertes/Dialogues** de validation.

---

## 🗂️ Structure du projet

```
pharmacie-app/
├── pom.xml
├── init_db.sql
├── README.md
└── src/main/
    ├── java/com/pharmacie/
    │   ├── MainApp.java
    │   ├── model/        (Medicament, Vente)
    │   ├── dao/          (Database, MedicamentDAO, VenteDAO)
    │   ├── controller/   (Main, Medicament, Vente, Dashboard)
    │   └── util/         (AlertUtil, CSVExporter)
    └── resources/com/pharmacie/
        ├── main.fxml  medicament.fxml  vente.fxml  dashboard.fxml
        └── styles.css
```

---

## 🔒 Qualité & sécurité

- Toutes les requêtes utilisent des **`PreparedStatement`** (protection anti-injection SQL).
- **Validation des entrées** (champs vides, valeurs négatives, date d'expiration passée).
- **Gestion des cas limites** : stock insuffisant, suppression d'un médicament référencé
  (contrainte FK `ON DELETE RESTRICT`).
- Aucune logique métier dans les vues FXML : tout est dans les contrôleurs / DAO.

---

## 🎥 Lien vidéo de démonstration

https://drive.google.com/file/d/1ZORaX9krZihg27HSoPsmYl13lu5UrwAo/view?usp=sharing
