-- =====================================================================
--  Script d'initialisation de la base de données - Gestion de Pharmacie
--  Exécution : mysql -u root -p < init_db.sql
-- =====================================================================

CREATE DATABASE IF NOT EXISTS pharmacie_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE pharmacie_db;

-- L'ordre de suppression respecte les contraintes de clé étrangère :
--   ligne_vente → vente, medicament   |   reglement → client   |   vente → client
DROP TABLE IF EXISTS ligne_vente;
DROP TABLE IF EXISTS reglement;
DROP TABLE IF EXISTS vente;
DROP TABLE IF EXISTS client;
DROP TABLE IF EXISTS medicament;

-- ---------------------------------------------------------------------
--  Table : medicament
-- ---------------------------------------------------------------------
CREATE TABLE medicament (
    id              INT AUTO_INCREMENT PRIMARY KEY,
    nom             VARCHAR(150)  NOT NULL,
    description     TEXT,
    categorie       VARCHAR(50)   NOT NULL,
    prix            DECIMAL(10,2) NOT NULL,
    quantite_stock  INT           NOT NULL DEFAULT 0,
    seuil_alerte    INT           NOT NULL DEFAULT 10,
    date_expiration DATE,
    sur_ordonnance  BOOLEAN       NOT NULL DEFAULT FALSE,
    disponible      BOOLEAN       NOT NULL DEFAULT TRUE,
    fournisseur     VARCHAR(150)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
--  Table : vente (en-tête du ticket de caisse)
--  Une vente = un ticket pouvant contenir plusieurs médicaments
--  (voir la table ligne_vente). Le total est stocké après remise.
-- ---------------------------------------------------------------------
CREATE TABLE vente (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    date_vente    DATETIME      NOT NULL,
    mode_paiement VARCHAR(20)   NOT NULL,
    remise        DECIMAL(5,2)  DEFAULT 0,    -- pourcentage de remise (0..100)
    total         DECIMAL(10,2) NOT NULL,     -- montant final, après remise
    paye          BOOLEAN       DEFAULT TRUE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
--  Table : ligne_vente (détail du ticket : un médicament + une quantité)
--  - vente_id      → vente (ON DELETE CASCADE : supprimer le ticket
--                    supprime automatiquement ses lignes)
--  - medicament_id → medicament (le médicament vendu)
-- ---------------------------------------------------------------------
CREATE TABLE ligne_vente (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    vente_id      INT           NOT NULL,
    medicament_id INT           NOT NULL,
    quantite      INT           NOT NULL,
    prix_unitaire DECIMAL(10,2) NOT NULL,     -- prix au moment de la vente
    CONSTRAINT fk_ligne_vente
        FOREIGN KEY (vente_id) REFERENCES vente(id)
        ON DELETE CASCADE,
    CONSTRAINT fk_ligne_medicament
        FOREIGN KEY (medicament_id) REFERENCES medicament(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
--  Table : client (gestion des ventes à crédit / carnet)
-- ---------------------------------------------------------------------
CREATE TABLE client (
    id             INT AUTO_INCREMENT PRIMARY KEY,
    nom            VARCHAR(100)  NOT NULL,
    telephone      VARCHAR(20),
    adresse        VARCHAR(200),
    plafond_credit DECIMAL(10,2) DEFAULT 0     -- 0 = pas de limite de crédit
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
--  Table : reglement (paiements d'un client sur son ardoise)
--  ON DELETE CASCADE : supprimer un client efface ses règlements
-- ---------------------------------------------------------------------
CREATE TABLE reglement (
    id             INT AUTO_INCREMENT PRIMARY KEY,
    client_id      INT           NOT NULL,
    date_reglement DATETIME      NOT NULL,
    montant        DECIMAL(10,2) NOT NULL,
    CONSTRAINT fk_reglement_client
        FOREIGN KEY (client_id) REFERENCES client(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
--  Lien Vente -> Client : une vente peut être faite « à crédit » au nom
--  d'un client (client_id renseigné, paye = FALSE). Sinon client_id = NULL.
--  Convention : paye = FALSE  =>  vente à crédit (ardoise).
--  ON DELETE SET NULL : supprimer un client (une fois son ardoise soldée)
--  détache ses ventes (client_id = NULL) au lieu de bloquer la suppression.
--  Les ventes restent ainsi dans l'historique / le chiffre d'affaires.
-- ---------------------------------------------------------------------
ALTER TABLE vente
    ADD COLUMN client_id INT NULL,
    ADD CONSTRAINT fk_vente_client FOREIGN KEY (client_id) REFERENCES client(id)
        ON DELETE SET NULL;

-- ---------------------------------------------------------------------
--  Base de données médicaments commercialisés au Maroc (263 références)
--  Prix = PPV (Prix Public de Vente) en MAD ; laboratoires réels.
--  Stock / seuil / date d'expiration / disponibilité : valeurs réalistes.
-- ---------------------------------------------------------------------
INSERT INTO medicament
    (nom, description, categorie, prix, quantite_stock, seuil_alerte, date_expiration, sur_ordonnance, disponible, fournisseur)
VALUES
    ('Doliprane 1000mg', 'Paracétamol 1g, antalgique et antipyrétique.', 'Antalgique', 13.70, 35, 15, '2029-05-13', FALSE, TRUE, 'Sanofi'),
    ('Doliprane 500mg', 'Paracétamol 500mg, douleurs et fièvre.', 'Antalgique', 9.80, 248, 25, '2027-02-14', FALSE, TRUE, 'Sanofi'),
    ('Doliprane Sirop Enfant', 'Paracétamol suspension buvable pédiatrique.', 'Antalgique', 16.50, 231, 12, '2028-11-26', FALSE, TRUE, 'Sanofi'),
    ('Efferalgan 500mg', 'Paracétamol effervescent 500mg.', 'Antalgique', 15.90, 205, 30, '2029-04-19', FALSE, TRUE, 'Bristol-Myers'),
    ('Efferalgan Vitamine C', 'Paracétamol + vitamine C effervescent.', 'Antalgique', 17.70, 197, 30, '2029-01-07', FALSE, TRUE, 'Bristol-Myers'),
    ('Dafalgan 1000mg', 'Paracétamol 1g comprimé.', 'Antalgique', 14.00, 66, 8, '2026-12-31', FALSE, TRUE, 'UPSA'),
    ('Panadol 500mg', 'Paracétamol 500mg comprimé pelliculé.', 'Antalgique', 12.50, 33, 15, '2027-02-04', FALSE, TRUE, 'GSK'),
    ('Paracétamol Cooper 1g', 'Paracétamol générique 1g.', 'Antalgique', 8.90, 120, 8, '2029-04-18', FALSE, TRUE, 'Cooper Pharma'),
    ('Aspirine 500mg', 'Acide acétylsalicylique, antalgique antipyrétique.', 'Antalgique', 12.00, 178, 15, '2027-09-22', FALSE, TRUE, 'Bayer'),
    ('Aspégic 1000mg', 'Acétylsalicylate de lysine sachet.', 'Antalgique', 22.00, 106, 15, '2028-06-30', FALSE, TRUE, 'Sanofi'),
    ('Spasfon Comprimés', 'Phloroglucinol, antispasmodique digestif et urinaire.', 'Antalgique', 25.00, 242, 15, '2028-08-27', FALSE, TRUE, 'Teva'),
    ('Spasfon Lyoc', 'Phloroglucinol lyophilisat oral.', 'Antalgique', 28.00, 195, 25, '2026-12-22', FALSE, TRUE, 'Teva'),
    ('Doliprane Codéine', 'Paracétamol + codéine, douleurs modérées à sévères.', 'Antalgique', 32.00, 190, 15, '2027-01-18', TRUE, TRUE, 'Sanofi'),
    ('Tramadol 50mg', 'Antalgique opioïde palier II.', 'Antalgique', 38.00, 147, 25, '2028-03-08', TRUE, TRUE, 'Cooper Pharma'),
    ('Izalgi', 'Paracétamol + opium + caféine.', 'Antalgique', 42.00, 78, 20, '2027-05-03', TRUE, TRUE, 'Sanofi'),
    ('Lamaline', 'Paracétamol + opium + caféine, douleurs.', 'Antalgique', 45.00, 229, 40, '2028-04-11', TRUE, TRUE, 'Maphar'),
    ('Migpriv', 'Acétylsalicylate + métoclopramide, crise migraineuse.', 'Antalgique', 35.00, 11, 15, '2028-08-01', FALSE, TRUE, 'Sanofi'),
    ('Nodol 1g', 'Paracétamol générique 1g.', 'Antalgique', 8.50, 28, 20, '2029-05-04', FALSE, TRUE, 'Pharma 5'),
    ('Doliprane Pédiatrique Sachet', 'Paracétamol poudre orale enfant.', 'Antalgique', 15.00, 227, 10, '2028-12-06', FALSE, TRUE, 'Sanofi'),
    ('Perfalgan', 'Paracétamol injectable IV (usage hospitalier).', 'Antalgique', 55.00, 134, 30, '2029-04-19', TRUE, TRUE, 'Bristol-Myers'),
    ('Ibuprofène 400mg', 'AINS, douleurs et inflammation.', 'Anti-inflammatoire', 22.00, 106, 25, '2027-12-30', FALSE, TRUE, 'Maphar'),
    ('Brufen 400mg', 'Ibuprofène 400mg comprimé.', 'Anti-inflammatoire', 24.00, 221, 20, '2029-03-26', FALSE, TRUE, 'Abbott'),
    ('Nurofen 200mg', 'Ibuprofène 200mg.', 'Anti-inflammatoire', 28.00, 136, 25, '2026-09-08', FALSE, TRUE, 'Reckitt'),
    ('Advil 200mg', 'Ibuprofène 200mg comprimé enrobé.', 'Anti-inflammatoire', 27.50, 152, 12, '2027-04-09', FALSE, TRUE, 'Pfizer'),
    ('Voltarène 50mg', 'Diclofénac comprimé gastro-résistant.', 'Anti-inflammatoire', 30.00, 214, 8, '2027-02-14', TRUE, TRUE, 'Novartis'),
    ('Voltarène Gel', 'Diclofénac gel 1% application locale.', 'Anti-inflammatoire', 40.00, 188, 30, '2028-12-14', FALSE, TRUE, 'Novartis'),
    ('Voltarène LP 75mg', 'Diclofénac libération prolongée.', 'Anti-inflammatoire', 36.00, 125, 10, '2029-04-01', TRUE, TRUE, 'Novartis'),
    ('Profénid 100mg', 'Kétoprofène, AINS.', 'Anti-inflammatoire', 34.00, 231, 12, '2027-03-25', TRUE, TRUE, 'Sanofi'),
    ('Bi-Profénid', 'Kétoprofène LP 150mg.', 'Anti-inflammatoire', 42.00, 165, 20, '2029-03-06', TRUE, TRUE, 'Sanofi'),
    ('Feldène 20mg', 'Piroxicam, anti-inflammatoire.', 'Anti-inflammatoire', 38.00, 187, 25, '2027-12-15', TRUE, TRUE, 'Pfizer'),
    ('Mobic 15mg', 'Méloxicam, AINS sélectif.', 'Anti-inflammatoire', 48.00, 148, 20, '2028-04-09', TRUE, TRUE, 'Boehringer'),
    ('Celebrex 200mg', 'Célécoxib, anti-COX2.', 'Anti-inflammatoire', 95.00, 145, 40, '2029-05-11', TRUE, TRUE, 'Pfizer'),
    ('Indocid 25mg', 'Indométacine, AINS.', 'Anti-inflammatoire', 30.00, 183, 20, '2028-10-19', TRUE, TRUE, 'Maphar'),
    ('Nifluril Gel', 'Acide niflumique gel.', 'Anti-inflammatoire', 44.00, 115, 12, '2028-03-12', FALSE, TRUE, 'Maphar'),
    ('Ketum Gel', 'Kétoprofène gel 2.5%.', 'Anti-inflammatoire', 46.00, 217, 15, '2026-08-06', FALSE, TRUE, 'Menarini'),
    ('Apranax 550mg', 'Naproxène sodique.', 'Anti-inflammatoire', 40.00, 13, 10, '2029-02-11', TRUE, TRUE, 'Roche'),
    ('Amoxicilline 500mg', 'Antibiotique bêta-lactamine.', 'Antibiotique', 45.00, 210, 25, '2029-04-16', TRUE, TRUE, 'Cooper Pharma'),
    ('Amoxicilline 1g', 'Antibiotique bêta-lactamine 1g.', 'Antibiotique', 55.00, 97, 12, '2028-01-02', TRUE, TRUE, 'Cooper Pharma'),
    ('Clamoxyl 1g', 'Amoxicilline 1g.', 'Antibiotique', 60.00, 182, 20, '2029-02-28', TRUE, TRUE, 'GSK'),
    ('Augmentin 1g', 'Amoxicilline + acide clavulanique.', 'Antibiotique', 78.00, 135, 20, '2028-12-24', TRUE, TRUE, 'GSK'),
    ('Augmentin Sirop', 'Amoxicilline + clavulanique suspension enfant.', 'Antibiotique', 52.00, 147, 40, '2026-09-25', TRUE, TRUE, 'GSK'),
    ('Clamoxyl Sirop', 'Amoxicilline suspension pédiatrique.', 'Antibiotique', 40.00, 217, 15, '2028-04-27', TRUE, TRUE, 'GSK'),
    ('Zinnat 500mg', 'Céfuroxime, céphalosporine 2e génération.', 'Antibiotique', 110.00, 54, 10, '2029-01-01', TRUE, TRUE, 'GSK'),
    ('Oroken 200mg', 'Céfixime, céphalosporine 3e génération.', 'Antibiotique', 95.00, 181, 25, '2027-12-31', TRUE, TRUE, 'Maphar'),
    ('Rocéphine 1g', 'Ceftriaxone injectable.', 'Antibiotique', 75.00, 120, 10, '2028-12-06', TRUE, TRUE, 'Roche'),
    ('Pyostacine 500mg', 'Pristinamycine, antibiotique.', 'Antibiotique', 120.00, 49, 20, '2026-11-27', TRUE, TRUE, 'Sanofi'),
    ('Zithromax 250mg', 'Azithromycine, macrolide.', 'Antibiotique', 95.00, 171, 15, '2029-05-04', TRUE, TRUE, 'Pfizer'),
    ('Azithromycine 500mg', 'Macrolide générique.', 'Antibiotique', 70.00, 99, 10, '2027-08-21', TRUE, TRUE, 'Pharma 5'),
    ('Rovamycine 3MUI', 'Spiramycine, macrolide.', 'Antibiotique', 65.00, 196, 20, '2027-05-14', TRUE, TRUE, 'Sanofi'),
    ('Josacine 500mg', 'Josamycine, macrolide.', 'Antibiotique', 72.00, 120, 8, '2027-01-23', TRUE, TRUE, 'Astellas'),
    ('Ciflox 500mg', 'Ciprofloxacine, fluoroquinolone.', 'Antibiotique', 85.00, 5, 20, '2027-01-05', TRUE, TRUE, 'Bayer'),
    ('Ciprofloxacine 500mg', 'Fluoroquinolone générique.', 'Antibiotique', 55.00, 55, 12, '2027-03-23', TRUE, TRUE, 'Cooper Pharma'),
    ('Tavanic 500mg', 'Lévofloxacine, fluoroquinolone.', 'Antibiotique', 130.00, 5, 25, '2028-01-19', TRUE, TRUE, 'Sanofi'),
    ('Oflocet 200mg', 'Ofloxacine.', 'Antibiotique', 60.00, 167, 15, '2027-05-31', TRUE, TRUE, 'Sanofi'),
    ('Bactrim Forte', 'Sulfaméthoxazole + triméthoprime.', 'Antibiotique', 38.00, 6, 15, '2029-04-21', TRUE, TRUE, 'Roche'),
    ('Flagyl 500mg', 'Métronidazole, antibactérien antiparasitaire.', 'Antibiotique', 32.00, 245, 10, '2027-10-18', TRUE, TRUE, 'Sanofi'),
    ('Doxycycline 100mg', 'Cycline antibactérienne.', 'Antibiotique', 35.00, 126, 30, '2027-04-13', TRUE, TRUE, 'Maphar'),
    ('Tetracycline 250mg', 'Antibiotique cycline.', 'Antibiotique', 28.00, 250, 30, '2029-05-17', TRUE, TRUE, 'Cooper Pharma'),
    ('Fucidine Comprimés', 'Acide fusidique, antistaphylococcique.', 'Antibiotique', 58.00, 79, 10, '2028-11-20', TRUE, TRUE, 'Leo Pharma'),
    ('Dalacine 300mg', 'Clindamycine.', 'Antibiotique', 90.00, 176, 10, '2027-04-22', TRUE, TRUE, 'Pfizer'),
    ('Ospen 1MUI', 'Phénoxyméthylpénicilline.', 'Antibiotique', 42.00, 205, 30, '2028-04-05', TRUE, TRUE, 'Sandoz'),
    ('Extencilline', 'Benzathine benzylpénicilline injectable.', 'Antibiotique', 50.00, 134, 20, '2028-09-25', TRUE, TRUE, 'Sanofi'),
    ('Maalox', 'Hydroxyde d''aluminium et magnésium, anti-acide.', 'Gastro-entérologie', 28.00, 211, 10, '2029-06-18', FALSE, TRUE, 'Sanofi'),
    ('Gaviscon', 'Alginate de sodium, reflux gastro-œsophagien.', 'Gastro-entérologie', 38.00, 211, 12, '2028-08-27', FALSE, TRUE, 'Reckitt'),
    ('Smecta', 'Diosmectite, antidiarrhéique sachet.', 'Gastro-entérologie', 35.00, 8, 10, '2028-09-23', FALSE, TRUE, 'Ipsen'),
    ('Inexium 40mg', 'Ésoméprazole, IPP anti-ulcéreux.', 'Gastro-entérologie', 95.00, 18, 15, '2028-07-11', TRUE, TRUE, 'AstraZeneca'),
    ('Mopral 20mg', 'Oméprazole, IPP.', 'Gastro-entérologie', 60.00, 244, 8, '2026-09-09', TRUE, TRUE, 'AstraZeneca'),
    ('Oméprazole 20mg', 'IPP générique.', 'Gastro-entérologie', 32.00, 135, 20, '2028-05-20', FALSE, TRUE, 'Pharma 5'),
    ('Pantotop 40mg', 'Pantoprazole, IPP.', 'Gastro-entérologie', 55.00, 179, 15, '2029-01-25', TRUE, TRUE, 'Takeda'),
    ('Lansoprazole 30mg', 'IPP générique.', 'Gastro-entérologie', 48.00, 88, 10, '2029-05-03', TRUE, TRUE, 'Cooper Pharma'),
    ('Motilium 10mg', 'Dompéridone, antiémétique prokinétique.', 'Gastro-entérologie', 36.00, 247, 20, '2027-07-03', FALSE, TRUE, 'Janssen'),
    ('Primperan 10mg', 'Métoclopramide, antiémétique.', 'Gastro-entérologie', 24.00, 44, 30, '2029-06-17', TRUE, TRUE, 'Sanofi'),
    ('Débridat 100mg', 'Trimébutine, troubles fonctionnels intestinaux.', 'Gastro-entérologie', 40.00, 57, 20, '2028-06-06', FALSE, TRUE, 'Pfizer'),
    ('Imodium 2mg', 'Lopéramide, antidiarrhéique.', 'Gastro-entérologie', 30.00, 122, 30, '2027-11-08', FALSE, TRUE, 'Janssen'),
    ('Ercéfuryl 200mg', 'Nifuroxazide, antidiarrhéique.', 'Gastro-entérologie', 34.00, 178, 10, '2028-10-13', FALSE, TRUE, 'Sanofi'),
    ('Ultra-Levure 200mg', 'Saccharomyces boulardii, probiotique.', 'Gastro-entérologie', 42.00, 13, 12, '2027-07-09', FALSE, TRUE, 'Biocodex'),
    ('Forlax 10g', 'Macrogol, laxatif osmotique.', 'Gastro-entérologie', 38.00, 16, 40, '2026-10-25', FALSE, TRUE, 'Ipsen'),
    ('Duphalac', 'Lactulose, laxatif sirop.', 'Gastro-entérologie', 33.00, 198, 40, '2027-08-09', FALSE, TRUE, 'Abbott'),
    ('Dulcolax 5mg', 'Bisacodyl, laxatif stimulant.', 'Gastro-entérologie', 30.00, 128, 40, '2026-08-29', FALSE, TRUE, 'Boehringer'),
    ('Microlax', 'Lavement rectal solution.', 'Gastro-entérologie', 36.00, 38, 40, '2027-10-09', FALSE, TRUE, 'Johnson & Johnson'),
    ('Spasfon Sirop', 'Phloroglucinol, antispasmodique.', 'Gastro-entérologie', 27.00, 137, 10, '2027-06-12', FALSE, TRUE, 'Teva'),
    ('Météospasmyl', 'Alvérine + siméticone, ballonnements.', 'Gastro-entérologie', 44.00, 174, 10, '2028-09-24', FALSE, TRUE, 'Mayoly'),
    ('Phosphalugel', 'Phosphate d''aluminium, pansement gastrique.', 'Gastro-entérologie', 30.00, 74, 20, '2028-11-13', FALSE, TRUE, 'Astellas'),
    ('Buscopan 10mg', 'Butylscopolamine, antispasmodique.', 'Gastro-entérologie', 28.00, 227, 10, '2028-09-10', FALSE, TRUE, 'Boehringer'),
    ('Aerius 5mg', 'Desloratadine, antihistaminique.', 'Allergie', 48.00, 83, 10, '2028-06-22', FALSE, TRUE, 'MSD'),
    ('Zyrtec 10mg', 'Cétirizine, antihistaminique.', 'Allergie', 40.00, 49, 15, '2029-02-23', FALSE, TRUE, 'UCB'),
    ('Cétirizine 10mg', 'Antihistaminique générique.', 'Allergie', 22.00, 132, 20, '2028-02-28', FALSE, TRUE, 'Cooper Pharma'),
    ('Clarityne 10mg', 'Loratadine, antihistaminique.', 'Allergie', 38.00, 124, 10, '2028-05-16', FALSE, TRUE, 'Bayer'),
    ('Xyzall 5mg', 'Lévocétirizine, antihistaminique.', 'Allergie', 45.00, 137, 20, '2029-01-14', FALSE, TRUE, 'UCB'),
    ('Polaramine', 'Dexchlorphéniramine, antihistaminique.', 'Allergie', 26.00, 35, 25, '2028-01-30', FALSE, TRUE, 'Schering'),
    ('Atarax 25mg', 'Hydroxyzine, antihistaminique sédatif.', 'Allergie', 30.00, 213, 10, '2027-09-30', TRUE, TRUE, 'UCB'),
    ('Telfast 180mg', 'Fexofénadine, antihistaminique.', 'Allergie', 52.00, 64, 8, '2027-01-25', FALSE, TRUE, 'Sanofi'),
    ('Primalan 10mg', 'Méquitazine, antihistaminique.', 'Allergie', 34.00, 229, 20, '2028-05-25', FALSE, TRUE, 'Pierre Fabre'),
    ('Tinset', 'Oxatomide, antiallergique.', 'Allergie', 36.00, 109, 25, '2027-07-27', FALSE, TRUE, 'Janssen'),
    ('Toplexil Sirop', 'Oxomémazine, sirop antitussif toux sèche.', 'Respiratoire', 28.50, 11, 15, '2027-06-05', FALSE, TRUE, 'Sanofi'),
    ('Ventoline Spray', 'Salbutamol, bronchodilatateur aérosol.', 'Respiratoire', 38.00, 180, 30, '2027-10-05', TRUE, TRUE, 'GSK'),
    ('Bricanyl', 'Terbutaline, bronchodilatateur.', 'Respiratoire', 40.00, 33, 30, '2028-02-13', TRUE, TRUE, 'AstraZeneca'),
    ('Symbicort Turbuhaler', 'Budésonide + formotérol, asthme.', 'Respiratoire', 180.00, 51, 30, '2027-10-01', TRUE, TRUE, 'AstraZeneca'),
    ('Seretide Diskus', 'Fluticasone + salmétérol.', 'Respiratoire', 210.00, 21, 30, '2028-01-19', TRUE, TRUE, 'GSK'),
    ('Singulair 10mg', 'Montélukast, antiasthmatique.', 'Respiratoire', 95.00, 38, 10, '2028-01-10', TRUE, TRUE, 'MSD'),
    ('Solupred 20mg', 'Prednisolone, corticoïde oral.', 'Respiratoire', 32.00, 29, 20, '2027-07-04', TRUE, TRUE, 'Sanofi'),
    ('Célestène', 'Bétaméthasone, corticoïde.', 'Respiratoire', 38.00, 32, 40, '2026-11-19', TRUE, TRUE, 'Schering'),
    ('Rhinofébral', 'Décongestionnant rhume.', 'ORL', 30.00, 189, 10, '2027-02-21', FALSE, TRUE, 'Cooper Pharma'),
    ('Actifed Rhume', 'Décongestionnant + antihistaminique.', 'ORL', 34.00, 134, 15, '2028-02-05', FALSE, TRUE, 'Johnson & Johnson'),
    ('Fervex Adulte', 'Paracétamol + vit C + phéniramine, état grippal.', 'ORL', 36.00, 155, 10, '2028-03-06', FALSE, TRUE, 'UPSA'),
    ('Doliprane Rhume', 'Paracétamol + pseudoéphédrine.', 'ORL', 33.00, 243, 15, '2027-06-14', FALSE, TRUE, 'Sanofi'),
    ('Mucomyst 200mg', 'Acétylcystéine, mucolytique sachet.', 'Respiratoire', 28.00, 71, 15, '2026-11-24', FALSE, TRUE, 'Bristol-Myers'),
    ('Fluimucil 600mg', 'Acétylcystéine effervescent.', 'Respiratoire', 32.00, 8, 20, '2027-12-27', FALSE, TRUE, 'Zambon'),
    ('Bronchokod Sirop', 'Carbocistéine, mucolytique.', 'Respiratoire', 26.00, 8, 8, '2027-02-01', FALSE, TRUE, 'Sanofi'),
    ('Surbronc', 'Ambroxol, fluidifiant bronchique.', 'Respiratoire', 30.00, 65, 8, '2028-04-13', FALSE, TRUE, 'Sanofi'),
    ('Maxilase Sirop', 'Alpha-amylase, maux de gorge.', 'ORL', 28.00, 36, 10, '2028-07-05', FALSE, TRUE, 'Sanofi'),
    ('Strepsils Pastilles', 'Antiseptique de la gorge.', 'ORL', 24.00, 85, 20, '2026-10-04', FALSE, TRUE, 'Reckitt'),
    ('Hexaspray', 'Biclotymol, collutoire gorge.', 'ORL', 32.00, 241, 20, '2028-04-26', FALSE, TRUE, 'Bouchara'),
    ('Pivalone Spray', 'Tixocortol, traitement nasal.', 'ORL', 40.00, 160, 12, '2029-02-20', TRUE, TRUE, 'Sanofi'),
    ('Pulmicort', 'Budésonide nébulisation.', 'Respiratoire', 95.00, 114, 40, '2027-03-20', TRUE, TRUE, 'AstraZeneca'),
    ('Théralène Sirop', 'Alimémazine, antitussif sédatif.', 'Respiratoire', 30.00, 180, 15, '2029-05-10', TRUE, TRUE, 'Sanofi'),
    ('Atorvastatine 20mg', 'Hypolipémiant, cholestérol.', 'Cardiologie', 65.00, 179, 15, '2028-09-22', TRUE, TRUE, 'Pfizer'),
    ('Tahor 20mg', 'Atorvastatine, statine.', 'Cardiologie', 95.00, 79, 15, '2026-11-14', TRUE, TRUE, 'Pfizer'),
    ('Crestor 10mg', 'Rosuvastatine, statine.', 'Cardiologie', 110.00, 48, 20, '2026-09-05', TRUE, TRUE, 'AstraZeneca'),
    ('Zocor 20mg', 'Simvastatine, statine.', 'Cardiologie', 70.00, 77, 15, '2028-03-03', TRUE, TRUE, 'MSD'),
    ('Amlor 5mg', 'Amlodipine, inhibiteur calcique.', 'Cardiologie', 55.00, 191, 10, '2028-03-18', TRUE, TRUE, 'Pfizer'),
    ('Amlodipine 5mg', 'Antihypertenseur générique.', 'Cardiologie', 30.00, 201, 20, '2028-05-02', TRUE, TRUE, 'Pharma 5'),
    ('Coversyl 5mg', 'Périndopril, IEC antihypertenseur.', 'Cardiologie', 75.00, 154, 8, '2028-06-19', TRUE, TRUE, 'Servier'),
    ('Triatec 5mg', 'Ramipril, IEC.', 'Cardiologie', 58.00, 55, 25, '2026-11-10', TRUE, TRUE, 'Sanofi'),
    ('Tareg 80mg', 'Valsartan, antihypertenseur ARA II.', 'Cardiologie', 80.00, 189, 10, '2027-06-16', TRUE, TRUE, 'Novartis'),
    ('Cozaar 50mg', 'Losartan, ARA II.', 'Cardiologie', 72.00, 163, 10, '2027-03-18', TRUE, TRUE, 'MSD'),
    ('Aprovel 150mg', 'Irbésartan, ARA II.', 'Cardiologie', 78.00, 14, 10, '2028-07-13', TRUE, TRUE, 'Sanofi'),
    ('Lasilix 40mg', 'Furosémide, diurétique de l''anse.', 'Cardiologie', 24.00, 157, 40, '2028-03-28', TRUE, TRUE, 'Sanofi'),
    ('Aldactone 25mg', 'Spironolactone, diurétique épargneur.', 'Cardiologie', 38.00, 12, 20, '2027-04-03', TRUE, TRUE, 'Pfizer'),
    ('Ténormine 50mg', 'Aténolol, bêta-bloquant.', 'Cardiologie', 32.00, 103, 20, '2027-11-21', TRUE, TRUE, 'AstraZeneca'),
    ('Sectral 200mg', 'Acébutolol, bêta-bloquant.', 'Cardiologie', 36.00, 203, 20, '2027-10-11', TRUE, TRUE, 'Sanofi'),
    ('Kardégic 75mg', 'Acétylsalicylate, antiagrégant plaquettaire.', 'Cardiologie', 28.00, 203, 10, '2027-07-29', TRUE, TRUE, 'Sanofi'),
    ('Plavix 75mg', 'Clopidogrel, antiagrégant.', 'Cardiologie', 130.00, 4, 40, '2028-10-08', TRUE, TRUE, 'Sanofi'),
    ('Préviscan 20mg', 'Fluindione, anticoagulant AVK.', 'Cardiologie', 35.00, 206, 10, '2027-10-29', TRUE, TRUE, 'Merck'),
    ('Sintrom 4mg', 'Acénocoumarol, anticoagulant.', 'Cardiologie', 32.00, 10, 8, '2028-02-05', TRUE, TRUE, 'Novartis'),
    ('Lanoxin', 'Digoxine, insuffisance cardiaque.', 'Cardiologie', 26.00, 143, 20, '2028-11-20', TRUE, TRUE, 'Aspen'),
    ('Cardensiel 5mg', 'Bisoprolol, bêta-bloquant.', 'Cardiologie', 48.00, 72, 15, '2027-04-28', TRUE, TRUE, 'Merck'),
    ('Loxen 20mg', 'Nicardipine, inhibiteur calcique.', 'Cardiologie', 42.00, 246, 40, '2027-01-18', TRUE, TRUE, 'Novartis'),
    ('Daflon 500mg', 'Diosmine + hespéridine, insuffisance veineuse.', 'Cardiologie', 75.00, 219, 10, '2026-10-04', FALSE, TRUE, 'Servier'),
    ('Ginkor Fort', 'Veinotonique, jambes lourdes.', 'Cardiologie', 68.00, 171, 25, '2028-01-13', FALSE, TRUE, 'Beaufour'),
    ('Glucophage 850mg', 'Metformine, antidiabétique oral.', 'Antidiabétique', 32.00, 92, 40, '2029-06-18', TRUE, TRUE, 'Merck'),
    ('Metformine 1000mg', 'Antidiabétique biguanide générique.', 'Antidiabétique', 28.00, 198, 15, '2026-11-11', TRUE, TRUE, 'Pharma 5'),
    ('Amarel 2mg', 'Glimépiride, sulfamide hypoglycémiant.', 'Antidiabétique', 45.00, 173, 8, '2027-11-28', TRUE, TRUE, 'Sanofi'),
    ('Diamicron 60mg', 'Gliclazide LM, antidiabétique.', 'Antidiabétique', 55.00, 125, 8, '2027-10-16', TRUE, TRUE, 'Servier'),
    ('Januvia 100mg', 'Sitagliptine, inhibiteur DPP-4.', 'Antidiabétique', 180.00, 35, 10, '2028-10-13', TRUE, TRUE, 'MSD'),
    ('Lantus SoloStar', 'Insuline glargine, stylo injectable.', 'Antidiabétique', 250.00, 26, 12, '2028-02-03', TRUE, TRUE, 'Sanofi'),
    ('Novomix 30', 'Insuline aspart biphasique.', 'Antidiabétique', 220.00, 58, 12, '2028-08-24', TRUE, TRUE, 'Novo Nordisk'),
    ('Levothyrox 100µg', 'Lévothyroxine, hypothyroïdie.', 'Endocrinologie', 22.00, 96, 20, '2029-02-10', TRUE, TRUE, 'Merck'),
    ('Néo-Mercazole 5mg', 'Carbimazole, hyperthyroïdie.', 'Endocrinologie', 38.00, 145, 20, '2028-04-18', TRUE, TRUE, 'Amdipharm'),
    ('Lexomil 6mg', 'Bromazépam, anxiolytique benzodiazépine.', 'Neurologie', 28.00, 53, 10, '2028-11-05', TRUE, TRUE, 'Roche'),
    ('Xanax 0.25mg', 'Alprazolam, anxiolytique.', 'Neurologie', 32.00, 44, 20, '2026-07-29', TRUE, TRUE, 'Pfizer'),
    ('Témesta 1mg', 'Lorazépam, anxiolytique.', 'Neurologie', 30.00, 248, 15, '2028-11-01', TRUE, TRUE, 'Pfizer'),
    ('Valium 10mg', 'Diazépam, anxiolytique myorelaxant.', 'Neurologie', 26.00, 208, 8, '2027-07-07', TRUE, TRUE, 'Roche'),
    ('Stilnox 10mg', 'Zolpidem, hypnotique.', 'Neurologie', 36.00, 26, 15, '2028-08-20', TRUE, TRUE, 'Sanofi'),
    ('Prozac 20mg', 'Fluoxétine, antidépresseur ISRS.', 'Neurologie', 58.00, 144, 15, '2027-04-27', TRUE, TRUE, 'Lilly'),
    ('Seropram 20mg', 'Citalopram, antidépresseur.', 'Neurologie', 52.00, 187, 10, '2026-08-25', TRUE, TRUE, 'Lundbeck'),
    ('Deroxat 20mg', 'Paroxétine, antidépresseur.', 'Neurologie', 60.00, 141, 12, '2028-04-07', TRUE, TRUE, 'GSK'),
    ('Laroxyl 25mg', 'Amitriptyline, antidépresseur tricyclique.', 'Neurologie', 30.00, 151, 8, '2028-10-01', TRUE, TRUE, 'Teofarma'),
    ('Depakine 500mg', 'Valproate de sodium, antiépileptique.', 'Neurologie', 48.00, 102, 25, '2029-06-10', TRUE, TRUE, 'Sanofi'),
    ('Tegretol 200mg', 'Carbamazépine, antiépileptique.', 'Neurologie', 42.00, 212, 40, '2027-06-07', TRUE, TRUE, 'Novartis'),
    ('Keppra 500mg', 'Lévétiracétam, antiépileptique.', 'Neurologie', 150.00, 9, 10, '2027-05-05', TRUE, TRUE, 'UCB'),
    ('Rivotril 2mg', 'Clonazépam, antiépileptique.', 'Neurologie', 34.00, 90, 25, '2028-01-05', TRUE, TRUE, 'Roche'),
    ('Sibelium 10mg', 'Flunarizine, vertiges et migraine.', 'Neurologie', 40.00, 84, 8, '2027-08-11', TRUE, TRUE, 'Janssen'),
    ('Tanganil 500mg', 'Acétylleucine, traitement du vertige.', 'Neurologie', 36.00, 46, 15, '2028-03-14', FALSE, TRUE, 'Pierre Fabre'),
    ('Lyrica 75mg', 'Prégabaline, douleurs neuropathiques.', 'Neurologie', 120.00, 21, 15, '2027-04-19', TRUE, TRUE, 'Pfizer'),
    ('Lepticur 10mg', 'Tropatépine, antiparkinsonien.', 'Neurologie', 32.00, 104, 12, '2026-08-07', TRUE, TRUE, 'Sanofi'),
    ('Bétadine Dermique', 'Povidone iodée, antiseptique cutané.', 'Dermatologie', 30.00, 221, 30, '2029-03-28', FALSE, TRUE, 'Mylan'),
    ('Bétadine Solution Vaginale', 'Povidone iodée, antiseptique gynéco.', 'Dermatologie', 34.00, 245, 20, '2028-07-16', FALSE, TRUE, 'Mylan'),
    ('Biseptine', 'Antiseptique chlorhexidine.', 'Dermatologie', 32.00, 212, 25, '2027-07-03', FALSE, TRUE, 'Bayer'),
    ('Eosine 2%', 'Antiseptique asséchant.', 'Dermatologie', 14.00, 189, 25, '2026-09-17', FALSE, TRUE, 'Cooper Pharma'),
    ('Cicatryl', 'Cicatrisant, plaies superficielles.', 'Dermatologie', 28.00, 50, 15, '2027-05-11', FALSE, TRUE, 'Bayer'),
    ('Cicalfate Crème', 'Réparateur cutané Avène.', 'Dermatologie', 75.00, 46, 8, '2027-03-14', FALSE, TRUE, 'Pierre Fabre'),
    ('Fucidine Crème', 'Acide fusidique, antibactérien local.', 'Dermatologie', 48.00, 136, 40, '2026-07-23', TRUE, TRUE, 'Leo Pharma'),
    ('Pevaryl Crème', 'Éconazole, antifongique cutané.', 'Dermatologie', 44.00, 220, 15, '2026-11-26', FALSE, TRUE, 'Janssen'),
    ('Daktarin Gel', 'Miconazole, antifongique.', 'Dermatologie', 42.00, 99, 15, '2027-10-04', FALSE, TRUE, 'Janssen'),
    ('Lamisil Crème', 'Terbinafine, antifongique.', 'Dermatologie', 55.00, 141, 10, '2027-12-09', FALSE, TRUE, 'Novartis'),
    ('Locoid Crème', 'Hydrocortisone, dermocorticoïde.', 'Dermatologie', 38.00, 37, 10, '2028-05-17', TRUE, TRUE, 'Leo Pharma'),
    ('Diprosone Crème', 'Bétaméthasone, dermocorticoïde.', 'Dermatologie', 40.00, 129, 10, '2026-12-15', TRUE, TRUE, 'Schering'),
    ('Dermoval Crème', 'Clobétasol, dermocorticoïde puissant.', 'Dermatologie', 45.00, 102, 15, '2028-03-27', TRUE, TRUE, 'GSK'),
    ('Aciclovir Crème', 'Antiviral, herpès labial.', 'Dermatologie', 32.00, 170, 10, '2028-06-30', FALSE, TRUE, 'Cooper Pharma'),
    ('Zovirax Crème', 'Aciclovir, bouton de fièvre.', 'Dermatologie', 48.00, 126, 20, '2027-03-23', FALSE, TRUE, 'GSK'),
    ('Bepanthen Crème', 'Dexpanthénol, réparation cutanée.', 'Dermatologie', 40.00, 147, 25, '2027-12-06', FALSE, TRUE, 'Bayer'),
    ('Mitosyl', 'Pommade érythème fessier du nourrisson.', 'Dermatologie', 35.00, 217, 15, '2029-02-06', FALSE, TRUE, 'Sanofi'),
    ('Roaccutane 20mg', 'Isotrétinoïne, acné sévère.', 'Dermatologie', 130.00, 40, 15, '2027-01-04', TRUE, TRUE, 'Roche'),
    ('Diane 35', 'Cyprotérone + éthinylestradiol, acné.', 'Dermatologie', 55.00, 22, 10, '2029-04-27', TRUE, TRUE, 'Bayer'),
    ('Effacné Gel', 'Peroxyde de benzoyle, acné.', 'Dermatologie', 42.00, 204, 15, '2028-01-13', FALSE, TRUE, 'Galderma'),
    ('Ketoderm', 'Kétoconazole, antifongique cutané.', 'Dermatologie', 46.00, 197, 40, '2027-10-24', FALSE, TRUE, 'Janssen'),
    ('Tobrex Collyre', 'Tobramycine, antibiotique oculaire.', 'Ophtalmologie', 42.00, 48, 15, '2028-12-20', TRUE, TRUE, 'Alcon'),
    ('Rifamycine Collyre', 'Antibiotique ophtalmique.', 'Ophtalmologie', 32.00, 134, 25, '2028-05-28', FALSE, TRUE, 'Sanofi'),
    ('Maxidrol Collyre', 'Antibiotique + corticoïde oculaire.', 'Ophtalmologie', 48.00, 87, 40, '2029-04-24', TRUE, TRUE, 'Alcon'),
    ('Dacryosérum', 'Sérum physiologique lavage oculaire.', 'Ophtalmologie', 24.00, 108, 15, '2027-07-15', FALSE, TRUE, 'Bausch'),
    ('Vismed Gel', 'Larmes artificielles, sécheresse oculaire.', 'Ophtalmologie', 65.00, 55, 20, '2027-10-12', FALSE, TRUE, 'TRB'),
    ('Cosopt Collyre', 'Dorzolamide + timolol, glaucome.', 'Ophtalmologie', 95.00, 226, 15, '2028-07-05', TRUE, TRUE, 'MSD'),
    ('Xalatan Collyre', 'Latanoprost, glaucome.', 'Ophtalmologie', 120.00, 56, 30, '2028-09-07', TRUE, TRUE, 'Pfizer'),
    ('Vitamine C 1000mg', 'Acide ascorbique, tonus.', 'Vitamine', 35.00, 59, 10, '2029-01-08', FALSE, TRUE, 'Bayer'),
    ('Supradyn', 'Multivitamines et minéraux.', 'Vitamine', 55.00, 195, 30, '2027-04-06', FALSE, TRUE, 'Bayer'),
    ('Magnésium B6', 'Magnésium + vitamine B6, fatigue.', 'Vitamine', 38.00, 115, 15, '2028-05-22', FALSE, TRUE, 'Sanofi'),
    ('Magné B6', 'Magnésium pidolate + B6.', 'Vitamine', 42.00, 218, 10, '2028-05-04', FALSE, TRUE, 'Sanofi'),
    ('Bérocca', 'Vitamines B et C effervescent.', 'Vitamine', 58.00, 73, 20, '2028-01-09', FALSE, TRUE, 'Bayer'),
    ('Tot''héma', 'Fer + cuivre + manganèse, anémie.', 'Vitamine', 45.00, 42, 25, '2028-01-19', FALSE, TRUE, 'Innotech'),
    ('Tardyféron 80mg', 'Sulfate de fer, anémie ferriprive.', 'Vitamine', 32.00, 64, 15, '2027-05-08', FALSE, TRUE, 'Pierre Fabre'),
    ('Fer Fumafer', 'Fumarate ferreux, carence martiale.', 'Vitamine', 28.00, 148, 10, '2028-01-18', FALSE, TRUE, 'Teofarma'),
    ('Vitamine D3 Zyma', 'Cholécalciférol, carence en vit D.', 'Vitamine', 30.00, 80, 30, '2029-02-11', FALSE, TRUE, 'Cooper Pharma'),
    ('Stérogyl', 'Vitamine D2 solution buvable.', 'Vitamine', 24.00, 167, 20, '2028-10-14', FALSE, TRUE, 'Desma'),
    ('Calcium Sandoz', 'Carbonate de calcium effervescent.', 'Vitamine', 40.00, 10, 25, '2028-05-23', FALSE, TRUE, 'Sandoz'),
    ('Calperos D3', 'Calcium + vitamine D3.', 'Vitamine', 48.00, 91, 10, '2029-04-27', FALSE, TRUE, 'Maphar'),
    ('Speciafoldine 5mg', 'Acide folique, grossesse / anémie.', 'Vitamine', 22.00, 237, 40, '2029-06-11', FALSE, TRUE, 'Sanofi'),
    ('Oligobs Grossesse', 'Complément prénatal multivitamines.', 'Vitamine', 95.00, 58, 20, '2028-07-09', FALSE, TRUE, 'CCD'),
    ('Gélules Oméga 3', 'Acides gras essentiels, complément.', 'Vitamine', 75.00, 170, 15, '2026-11-18', FALSE, TRUE, 'Sothema'),
    ('Pharmaton', 'Tonique multivitaminé ginseng.', 'Vitamine', 85.00, 241, 20, '2027-07-08', FALSE, TRUE, 'Boehringer'),
    ('Sargenor', 'Arginine aspartate, asthénie.', 'Vitamine', 50.00, 7, 15, '2027-12-17', FALSE, FALSE, 'Maphar'),
    ('Vitascorbol', 'Vitamine C comprimé à croquer.', 'Vitamine', 28.00, 153, 40, '2028-11-14', FALSE, TRUE, 'Cooper Pharma'),
    ('Microgynon', 'Contraceptif oral combiné.', 'Gynécologie', 35.00, 218, 20, '2029-04-03', TRUE, TRUE, 'Bayer'),
    ('Jasmine', 'Drospirénone + éthinylestradiol, pilule.', 'Gynécologie', 65.00, 91, 8, '2026-10-03', TRUE, TRUE, 'Bayer'),
    ('Cérazette', 'Désogestrel, pilule progestative.', 'Gynécologie', 55.00, 198, 12, '2027-03-23', TRUE, TRUE, 'MSD'),
    ('Norlevo', 'Lévonorgestrel, contraception d''urgence.', 'Gynécologie', 60.00, 174, 15, '2028-05-17', FALSE, TRUE, 'HRA Pharma'),
    ('Utrogestan 200mg', 'Progestérone micronisée.', 'Gynécologie', 48.00, 9, 12, '2029-02-09', TRUE, TRUE, 'Besins'),
    ('Duphaston 10mg', 'Dydrogestérone, troubles du cycle.', 'Gynécologie', 52.00, 164, 40, '2028-08-13', TRUE, TRUE, 'Abbott'),
    ('Gyno-Pevaryl', 'Éconazole ovule, mycose vaginale.', 'Gynécologie', 44.00, 25, 25, '2027-08-07', FALSE, TRUE, 'Janssen'),
    ('Polygynax', 'Ovule anti-infectieux gynécologique.', 'Gynécologie', 50.00, 142, 8, '2027-01-30', TRUE, TRUE, 'Innotech'),
    ('Spasfon Suppositoire', 'Antispasmodique, douleurs menstruelles.', 'Gynécologie', 26.00, 44, 15, '2027-10-11', FALSE, TRUE, 'Teva'),
    ('Antarène 400mg', 'Ibuprofène, dysménorrhée.', 'Gynécologie', 30.00, 246, 20, '2027-09-14', FALSE, TRUE, 'Mylan'),
    ('Monuril 3g', 'Fosfomycine, cystite aiguë.', 'Urologie', 65.00, 160, 40, '2027-07-03', TRUE, TRUE, 'Zambon'),
    ('Josir 0.4mg', 'Tamsulosine, hypertrophie prostatique.', 'Urologie', 70.00, 185, 15, '2027-01-07', TRUE, TRUE, 'Astellas'),
    ('Xatral 10mg', 'Alfuzosine, troubles urinaires prostate.', 'Urologie', 75.00, 150, 20, '2027-04-17', TRUE, TRUE, 'Sanofi'),
    ('Ditropan 5mg', 'Oxybutynine, incontinence urinaire.', 'Urologie', 38.00, 32, 8, '2028-01-24', TRUE, TRUE, 'Sanofi'),
    ('Viagra 50mg', 'Sildénafil, dysfonction érectile.', 'Urologie', 110.00, 29, 8, '2027-08-02', TRUE, TRUE, 'Pfizer'),
    ('Zentel 400mg', 'Albendazole, antiparasitaire.', 'Antiparasitaire', 28.00, 145, 25, '2027-11-04', FALSE, TRUE, 'GSK'),
    ('Fluvermal', 'Flubendazole, vermifuge.', 'Antiparasitaire', 30.00, 246, 20, '2028-06-16', FALSE, TRUE, 'Janssen'),
    ('Vermox 100mg', 'Mébendazole, vermifuge.', 'Antiparasitaire', 26.00, 92, 15, '2028-04-29', FALSE, TRUE, 'Janssen'),
    ('Nizoral 200mg', 'Kétoconazole, antifongique systémique.', 'Antifongique', 55.00, 160, 20, '2027-12-23', TRUE, TRUE, 'Janssen'),
    ('Triflucan 150mg', 'Fluconazole, antifongique.', 'Antifongique', 60.00, 130, 15, '2027-12-13', TRUE, TRUE, 'Pfizer'),
    ('Sporanox 100mg', 'Itraconazole, antifongique.', 'Antifongique', 95.00, 14, 40, '2029-04-17', TRUE, FALSE, 'Janssen'),
    ('Mycoster Crème', 'Ciclopirox, antifongique cutané.', 'Antifongique', 46.00, 128, 15, '2027-12-20', FALSE, TRUE, 'Pierre Fabre'),
    ('Lariam 250mg', 'Méfloquine, antipaludéen.', 'Antiparasitaire', 80.00, 219, 20, '2027-08-30', TRUE, TRUE, 'Roche'),
    ('Nivaquine 100mg', 'Chloroquine, antipaludéen.', 'Antiparasitaire', 22.00, 99, 15, '2029-06-02', TRUE, TRUE, 'Sanofi'),
    ('Colchicine 1mg', 'Crise de goutte.', 'Rhumatologie', 28.00, 220, 20, '2028-04-01', TRUE, TRUE, 'Mayoly'),
    ('Zyloric 300mg', 'Allopurinol, hyperuricémie / goutte.', 'Rhumatologie', 32.00, 60, 30, '2026-11-06', TRUE, TRUE, 'Aspen'),
    ('Décontractyl', 'Méphénésine, myorelaxant.', 'Rhumatologie', 30.00, 213, 20, '2026-11-28', FALSE, TRUE, 'Sanofi'),
    ('Coltramyl 4mg', 'Thiocolchicoside, myorelaxant.', 'Rhumatologie', 42.00, 190, 40, '2029-05-26', TRUE, TRUE, 'Sanofi'),
    ('Structum 500mg', 'Chondroïtine sulfate, arthrose.', 'Rhumatologie', 75.00, 179, 25, '2028-03-21', FALSE, TRUE, 'Pierre Fabre'),
    ('Art 50', 'Diacéréine, arthrose.', 'Rhumatologie', 68.00, 128, 30, '2027-01-20', TRUE, TRUE, 'Negma'),
    ('Cortancyl 20mg', 'Prednisone, corticoïde.', 'Anti-inflammatoire', 28.00, 223, 25, '2028-05-14', TRUE, TRUE, 'Sanofi'),
    ('Hydrocortisone 10mg', 'Corticoïde substitutif.', 'Anti-inflammatoire', 24.00, 130, 15, '2028-06-13', TRUE, TRUE, 'Sanofi'),
    ('Sérum Physiologique', 'Chlorure de sodium 0.9% dosettes.', 'Divers', 18.00, 97, 10, '2026-12-25', FALSE, TRUE, 'Cooper Pharma'),
    ('Hexomédine', 'Hexamidine, antiseptique.', 'Dermatologie', 30.00, 148, 10, '2027-12-28', FALSE, TRUE, 'Sanofi'),
    ('Smecta Fraise', 'Diosmectite arôme fraise, diarrhée.', 'Gastro-entérologie', 35.00, 247, 25, '2028-09-10', FALSE, TRUE, 'Ipsen'),
    ('Oscillococcinum', 'Médicament homéopathique état grippal.', 'Divers', 55.00, 166, 10, '2027-10-01', FALSE, TRUE, 'Boiron'),
    ('Camilia', 'Homéopathie poussées dentaires bébé.', 'Divers', 48.00, 12, 20, '2027-11-24', FALSE, TRUE, 'Boiron'),
    ('Stodal Sirop', 'Sirop homéopathique contre la toux.', 'Divers', 50.00, 135, 25, '2027-04-04', FALSE, TRUE, 'Boiron'),
    ('Arnica Gel', 'Homéopathie, contusions et coups.', 'Divers', 40.00, 136, 12, '2028-01-24', FALSE, TRUE, 'Boiron'),
    ('Doliprane Sachet Orange', 'Paracétamol poudre orale aromatisée.', 'Antalgique', 15.50, 203, 20, '2027-04-24', FALSE, TRUE, 'Sanofi'),
    ('Nautamine', 'Diphénhydramine, mal des transports.', 'Divers', 26.00, 148, 40, '2028-05-16', FALSE, TRUE, 'Sanofi'),
    ('Vogalène 15mg', 'Métopimazine, nausées et vomissements.', 'Gastro-entérologie', 32.00, 98, 40, '2028-09-28', TRUE, TRUE, 'Teva'),
    ('Gaviscon Menthe', 'Alginate, reflux, suspension menthe.', 'Gastro-entérologie', 40.00, 141, 30, '2027-08-10', FALSE, TRUE, 'Reckitt'),
    ('Lysopaïne', 'Pastilles maux de gorge antiseptiques.', 'ORL', 26.00, 43, 30, '2027-05-28', FALSE, TRUE, 'Boehringer'),
    ('Humex Rhume', 'Paracétamol + décongestionnant.', 'ORL', 33.00, 191, 10, '2027-04-13', FALSE, TRUE, 'Urgo'),
    ('Vicks VapoRub', 'Baume pectoral, décongestionnant.', 'Respiratoire', 28.00, 209, 40, '2026-11-21', FALSE, TRUE, 'Procter & Gamble'),
    ('Sirop Prospan', 'Extrait de lierre, toux grasse.', 'Respiratoire', 45.00, 210, 40, '2026-09-27', FALSE, TRUE, 'Engelhard'),
    ('Codoliprane', 'Paracétamol + codéine, douleurs.', 'Antalgique', 30.00, 76, 15, '2027-07-20', TRUE, TRUE, 'Sanofi'),
    ('Antibio-Synalar', 'Antibiotique + corticoïde auriculaire.', 'ORL', 40.00, 40, 15, '2028-07-18', TRUE, TRUE, 'Recordati'),
    ('Otipax', 'Solution auriculaire antalgique.', 'ORL', 36.00, 37, 20, '2027-06-28', FALSE, TRUE, 'Biocodex'),
    ('Panotile', 'Gouttes auriculaires anti-infectieuses.', 'ORL', 38.00, 52, 8, '2027-08-03', TRUE, TRUE, 'Sanofi');

-- ---------------------------------------------------------------------
--  Données d'exemple : clients (carnet de crédit)
-- ---------------------------------------------------------------------
INSERT INTO client (nom, telephone, adresse, plafond_credit) VALUES
    ('Mohamed Alaoui',  '0612345678', 'Oujda, Hay El Qods',     500.00),  -- #1
    ('Fatima Zahra',    '0698765432', 'Berkane, Centre',        300.00),  -- #2
    ('Youssef Idrissi', '0655443322', 'Nador, Av. Hassan II',     0.00);  -- #3 (sans limite)

-- ---------------------------------------------------------------------
--  Données d'exemple : 6 tickets de vente.
--  #1..#4 = ventes réglées (client_id NULL, paye = TRUE)
--  #5..#6 = ventes à crédit (client_id renseigné, paye = FALSE)
--  total = SOMME(quantite * prix_unitaire) * (1 - remise/100)
-- ---------------------------------------------------------------------
INSERT INTO vente (date_vente, mode_paiement, remise, total, paye, client_id) VALUES
    ('2026-06-10 09:15:00', 'Espèces',    0.00, 49.40, TRUE,  NULL),  -- #1
    ('2026-06-12 14:30:00', 'Carte',     10.00, 66.96, TRUE,  NULL),  -- #2
    ('2026-06-15 11:00:00', 'Ordonnance', 0.00, 90.00, TRUE,  NULL),  -- #3
    ('2026-06-18 16:45:00', 'Espèces',    5.00, 58.90, TRUE,  NULL),  -- #4
    ('2026-06-19 10:00:00', 'À crédit',   0.00, 112.00, FALSE, 1),    -- #5 (Mohamed Alaoui)
    ('2026-06-19 11:30:00', 'À crédit',   0.00, 72.90, FALSE, 2);     -- #6 (Fatima Zahra)

-- Détail des tickets (medicament_id renvoie aux médicaments insérés ci-dessus)
INSERT INTO ligne_vente (vente_id, medicament_id, quantite, prix_unitaire) VALUES
    (1,  1, 2, 13.70),   -- Doliprane 1000mg x2
    (1, 21, 1, 22.00),   -- Ibuprofène 400mg x1
    (2,  2, 3,  9.80),   -- Doliprane 500mg x3
    (2, 37, 1, 45.00),   -- Amoxicilline 500mg x1
    (3, 37, 2, 45.00),   -- Amoxicilline 500mg x2 (sur ordonnance)
    (4,  1, 1, 13.70),   -- Doliprane 1000mg x1
    (4,  3, 1, 16.50),   -- Doliprane Sirop Enfant x1
    (4,  4, 2, 15.90),   -- Efferalgan 500mg x2
    (5, 37, 2, 45.00),   -- crédit #5 : Amoxicilline 500mg x2
    (5, 21, 1, 22.00),   --            Ibuprofène 400mg x1
    (6,  1, 3, 13.70),   -- crédit #6 : Doliprane 1000mg x3
    (6,  4, 2, 15.90);   --            Efferalgan 500mg x2

-- ---------------------------------------------------------------------
--  Données d'exemple : règlement partiel du client #1 (Mohamed Alaoui)
--  Solde attendu #1 = 112.00 - 50.00 = 62.00 ; solde #2 = 72.90
-- ---------------------------------------------------------------------
INSERT INTO reglement (client_id, date_reglement, montant) VALUES
    (1, '2026-06-19 15:00:00', 50.00);
