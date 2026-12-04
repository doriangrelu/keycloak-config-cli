# US-010-01 — Sélection des fichiers d'environnement à l'import : plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes sont des cases à cocher (`- [ ]`).

**Objectif :** à l'import en ligne de commande, un fichier `<nom>.<env>.json|yaml|yml` n'est lu que si l'environnement de l'exécution vaut `<env>` ; chaque fichier écarté est journalisé ; l'environnement est la variable Mustache désignée par `import.environment.variable`.

**Architecture :** une règle pure du domaine (`domain.environment.EnvironmentSelection`) dit l'environnement d'un fichier et s'il est retenu ; `ImportFileReader` (infrastructure.source) l'applique entre la lecture des fichiers et leur rendu Mustache, pour qu'un fichier écarté ne soit jamais rendu. La valeur de l'environnement est résolue au moment de la lecture, donc avant toute modification de Keycloak ; sans valeur, `InvalidImportException` (code `2`).

**Stack :** Java 25, Spring Boot 4 (`@ConfigurationProperties`), JUnit 5, AssertJ, `OutputCaptureExtension`, Testcontainers (Keycloak 26.5.3).

**Spec :** [ADR-012](../ADR-012-fichiers-par-environnement.md), [EPIC-010](../epics/EPIC-010-fichiers-par-environnement.md) (US-010-01).

## Contraintes globales

- Branche : `feature/US-010-01-environment-files`.
- Environnement d'un fichier : le segment entre l'avant-dernier et le dernier point du nom simple du fichier, quand l'extension est `json`, `yaml` ou `yml` ; segment vide ou autre extension : aucun environnement. Comparaison de l'environnement exacte, casse comprise.
- Message d'un fichier écarté, exact, niveau INFO : `Skipped for environment '<env de l'exécution>': <nom simple du fichier> (environment '<env du fichier>')`.
- Propriété `import.environment.variable`, sans défaut ; absente ou vide : fonction inactive, lecture inchangée.
- Valeur : `import.mustache.variables.<variable>`, puis la variable d'environnement `KCC_VAR_<variable>` ; jamais le défaut d'un placeholder ; indépendante de `import.mustache.enabled`. Valeur absente ou vide : `InvalidImportException` dont le message cite le nom de la variable, `import.environment.variable`, `import.mustache.variables.<variable>` et `KCC_VAR_<variable>`, et aucune valeur.
- Un fichier écarté n'est jamais rendu par Mustache.
- Couches : `domain` ne dépend que de `java..` (`ArchitectureTest`).
- En-tête de licence copié d'un fichier voisin ; `./mvnw -B -q spotless:apply` avant chaque commit.
- Commits : auteur `Dorian GRELU <doriangrelu839@gmail.com>`, fin `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Points de revue

1. Un fichier d'un autre environnement qui contient une variable Mustache non définie ne fait pas échouer l'import (il n'est pas rendu) — test de la Task 2.
2. Un nom de fichier encodé dans une URI (`09%20test.qua.json`, entrée de zip `jar:file:…!/shop/09-x.qua.json`) garde son environnement — tests de la Task 1.
3. Une valeur vide (`import.mustache.variables.env=`) est traitée comme absente, pas comme l'environnement `""` — test de la Task 2.
4. Une location qui désigne directement un fichier d'un autre environnement est écartée comme les autres, avec son message — test de la Task 2.
5. Le dry-run passe par la même lecture : les fichiers écartés y sont journalisés de la même façon — assertion du test d'intégration de la Task 2.

---

### Task 1: La règle du domaine

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/domain/environment/EnvironmentSelection.java` (+ `package-info.java` comme les paquets voisins)
- Test : `src/test/java/io/github/doriangrelu/keycloak/config/domain/environment/EnvironmentSelectionTest.java`

**Interfaces :**
- Produit :
  - `public record EnvironmentSelection(String environment)` — `environment` non nul et non vide, sinon `IllegalArgumentException`.
  - `public static Optional<String> environmentOf(String fileName)` — `fileName` peut être un nom simple, un chemin ou une URI : le nom simple est ce qui suit le dernier `/` ou `\`. Extension comparée sans tenir compte de la casse (`.YAML` compte), environnement tel qu'écrit.
  - `public boolean retains(String fileName)` — vrai si le fichier n'a pas d'environnement ou si son environnement égale `environment`.
  - `public String skippedMessage(String fileName)` — le message exact des contraintes globales ; `IllegalArgumentException` pour un fichier retenu.

- [ ] **Étape 1 : écrire les tests qui échouent**

`EnvironmentSelectionTest`, un test paramétré pour `environmentOf` et des tests nommés pour le reste :

| Entrée de `environmentOf` | Attendu |
|---|---|
| `09-clients-test.qua.json` | `qua` |
| `09-clients.json` | vide |
| `x.qua.yaml`, `x.qua.yml`, `x.qua.YAML` | `qua` |
| `x.QUA.json` | `QUA` |
| `x.qua.txt` | vide |
| `x..json` | vide |
| `20-app.v2.json` | `v2` |
| `app.qua.backup.json` | `backup` |
| `file:/D:/repo/shop/09-x.qua.json` | `qua` |
| `jar:file:/r.zip!/shop/09-x.qua.json` | `qua` |
| `file:/repo/09%20test.qua.json` | `qua` |
| `C:\repo\shop\09-x.qua.json` | `qua` |

- `aFileOfTheEnvironmentIsRetained` : `new EnvironmentSelection("qua").retains("09-x.qua.json")` vrai.
- `aFileOfAnotherEnvironmentIsNotRetained` : `"prod"` sur `09-x.qua.json` faux ; `"qua"` sur `09-x.QUA.json` faux.
- `aFileWithoutEnvironmentIsAlwaysRetained` : `"prod"` sur `09-clients.json` vrai.
- `theSkippedMessageNamesBothEnvironments` : `new EnvironmentSelection("prod").skippedMessage("file:/repo/shop/09-clients-test.qua.json")` égale `Skipped for environment 'prod': 09-clients-test.qua.json (environment 'qua')`.
- `aRetainedFileHasNoSkippedMessage` : `IllegalArgumentException`.
- `anEnvironmentIsNeverBlank` : `new EnvironmentSelection("")` et `null` lèvent une exception.

- [ ] **Étape 2 : les voir échouer**

Run: `./mvnw -B -q test -Dtest=EnvironmentSelectionTest`
Expected: échec de compilation, `EnvironmentSelection` n'existe pas.

- [ ] **Étape 3 : écrire `EnvironmentSelection`** selon les interfaces ci-dessus ; Javadoc qui renvoie à l'ADR-012.

- [ ] **Étape 4 : les voir passer, ainsi que les couches**

Run: `./mvnw -B -q test -Dtest='EnvironmentSelectionTest,ArchitectureTest'`
Expected: tout vert.

- [ ] **Étape 5 : commit**

```bash
git add src/main/java/io/github/doriangrelu/keycloak/config/domain/environment src/test/java/io/github/doriangrelu/keycloak/config/domain/environment
git commit -m "feat(import): the environment a file is meant for, from its name"
```

### Task 2: La sélection à l'import

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/EnvironmentVariable.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/ImportFileReader.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/cli/properties/ImportConfigProperties.java` (classe imbriquée `ImportEnvironmentProperties`, champ `environment`, comme `ImportFilesProperties`)
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/cli/ImportCommandConfiguration.java` (`importFileSource`)
- Modifier : `src/main/resources/application.properties` (ligne `import.environment.variable=` après `import.files.include-hidden-files`)
- Modifier : `documentation/getting-started/configuration.md` (ligne du tableau après `import.files.include-hidden-files` : `` | `import.environment.variable` | `IMPORT_ENVIRONMENT_VARIABLE` | - | Mustache variable holding the environment: a file named `<name>.<env>.json` (or `.yaml`, `.yml`) is then imported only when this variable has the value `<env>` | ``, texte exact ; la page qui détaille la fonction vient avec l'US-010-03)
- Test : `src/test/java/io/github/doriangrelu/keycloak/config/infrastructure/source/ImportFileReaderTest.java`
- Test : `src/test/java/io/github/doriangrelu/keycloak/config/service/ImportEnvironmentFilesIT.java`, fichiers dans `src/test/resources/import-files/environment-files/`

**Interfaces :**
- Consomme : `EnvironmentSelection` (Task 1).
- Produit :
  - `public final class EnvironmentVariable` : `EnvironmentVariable(String name, Map<String, String> variables, Function<String, Optional<String>> environment)` ; `public EnvironmentSelection selection()` — valeur de `variables.get(name)`, sinon de `environment.apply("KCC_VAR_" + name)` ; absente ou vide : `InvalidImportException` (message des contraintes globales, par exemple `The environment is given by the variable 'env' (import.environment.variable), which has no value: set import.mustache.variables.env or KCC_VAR_env`). Réutiliser le préfixe `KCC_VAR_` tel que `MustacheTemplates` l'emploie, sans le dupliquer s'il est accessible.
  - `ImportFileReader(FileLocations, Optional<MustacheTemplates>, Optional<EnvironmentVariable>)` ; le constructeur à deux arguments reste et délègue avec `Optional.empty()`.
  - `ImportConfigProperties.getEnvironment().getVariable()` : `String`, `null` ou vide quand la propriété est absente.

- [ ] **Étape 1 : écrire les tests unitaires qui échouent** dans `ImportFileReaderTest` (`@ExtendWith(OutputCaptureExtension.class)`), dossier temporaire avec `09-clients.json`, `09-clients-test.qua.json`, `09-clients-perf.qa.json`, location = le dossier :

- `onlyTheFilesOfTheEnvironmentAreRead` : variable `env` = `qua` par `variables` → noms lus se terminant par `09-clients.json` et `09-clients-test.qua.json` ; la sortie capturée contient `Skipped for environment 'qua': 09-clients-perf.qa.json (environment 'qa')`.
- `everyFileIsReadWithoutEnvironmentVariable` : constructeur à deux arguments → les trois fichiers.
- `theEnvironmentComesFromKccVarWhenNoVariableIsSet` : `variables` vide, fonction d'environnement qui donne `qua` pour `KCC_VAR_env` → mêmes deux fichiers.
- `theImportVariableWinsOverKccVar` : `variables` `env=qua`, `KCC_VAR_env` = `qa` → `09-clients-perf.qa.json` écarté.
- `aMissingEnvironmentFailsTheRead` : ni l'un ni l'autre → `InvalidImportException` dont le message contient `'env'`, `import.environment.variable`, `import.mustache.variables.env`, `KCC_VAR_env`.
- `anEmptyEnvironmentFailsTheRead` : `variables` `env=""` → même exception.
- `aSkippedFileIsNeverRendered` : templating activé sans variable `undefinedVar`, un fichier `10-x.prod.json` contenant `{{undefinedVar}}`, environnement `qua` → aucune exception, le fichier n'est pas lu.
- `aLocationNamingAFileOfAnotherEnvironmentIsSkipped` : location = l'URI de `09-clients-perf.qa.json`, environnement `qua` → liste vide et message.
- `selectionDoesNotNeedTemplating` : templating désactivé, environnement `qua` → deux fichiers.

- [ ] **Étape 2 : les voir échouer**

Run: `./mvnw -B -q test -Dtest=ImportFileReaderTest`
Expected: échec de compilation (`EnvironmentVariable`, constructeur à trois arguments).

- [ ] **Étape 3 : écrire `EnvironmentVariable` et modifier `ImportFileReader.read`** : résoudre la sélection une fois par appel, avant de lire les fichiers ; filtrer avec `retains(file.name())` ; journaliser `skippedMessage` en INFO (logger SLF4J de la classe) ; rendre ensuite les seuls fichiers retenus.

- [ ] **Étape 4 : les voir passer**

Run: `./mvnw -B -q test -Dtest='ImportFileReaderTest,FileLocationsTest,EnvironmentSelectionTest'`
Expected: tout vert.

- [ ] **Étape 5 : propriété et câblage** : `ImportEnvironmentProperties(String variable)` avec `@DefaultValue` sur le champ parent ; dans `importFileSource`, `Optional.ofNullable(variable).filter(v -> !v.isBlank()).map(v -> new EnvironmentVariable(v, properties.getMustache().getVariables(), name -> Optional.ofNullable(System.getenv(name))))` ; ligne de `application.properties` et de `configuration.md`.

- [ ] **Étape 6 : écrire le test d'intégration qui échoue**

Fichiers `import-files/environment-files/` (realm `{{env}}-environment-files`, `enabled: true`) :
- `0_realm.json` : le realm ;
- `1_clients.json` : client `app` ;
- `2_clients-test.qua.json` : client `qa-tester` ;
- `3_clients-perf.qa.json` : client `perf`, avec un placeholder `{{perfOnly}}` jamais défini dans son `description`.

`ImportEnvironmentFilesIT extends AbstractImportIT`, `@ExtendWith(OutputCaptureExtension.class)`, propriétés `import.mustache.enabled=true`, `import.environment.variable=env`, `import.mustache.variables.env=qua` ; import par `importRealms.importFiles(List.of("classpath:import-files/environment-files/*"))` :
- `theFilesOfQuaAreImportedInQua` : realm `qua-environment-files` avec les clients `app` et `qa-tester`, sans `perf` ; sortie contenant `Skipped for environment 'qua': 3_clients-perf.qa.json (environment 'qa')`.
- `@Nested` avec `import.mustache.variables.env=prod` (modèle : `AuthorizeImportUsingServiceAccountIT`), import par l'`ImportRealms` du contexte imbriqué : `theFilesOfQuaAreSkippedInProd` : realm `prod-environment-files` avec `app` seul ; sortie contenant les deux lignes `Skipped for environment 'prod': …`.
- `@Nested` avec en plus `import.dry-run=true` et `env=prod` : `theDryRunListsTheSkippedFiles` : la sortie contient `Skipped for environment 'prod': 2_clients-test.qua.json (environment 'qua')`.

- [ ] **Étape 7 : le voir passer** (Docker démarré)

Run: `./mvnw -B -q verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='ImportEnvironmentFilesIT,ImportRealmTemplateIT' -Dfailsafe.failIfNoSpecifiedTests=false`
Expected: tout vert (`ImportRealmTemplateIT` prouve que l'import sans la propriété ne change pas).

- [ ] **Étape 8 : commit**

```bash
git add src documentation/getting-started/configuration.md
git commit -m "feat(import): files of another environment are skipped and listed"
```

À la fin de la story : `./mvnw -B verify` (une seule fois), seules les 20 erreurs MockServer connues sous Windows sont admises.
