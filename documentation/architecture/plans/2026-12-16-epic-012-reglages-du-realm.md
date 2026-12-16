# US-012-02 — Les réglages du realm dans `realm show` — plan d'implémentation

> **Pour les agents :** exécution avec superpowers:subagent-driven-development (ou executing-plans), tâche par tâche, cases `- [ ]`. Branche `feature/US-012-02-realm-settings`, depuis `feature/US-012-03-delete` (empilée ; elle ne dépend que des interfaces de l'US-012-01).

**But :** `realm show` garde sa liste des clients, rôles et groupes et gagne `Settings:` : les clés de premier niveau de tous les fichiers du realm, hors listes d'éléments, avec leurs valeurs (listes d'objets résumées, `--full` pour les afficher), puis les écarts aux règles du realm.

**Architecture :** le port gagne les clés écrites du realm, par fichier ; `ShowElement` (US-012-01) gagne `realm(folder)`, qui fusionne les fichiers, masque les secrets avec `ShownValues` et évalue les règles du realm ; `RealmCommands.show` ajoute la section avec `ValueLines` et `FindingLines`.

**Pile :** Java 25, Spring Shell 4, JUnit 5, AssertJ.

**Spec :** [ADR-015 §1, « Le realm »](../ADR-015-consulter-supprimer-durcir.md), [EPIC-012, US-012-02](../epics/EPIC-012-consulter-supprimer-durcir.md). Interfaces de l'US-012-01 : [plan](2026-12-16-epic-012-detail-des-elements.md), Tasks 1, 3, 4, 5.

## Contraintes globales

- Clés exclues : `clients`, `roles`, `groups` seulement ; tout le reste de premier niveau est montré (`realm`, `users`, `defaultGroups`, `clientScopes`…), un objet aplati en feuilles (`smtpServer.password`).
- Valeurs telles qu'écrites, placeholders non rendus ; secrets masqués par `ShownValues.masked` (`smtpServer.password: x` → `(hidden)`, `{{smtpPassword}}` gardé) ; liste d'objets : `N items (--full to show them)`.
- Une clé écrite dans plusieurs fichiers avec la même valeur : une ligne ; avec des valeurs différentes : une ligne par valeur, suivie des fichiers qui la portent `(00-realm.yaml)`, `(00-realm.qua.yaml)`.
- Ordre de sortie : `Clients:`, `Roles:`, `Groups:` (inchangés), `Settings:`, puis `Rule findings:` du realm, lignes de `FindingLines` et `Not checked (placeholders): <ids>` ; une section vide est omise, sauf les trois listes existantes.
- Hors ligne, fichiers seulement ; un fichier illisible est ignoré (le realm reste montrable en lecture seule).
- Aucune nouvelle option hors `--full` ; `realm show` sans `--full` garde sa sortie actuelle pour les trois listes (tests existants inchangés).

## Points de revue

- `smtpServer` avec `password` en dur et `user` : `smtpServer.password  (hidden)`, `smtpServer.user  noreply`.
- `sslRequired` différent dans `00-realm.yaml` et `00-realm.qua.yaml` : deux lignes, chacune avec son fichier.
- `clientScopes` avec un `protocolMappers` qui porte un `config` à secret, `--full` : la valeur interne `(hidden)`.
- Un realm sans écart : pas de `Rule findings:` ; `bruteForceProtected` absent : `[required] realm.brute-force`.
- Liste de valeurs vide (`defaultDefaultClientScopes: []`) : `[]`.

---

### Task 1 : les clés écrites du realm

**Fichiers :** modifier `infrastructure/source/definition/KeyViews.java`, `RealmDefinitionFiles.java`, le port `RealmDefinitions.java`, `FakeRealmDefinitions` ; tests `KeyViewsTest`, `RealmDefinitionFilesTest`.

**Interfaces :**
- Consomme : `WrittenKeys`, `WrittenValue`, `KeyViews.written(TreeObject, Set<String>)` (US-012-01).
- Produit : port `Map<String, WrittenKeys> realmWrittenKeys(String folder)` — par nom de fichier, dans l'ordre de lecture, les clés de premier niveau sans `clients`, `roles`, `groups` ; un fichier sans telle clé est absent.

- [ ] Tests rouges : `displayName` en `Text`, `smtpServer.password` en feuille, `clientScopes` en `Items`, `defaultDefaultClientScopes` en `Texts` ; ni `clients` ni `groups` ; deux fichiers → deux entrées ; un fichier illisible ignoré.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='KeyViewsTest,RealmDefinitionFilesTest'` vert.
- [ ] Commit `feat(shell): the written settings of a realm, by file`.

### Task 2 : les réglages dans `ShowElement`

**Fichiers :** créer `application/definition/RealmSettings.java` ; modifier `application/definition/ShowElement.java` ; tests `ShowElementTest`.

**Interfaces :**
- Consomme : `ShownValues.masked`, `RuleEngine.report`, `RuleEngine.unverifiable` (US-012-01), `realmKeys`, `load`.
- Produit : `record RealmSettings.Setting(KeyPath key, WrittenValue value, List<String> files)` ; `record RealmSettings(List<Setting> settings, List<Finding> findings, List<Finding> unverifiable)` avec `boolean varies(KeyPath key)` (la clé a plusieurs valeurs) ; `ShowElement.realm(String folder) : RealmSettings` — clés dans l'ordre de leur première apparition, valeurs égales réunies (comparées après masquage), règles `RuleElement.REALM` sur `realmKeys(folder)` avec `RealmContext(realm, Optional.empty(), builtIns)` ; `UnknownRealmFolderException` pour un dossier inconnu.

- [ ] Tests rouges : fusion d'une même valeur sur deux fichiers (une `Setting`, deux fichiers) ; deux valeurs → deux `Setting`, `varies` vrai ; secret en dur masqué, placeholder gardé ; écarts du realm et non vérifiables ; dossier inconnu.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='ShowElementTest,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): the settings of a realm and its rule findings`.

### Task 3 : la section `Settings:` de `realm show`

**Fichiers :** modifier `infrastructure/cli/shell/RealmCommands.java` (dépend de `ShowElement`), `ShellCommandConfiguration.java` ; tests `RealmCommandsIT` (fixture `src/test/resources/definition/realms/` complétée ou `definition/settings/demo/`).

**Interfaces :**
- Consomme : `ValueLines.of(WrittenValue, boolean)`, `FindingLines.finding(ShellStyle, Finding, Optional<String>)` (US-012-01).
- Produit : `realm show [--full]` ; ligne `  <clé>  <valeur>` (clés alignées sur la plus longue), suffixe `  (<fichier>, <fichier>)` quand `varies(key)` ; lignes de `--full` indentées sous la clé.

- [ ] Tests rouges : `realm show` → `Settings:` après `Groups:`, `displayName  Shop`, `smtpServer.password  (hidden)`, `clientScopes  2 items (--full to show them)`, `Rule findings:` avec `[required] realm.brute-force` ; `--full` affiche les `clientScopes` ; valeurs différentes par environnement → deux lignes avec leur fichier ; les tests existants de `realm show` restent verts sans modification.
- [ ] Implémentation.
- [ ] `./mvnw -B -q verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='RealmCommandsIT' -Dfailsafe.failIfNoSpecifiedTests=false` vert.
- [ ] Commit `feat(shell): realm show lists the settings of the realm`.

### Task 4 : documentation, sample, build complet

**Fichiers :** `documentation/reference/shell-commands.md` (`realm show` : la section, `--full`, secrets, valeurs par environnement), `documentation/getting-started/shell-basics.md` (mention de `realm show` dans la session), `CHANGELOG.md` (`Unreleased`, Added) ; sample : ajout à `sample/shell/show.kcc` d'un `realm show` et à `sample/scripts/21-shell-show.sh` des contrôles `Settings:` et `smtpServer.password` absent en clair (le realm `catalog` gagne un `smtpServer` à mot de passe `{{smtpPassword}}` et un `displayName`).

- [ ] Documentation et scénario.
- [ ] `./mvnw -B -q spotless:apply`, puis `./mvnw -B verify` (seules les erreurs MockServer connues sous Windows) et `./sample/scripts/run-all.sh` verts.
- [ ] Commit `docs(shell): the settings of the realm in realm show`.
