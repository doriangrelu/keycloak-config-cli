# US-012-03 — Supprimer un client, un rôle, un groupe — plan d'implémentation

> **Pour les agents :** exécution avec superpowers:subagent-driven-development (ou executing-plans), tâche par tâche, cases `- [ ]`. Branche `feature/US-012-03-delete`, depuis `feature/US-012-01-detail` (l'index des citations).

**But :** `client delete <clientId>`, `role delete <name> [--client <clientId>]`, `group delete <path>` calculent un plan de tout ce qu'ils retirent (l'élément, ses rôles, ses sous-groupes, le compte de service, chaque citation retirable), le montrent par fichier et ligne, puis l'écrivent après confirmation ; ce qui ne se retire pas proprement bloque, code `2`.

**Architecture :** le domaine gagne `DeletionPlan` ; l'application gagne `DeleteElement` (cascade, refus, dernière déclaration, à partir de `Citations` de l'US-012-01) et `DeclarationDeletions.afterDeletion` (dry-run connecté) ; le port gagne `remove` et `importFilesWithout`, appliqués par l'adaptateur sur les arbres (`Removals`) ; le shell ajoute les commandes et `DeletionLines`.

**Pile :** Java 25, Spring Shell 4, JUnit 5, AssertJ, Testcontainers (dry-run connecté).

**Spec :** [ADR-015 §2 et §4](../ADR-015-consulter-supprimer-durcir.md), [EPIC-012, US-012-03](../epics/EPIC-012-consulter-supprimer-durcir.md). Interfaces de l'US-012-01 : [plan](2026-12-16-epic-012-detail-des-elements.md), Task 1.

## Contraintes globales

- Question `Delete these elements?`, **non** par défaut ; `--apply` écrit sans demander ; sans réponse (script), rien n'est écrit : `Nothing written: run again with --apply`, code `0` (comme `realm reorganize`). Succès : `✔ Client 'shop-web' deleted: 3 files written` (`Role`, `Group` de même).
- Une citation retirée d'une liste laisse la liste, même vide ; une liste sous une clé de client (`clientRoles."<c>"`, `composites.client."<c>"`) devenue vide est retirée avec sa clé.
- Une clé de type (`clients`, `groups`, `roles.realm`) n'est jamais retirée. `roles.client."<c>"` l'est avec son client.
- Dernier élément d'un type, jugé sur tout le realm : `The <pluriel> stay declared (<clé>: []): at the next import, Keycloak keeps no <singulier> missing from the files.` — `clients`/`client`/`clients`, `groups`/`group`/`groups`, `realm roles`/`realm role`/`roles.realm`, `roles of client '<c>'`/`role of client '<c>'`/`roles.client."<c>"`.
- Refus, code `2`, rien écrit, liste des citations à traiter : mapper de fournisseur d'identité, `authorizationSettings` (hors celles du client supprimé), citation `possibly` (placeholder compatible) ; élément créé par Keycloak ; realm en lecture seule (`ReadOnlyRealmException`) ; fichier touché non formaté (`UnformattedFileException`, même message que pour une modification).
- Connecté : après le plan, ce que le prochain import supprimera sur la cible, valeurs connues de la session seulement, rien demandé, aucune valeur affichée ; sinon la raison, et la commande continue. Hors ligne : rien.
- Le realm ne se supprime pas ; fichiers d'environnement : retrait dans chaque fichier, chacun nommé.

## Points de revue

- Une valeur écrite deux fois (`realmRoles: [a, a]`) : les deux retirées.
- Un utilisateur compte de service du client, qui a aussi des rôles : retiré une fois, ses citations ni listées ni retirées à part.
- Un client dont les rôles sont dans `30-roles.yaml` et `30-roles.qua.yaml` : `roles.client."<c>"` retiré des deux.
- Un refus en script avec `--apply` : code `2`, rien écrit (le refus précède la question).
- Le seul client de `20-clients.yaml` quand d'autres sont dans `20-clients.qua.yaml` : `clients: []` reste, pas de message de dernier élément (il en reste sur le realm).

---

### Task 1 : les écritures de retrait du port

**Fichiers :**
- Créer : `infrastructure/source/definition/Removals.java`
- Modifier : `TreeObject.java`, `YamlDocumentTree.java`, `JsonDocumentTree.java`, `RealmDefinitionFiles.java`, le port `RealmDefinitions.java`, `FakeRealmDefinitions` (enregistre les retraits reçus)
- Tests : `DocumentTreeTest`, `RemoveTest` (fixture `src/test/resources/definition/remove/demo/`, YAML et JSON), `RealmImportFilesWithElementTest` (ou un `RealmImportFilesWithoutTest`)

**Interfaces :**
- Consomme : `Removal.Entry`, `Removal.Key`, `Removal.Value` (US-012-01).
- Produit : `TreeObject.removeObject(String listKey, Origin at) : boolean` (la liste reste, même vide) ; `static void Removals.apply(TreeObject root, String file, List<Removal> removals)` (les retraits de ce fichier ; un objet trouvé par `isAt` dans tout l'arbre ; `Value` retire chaque occurrence par `setTexts`, puis la clé si elle est sous `clientRoles` ou `composites.client` et vide) ; port `List<String> remove(String folder, List<Removal> removals)` (chaque fichier touché écrit une fois, noms triés) et `List<ImportFile> importFilesWithout(String folder, List<Removal> removals, Map<String, String> values, Optional<EnvironmentSelection> selection)` (en mémoire, mêmes règles que `importFilesWith`).

- [ ] Tests rouges : `removeObject` en YAML et JSON (commentaires voisins gardés, liste vide gardée) ; `Entry` d'un client, d'un groupe avec sous-groupes, d'un utilisateur ; `Key` `roles.client."shop-web"` à la racine ; `Value` dans `realmRoles` (liste vide gardée), dans `clientRoles."shop-web"` (clé retirée si vide), dans `defaultGroups` ; deux retraits dans un fichier → une écriture ; `importFilesWithout` ne touche pas au disque.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='DocumentTreeTest,RemoveTest,RealmImportFiles*,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): remove elements, keys and values from the files of a realm`.

### Task 2 : le plan de suppression

**Fichiers :**
- Créer : `domain/definition/DeletionPlan.java` ; `application/definition/DeleteElement.java`, `DeletionRefusedException.java`, `BuiltInElementException.java`
- Modifier : `infrastructure/cli/ShellAdaptersConfiguration.java` (bean `DeleteElement`)
- Tests : `DeletionPlanTest`, `DeleteElementTest` (avec `FakeRealmDefinitions`, `citations` renseigné)

**Interfaces :**
- Consomme : `Citations.of`, `Citations.possibly`, `Citations.mentioning`, `Citation.removal()`, `RealmDefinitions.load`, `unformattedFiles` ; `RuleBook.builtIns(Consumer<String>)`.
- Produit :
  - `record DeletionPlan.Deleted(String label, Origin origin, Optional<Removal> removal)` — libellés `client <c>`, `roles of <c> (<n>): a, b` (un par fichier), `role <r>`, `role <r> of client <c>`, `group <path>`, `sub-group <path>` (sans retrait propre), `user <username> (service account of <c>)`.
  - `record DeletionPlan(ElementRef element, List<Deleted> deleted, List<Citation> citations, List<Citation> manual, List<Citation> uncertain, List<Mention> mentions, Optional<String> keptDeclaration)` ; `boolean refused()` ; `List<Removal> removals()` (ceux de `deleted` puis des `citations`, sans doublon) ; `Set<String> files()`.
  - `DeleteElement(RealmDefinitions definitions, RuleBook rules)` : `DeletionPlan plan(String folder, ElementRef element, Consumer<String> warnings)` ; `List<String> apply(String folder, DeletionPlan plan)`.
  - `DeletionRefusedException(DeletionPlan plan)` (`ApplicationException`, message `<label> cannot be deleted: handle these citations by hand first` puis une ligne par citation) ; `BuiltInElementException(ElementRef element)` (`<label> is created by Keycloak: the shell does not delete it`).
- Cascade : un client → ses `Entry` (chaque fichier), `Key` `roles.client."<c>"` de chaque fichier qui en a, l'utilisateur cité par `serviceAccountClientId`, les citations du client et de chacun de ses rôles ; un rôle → ses `Entry` et ses citations ; un groupe → ses `Entry`, ses sous-groupes (de `RealmDefinition.groups()`), leurs citations. Une citation dont l'objet qui cite est retiré par le plan (rôle du client, sous-groupe, compte de service) n'est ni listée ni retirée.
- Ordre des contrôles : élément inconnu (`Unknown*Exception`), lecture seule, créé par Keycloak (`BuiltIns`, plus `default-roles-<realm>`), refus (`DeletionRefusedException`), fichier non formaté parmi `files()`.

- [ ] Tests rouges : cascade d'un client (rôles, compte de service, groupe, composite du rôle par défaut, `scopeMappings` `Entry`, `clientScopeMappings."<c>"` `Key`) ; rôle de client ; groupe avec sous-groupe cité par un utilisateur ; élément présent dans deux fichiers → deux `Entry` ; dernier groupe → `keptDeclaration` = `groups`, pas pour un client restant ailleurs ; mapper, mention d'un autre client, `{{env}}-admin` pour `qua-admin` → `DeletionRefusedException`, mais pas pour `admin` ; mention dans le client supprimé ignorée ; `realm-management`, `offline_access` → `BuiltInElementException` ; lecture seule ; non formaté.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='DeletionPlanTest,DeleteElementTest,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): the plan of the deletion of an element, with its citations`.

### Task 3 : ce que supprimera le prochain import (connecté)

**Fichiers :** modifier `application/definition/DeclarationDeletions.java`, `infrastructure/cli/shell/SessionDeclarationWarning.java` ; tests `DeclarationDeletionsTest`.

**Interfaces :**
- Produit : `DeclarationDeletions.afterDeletion(String folder, DeletionPlan plan, Connection connection, VariableValues remembered) : String` — dry-run sur `importFilesWithout(folder, plan.removals(), values, selection)`, valeurs de `resolveKnown(folder, remembered)` et `knownSelection` ; texte `At the next import, these elements of Keycloak will be deleted on <target> (<n>): <type> <name>, …` (10 au plus, `and N more`), ou `Nothing of Keycloak would be deleted on <target> by the next import.`, ou `What the next import deletes on <target> is not known (dry run not possible: <reason>)`, raisons de `text` réutilisées ; `<type>` = `ResourceType` en minuscules, `_` → espace. `SessionDeclarationWarning.afterDeletion(Questions questions, String folder, DeletionPlan plan) : Optional<String>` (vide hors ligne).

- [ ] Tests rouges : les suppressions du plan d'import listées ; aucune ; variable sans valeur → raison `variable 'x' has no value`, aucune valeur dans le texte ; Keycloak injoignable.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='DeclarationDeletionsTest'` vert.
- [ ] Commit `feat(shell): a connected deletion tells what the next import deletes on the target`.

### Task 4 : les commandes `delete`

**Fichiers :**
- Créer : `infrastructure/cli/shell/DeletionLines.java`
- Modifier : `ClientCommands.java`, `RoleCommands.java`, `GroupCommands.java`, `ShellCommandConfiguration.java`
- Tests : `ElementDeleteIT` (fixture `src/test/resources/definition/delete/demo/`), `FirstDeclarationConnectedIT` (un cas `client delete` connecté)

**Interfaces :**
- Produit : `static List<String> DeletionLines.of(ShellStyle style, DeletionPlan plan)` — `Will be deleted:` puis `  <label>  <fichier>:<ligne>` pour `deleted`, `  <citing.name()>  <key>: <written>  <fichier>:<ligne>` pour `citations` (valeurs d'un même objet et d'une même clé réunies), puis le message de `keptDeclaration` ; commandes `client delete <clientId> [--apply]`, `role delete <name> [--client <clientId>] [--apply]`, `group delete <path> [--apply]`.
- Déroulé : plan (les refus sortent en exception, code `2`) ; lignes ; texte connecté ; question ou `--apply` ; `apply` ; ligne de succès avec le nombre de fichiers écrits.

- [ ] Tests rouges : `client delete shop-web --apply` en script → fichiers sans le client, ses rôles, ses citations, code `0` ; sans `--apply` → `Nothing written: run again with --apply`, fichiers inchangés ; session, réponse `n` → rien écrit ; refus → code `2` et la liste ; dernier groupe → `groups: []` écrit et message ; `role delete manager --client shop-web` ; `group delete /team`.
- [ ] Implémentation.
- [ ] `./mvnw -B -q verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='ElementDeleteIT,FirstDeclarationConnectedIT' -Dfailsafe.failIfNoSpecifiedTests=false` vert.
- [ ] Commit `feat(shell): client delete, role delete and group delete`.

### Task 5 : documentation, sample, build complet

**Fichiers :** `documentation/reference/shell-commands.md` (les trois `delete`, refus, `--apply`, connecté), `documentation/getting-started/shell-basics.md` (« The first declaration of a type » : une suppression garde la liste vide), `documentation/reference/managed-resources.md` (supprimer depuis le shell garde le type déclaré), `CHANGELOG.md` (`Unreleased`, Added) ; sample : `sample/shell/delete.kcc`, `sample/scripts/22-shell-delete.sh` — copie de `sample/shell/catalog/` (US-012-01) dans `work/`, `realm import --apply` connecté, `client delete shop-web --apply`, contrôles des fichiers, puis `realm dry-run` connecté : code `10` et la suppression de `shop-web` annoncée.

- [ ] Documentation et scénario.
- [ ] `./mvnw -B -q spotless:apply`, puis `./mvnw -B verify` (seules les erreurs MockServer connues sous Windows) et `./sample/scripts/run-all.sh` verts.
- [ ] Commit `docs(shell): delete a client, a role or a group`.
