# US-010-02 — Sélection des fichiers d'environnement dans le shell : plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes sont des cases à cocher (`- [ ]`).

**Objectif :** `realm dry-run`, `realm import` et l'avertissement de première déclaration en mode connecté ne retiennent que les fichiers de l'environnement, avec la même règle que l'import en ligne de commande (US-010-01), et affichent les fichiers écartés.

**Architecture :** la règle du domaine `EnvironmentSelection` (US-010-01) est réutilisée. L'application résout la valeur de l'environnement (`ResolveVariables`), ne liste et ne résout que les variables des fichiers retenus (`ListVariables`), calcule les messages des fichiers écartés à partir des noms de `RealmDefinitions.sources`, et passe la sélection au port `RealmDefinitions.importFiles…`, dont l'adaptateur (`RealmDefinitionFiles`) écarte les fichiers avant tout rendu Mustache, par `ImportFileReader`. Le nom de la variable vient de la même propriété que l'import en ligne de commande.

**Stack :** Java 25, Spring Boot 4, Spring Shell, JUnit 5, AssertJ, Testcontainers (Keycloak 26.5.3).

**Spec :** [ADR-012](../ADR-012-fichiers-par-environnement.md) (section « Le shell », lot A), [EPIC-010](../epics/EPIC-010-fichiers-par-environnement.md) (US-010-02).

## Contraintes globales

- Branche : `feature/US-010-02-shell-environment-files`.
- Nom de la variable : propriété `import.environment.variable`, la même qu'en ligne de commande (lue par la configuration du shell ; vide ou absente : fonction inactive, comportement inchangé).
- Valeur de l'environnement dans le shell : `--var <variable>=…`, puis la valeur de la session, puis `KCC_VAR_<variable>`, puis une question ; **jamais** la valeur par défaut d'un placeholder. Une réponse est retenue par la session comme les autres variables. Sans réponse possible (script) : `MissingVariableException` de la variable.
- Les variables qui n'apparaissent que dans des fichiers écartés ne sont ni demandées ni rendues ; un fichier écarté n'est jamais rendu.
- Message d'un fichier écarté, exact, identique à l'import en ligne de commande : `EnvironmentSelection.skippedMessage(nom)`, soit `Skipped for environment '<env>': <fichier> (environment '<env du fichier>')`, une ligne par fichier, dans l'ordre des fichiers, affichée après l'en-tête `Dry run of …` / `Import of …` et avant les changements.
- Avertissement de première déclaration (`DeclarationDeletions`) : même sélection, valeur connue seulement (`--var` n'existe pas ici : session, puis `KCC_VAR_<variable>`), sans question ; valeur inconnue : le repli existant `(dry run on <target> not possible: variable '<variable>' has no value)`.
- `realm open`, `realm show`, `variables list`, les règles, les commandes d'édition et `… diff` voient tous les fichiers : inchangés.
- Couches : `application` ne voit que `domain`, `java..` et `org.springframework.stereotype` ; `infrastructure.cli.shell` ne voit ni `infrastructure.source` ni `infrastructure.keycloak` (`ArchitectureTest`).
- Aucune valeur de variable dans une sortie ou un message.
- En-tête de licence ; `./mvnw -B -q spotless:apply` avant chaque commit ; commits : auteur `Dorian GRELU <doriangrelu839@gmail.com>`, fin `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Points de revue

1. Une variable présente seulement dans un fichier `.qa` n'est pas demandée en `qua`, et son placeholder sans défaut ne fait pas échouer le rendu — tests des Tasks 2 et 3.
2. La valeur par défaut d'un placeholder `{{env:dev}}` ne sert jamais d'environnement : sans `--var`, session ni `KCC_VAR_env`, la question est posée (ou l'exception levée en script) — test de la Task 2.
3. L'environnement répondu une fois est retenu : un second `realm dry-run` ne redemande pas — test de la Task 2.
4. `realm import` importe exactement les fichiers montrés par son plan (les fichiers retenus) — test de la Task 3.
5. Sans la propriété, `realm dry-run` sur un dossier qui contient `x.qua.json` lit tout, comme avant — test de la Task 1 et non-régression des tests existants.

---

### Task 1: Le port et l'adaptateur de fichiers

**Fichiers :**
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/ImportFileReader.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/port/RealmDefinitions.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/definition/RealmDefinitionFiles.java`
- Test : `src/test/java/io/github/doriangrelu/keycloak/config/infrastructure/source/ImportFileReaderTest.java`, `src/test/java/io/github/doriangrelu/keycloak/config/infrastructure/source/definition/RealmImportFilesTest.java`, `…/RealmImportFilesWithElementTest.java`

**Interfaces :**
- Consomme : `EnvironmentSelection` (US-010-01).
- Produit :
  - `ImportFileReader.read(Collection<String> locations, Optional<EnvironmentSelection> selection)` : public ; écarte les fichiers non retenus (journal INFO, comme aujourd'hui) puis rend les autres. `read(locations)` garde son comportement (sélection par `EnvironmentVariable` si configurée) en déléguant à cette méthode.
  - `RealmDefinitions.importFiles(String folder, Map<String, String> values, Optional<EnvironmentSelection> selection)` et `importFilesWith(String folder, ElementDefinition element, Map<String, String> values, Optional<EnvironmentSelection> selection)` ; les signatures existantes deviennent des méthodes `default` qui délèguent avec `Optional.empty()`.
  - Dans `importFilesWith`, le fichier en mémoire de l'élément suit la même règle (retenu ou écarté par son nom).

- [ ] **Étape 1 : écrire les tests qui échouent**
  - `ImportFileReaderTest.aGivenSelectionSkipsTheFilesOfAnotherEnvironment` : `read(List.of(dossier), Optional.of(new EnvironmentSelection("qua")))` sur `09-clients.json`, `09-clients-test.qua.json`, `09-clients-perf.qa.json` → deux fichiers ; message `Skipped for environment 'qua': 09-clients-perf.qa.json (environment 'qa')` dans la sortie capturée.
  - `RealmImportFilesTest.theFilesOfAnotherEnvironmentAreNeitherReadNorRendered` : dossier de realm avec `00-realm.yaml`, `20-clients.qua.yaml`, `20-clients.qa.yaml` contenant `{{perfOnly}}` sans défaut ; `importFiles(folder, Map.of(), Optional.of(new EnvironmentSelection("qua")))` → `00-realm.yaml` et `20-clients.qua.yaml`, aucune exception.
  - `RealmImportFilesTest.withoutSelectionEveryFileIsRead` : mêmes fichiers sans le placeholder, `importFiles(folder, Map.of())` → les trois fichiers.
  - `RealmImportFilesWithElementTest.theFilesOfAnotherEnvironmentAreLeftOutWithTheElement` : dossier avec `00-realm.yaml`, `20-clients.yaml` et `20-clients.qa.yaml` (`{{perfOnly}}` sans défaut) ; `importFilesWith(folder, <un client>, Map.of(), Optional.of(new EnvironmentSelection("qua")))` → `00-realm.yaml` et `20-clients.yaml` (avec le client), sans `20-clients.qa.yaml`, aucune exception.

- [ ] **Étape 2 : les voir échouer** — Run: `./mvnw -B -q test -Dtest='ImportFileReaderTest,RealmImportFilesTest,RealmImportFilesWithElementTest'` — Expected: échec de compilation (méthodes absentes).

- [ ] **Étape 3 : implémenter** selon les interfaces ; dans `RealmDefinitionFiles.renderedFiles`, la sélection est appliquée à la lecture (`read(…, selection)`) puis au fichier en mémoire, avant tout rendu.

- [ ] **Étape 4 : les voir passer** — même commande, puis `./mvnw -B -q test -Dtest='*RealmImportFiles*,ImportFileReaderTest,ArchitectureTest'` — Expected: vert.

- [ ] **Étape 5 : commit** — `feat(shell): the realm files of another environment can be left out of an import`

### Task 2: L'application — environnement, variables, messages

**Fichiers :**
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/ResolveVariables.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/ListVariables.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/ImportOpenedRealm.java`, `PreparedImport.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/DeclarationDeletions.java`
- Test : `src/test/java/io/github/doriangrelu/keycloak/config/application/definition/ResolveVariablesTest.java`, `ImportOpenedRealmTest.java`, `DeclarationDeletionsTest.java`

**Interfaces :**
- Consomme : Task 1 (`importFiles`/`importFilesWith` avec sélection), `EnvironmentSelection`.
- Produit :
  - `ResolveVariables(ListVariables, Function<String, Optional<String>> environment, Questions questions, Optional<String> environmentVariable)` ; le constructeur à trois arguments délègue avec `Optional.empty()`.
  - `Optional<EnvironmentSelection> selection(Map<String, String> given, VariableValues remembered)` : vide sans variable configurée ; sinon `--var`, session, `KCC_VAR_`, puis question (réponse retenue) ; jamais un défaut ; `MissingVariableException` sans réponse. Les `given` sont retenus par la session comme dans `resolve`.
  - `Optional<EnvironmentSelection> knownSelection(VariableValues remembered)` : même chose sans `given` ni question ; valeur inconnue : `MissingVariableException`.
  - `resolve(folder, given, remembered, Optional<EnvironmentSelection>)` et `resolveKnown(folder, element, remembered, Optional<EnvironmentSelection>)` : seules les variables des fichiers retenus ; les signatures existantes délèguent avec `Optional.empty()`.
  - `ListVariables.list(String folder, Predicate<String> file)` et `listWith(String folder, ElementDefinition element, Predicate<String> file)` : `Variables.of` sur les seules entrées de `sources`/`sourcesWith` dont le nom passe le prédicat ; les signatures existantes gardent tout.
  - `PreparedImport` : nouveau composant `List<String> skipped` (messages, dans l'ordre des fichiers), constructeur à quatre arguments conservé (liste vide).
  - `ImportOpenedRealm.prepare` : sélection d'abord, puis variables des fichiers retenus, puis fichiers rendus avec la sélection, `skipped` calculé sur les noms de `definitions.sources(folder)` non retenus. `dryRun` rend désormais le `PreparedImport` (la commande affiche `skipped` puis le rapport).
  - `DeclarationDeletions` : `knownSelection`, puis `resolveKnown` et `importFilesWith` avec la sélection.

- [ ] **Étape 1 : écrire les tests qui échouent** (faux `RealmDefinitions` et `Connection` des tests existants, variable `env` configurée) :
  - `ResolveVariablesTest` : `theEnvironmentComesFromTheGivenValue`, `…FromTheSession`, `…FromKccVar`, `theEnvironmentIsAskedAndRemembered` (une seule question pour deux appels), `theDefaultOfAPlaceholderIsNeverTheEnvironment` (fichier `{{env:dev}}`, aucune autre source → question), `aScriptWithoutEnvironmentFails` (`MissingVariableException` dont `variable()` vaut `env`), `noSelectionWithoutEnvironmentVariable`, `theVariablesOfSkippedFilesAreNotAsked` (`{{perfOnly}}` seulement dans `20-clients.qa.yaml`, environnement `qua` → aucune question pour `perfOnly`).
  - `ImportOpenedRealmTest` : `onlyTheFilesOfTheEnvironmentAreImported` (la connexion reçoit les seuls fichiers retenus) ; `theSkippedFilesAreListed` (`prepared.skipped()` égale `List.of("Skipped for environment 'qua': 20-clients.qa.yaml (environment 'qa')")`) ; `withoutEnvironmentVariableNothingIsSkipped`.
  - `DeclarationDeletionsTest` : `theFirstDeclarationDryRunUsesTheEnvironment` (fichiers d'un autre environnement absents du dry run) ; `anUnknownEnvironmentGivesTheUsualFallback` (texte contenant `variable 'env' has no value`).

- [ ] **Étape 2 : les voir échouer** — Run: `./mvnw -B -q test -Dtest='ResolveVariablesTest,ImportOpenedRealmTest,DeclarationDeletionsTest'` — Expected: échec de compilation.

- [ ] **Étape 3 : implémenter** selon les interfaces ; la question de l'environnement passe par le même mécanisme que les autres variables (`valueOf` sur un `VariableUse` sans défaut).

- [ ] **Étape 4 : les voir passer** — même commande, puis `./mvnw -B -q test -Dtest='*Variables*Test,ImportOpenedRealmTest,DeclarationDeletionsTest,ArchitectureTest'` — Expected: vert, tests existants inchangés.

- [ ] **Étape 5 : commit** — `feat(shell): the dry run and the import of a realm keep the files of its environment`

### Task 3: Les commandes et la configuration du shell

**Fichiers :**
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/cli/shell/ShellCommandConfiguration.java` (lecture de `import.environment.variable` par l'`Environment` Spring, passée aux `ResolveVariables` de `RealmImportCommands` et de `SessionDeclarationWarning` ; `DiffCommands` inchangé)
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/cli/shell/RealmImportCommands.java` (lignes `skipped` après l'en-tête, avant les changements, dans `realm dry-run` et `realm import`)
- Test : `src/test/java/io/github/doriangrelu/keycloak/config/infrastructure/cli/shell/RealmImportKeycloakIT.java` (ou une nouvelle classe `RealmImportEnvironmentKeycloakIT` sur le même modèle), fichiers de realm de test sur le modèle des tests existants

**Interfaces :**
- Consomme : Task 2 (`ResolveVariables` à quatre arguments, `ImportOpenedRealm.dryRun` qui rend un `PreparedImport`, `PreparedImport.skipped()`).

- [ ] **Étape 1 : écrire le test d'intégration qui échoue** — dossier de realm `shop` : `00-realm.yaml` (`realm: "{{env}}-shop"`), `20-clients.yaml` (client `app`), `21-clients-test.qua.yaml` (client `qa-tester`), `22-clients-perf.qa.yaml` (client `perf`, `description: "{{perfOnly}}"`) ; propriété `import.environment.variable=env` :
  - `theDryRunListsTheSkippedFilesAndAsksNothingForThem` : script `realm open shop`, `connect <cible>`, `realm dry-run --var env=qua` → sortie contenant `Skipped for environment 'qua': 22-clients-perf.qa.yaml (environment 'qa')`, aucune erreur sur `perfOnly`.
  - `theImportCreatesOnlyTheClientsOfTheEnvironment` : `realm import --apply --var env=qua` → realm `qua-shop` avec `app` et `qa-tester`, sans `perf`.
  - `aScriptWithoutEnvironmentFails` : `realm dry-run` sans `--var` ni `KCC_VAR_env` → code de sortie `2`, message citant `env`.
  - Sans la propriété (test existant de `RealmImportKeycloakIT` inchangé) : comportement identique.

- [ ] **Étape 2 : le voir échouer** (Docker démarré) — Run: `./mvnw -B -q verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='RealmImport*IT' -Dfailsafe.failIfNoSpecifiedTests=false` — Expected: échec des nouveaux tests.

- [ ] **Étape 3 : implémenter** le câblage et l'affichage.

- [ ] **Étape 4 : le voir passer** — même commande, plus `FirstDeclaration*IT` et `ArchitectureTest` — Expected: vert.

- [ ] **Étape 5 : commit** — `feat(shell): realm dry-run and realm import show the files left out for the environment`

À la fin de la story : `./mvnw -B verify` (une seule fois), seules les 20 erreurs MockServer connues sous Windows admises.
