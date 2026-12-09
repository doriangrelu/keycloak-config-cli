# US-010-03 — Fichiers d'environnement : documentation et sample — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development ou superpowers:executing-plans (recommandé ici), tâche par tâche. Les étapes sont des cases à cocher (`- [ ]`).

**Objectif :** documenter les fichiers propres à un environnement (ligne de commande et shell), les annoncer dans le CHANGELOG, et prouver le comportement sur un vrai Keycloak par un scénario du sample : le même dossier importé en `qua` puis en `prod`.

**Architecture :** aucune ligne de Java. Une page de documentation dédiée, `documentation/advanced/environment-files.md`, porte la règle complète ; les autres pages renvoient vers elle en une ou deux phrases. Le scénario `18-import-environment-files.sh` suit le modèle de `16-import-environment-variables.sh` (CLI) et de `13-shell-connected-import.sh` (shell connecté).

**Stack :** Markdown, Bash, Docker Compose, Keycloak 26.5.3 (sample).

**Spec :** [ADR-012](../ADR-012-fichiers-par-environnement.md), [EPIC-010](../epics/EPIC-010-fichiers-par-environnement.md) (US-010-03, et les mineurs reportés des US-010-01 et US-010-02 à documenter).

## Contraintes globales

- Branche : `feature/US-010-03-environment-files-docs`.
- Documentation utilisateur et scripts en anglais ; ce plan et l'EPIC en français.
- Messages cités **exactement** comme le code les produit :
  - fichier écarté : `Skipped for environment '<env>': <file> (environment '<fileEnv>')` ;
  - ligne de commande sans valeur (code `2`) : `The environment is given by the variable 'env' (import.environment.variable), which has no value: set import.mustache.variables.env or KCC_VAR_env` ;
  - shell en script sans valeur (code `2`) : `Variable 'env' has no value: give it with --var env=… or KCC_VAR_env`.
- Valeur de l'environnement : en ligne de commande `import.mustache.variables.<variable>` puis `KCC_VAR_<variable>` ; dans le shell `--var`, la session, `KCC_VAR_<variable>`, puis une question. **Jamais** le défaut d'un placeholder. Une valeur vide compte comme absente.
- Hôtes d'exemple : `example.org` / `example.com` seulement ; aucune mention d'entreprise ; aucune valeur de secret affichée par le sample.
- Commits : auteur `Dorian GRELU <doriangrelu839@gmail.com>`, fin `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Points de revue

1. Le piège du nettoyage : un type déclaré seulement par des fichiers d'environnement n'est pas nettoyé dans les autres environnements ; la page dit comment l'éviter (déclarer le type dans un fichier commun, au besoin `clients: []`), et le sample déclare `clients` dans le fichier commun.
2. Tous les fichiers écartés : l'import se termine avec le code `0` et les seules lignes `Skipped` — écrit dans la page.
3. Un point dans un nom (`20-app.v2.json`) en fait un fichier de l'environnement `v2` dès que la propriété est posée — écrit dans la page.
4. `import.mustache.variables.env` vide masque `KCC_VAR_env` (la valeur vide compte comme absente, le message dit « no value ») — écrit dans la page.
5. Le shell : `realm dry-run` et `realm import` filtrent ; `realm open`, `realm show`, `variables list`, les règles, l'édition et `… diff` voient tous les fichiers — écrit dans la page et dans `shell/commands.md`, vérifié par le sample (dry-run connecté en `prod`).

---

### Task 1: La documentation et le CHANGELOG

**Fichiers :**
- Créer : `documentation/advanced/environment-files.md`
- Modifier : `documentation/README.md` (section « Advanced Topics », après « Dry Run » dans l'ordre alphabétique : `- [Environment-Specific Files](advanced/environment-files.md)`)
- Modifier : `documentation/getting-started/configuration.md:44` (la ligne `import.environment.variable` se termine par un lien `See [Environment-Specific Files](../advanced/environment-files.md).`)
- Modifier : `documentation/advanced/templating.md` (une phrase à la fin de la section `KCC_VAR_<name>` : la variable désignée par `import.environment.variable` choisit aussi les fichiers, lien)
- Modifier : `documentation/shell/commands.md` (section « Importing the opened realm », nouvelle sous-section `### The files of an environment` avant `### \`realm dry-run\``)
- Modifier : `documentation/concepts/managed-resources.md` (section « Several Files for One Realm » : un paragraphe sur le piège, lien)
- Modifier : `documentation/getting-started/usage-guide.md` (section « 3. Variables and secrets » : un paragraphe « Resources of one environment only », exemple de deux lignes de nom de fichier, lien)
- Modifier : `CHANGELOG.md` (`## [Unreleased]` → `### Added`, une entrée)

- [ ] **Étape 1 : écrire `environment-files.md`**, sections dans cet ordre :
  1. `# Environment-Specific Files` : à quoi ça sert (clients de test en `qua`), une phrase.
  2. `## Naming` : `<name>.<env>.json|yaml|yml`, le segment entre l'avant-dernier et le dernier point, comparaison exacte casse comprise ; extension sans tenir compte de la casse ; `09-clients.json` sans environnement s'importe partout ; `.qua.json` (base vide) n'est pas un fichier d'environnement ; exemple d'arborescence `shop/` : `00-realm.yaml`, `20-clients.yaml`, `20-clients.qua.yaml`, `20-clients.qa.yaml`.
  3. `## Enabling it` : `import.environment.variable=env`, la même variable que le préfixe du realm (`realm: "{{env}}-shop"`) ; d'où vient la valeur (contraintes globales), jamais d'un défaut et pourquoi en une phrase ; indépendant de `import.mustache.enabled` ; sans la propriété rien ne change. Commande d'exemple en `qua` (celle de l'EPIC, adaptée).
  4. `## Skipped files` : le message exact, au dry run comme à l'import, une ligne par fichier ; il sert à voir une faute de frappe (`qa` au lieu de `qua`) ; un fichier écarté n'est jamais rendu (ses variables ne sont pas demandées) ; points de revue 2 et 3.
  5. `## When the environment has no value` : code `2` avant toute modification, message exact ; valeur vide = absente ; point de revue 4.
  6. `## In the shell` : point de revue 5, ordre des valeurs, question et retenue par la session, message exact en script ; exemple :
     ```text
     kcc:shop@dev> realm dry-run --var env=qua
     Dry run of 'qua-shop' on dev (https://keycloak.dev.example.org)
     Skipped for environment 'qua': 20-clients.qa.yaml (environment 'qa')
     ...
     ```
     Le shell lit la propriété `import.environment.variable` comme la ligne de commande (`--import.environment.variable=env` au lancement).
  7. `## What it does not do` : pas de surcharge d'une ressource commune (contenu différent → code `2`), contenu jamais filtré, pas de liste d'environnements, le shell n'écrit pas encore dans un fichier d'environnement.
  8. `## Cleanup` : point de revue 1, avec l'exemple `clients: []`, lien vers [Managed Resources](../../getting-started/how-it-works.md).
- [ ] **Étape 2 : les liens et paragraphes** des autres fichiers listés ci-dessus, chacun en une à trois phrases qui renvoient vers la page.
- [ ] **Étape 3 : l'entrée du CHANGELOG**, sous `## [Unreleased]` / `### Added` : `Environment-specific import files: with import.environment.variable=<variable>, a file named <name>.<env>.json (or .yaml, .yml) is imported only when the variable has the value <env> …`, couvrant ligne de commande, shell (`realm dry-run`, `realm import`), message des fichiers écartés, code `2` sans valeur, sans la propriété rien ne change, le piège du nettoyage, lien vers la page.
- [ ] **Étape 4 : vérifier**
  Run : `grep -rn "environment-files.md" documentation CHANGELOG.md` → au moins 7 fichiers ; chaque lien relatif ouvert existe (`ls` du chemin résolu) ; `grep -rnE "Skipped for environment|which has no value|has no value: give it" documentation/advanced/environment-files.md` → les trois messages, identiques aux contraintes globales.
- [ ] **Étape 5 : commit** `docs: environment-specific import files`

### Task 2: Le scénario du sample

**Fichiers :**
- Créer : `sample/realms/environment-files/00-realm.yaml` (`realm: "{{env}}-store"`, `enabled: true`)
- Créer : `sample/realms/environment-files/20-clients.yaml` (`clients:` avec `store-web`, public, redirect URI `https://store.example.org/*`)
- Créer : `sample/realms/environment-files/20-clients.qua.yaml` (`clients:` avec `store-test`, public, redirect URI `https://store-test.example.org/*`)
- Créer : `sample/realms/environment-files/20-clients.qa.yaml` (la faute de frappe volontaire : `clients:` avec `store-typo` ; un commentaire en tête le dit)
- Créer : `sample/scripts/18-import-environment-files.sh`
- Modifier : `sample/scripts/00-up.sh` (supprimer les realms `qua-store` et `prod-store` d'un run précédent, dans la boucle `for extra in …`)
- Modifier : `sample/README.md` (ligne `18-…` du tableau des scripts, `qua-store`/`prod-store` dans la ligne `00-up.sh`, ligne `realms/environment-files` du tableau des dossiers)

**Interfaces :**
- Consomme : `cli`, `shell_cli_connected`, `expect_exit`, `expect_output`, `expect_in`, `client_ids`, `pass`/`fail`, `$REALM` de `lib.sh` ; `shell/kcc-targets.yaml` (cible `sample`).

- [ ] **Étape 1 : écrire le scénario**, quatre `scenario` dans cet ordre, `REALM` sauvegardé puis restauré comme dans `13-…` :
  1. « The same folder imported in qua » : `cli --import.files.locations=/config/environment-files/* --import.mustache.enabled=true --import.environment.variable=env --import.mustache.variables.env=qua` → `expect_exit 0` ; `expect_output "Skipped for environment 'qua': 20-clients.qa.yaml (environment 'qa')"` ; `REALM=qua-store` : `expect_in "$(client_ids)" store-web`, `expect_in "$(client_ids)" store-test`, et `store-typo` absent (`fail` s'il est présent).
  2. « The same folder imported in prod » : même commande avec `env=prod` → `expect_exit 0` ; les deux lignes `Skipped for environment 'prod': 20-clients.qua.yaml (environment 'qua')` et `… 20-clients.qa.yaml (environment 'qa')` ; `REALM=prod-store` : `store-web` présent, `store-test` et `store-typo` absents.
  3. « Without a value for the environment, nothing is imported » : même commande sans `--import.mustache.variables.env` → `expect_exit 2` ; `expect_output "import.environment.variable"` et `expect_output "KCC_VAR_env"`.
  4. « The shell keeps the files of the environment » : copier `realms/environment-files` dans `shell/work/store` et `shell/kcc-targets.yaml` dans `shell/work/` ; `shell_cli_connected --import.environment.variable=env --shell.realm=store --shell.command="realm dry-run --var env=prod"` → `expect_exit 0` (rien à changer après le scénario 2) ; `expect_output "Skipped for environment 'prod': 20-clients.qua.yaml (environment 'qua')"` ; `expect_output "no change pending"`.
- [ ] **Étape 2 : 00-up.sh et README du sample** (fichiers ci-dessus).
- [ ] **Étape 3 : vérifier sur un vrai Keycloak**
  Run : `./mvnw -B clean package -DskipTests`, puis `./sample/scripts/00-up.sh && ./sample/scripts/18-import-environment-files.sh`.
  Expected : toutes les vérifications `PASS`, résumé avec `0 failed`. Si le scénario 4 échoue parce que la copie du dossier dans `shell/work` n'est pas lisible depuis le conteneur, la copier comme `13-…` copie ses fichiers ; ne pas affaiblir une vérification.
- [ ] **Étape 4 : commit** `test(sample): the same folder imported in qua and in prod`

### Task 3: Fin de l'US

- [ ] **Étape 1 :** `./sample/scripts/run-all.sh` → `0 failed` (les scénarios précédents ne sont pas perturbés).
- [ ] **Étape 2 :** EPIC-010 : US-010-03 « Terminé », section « Réalisé US-010-03 » ; `TASKS.md` : « En cours (lot A terminé, US-010-04 à cadrer) ». Commit `docs(architecture): US-010-03 done`.

Pas de `./mvnw -B verify` complet : aucune ligne de Java ni de ressource Maven ne change ; le build du JAR de l'étape 3 de la Task 2 et le sample tiennent lieu de vérification.
