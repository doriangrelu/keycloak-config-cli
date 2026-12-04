# US-011-01 — Les dossiers de realm reconnus seuls : plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes sont des cases à cocher (`- [ ]`).

**Objectif :** le shell ne prend pour realm qu'un dossier qui en contient un, reconnaît seul les deux organisations (un sous-dossier par realm, ou `shell.root` qui est le realm), ouvre le realm quand il n'y a pas de doute, et ne lit jamais comme fichier du realm un fichier qui ne déclare pas `realm` (`kcc-targets.yaml`, fichier de règles).

**Architecture :** la reconnaissance vit dans l'adaptateur de fichiers (`RealmDefinitionFiles`) : une fonction `RealmFiles.declaresRealm` décide si un fichier est un fichier de realm ; `definitionFiles` et la liste des fichiers importés ne gardent que ceux-là ; `folders()` ne garde que les sous-dossiers qui en ont, ou rend le seul dossier racine. Le port `RealmDefinitions` gagne `singleRealmFolder()`. L'application décide du dossier à ouvrir au démarrage (`ReadRealms.startingFolder`), le lanceur l'ouvre et le dit.

**Stack :** Java 25, Spring Boot 4, Spring Shell 4.0.4, SnakeYAML/Jackson (via `DocumentTrees`), JUnit 5, AssertJ.

**Spec :** [ADR-013](../ADR-013-ergonomie-du-shell.md) (section 1), [EPIC-011](../epics/EPIC-011-ergonomie-du-shell.md) (US-011-01).

## Contraintes globales

- Branche : `feature/US-011-01-realm-folders`.
- **Fichier de realm** : fichier régulier `.json`, `.yaml` ou `.yml` (même filtre de format qu'aujourd'hui, `DefinitionFormat.ofFileName`) dont le document a une clé `realm` au premier niveau. Lu sans rendu Mustache. S'il ne se lit pas (sections Mustache, placeholder non quoté), on cherche dans le texte : YAML `(?m)^realm\s*:` (colonne 0) ; JSON `(?m)^\s{0,2}"realm"\s*:`.
- **Dossier de realm** : sous-dossier non caché de `shell.root` qui contient au moins un fichier de realm. `shell.root` qui contient lui-même au moins un fichier de realm est un **dossier d'un seul realm**.
- Identifiant d'un dossier d'un seul realm : le nom du dossier racine (`Path.toAbsolutePath().normalize().getFileName()`, `.` s'il n'en a pas) ; `realm open .` et `shell.realm=.` désignent aussi ce dossier.
- Messages exacts (anglais) :
  - dossier mixte (code `2`) : `The root of the shell holds both realm files and realm folders (<dossiers, séparés par ", ">): keep one layout, one folder per realm or the files of a single realm`
  - création ou extraction refusée (code `2`) : `The root of the shell is the folder of the realm '<nom>': start the shell on its parent folder to create or extract another realm`
  - ouverture au démarrage, dossier d'un seul realm : `Opened the realm folder '<nom>': the root of the shell is the folder of a single realm`
  - ouverture au démarrage, un seul sous-dossier : `Opened the realm folder '<nom>': the only realm folder of the root`
- Ouverture au démarrage, sans `shell.realm` : le dossier d'un seul realm est ouvert **dans tous les modes** (aucune ambiguïté) ; le seul sous-dossier de realm n'est ouvert **qu'en session interactive** (un script reste explicite). `shell.realm` garde la priorité ; le dossier mixte arrête le lancement même avec `shell.realm`.
- L'import en ligne de commande (`import.files.locations`) ne change pas.
- Couches (`ArchitectureTest`) : `application` ne voit que `domain`, `java..`, `org.springframework.stereotype` ; `infrastructure.cli.shell` ne voit pas `infrastructure.source`.
- En-tête de licence ; `./mvnw -B -q spotless:apply` avant chaque commit ; auteur `Dorian GRELU <doriangrelu839@gmail.com>`, fin `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Points de revue

1. Un fichier d'un dossier de realm **sans** clé `realm`, à côté des autres (`kcc-targets.yaml`, `rules.yaml`), n'est ni chargé, ni formaté par `realm format`, ni déplacé par `realm reorganize`, ni importé par `realm dry-run`/`realm import` — tests des Tasks 1 et 2.
2. Un fichier non lisible avant rendu mais qui déclare `realm` (`{{#cond}}` en YAML) garde le dossier comme dossier de realm, et le realm s'ouvre en lecture seule comme aujourd'hui — test de la Task 1.
3. Un sous-dossier qui ne contient que des fichiers sans `realm` (`bin`, `docs` avec un `package.json`) n'apparaît pas dans `realm list` et `realm open bin` répond « inconnu » — test de la Task 2.
4. Les tests existants dont les dossiers de realm contiennent un fichier sans `realm` : un tel fichier n'était pas importable ; lui ajouter la clé `realm` dans le fichier de test, jamais affaiblir l'assertion (ruling à ledgeriser si cela arrive).
5. `shell.realm=realm` du dépôt de l'utilisateur (racine qui contient `bin/` et `realm/`) continue de marcher, et `realm list` n'y montre que `realm` — test de la Task 3 (reproduit avec une racine temporaire `bin/` + `realm/`).

---

### Task 1: Ne lire que les fichiers de realm

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/definition/RealmFiles.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/definition/RealmDefinitionFiles.java` (`definitionFiles`, `renderedFiles`)
- Test : `src/test/java/.../infrastructure/source/definition/RealmFilesTest.java`, `RealmDefinitionFilesTest.java`, `RealmImportFilesTest.java`, `ReorganizeFilesTest.java`

**Interfaces :**
- Produit : `final class RealmFiles` avec `static boolean declaresRealm(String fileName, String content)` et `static List<Path> realmFiles(Path directory)` (fichiers de definition triés qui déclarent `realm`). `RealmDefinitionFiles.definitionFiles(directory)` délègue à `realmFiles`.

- [ ] **Étape 1 : tests de `RealmFilesTest`** : `declaresRealm` vrai pour `realm: shop`, `realm: "{{env}}-shop"`, `{"realm": "shop"}`, un YAML à section Mustache non lisible avec `realm:` en colonne 0 ; faux pour `targets:\n  local:\n    url: x` (kcc-targets), `clients: []`, un JSON où `realm` n'est qu'imbriqué (`{"clients":[{"realm":"x"}]}`), un fichier vide.
- [ ] **Étape 2 : les voir échouer** — `./mvnw -B -q test -Dtest=RealmFilesTest` : erreur de compilation (classe absente).
- [ ] **Étape 3 : implémenter `RealmFiles`** : lecture par `DocumentTrees.parse` (clé de premier niveau), repli texte en cas d'exception de lecture (motifs des contraintes globales).
- [ ] **Étape 4 : tests de l'adaptateur** : dans un dossier de realm avec `00-realm.yaml`, `20-clients.yaml` et `kcc-targets.yaml` : `load` ignore `kcc-targets.yaml` (`RealmDefinitionFilesTest`) ; `importFiles` ne le contient pas (`RealmImportFilesTest`) ; `format` et `planReorganization` ne le citent pas (`ReorganizeFilesTest`).
- [ ] **Étape 5 : les voir échouer, puis brancher** `definitionFiles` sur `RealmFiles.realmFiles`, et dans `renderedFiles` passer à `ImportFileReader` les URI des fichiers de `realmFiles(directory)` qui ne sont pas cachés (au lieu de `directory/*`), dans le même ordre.
- [ ] **Étape 6 : vérifier** — `./mvnw -B -q test -Dtest='RealmFilesTest,RealmDefinitionFilesTest,RealmImportFilesTest,RealmImportFilesWithElementTest,ReorganizeFilesTest,SaveTest,CreateRealmFilesTest,ExtractedRealmFilesTest'` → vert.
- [ ] **Étape 7 : commit** `feat(shell): only the files that declare a realm belong to a realm folder`

### Task 2: Les dossiers de realm et le dossier d'un seul realm

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/MixedRealmLayoutException.java`, `SingleRealmFolderException.java` (toutes deux `ApplicationException`, code `2`)
- Modifier : `application/definition/port/RealmDefinitions.java` (`Optional<String> singleRealmFolder()`), `infrastructure/source/definition/RealmDefinitionFiles.java` (`folders`, résolution d'un dossier, `createRealm`, `createExtractedRealm`), `src/test/java/.../application/definition/FakeRealmDefinitions.java`
- Test : `RealmDefinitionFilesTest.java`, `CreateRealmFilesTest.java`, `ExtractedRealmFilesTest.java`

**Interfaces :**
- Consomme : `RealmFiles.realmFiles` (Task 1).
- Produit : `RealmDefinitions.singleRealmFolder()` : le nom du dossier racine quand il est un dossier d'un seul realm, vide sinon ; lève `MixedRealmLayoutException` pour un dossier mixte. `folders()` : `[nom]` en dossier d'un seul realm, sinon les sous-dossiers de realm triés ; lève `MixedRealmLayoutException` pour un dossier mixte. Toutes les méthodes qui prennent un `folder` acceptent le nom du dossier racine ou `.` en dossier d'un seul realm (une méthode privée `directoryOf(folder)` remplace `root.resolve(folder)`).

- [ ] **Étape 1 : tests** (`RealmDefinitionFilesTest`) :
  - racine `bin/` (un `.jar`), `docs/` (`package.json`), `shop/` (`00-realm.yaml`) : `folders()` == `[shop]`, `load("bin")` vide ;
  - racine avec `00-realm.json` et `kcc-targets.yaml` : `folders()` == `[<nom de la racine>]`, `singleRealmFolder()` présent, `load(".")` et `load(<nom>)` chargent le realm ;
  - racine avec `00-realm.yaml` et `shop/00-realm.yaml` : `folders()` lève `MixedRealmLayoutException` dont le message est celui des contraintes globales, avec `shop` ;
  - dossier d'un seul realm : `createRealm(...)` et `createExtractedRealm(...)` lèvent `SingleRealmFolderException` (message exact) sans rien écrire (`CreateRealmFilesTest`, `ExtractedRealmFilesTest`).
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter** ; `FakeRealmDefinitions.singleRealmFolder()` rend vide par défaut, avec un setter pour les tests de l'application.
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='RealmDefinitionFilesTest,CreateRealmFilesTest,ExtractedRealmFilesTest,RealmImportFilesTest,ReadRealmsTest,ArchitectureTest'` → vert.
- [ ] **Étape 5 : commit** `feat(shell): realm list and realm open only see realm folders, and the root can be the folder of one realm`

### Task 3: Ouvrir le realm au démarrage

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/StartingFolder.java` (`record StartingFolder(String folder, String message)`)
- Modifier : `application/definition/ReadRealms.java` (`Optional<StartingFolder> startingFolder(boolean interactive)`), `infrastructure/cli/shell/ShellLauncher.java` (`openRealm`)
- Test : `ReadRealmsTest.java`, `ShellLauncherTest.java`, `ShellLauncherIT.java`

**Interfaces :**
- Consomme : `RealmDefinitions.singleRealmFolder()`, `folders()` (Task 2).
- Produit : `ReadRealms.startingFolder(interactive)` : le dossier d'un seul realm (tous modes), sinon le seul dossier de realm si `interactive`, sinon vide ; le message est celui des contraintes globales.

- [ ] **Étape 1 : tests** :
  - `ReadRealmsTest` : dossier d'un seul realm → présent en script et en interactif, message « the root of the shell is the folder of a single realm » ; un seul sous-dossier → présent en interactif seulement ; deux sous-dossiers → vide ; dossier mixte → `MixedRealmLayoutException`.
  - `ShellLauncherTest` : sans `shell.realm`, racine d'un seul realm et `shell.command="realm show"` → la sortie commence par `Opened the realm folder '<nom>': …` et montre le realm ; avec `shell.realm`, aucune ouverture automatique ; racine mixte → code `2` et le message, même avec `shell.realm`.
  - `ShellLauncherIT` : la racine `bin/` + `realm/` du point de revue 5, `shell.realm=realm`, `shell.command="realm list"` → la sortie est `realm` seul.
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter** : dans `ShellLauncher.openRealm`, `shell.realm` d'abord ; sinon `startingFolder(interactif)` (interactif = ni `shell.command` ni `shell.script`) : ouvrir comme `shell.realm`, puis écrire le message. Le contrôle du dossier mixte passe par `readRealms.list()` avant tout, avec le traitement d'erreur existant (message, code `2`).
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='ReadRealmsTest,ShellLauncherTest,ArchitectureTest'` puis `./mvnw -B -q verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='ShellLauncherIT,RealmCommandsIT,RealmCreateIT,RealmExtractCommandsIT,RealmReorganizeIT' -Dfailsafe.failIfNoSpecifiedTests=false` → vert.
- [ ] **Étape 5 : commit** `feat(shell): open the realm at start when the folder leaves no doubt`

### Task 4: Documentation, CHANGELOG et sample

**Fichiers :**
- Modifier : `documentation/shell/README.md` (section `## Two layouts` après « Starting the shell » : les deux organisations avec une arborescence chacune, la règle du fichier de realm, l'ouverture au démarrage, le dossier mixte refusé, `kcc-targets.yaml` dans le dossier d'un seul realm, `realm create`/`realm extract` refusés), `documentation/shell/files.md` (« One realm, one folder » : seuls les fichiers qui déclarent `realm`), `documentation/shell/commands.md` (`realm list`, `realm open`), `CHANGELOG.md` (`Unreleased` : `Added` pour le dossier d'un seul realm et l'ouverture au démarrage, `Changed` pour `realm list`/`realm open` plus stricts et les fichiers sans `realm` ignorés)
- Créer : `sample/shell/single-realm/` (`00-realm.yaml` realm `single`, `20-clients.yaml` un client public, `kcc-targets.yaml` copié de `sample/shell/kcc-targets.yaml` au lancement, pas commité) ; `sample/scripts/19-shell-realm-folders.sh`
- Modifier : `sample/scripts/00-up.sh` (realm `single` supprimé), `sample/README.md`

- [ ] **Étape 1 : le scénario** :
  1. racine `shell/work/layouts` avec `bin/` (un fichier `tool.jar` vide) et `shop/` (copie de `single-realm`) : `shell_cli`-like avec `--shell.root=/shell/work/layouts --shell.command="realm list"` → sortie `shop` seule, `bin` absent ;
  2. `--shell.root=/shell/work/single` (copie de `single-realm` + `kcc-targets.yaml`), connecté, `--shell.command="realm dry-run"` sans `shell.realm` → `Opened the realm folder 'single'`, code `10`, `kcc-targets.yaml` n'est pas parmi les fichiers importés (aucune erreur sur `targets`) ;
  3. même racine, `--shell.command="realm create --folder=x --realm=x --format=yaml"` → code `2`, message « start the shell on its parent folder ».
  Les copies se font depuis un conteneur, comme `18-…`.
- [ ] **Étape 2 : la documentation et le CHANGELOG.**
- [ ] **Étape 3 : vérifier** — `./mvnw -B clean package -DskipTests`, `./sample/scripts/00-up.sh && ./sample/scripts/19-shell-realm-folders.sh` → `0 failed` ; liens relatifs des pages modifiées résolus.
- [ ] **Étape 4 : commit** `docs(shell): two layouts of realm folders`

### Fin de l'US

`./mvnw -B verify` (seules les 20 erreurs MockServer connues sous Windows), `./sample/scripts/run-all.sh` → `0 failed`, EPIC-011 « Réalisé US-011-01 », `TASKS.md` « En cours ».
