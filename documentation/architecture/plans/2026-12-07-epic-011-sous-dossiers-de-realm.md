# US-011-05 — Les sous-dossiers d'un dossier de realm : plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes sont des cases à cocher (`- [ ]`).

**Objectif :** le shell lit, à toute profondeur, les fichiers de realm des sous-dossiers d'un dossier de realm, les désigne par leur chemin relatif, les charge, formate, réorganise, soumet au dry-run et importe comme ceux du premier niveau ; le refus du dossier mixte devient « un seul realm par dossier ».

**Architecture :** tout se joue dans l'adaptateur `infrastructure.source.definition`. `RealmFiles.realmFiles` parcourt l'arbre et rend les fichiers dans l'ordre de l'import en ligne de commande ; un fichier y est identifié par `RealmFiles.relativeName` (`clients/04-x.yaml`). `RealmDefinitionFiles` et `Reorganization` passent du nom du fichier à ce chemin relatif. L'application ne gagne qu'une exception (`DifferentRealmsInFolderException`, qui remplace `MixedRealmLayoutException`) ; le domaine gagne une surcharge de `EnvironmentSelection.skippedMessage` et la liste `kept` de `ReorganizationPlan`. Les ports gardent leurs signatures.

**Stack :** Java 25, Spring Boot 4, Spring Shell, SnakeYAML/Jackson (via `DocumentTrees`), JUnit 5, AssertJ.

**Spec :** [ADR-014](../ADR-014-sous-dossiers-de-realm.md), [EPIC-011](../epics/EPIC-011-ergonomie-du-shell.md) (US-011-05). Contexte : [ADR-013](../ADR-013-ergonomie-du-shell.md) §1, [ADR-012](../ADR-012-fichiers-par-environnement.md).

## Contraintes globales

- Branche : `feature/US-011-05-realm-subfolders` (worktree `.claude/worktrees/us-011-05`), version visée `7.0.0-rc.5`. Ne pas toucher la branche `feature/US-011-02-terminal`.
- **Fichiers d'un realm** : fichiers de realm (règle `RealmFiles.declaresRealm`, inchangée) du dossier de realm **et de tous ses sous-dossiers**. Exclus à toute profondeur : un fichier ou un dossier dont le nom commence par `.` ou que `Files.isHidden` dit caché. Un dossier lié (lien symbolique vers un dossier) n'est pas parcouru ; un fichier lié se lit (`Files.isRegularFile`, qui suit le lien). Un sous-dossier illisible fait échouer la lecture (`UncheckedIOException`), il n'est jamais sauté en silence : sauter des fichiers ferait supprimer des ressources à l'import.
- **Détection inchangée** : `RealmFiles.holdsRealmFile` et `realm list` ne regardent que le premier niveau.
- **Nom d'un fichier** : chemin relatif au dossier de realm, segments joints par `/` sur tous les systèmes, sans `./` : `00-realm.yaml`, `clients/04-my-backend-client.yaml`.
- **Ordre** : `Comparator.comparing(file -> file.toUri().toString())`, l'ordre de `FileLocations` (qui trie par `resource.getURI().toString()`). Même ordre pour l'import du shell, l'affichage et le « premier fichier » de l'écriture.
- **Un seul realm par dossier** : valeurs de `realm` comparées en texte brut avant rendu (`TreeObject.text("realm")`) ; un fichier illisible avant rendu n'entre pas dans la comparaison. Contrôle dans `RealmDefinitionFiles.load` et dans la lecture des fichiers d'import (`renderedFiles`). Jamais dans `folders()` / `realm list`.
- **Fichiers d'environnement** : `EnvironmentSelection.environmentOf(nom).isPresent()` (lu sur le nom du fichier seul). Jamais cible d'un nouvel élément ; jamais fusionnés, déplacés, renommés ni supprimés par `realm reorganize`.
- Messages exacts (anglais) :
  - realms différents (code `2`) : `The files of the realm folder '<dossier>' declare different realms: '<valeur>' (<fichiers, séparés par ", ">), '<valeur>' (<fichiers>): keep the files of one realm per folder` — valeurs dans l'ordre du premier fichier qui les déclare.
  - fichier d'environnement gardé par `realm reorganize` : `Kept for its environment: <fichier>`
  - fichier écarté pour l'environnement, dans le shell : `Skipped for environment '<env>': <chemin relatif> (environment '<env du fichier>')` (l'import en ligne de commande garde le nom simple).
- L'import en ligne de commande (`FileLocations`, `ImportFileReader`) et la normalisation ne changent pas de code.
- Couches (`ArchitectureTest`) : `application` ne voit que `domain`, `java..`, `org.springframework.stereotype` ; `infrastructure.cli.shell` ne voit pas `infrastructure.source`.
- En-tête de licence sur chaque nouveau fichier Java ; `./mvnw -B -q spotless:apply` avant chaque commit ; `MAVEN_OPTS=-Xmx768m`, un build à la fois ; tests ciblés pendant les tâches, `./mvnw -B verify` une fois à la fin.
- Commits : `git -c user.email=doriangrelu839@gmail.com -c user.name="Dorian GRELU" commit`, message terminé par `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Exemples en `example.org` / `example.com`, aucune mention d'entreprise.

## Points de revue

1. **Deux fichiers de même nom** dans deux sous-dossiers (`a/clients.yaml`, `b/clients.yaml`) : deux origines distinctes, `client edit` modifie le bon, `realm format` les cite tous deux — tests de la Task 2.
2. **Ordre accentué ou avec espace** (`équipe/`, `mes clients/`, `Zeta.yaml` contre `alpha/`) : l'ordre du shell est celui de `FileLocations` sur `<dossier>/**/*` — test de parité de la Task 1. Un réglage de realm posé dans deux fichiers garde la valeur du dernier dans cet ordre.
3. **Un sous-dossier d'un autre realm** sous la racine d'un seul realm (l'ancien « dossier mixte ») : refusé à l'ouverture et au démarrage avec le message des contraintes, et accepté quand les valeurs de `realm` sont identiques — tests de la Task 3.
4. **Un fichier d'environnement en sous-dossier** (`clients/09-test.qua.yaml`) : ni cible de `client create`, ni touché par `realm reorganize` (même s'il porte un nom standard comme `20-clients.qua.yaml`), écarté hors `qua` par le dry-run avec son chemin relatif — tests des Tasks 2 et 4.
5. **`realm reorganize` sur l'archétype** : les fichiers de `clients/` et `identity-providers/` passent dans `20-clients.yaml` et `00-realm.yaml`, les deux dossiers disparaissent ; un dossier qui garde un `README.md` reste — tests de la Task 4.

---

### Task 1: Lire l'arbre d'un dossier de realm, dans l'ordre de l'import

**Fichiers :**
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/definition/RealmFiles.java`
- Test : `src/test/java/io/github/doriangrelu/keycloak/config/infrastructure/source/definition/RealmFilesTest.java`

**Interfaces :**
- Produit : `static List<Path> realmFiles(Path directory)` — fichiers de realm de l'arbre, chemins absolus, ordre des contraintes globales. `static String relativeName(Path directory, Path file)` — nom du fichier selon les contraintes globales. `holdsRealmFile` inchangé (premier niveau).

- [ ] **Étape 1 : tests `RealmFilesTest`** (dossier temporaire `@TempDir`) :
  - `readsTheFilesOfSubFoldersAtAnyDepth` : `00-realm.yaml`, `clients/04-a.yaml`, `idp/saml/06-b.yaml` (tous `realm: shop`) → `realmFiles` rend les trois ; `relativeName` donne `clients/04-a.yaml`, `idp/saml/06-b.yaml`.
  - `skipsHiddenFilesAndFoldersAtAnyDepth` : `.git/x.yaml`, `clients/.draft.yaml`, `.idea/sub/y.yaml` (avec `realm`) absents.
  - `skipsFilesWithoutRealmInSubFolders` : `clients/notes.yaml` (`notes: x`) absent.
  - `sortsLikeTheCommandLineImport` : arbre `00-realm.yaml`, `Zeta.yaml`, `alpha/a.yaml`, `équipe/b.yaml`, `mes clients/c.yaml`, `clients.yaml`, `clients/d.yaml` ; `realmFiles(dir)` mappé en `toUri().toString()` est égal à `new FileLocations(new PathMatchingResourcePatternResolver(), List.of(), false).read(List.of(dir.toUri() + "**/*")).stream().map(ImportFile::name).toList()`.
  - `doesNotWalkLinkedFolders` (`@DisabledOnOs(OS.WINDOWS)`) : `linked -> ../other` (dossier avec `realm`) absent ; un fichier lié `l.yaml -> ../f.yaml` présent.
  - `failsOnAnUnreadableSubFolder` (`@DisabledOnOs(OS.WINDOWS)`, permissions `---------`) : `assertThatThrownBy(() -> realmFiles(dir)).isInstanceOf(UncheckedIOException.class)`.
  - `holdsRealmFileOnlyLooksAtTheFirstLevel` : un dossier dont seul `sub/00-realm.yaml` déclare `realm` → `holdsRealmFile` faux.
- [ ] **Étape 2 : les voir échouer** — `./mvnw -B -q test -Dtest=RealmFilesTest` : `relativeName` absent, sous-dossiers non lus.
- [ ] **Étape 3 : implémenter** `realmFiles` avec `Files.walkFileTree(directory, visitor)` sans `FOLLOW_LINKS` : `preVisitDirectory` saute (`SKIP_SUBTREE`) un sous-dossier caché (pas le dossier de départ) ; `visitFile` garde un fichier quand `Files.isRegularFile(file)`, format reconnu, non caché, `declaresRealm` ; `visitFileFailed` relance en `UncheckedIOException`. Tri final selon les contraintes. `relativeName` joint les segments de `directory.relativize(file)` par `/`.
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='RealmFilesTest,RealmDefinitionFilesTest'` → vert.
- [ ] **Étape 5 : commit** `feat(shell): a realm folder reads the realm files of its sub-folders`

### Task 2: Un fichier du realm désigné par son chemin relatif

**Fichiers :**
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/definition/RealmDefinitionFiles.java` (`load`, `unformattedFiles`, `format`, `sources`, `elementKeys`, `realmKeys`, `comparableKeys`, `fileOf`, `edit`, `renderedFiles`, `fileName`)
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/domain/environment/EnvironmentSelection.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/ImportOpenedRealm.java` (`skipped`)
- Test : `RealmDefinitionFilesTest.java`, `SaveTest.java`, `RealmImportFilesTest.java`, `RealmImportFilesWithElementTest.java` (même paquet que la Task 1), `src/test/java/.../domain/environment/EnvironmentSelectionTest.java`, `src/test/java/.../application/definition/ImportOpenedRealmTest.java`

**Interfaces :**
- Consomme : `RealmFiles.realmFiles`, `RealmFiles.relativeName` (Task 1).
- Produit : partout où l'adaptateur rendait `file.getFileName().toString()` pour un fichier du realm, il rend `RealmFiles.relativeName(directory, file)` : `Origin.file()`, clés de `sources`, `unformattedFiles`, `format`, `fileOf`, `save`. `public String skippedMessage(String fileName, String shownName)` dans `EnvironmentSelection` (l'environnement lu sur `fileName`, le message montre `shownName`) ; `skippedMessage(String)` délègue avec le nom simple.

- [ ] **Étape 1 : tests de l'adaptateur** (racine temporaire, realm `shop` : `00-realm.yaml`, `a/clients.yaml` client `one`, `b/clients.yaml` client `two`, `clients/09-test.qua.yaml` client `qa-only`) :
  - `RealmDefinitionFilesTest.loadsTheElementsOfSubFoldersWithTheirRelativePath` : origines `a/clients.yaml`, `b/clients.yaml`, `clients/09-test.qua.yaml`.
  - `RealmDefinitionFilesTest.formatNamesTheFilesOfSubFolders` : deux fichiers non formatés de même nom → `unformattedFiles` contient `a/clients.yaml` et `b/clients.yaml`.
  - `SaveTest.editsAnElementInItsSubFolderFile` : `save` de `two` modifié avec son `Origin` → seul `b/clients.yaml` change, rend `b/clients.yaml`.
  - `SaveTest.newElementGoesToTheFirstFileOfItsTypeThatIsNoEnvironmentFile` : `fileOf("shop", CLIENT)` vaut `a/clients.yaml` ; avec seulement `clients/09-test.qua.yaml` comme fichier de clients → `fileOf` vide et `save` d'un nouveau client crée `20-clients.yaml` à la racine.
  - `RealmImportFilesTest.importsTheFilesOfSubFoldersInImportOrder` : `importFiles` rend les quatre fichiers, noms (URI) dans l'ordre de `FileLocations` ; avec `EnvironmentSelection("prod")`, `clients/09-test.qua.yaml` absent.
  - `RealmImportFilesWithElementTest.replacesTheSubFolderFileOfTheElement` : `importFilesWith` d'une modification de `two` remplace le contenu de `b/clients.yaml` et laisse `a/clients.yaml` tel quel.
  - `EnvironmentSelectionTest.skippedMessageShowsTheGivenName` : `new EnvironmentSelection("prod").skippedMessage("clients/09-test.qua.yaml", "clients/09-test.qua.yaml")` vaut `Skipped for environment 'prod': clients/09-test.qua.yaml (environment 'qua')`.
  - `ImportOpenedRealmTest.skippedFilesShowTheirRelativePath` : `FakeRealmDefinitions` dont `sources` contient `clients/09-test.qua.yaml` → `PreparedImport.skipped()` contient le message ci-dessus.
- [ ] **Étape 2 : les voir échouer** — `./mvnw -B -q test -Dtest='RealmDefinitionFilesTest,SaveTest,RealmImportFilesTest,RealmImportFilesWithElementTest,EnvironmentSelectionTest,ImportOpenedRealmTest'`.
- [ ] **Étape 3 : implémenter** : remplacer chaque `file.getFileName().toString()` d'un fichier du realm par `relativeName` ; `directory.resolve(nomRelatif)` reste valable pour lire et écrire. `fileOf` saute les fichiers d'environnement. Dans `renderedFiles`, comparer le fichier écrit aux fichiers lus par chemin relatif (`relativeName(directory, Path.of(URI.create(file.name())))`), pas par nom simple, et trier les `ImportFile` par `name` (URI) comme aujourd'hui. `ImportOpenedRealm.skipped` appelle `skippedMessage(name, name)`.
- [ ] **Étape 4 : vérifier** — la commande de l'étape 2, plus `CreateRealmFilesTest,ExtractedRealmFilesTest,CreateGroupOnFilesTest,KeyViewsTest,ComparableKeyViewsTest` → vert.
- [ ] **Étape 5 : commit** `feat(shell): a file of a realm is named by its path in the realm folder`

### Task 3: Un seul realm par dossier, au lieu du refus du dossier mixte

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/DifferentRealmsInFolderException.java` (`extends ApplicationException`, code `2` comme `MixedRealmLayoutException`)
- Supprimer : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/MixedRealmLayoutException.java`
- Modifier : `RealmDefinitionFiles.java` (`singleRealmFolder`, `load`, `renderedFiles`), `application/definition/port/RealmDefinitions.java`, `ReadRealms.java`, `CreateRealm.java` (javadoc `@throws`)
- Test : `RealmDefinitionFilesTest.java`, `src/test/java/.../application/definition/FakeRealmDefinitions.java`, `ReadRealmsTest.java`, `CreateRealmTest.java`

**Interfaces :**
- Produit : `public DifferentRealmsInFolderException(String folder, Map<String, List<String>> filesByRealm)` — clés dans l'ordre d'apparition (`LinkedHashMap`), message des contraintes globales. `singleRealmFolder()` ne lève plus : il rend le nom de la racine dès qu'elle contient un fichier de realm.

- [ ] **Étape 1 : tests**
  - `RealmDefinitionFilesTest.aSingleRealmRootWithRealmSubFoldersOfTheSameRealmOpens` : racine `00-realm.yaml` + `clients/04-a.yaml` (même `realm: "{{env}}-shop"`) → `singleRealmFolder()` présent, `folders()` vaut le nom de la racine, `load(".")` voit le client.
  - `RealmDefinitionFilesTest.aSubFolderOfAnotherRealmIsRefusedAtLoading` : racine `realm: shop`, `billing/00-realm.yaml` `realm: billing` → `load(".")` lève `DifferentRealmsInFolderException` avec le message exact `The files of the realm folder '<racine>' declare different realms: 'shop' (00-realm.yaml), 'billing' (billing/00-realm.yaml): keep the files of one realm per folder` ; `importFiles` lève la même ; `folders()` ne lève pas.
  - `RealmDefinitionFilesTest.aFileUnreadableBeforeRenderingIsNotCompared` : `clients/x.yaml` avec section Mustache et ligne `realm: other` en colonne 0 → `load` ne lève pas.
  - Les tests existants qui attendaient `MixedRealmLayoutException` (lignes ~195 et ~238 de `RealmDefinitionFilesTest`) deviennent : mêmes valeurs de `realm` → accepté ; valeurs différentes → `DifferentRealmsInFolderException` au `load`.
  - `FakeRealmDefinitions` : `mixedWith` remplacé par une `DifferentRealmsInFolderException` levée par `load` ; `ReadRealmsTest` (ligne ~155) vérifie que `startingFolder` la propage et que `list` ne lève pas. Le cas « mixte » de `CreateRealmTest` (ligne ~126) est supprimé : `realm create` sur une racine d'un seul realm reste couvert par `SingleRealmFolderException`.
- [ ] **Étape 2 : les voir échouer** — `./mvnw -B -q test -Dtest='RealmDefinitionFilesTest,ReadRealmsTest,CreateRealmTest'`.
- [ ] **Étape 3 : implémenter** : une méthode privée `requireOneRealm(String folder, Path directory, List<Path> files)` dans `RealmDefinitionFiles`, appelée par `load` (sur les documents déjà lus) et par `renderedFiles` ; `singleRealmFolder` sans `realmFolderNames` ; supprimer `MixedRealmLayoutException` et ses mentions (`grep -rn MixedRealmLayout src` vide).
- [ ] **Étape 4 : vérifier** — la commande de l'étape 2 plus `ArchitectureTest,ImportOpenedRealmTest` → vert.
- [ ] **Étape 5 : commit** `feat(shell): a realm folder holds the files of one realm, sub-folders included`

### Task 4: `realm reorganize` ramène les sous-dossiers à la racine

**Fichiers :**
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/domain/definition/ReorganizationPlan.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/definition/Reorganization.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/cli/shell/RealmCommands.java` (affichage du plan, ~l. 189-205)
- Test : `ReorganizeFilesTest.java`, `src/test/java/.../application/definition/ReorganizeRealmTest.java`, `src/test/java/.../infrastructure/cli/shell/RealmReorganizeIT.java`

**Interfaces :**
- Consomme : `RealmFiles.realmFiles`, `RealmFiles.relativeName` (Task 1).
- Produit : `ReorganizationPlan(List<Move> moves, List<Rename> renames, List<String> removals, List<String> kept)` ; le constructeur à trois listes reste (`kept` vide) ; `isEmpty()` ignore `kept`. Noms des `Move`, `Rename`, `removals`, `kept` : chemins relatifs.

- [ ] **Étape 1 : tests `ReorganizeFilesTest`**
  - `bringsTheFilesOfSubFoldersToTheStandardLayout` : l'archétype (`00-realm.yaml`, `01-roles.yaml`, `clients/04-a.yaml`, `clients/05-b.yaml`, `identity-providers/06-c.yaml`) → `Move("clients", 1, "clients/04-a.yaml", "20-clients.yaml")`, idem `05-b`, `Move("identityProviders", 1, "identity-providers/06-c.yaml", "00-realm.yaml")` ; `removals` contient les trois fichiers ; après `reorganize`, les dossiers `clients/` et `identity-providers/` n'existent plus et `20-clients.yaml` contient `a` puis `b`.
  - `aSubFolderFileWithAStandardNameIsNotTheStandardFile` : `clients/20-clients.yaml` → déplacé vers `20-clients.yaml` à la racine, puis supprimé.
  - `keepsASubFolderThatHoldsAnotherFile` : `clients/README.md` reste, avec son dossier.
  - `leavesEnvironmentFilesInPlace` : `clients/09-test.qua.yaml` et `20-clients.qua.yaml` → absents de `moves`, `renames`, `removals` ; `kept` les contient ; fichiers inchangés après `reorganize` ; `clients/` reste.
  - `ReorganizeRealmTest` : `new ReorganizationPlan(List.of(), List.of(), List.of(), List.of("x.qua.yaml")).isEmpty()` est vrai.
  - `RealmReorganizeIT.showsTheKeptEnvironmentFiles` : la sortie contient `Kept for its environment: clients/09-test.qua.yaml`.
- [ ] **Étape 2 : les voir échouer** — `./mvnw -B -q test -Dtest='ReorganizeFilesTest,ReorganizeRealmTest'` puis `./mvnw -B -q verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='RealmReorganizeIT' -Dfailsafe.failIfNoSpecifiedTests=false`.
- [ ] **Étape 3 : implémenter** dans `Reorganization` :
  - les arbres sont indexés par `relativeName` ; les fichiers d'environnement n'y entrent pas et vont dans `kept` ;
  - seul un fichier **du premier niveau** a un rang standard (`existing`, `home`) : un fichier de sous-dossier n'a pas de `home`, toutes ses clés partent vers les fichiers standard de la racine ; il peut être le `candidate` renommé en `00-realm.<ext>` à la racine ;
  - le fichier temporaire d'une écriture est à côté de sa cible (`target.resolveSibling("." + target.getFileName() + ".tmp")`) ;
  - après les suppressions, supprimer chaque sous-dossier devenu vide, du plus profond au moins profond, jamais le dossier de realm ;
  - `RealmCommands` affiche une ligne `Kept for its environment: <fichier>` par fichier de `kept`, après les suppressions.
- [ ] **Étape 4 : vérifier** — les deux commandes de l'étape 2 → vert.
- [ ] **Étape 5 : commit** `feat(shell): realm reorganize brings the files of sub-folders to the standard layout`

### Task 5: Documentation, archétype, CHANGELOG et sample

**Fichiers :**
- Modifier : `documentation/shell/README.md` (« Two layouts », « The realm opened at start »), `documentation/shell/files.md`, `documentation/shell/commands.md` (`realm reorganize`), `documentation/reference/import-patterns.md`, `CHANGELOG.md` (`Unreleased`), `archetype/kc-config.sh`, `archetype/README.md` si elle cite les motifs
- Créer : `sample/shell/sub-folders/` (`00-realm.yaml`, `clients/20-web.yaml`, `clients/09-test.qua.yaml`, `roles/30-roles.yaml`, realm `sub-folders`, hôtes `example.org`), `sample/scripts/20-shell-realm-sub-folders.sh`
- Modifier : `sample/scripts/run-all.sh` si la liste des scénarios y est écrite

- [ ] **Étape 1 : documentation** : « Two layouts » — un dossier de realm possède ses sous-dossiers (exemple d'arbre avec `clients/`), le refus du dossier mixte remplacé par le message des realms différents ; `files.md` — chemin relatif, ordre, où va un nouvel élément, fichiers d'environnement jamais cibles ; `commands.md` — `realm reorganize` et ses sous-dossiers, `Kept for its environment` ; `import-patterns.md` — exemple `realm-config/**/*` pour un dossier de realm et ses sous-dossiers ; `kc-config.sh` utilise `"${SCRIPT_DIR}/realm-config/**/*.yaml"`.
- [ ] **Étape 2 : CHANGELOG** `Unreleased` : `Added` (sous-dossiers d'un dossier de realm dans le shell) et `Changed` (le dossier mixte n'est plus refusé ; des fichiers de realms différents dans un dossier le sont ; `realm reorganize` laisse les fichiers d'environnement en place).
- [ ] **Étape 3 : scénario** `20-shell-realm-sub-folders.sh` (sur le modèle de `19-shell-realm-folders.sh`) : `realm dry-run` connecté sur une copie de `sub-folders` → code `10`, le client de `clients/20-web.yaml` dans le plan ; avec l'environnement `prod` (activé comme dans `18-import-environment-files.sh`) le message `Skipped for environment 'prod': clients/09-test.qua.yaml` ; une copie à laquelle on ajoute `other/00-realm.yaml` (`realm: other`) → code `2` et `declare different realms`.
- [ ] **Étape 4 : vérifier** — `./mvnw -B clean package -DskipTests` puis `bash sample/scripts/20-shell-realm-sub-folders.sh` (Keycloak du sample démarré) → tous `pass`.
- [ ] **Étape 5 : commit** `docs(shell): sub-folders of a realm folder`

### Fin de story

- [ ] `./mvnw -B verify` (une fois) : vert, hors les erreurs MockServer connues sous Windows.
- [ ] `./sample/scripts/run-all.sh` vert.
- [ ] Section « Réalisé » de l'US-011-05 dans l'EPIC-011, statut dans `TASKS.md` (superpowers:finishing-a-development-branch).
