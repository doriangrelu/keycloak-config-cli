# EPIC-008, documentation et sample du mode connecté (US-008-07) — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans pour exécuter ce plan tâche par tâche. Les étapes utilisent des cases à cocher (`- [ ]`).

**Objectif :** le sample joue le mode connecté de bout en bout contre son Keycloak (connexion, dry-run et import, extraction, diff), et la documentation utilisateur du shell décrit exactement ce qui est livré.

**Architecture :** aucun code de production nouveau. Le sample lance le shell en mode script dans le conteneur de l'outil (`shell_cli`), avec une cible `sample` déclarée dans `kcc-targets.yaml` (sans secret) et le mot de passe de test du sample passé par `KCC_SAMPLE_PASSWORD`. Chaque scénario vérifie les codes de sortie, la sortie du shell et l'état de Keycloak (`kcadm`), comme les scénarios existants.

**Stack :** Bash, Docker Compose, Keycloak 26.5.3, le JAR de l'outil.

**Spec :** [EPIC-008](../epics/EPIC-008-shell-connecte.md) (US-008-07), [ADR-010](../ADR-010-shell-mode-connecte.md), AGENTS.md (« Documentation to keep in sync »).

## Contraintes globales

- Celles des plans précédents (anglais pour la doc utilisateur et le sample, français pour l'architecture ; aucune mention d'organisation ni de projet interne ; fins de ligne LF ; scripts du sample en mode `100755`, vérifiés octet par octet : aucun retour chariot).
- Branche `feature/US-008-07-sample-docs`. Commits au nom de `Dorian GRELU <doriangrelu839@gmail.com>`, avec la ligne `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Fin de story : `./mvnw -B verify` vert avec Docker (hors les 20 erreurs MockServer connues), `./sample/scripts/run-all.sh` vert, fusion, push sur les remotes du projet, EPIC-008 « Terminé ».
- **Aucun code de production** ne change ; si un scénario révèle un défaut, le décrire dans le rapport (fichier, comportement, reproduction) sans le corriger ni contourner l'assertion.
- **Cible du sample** : `sample/shell/kcc-targets.yaml`, cible `sample`, `url: http://keycloak:8080`, `user: admin` (identifiants de test du sample, déjà dans `docker-compose.yml`). Le scénario la copie dans `sample/shell/work/` (racine du shell, vidée par `00-up.sh`). `shell_cli` passe `KCC_SAMPLE_PASSWORD=admin` au conteneur (ou une variante `shell_cli_connected`) ; le mot de passe n'apparaît dans aucun fichier `.kcc` ni aucune sortie vérifiée.
- **Mémoire de la session** : les valeurs gardées (secrets des clients après `realm extract`, `--var`) ne vivent que dans une session ; un scénario qui en a besoin enchaîne les commandes dans un seul script `.kcc` (`shell.script`) avec `shell.target=sample`.
- **Realms des scénarios** : `connected` (scénario 13), `handmade` (14), réutilisé ou `diffed` (15) ; `00-up.sh` les supprime d'un run précédent.
- Le tableau de `sample/README.md` décrit chaque nouveau scénario en une ligne.

## Points de revue

1. **Le sample prouve le critère de l'ADR-010** : juste après `realm extract` d'un realm fait à la main, `realm dry-run` annonce `Dry run: no change pending.` (code `0`) → tâche 2.
2. **Aucun secret dans les fichiers extraits** (secret du client confidentiel absent de `sample/shell/work/handmade/`) → tâche 2.
3. **Un changement fait dans la console** apparaît dans `client diff`, puis disparaît après `realm import --apply` → tâche 2.
4. **Le mot de passe de test** n'est écrit dans aucun fichier `.kcc` ni dans la sortie → tâches 1 et 2.
5. **La documentation correspond aux sorties réelles** (textes copiés des scénarios) → tâche 3.

---

### Task 1: la cible du sample et le scénario d'import connecté

**Fichiers :**
- Créer : `sample/shell/kcc-targets.yaml`, `sample/shell/connected-import.kcc`, `sample/scripts/13-shell-connected-import.sh` (mode `100755`).
- Modifier : `sample/scripts/lib.sh` (mot de passe de la cible pour le shell), `sample/scripts/00-up.sh` (suppression des realms `connected`, `handmade`, `diffed` d'un run précédent), `sample/README.md` (tableau, et la cible du sample en quelques lignes).

**Interfaces :**
- Produit : la cible `sample` utilisable par les scénarios 14 et 15 ; un helper de `lib.sh` pour lancer le shell connecté.

- [ ] **Étape 1 :** le scénario 13 copie `kcc-targets.yaml` dans `work/`, lance un script qui crée le realm `connected` (un client, un rôle, un groupe, avec `--declare-type`), puis `realm dry-run` → code `10` et `Dry run: <n> change(s) pending.` ; `realm import --apply` → code `0` ; vérifie dans Keycloak (`kcadm`) le client, le rôle et le groupe ; relance `realm dry-run` → code `0` et `Dry run: no change pending.` ; vérifie que la sortie ne contient pas le mot de passe.
- [ ] **Étape 2 :** construire le JAR (`./mvnw -B -q clean package -DskipTests`) puis lancer `./sample/scripts/run-all.sh` → tous les contrôles passent, dont ceux du scénario 13.
- [ ] **Étape 3 : commit** `test(sample): connect the shell to the sample Keycloak, dry run and import`.

### Task 2: les scénarios d'extraction et de diff

**Fichiers :**
- Créer : `sample/scripts/14-shell-extract.sh`, `sample/scripts/15-shell-diff.sh` (mode `100755`), les scripts `.kcc` nécessaires sous `sample/shell/`.
- Modifier : `sample/README.md` (tableau).

**Interfaces :**
- Consomme : la cible et le helper de la tâche 1.

- [ ] **Étape 1 : scénario 14** : construit par `kcadm` un realm `handmade` (client confidentiel `shop` avec secret, client public `web`, rôle du realm, rôle de `shop`, groupe avec rôles, réglage modifié comme `loginWithEmailAllowed=false`) ; dans un seul script `.kcc` : `realm extract handmade` puis `realm dry-run` (le secret de `shop` vient de la mémoire) → `Dry run: no change pending.` et code `0` (point de revue 1) ; vérifie les fichiers `00-realm`, `20-clients`, `30-roles`, `40-groups` et que le secret de `shop` (lu par `kcadm`) n'est dans aucun fichier du dossier (point de revue 2) ; puis `realm import --apply` → code `0`, et Keycloak garde le même secret pour `shop`.
- [ ] **Étape 2 : scénario 15** : sur un realm du sample importé par le shell (celui du scénario 13 ou `diffed`), `kcadm` active `frontchannelLogout` et ajoute une URI de redirection au client ; `client diff <client>` (connecté) montre `frontchannelLogout` sous `In Keycloak, not in the files:` et `redirectUris` sous `Different:` (code `0`) ; `realm import --apply` ; `client diff` → `No difference` (point de revue 3).
- [ ] **Étape 3 :** construire le JAR puis lancer `./sample/scripts/run-all.sh` → tous les contrôles passent.
- [ ] **Étape 4 : commit** `test(sample): extract a hand-made realm, then diff after a change in Keycloak`.

### Task 3: la documentation utilisateur du mode connecté

**Fichiers :**
- Modifier : `documentation/shell/README.md` (un parcours complet `connect` → `realm extract` → `realm dry-run` → changement dans la console → `client diff` → `realm import`, avec les sorties réelles des scénarios ; un paragraphe « Known limits » qui regroupe les limites documentées du mode connecté), `documentation/shell/commands.md` (relecture : chaque texte de sortie, option et code de sortie conforme au code), `documentation/README.md` (index, si une page est ajoutée), `sample/README.md` (mention du mode connecté), `documentation/architecture/epics/EPIC-008-shell-connecte.md` (la session d'exemple en tête, avec les vraies sorties ; en français autour du bloc).
- Tests : aucun nouveau ; les sorties citées sont copiées des scénarios 13 à 15 ou des tests d'intégration.

- [ ] **Étape 1 :** relire `documentation/shell/*.md` contre le code (`RealmCommands`, `RealmImportCommands`, `RealmExtractCommands`, `DiffCommands`, `ConnectionCommands`, `ShellLauncher`) et les sorties des scénarios ; corriger chaque écart ; regrouper les limites connues (secrets masqués non comparés, premier import d'un profil utilisateur personnalisé, fournisseur d'identité sans flux de première connexion, Authorization Services, champs non écrits dans les objets comparés par `diff`, comptes de service non extraits…).
- [ ] **Étape 2 :** écrire le parcours complet dans `documentation/shell/README.md` et mettre la session d'exemple de l'EPIC à jour.
- [ ] **Étape 3 :** vérifier qu'aucune organisation n'est nommée (`grep`) et que les liens relatifs existent.
- [ ] **Étape 4 : commit** `docs(shell): the connected mode end to end`.

Fin de story : « Réalisé » de l'US-008-07, EPIC-008 « Terminé », `TASKS.md`, revue finale, `./mvnw -B verify` avec Docker, `./sample/scripts/run-all.sh`, fusion, push sur les remotes du projet.
