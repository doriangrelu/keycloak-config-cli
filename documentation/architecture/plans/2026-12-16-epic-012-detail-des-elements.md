# US-012-01 — Le détail d'un client, d'un rôle, d'un groupe — plan d'implémentation

> **Pour les agents :** exécution avec superpowers:subagent-driven-development (ou executing-plans), tâche par tâche, cases `- [ ]`. Branche `feature/US-012-01-detail`, depuis `docs/epic-012-shell` (ADR, EPIC et plans).

**But :** `client show <clientId>`, `role show <name> [--client <clientId>]`, `group show <path>` affichent la position, les champs dans le vocabulaire du shell, « Other keys » avec leurs valeurs, les références entrantes et les écarts aux règles ; le port `RealmDefinitions` gagne l'index des citations, réutilisé par la suppression (US-012-03).

**Architecture :** le domaine gagne le modèle des citations (`domain/definition/citation/`) et les valeurs écrites (`WrittenValue`, `WrittenKeys`) ; l'adaptateur de fichiers lit les citations (`CitationKeys`) et les clés écrites (`KeyViews.written`) ; l'application gagne `ShowElement` (le détail, sans fichiers) et `ShownValues` (masquage des secrets, réutilisé par l'US-012-02) ; le shell ajoute les trois commandes et leur mise en forme (`DetailLines`, `ValueLines`, `FindingLines`).

**Pile :** Java 25, Spring Shell 4, JUnit 5, AssertJ.

**Spec :** [ADR-015 §1 et §4](../ADR-015-consulter-supprimer-durcir.md), [EPIC-012, US-012-01](../epics/EPIC-012-consulter-supprimer-durcir.md).

## Contraintes globales

- Hors ligne : le détail ne lit que les fichiers, même connecté ; aucun rendu de placeholder (valeur telle qu'écrite).
- Secret : une clé dont le dernier segment est un secret (`SecretKeyNames.isSecretKey`) n'affiche sa valeur que si c'est un placeholder (`isTemplated`) ; sinon `(hidden)`. Vaut pour les champs, « Other keys » et l'intérieur des listes d'objets affichées par `--full`.
- Liste d'objets résumée : `1 item (--full to show them)`, `N items (--full to show them)` ; `--full` l'affiche en entier.
- Ordre des sections : en-tête (identifiant puis chaque position `fichier:ligne`, séparées par `, `), champs, `Other keys:`, `Used by:`, `Rule findings:` ; une section vide est omise. Titres avec deux-points, comme `Rule findings:` à l'ouverture.
- Élément inconnu : `UnknownClientException`, `UnknownRoleException`, `UnknownGroupException` existantes, code `2`.
- Couches : `domain` en Java pur ; `infrastructure.cli.shell` passe par `ShowElement` ; `org.keycloak` jamais hors `infrastructure.keycloak` (`ArchitectureTest`).
- Le port grossit : `FakeRealmDefinitions` (tests de l'application) implémente chaque nouvelle méthode.

## Points de revue

- Un client écrit dans `20-clients.yaml` et `20-clients.qua.yaml` : deux positions dans l'en-tête ; champs et « Other keys » lus dans la première (ordre des fichiers).
- Un client dont l'identifiant a un placeholder (`{{env}}-web`) : trouvé par son texte écrit ; une citation `{{env}}-web` est sûre, une citation `{{app}}` est « may cite it ».
- Un secret en dur dans `attributes."client.secret"` et dans la `config` d'un `protocolMappers` avec `--full` : `(hidden)` ; `{{shopSecret}}` affiché.
- Un realm en JSON : lignes des citations justes (origines de `JsonDocumentTree`).
- `group show /a` : sous-groupes `/a/b` listés ; une citation de `/a/b` n'apparaît pas dans « Used by » de `/a`.

---

### Task 1 : le modèle des citations et des valeurs écrites (domaine)

**Fichiers :**
- Créer dans `domain/definition/citation/` : `CitingKind.java`, `Citing.java`, `Removal.java`, `Citation.java`, `Mention.java`, `Citations.java` ; dans `domain/definition/` : `WrittenValue.java`, `WrittenKeys.java`
- Modifier : `domain/definition/TemplatedValue.java`, `domain/definition/ApplicationType.java`
- Tests : `src/test/java/io/github/doriangrelu/keycloak/config/domain/definition/citation/CitationsTest.java`, `TemplatedValueTest`, `ApplicationTypeTest`

**Interfaces (produites, utilisées telles quelles par l'US-012-03) :**
- `TemplatedValue.mayEqual(TemplatedValue other) : boolean` — vrai si les textes sont égaux ou si un texte peut satisfaire les deux, chaque placeholder valant n'importe quel texte (vide compris) : intersection de deux motifs à joker unique, programmation dynamique sur (i, j).
- `ApplicationType.label() : String` — `Single-page app (SPA)`, `Web application`, `Service`, `API`, `Custom`.
- `enum CitingKind { GROUP, ROLE, USER, SCOPE_MAPPING, CLIENT_SCOPE_MAPPING, DEFAULT_GROUPS, IDENTITY_PROVIDER_MAPPER, CLIENT }` avec `label()` : `group`, `role`, `user`, `scope mapping`, `client scope mapping`, `default groups`, `identity provider mapper`, `client`.
- `record Citing(CitingKind kind, String name, Origin origin)` — l'objet qui cite ; `origin.line() == 0` désigne la racine du fichier (affichée sans ligne).
- `sealed interface Removal` : `record Entry(Origin object)` (l'objet retiré de sa liste) ; `record Key(String file, Optional<Origin> holder, KeyPath key)` ; `record Value(String file, Optional<Origin> holder, KeyPath key, String value)` (toutes ses occurrences) ; `holder` vide = racine du fichier.
- `record Citation(ElementRef cited, Citing citing, KeyPath key, String written, Optional<Removal> removal)` — `cited` porte les identifiants tels qu'écrits ; `removal` vide = non retirable ; `boolean removable()`.
- `record Mention(Citing citing, KeyPath key, String text)` — un texte libre d'`authorizationSettings`.
- `record Citations(List<Citation> citations, List<Mention> mentions)` : `static Citations none()` ; `List<Citation> of(ElementRef element)` (même `kind`, `id` et `clientId` égaux au texte écrit) ; `List<Citation> possibly(ElementRef element)` (même `kind`, non égaux mais `mayEqual` sur `id` et `clientId`) ; `List<Mention> mentioning(ElementRef element)` (texte égal à l'identifiant, ou qui le contient entre guillemets doubles ; identifiant d'un rôle de client : `<clientId>/<name>`).
- `sealed interface WrittenValue` : `record Text(String raw)`, `record Texts(List<String> raws)`, `record Items(List<Object> items)` (valeurs Java simples : maps, listes, texte, nombres, booléens, null) ; `record WrittenKeys(Map<KeyPath, WrittenValue> values)` qui garde l'ordre du fichier, `static WrittenKeys empty()`.

- [ ] Tests rouges : `mayEqual` — `{{env}}-admin`/`qua-admin` vrai, `{{env}}-admin`/`admin` faux, `{{env}}-admin`/`viewer` faux, `{{role}}`/`viewer` vrai, `{{a}}-x`/`y-{{b}}` vrai, `a`/`a` vrai ; `Citations.of` ne rend que les égalités exactes, `possibly` les autres compatibles, jamais un rôle d'un autre propriétaire ; `mentioning` trouve `"shop-web/manager"` dans `[{"id":"shop-web/manager"}]`, pas `manager2` ; `WrittenKeys` garde l'ordre ; `label()` des cinq types.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='CitationsTest,TemplatedValueTest,ApplicationTypeTest,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): the citations of the elements of a realm and their written values`.

### Task 2 : l'index des citations lu dans les fichiers

**Fichiers :**
- Créer : `infrastructure/source/definition/CitationKeys.java`
- Modifier : `application/definition/port/RealmDefinitions.java`, `infrastructure/source/definition/RealmDefinitionFiles.java`, `src/test/.../application/definition/FakeRealmDefinitions.java` (champ `Citations citations = Citations.none()`)
- Tests : `src/test/.../infrastructure/source/definition/CitationKeysTest.java`, fixture `src/test/resources/definition/citations/demo/` (`00-realm.yaml`, `20-clients.yaml`, `30-roles.yaml`, `40-groups.yaml`, `50-links.yaml`, `50-links.qua.yaml`) et sa copie JSON `citations-json/demo/`

**Interfaces :**
- Produit : port `Citations citations(String folder)` — toutes les citations des fichiers lisibles, dans l'ordre des fichiers ; `static Citations CitationKeys.read(String file, TreeObject document, Set<String> clientIds)`.

Ce que lit `CitationKeys` (clé relative à l'objet qui cite ; `<c>` un identifiant de client) :

| Objet qui cite | Clé | Cite | Retrait |
|---|---|---|---|
| `groups[]`, `subGroups[]` (nom = chemin) | `realmRoles` ; `clientRoles."<c>"` | rôle du realm ; rôle de `<c>` | `Value` |
| `roles.realm[]`, `roles.client.<c>[]` | `composites.realm` ; `composites.client."<c>"` | idem | `Value` |
| `users[]` (nom = `username`) | `realmRoles`, `clientRoles."<c>"`, `groups` | rôle, rôle, groupe | `Value` |
| `users[]` | `serviceAccountClientId` | client | `Entry` (l'utilisateur) |
| `scopeMappings[]` (nom = `client` ou `clientScope`) | `roles` ; `client` | rôle du realm ; client | `Value` ; `Entry` |
| racine (`CLIENT_SCOPE_MAPPING`, nom `<c>`) | `clientScopeMappings."<c>"` | client `<c>` | `Key` |
| `clientScopeMappings.<c>[]` | `roles` ; `client` | rôle de `<c>` ; client | `Value` ; `Entry` |
| racine (`DEFAULT_GROUPS`) | `defaultGroups` | groupe | `Value` |
| `identityProviderMappers[]` (nom = `name`) | `config.role` (`<c>.<r>` si `<c>` est un client du dossier, sinon rôle du realm) ; `config.group` | rôle ; groupe | aucun |
| `clients[]` (`CLIENT`) | toute valeur texte sous `authorizationSettings` | `Mention` | — |

- [ ] Tests rouges : une citation par ligne du tableau, avec fichier, ligne de l'objet qui cite, clé et texte écrit ; un groupe cité dans `50-links.qua.yaml` y est trouvé ; un `config.role` `shop-web.manager` cite le rôle de client ; un fichier illisible est ignoré ; les mêmes citations depuis la fixture JSON.
- [ ] Implémentation (parcours des arbres de `DocumentTrees`, comme `elementKeys`).
- [ ] `./mvnw -B -q test -Dtest='CitationKeysTest,RealmDefinitionFilesTest,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): the index of the citations of a realm, read from its files`.

### Task 3 : les clés écrites d'un élément, avec leurs valeurs

**Fichiers :** modifier `infrastructure/source/definition/KeyViews.java`, `RealmDefinitionFiles.java`, le port, `FakeRealmDefinitions` ; tests `KeyViewsTest`.

**Interfaces :**
- Produit : port `Map<Origin, WrittenKeys> writtenKeys(String folder)` — mêmes origines que `elementKeys` ; feuilles seulement (un objet est aplati, sans entrée propre), valeurs telles qu'écrites, liste d'objets en `Items` ; sans `subGroups` pour un groupe, sans les flows par défaut pour un client. `static WrittenKeys KeyViews.written(TreeObject object, Set<String> skipped)`.

- [ ] Tests rouges : `attributes."pkce.code.challenge.method"` en `Text` ; `redirectUris` en `Texts` ; `protocolMappers` en `Items` de 2 maps ; un placeholder reste écrit ; pas de `publicClient` ajouté ; un groupe sans `subGroups`.
- [ ] Implémentation (réutilise `flatten`).
- [ ] `./mvnw -B -q test -Dtest='KeyViewsTest'` vert.
- [ ] Commit `feat(shell): the written keys of the elements of a realm`.

### Task 4 : le cas d'usage `ShowElement`

**Fichiers :**
- Créer : `application/definition/ShowElement.java`, `ElementDetail.java`, `ShownValues.java`
- Modifier : `domain/definition/rules/RuleEngine.java`, `infrastructure/cli/ShellAdaptersConfiguration.java` (bean `ShowElement`)
- Tests : `ShowElementTest`, `ShownValuesTest`, `RuleEngineTest`

**Interfaces :**
- Consomme : `citations`, `writtenKeys`, `elementKeys`, `load` ; `RuleBook.engine()`, `RuleBook.builtIns()`.
- Produit : `RuleEngine.unverifiable(RuleElement element, ElementKeys keys, RealmContext context) : List<Finding>` (outcome `UNVERIFIABLE`, règles actives) ; `ShownValues.HIDDEN = "(hidden)"`, `ShownValues.masked(KeyPath key, WrittenValue value) : WrittenValue` ; `record ElementDetail.Shown(String label, WrittenValue value)` ; `record ElementDetail(ElementRef element, List<Origin> origins, List<Shown> fields, List<Shown> otherKeys, List<Citation> usedBy, List<Citation> possiblyUsedBy, List<Mention> mentions, List<Finding> findings, List<Finding> unverifiable)` ; `ShowElement(RealmDefinitions definitions, RuleBook rules)` avec `ElementDetail client(String folder, String clientId)`, `ElementDetail role(String folder, String name, Optional<String> client)`, `ElementDetail group(String folder, String path)`.
- Champs, valeurs absentes omises — client : `Type` (`label()`), `Name`, `Description`, `Root URL`, `Base URL`, `Redirect URIs`, `Post logout redirect URIs`, `Web origins`, `Front-channel logout URL`, `Back-channel logout URL`, `Admin URL`, `Secret` ; rôle : `Owner` (`realm` ou `client <c>`), `Description`, `Composites` (`Texts` : rôles du realm, puis `<c>/<r>`) ; groupe : `Path`, `Realm roles`, `Client roles` (`<c>/<r>`), `Sub-groups` (enfants directs).
- Clés exclues de « Other keys » — client : `clientId`, `name`, `description`, `rootUrl`, `baseUrl`, `adminUrl`, `redirectUris`, `webOrigins`, `secret`, les cinq clés de `ClientFlows.KEYS`, `attributes."post.logout.redirect.uris"`, `attributes."frontchannel.logout.url"`, `attributes."backchannel.logout.url"` ; rôle : `name`, `description`, `composite`, `clientRole`, `composites.*` ; groupe : `name`, `path`, `realmRoles`, `clientRoles.*`.
- « Used by » d'un client : citations du client et de chacun de ses rôles ; mentions d'un client hors les siennes (`citing.kind() == CLIENT` et même nom).

- [ ] Tests rouges : `masked` — `secret: abc` → `(hidden)`, `secret: {{s}}` gardé, `Items` avec `config.clientSecret: x` masqué à l'intérieur, `description` intact ; client : champs, `attributes."pkce.code.challenge.method"` dans « Other keys », `usedBy` d'un groupe qui donne un de ses rôles, `possiblyUsedBy` d'un `{{app}}`, mention dans les `authorizationSettings` d'un autre client ; rôle de client trouvé par `--client`, composites lus ; groupe avec sous-groupes ; écarts et non vérifiables de la première position ; inconnus → exceptions `Unknown*`.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='ShowElementTest,ShownValuesTest,RuleEngineTest,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): the detail of a client, a role and a group`.

### Task 5 : les commandes `show`

**Fichiers :**
- Créer : `infrastructure/cli/shell/DetailLines.java`, `ValueLines.java`, `FindingLines.java` (extrait de `RealmCommands.findings`/`line`, qui l'utilise ; même classe et mêmes signatures que l'US-012-04, la seconde branche fusionnée garde l'existante)
- Modifier : `ClientCommands.java`, `RoleCommands.java`, `GroupCommands.java`, `ShellCommandConfiguration.java`
- Tests : `ElementShowIT` (sur le modèle de `RealmCommandsIT`), `ValueLinesTest` ; fixture `src/test/resources/definition/show/demo/`

**Interfaces :**
- Produit : `static List<String> ValueLines.of(WrittenValue value, boolean full)` (`Text` → le texte ; `Texts` → `a, b`, vide → `[]` ; `Items` résumé, ou en entier en blocs `- clé: valeur` indentés de 2 par niveau) ; `static List<String> DetailLines.of(ShellStyle style, ElementDetail detail, boolean full)` ; `FindingLines.element(ShellStyle style, Origin origin, String identifier)` et `FindingLines.finding(ShellStyle style, Finding finding, Optional<String> mark)` (ligne `    [<sévérité>] <id>: <message>`, `mark` vide ici).
- Commandes : `client show <clientId> [--full]`, `role show <name> [--client <clientId>] [--full]`, `group show <path> [--full]`, groupes `Clients`, `Roles`, `Groups`.
- Ligne de « Used by » : `  <kind.label()> <name>  <key>[: <written>]  <fichier>:<ligne>` (racine : fichier seul) ; suffixe ` (placeholder: may cite it)` pour `possiblyUsedBy` ; mention : `  client <name>  <key>  mentions it  <fichier>:<ligne>`. Écarts : `FindingLines`, puis `  Not checked (placeholders): <ids>`.

- [ ] Tests rouges : `client show shop-web` (en-tête, `Type  Single-page app (SPA)`, `protocolMappers  2 items (--full to show them)`, ligne `group /team  clientRoles."shop-web": manager  40-groups.yaml:4`, `[advice]`) ; `--full` affiche les mappers, secret en dur `(hidden)` ; `role show manager --client shop-web` ; `group show /team` ; `client show nope` → code `2` en script ; la session colorée peint les titres.
- [ ] Implémentation.
- [ ] `./mvnw -B -q verify -Dtest=ValueLinesTest -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='ElementShowIT,RealmCommandsIT' -Dfailsafe.failIfNoSpecifiedTests=false` vert.
- [ ] Commit `feat(shell): client show, role show and group show`.

### Task 6 : documentation, sample, build complet

**Fichiers :** `documentation/reference/shell-commands.md` (`client show`, `role show`, `group show`, avec un exemple et la règle des secrets), `documentation/getting-started/shell-basics.md` (une ligne `client show` dans la session), `CHANGELOG.md` (`Unreleased`, Added) ; sample : fixture `sample/shell/catalog/` (realm `catalog` : client `shop-web` avec `protocolMappers` et un secret `{{shopWebSecret}}`, rôles, groupe `/team`, utilisateur dans `50-links`), `sample/shell/show.kcc`, `sample/scripts/21-shell-show.sh` (sorties attendues : position, `Used by:`, pas de secret en clair).

- [ ] Documentation et scénario.
- [ ] `./mvnw -B -q spotless:apply`, puis `./mvnw -B verify` (seules les erreurs MockServer connues sous Windows) et `./sample/scripts/run-all.sh` verts.
- [ ] Commit `docs(shell): show the detail of an element`.
