# EPIC-008, éléments créés par Keycloak lus sur la cible (US-008-06) — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans pour exécuter ce plan tâche par tâche. Les étapes utilisent des cases à cocher (`- [ ]`).

**Objectif :** connecté, les rôles et clients créés par Keycloak lui-même sont lus sur la cible plutôt que dans le realm de référence `baseline/<version>`, pour les choix du shell (rôles d'un groupe, client d'un rôle) et la règle `group.defined-roles`. Hors connexion, rien ne change.

**Architecture :** « créé par Keycloak » se décide avec les règles de propriété de l'import (`Role.isOwnedByKeycloak`, `Client.isOwnedByKeycloak`), pour que les choix et l'import disent la même chose. La `Connection` rend les `BuiltIns` du realm sur la cible ; le shell fournit au `RuleBook` et aux cas d'usage un `KeycloakBuiltIns` qui choisit la cible quand une connexion et un realm sont ouverts, sinon la référence (`BaselineBuiltIns`), avec un cache par cible et par realm.

**Stack :** Java 25, Spring Boot 4.0.2, Spring Shell 4.0.4, Keycloak 26.5.3 (admin client), Testcontainers.

**Spec :** [ADR-010](../ADR-010-shell-mode-connecte.md) (« Complétion depuis Keycloak », recentrée le 30/11/2026 : les éléments faits à la main ne sont pas proposés ; « Précisions », point « Complétion »), [EPIC-008](../epics/EPIC-008-shell-connecte.md) (US-008-06), [ADR-009](../ADR-009-regles-de-configuration.md) (règle `group.defined-roles`).

Package racine : `io.github.doriangrelu.keycloak.config` (`...` ci-dessous).

## Contraintes globales

- Celles des plans précédents (licence, `spotless:apply`, ArchUnit : `infrastructure.cli.shell` ne voit ni `infrastructure.source` ni `infrastructure.keycloak`, ces deux-là ne se voient pas ; anglais pour le code et la doc utilisateur, français pour l'architecture ; aucune mention d'organisation ni de projet interne ; fins de ligne LF).
- Branche `feature/US-008-06-builtins`. Commits au nom de `Dorian GRELU <doriangrelu839@gmail.com>`, avec la ligne `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Fin de story : `./mvnw -B verify` vert avec Docker (hors les 20 erreurs MockServer connues), `./sample/scripts/run-all.sh` vert, fusion, push sur les remotes du projet, « Réalisé » dans l'EPIC.
- **Hors connexion, ou connecté sans realm ouvert, rien ne change** : `BaselineBuiltIns` comme aujourd'hui (tests existants inchangés).
- **Ce qui est lu sur la cible**, pour le realm ouvert (son nom rendu avec les valeurs connues : mémoire de la session, `KCC_VAR_`, valeur par défaut ; aucune question) : les clients dont `Client.isOwnedByKeycloak(realm)` est vrai (`clientIds`), les rôles du realm dont `Role.isOwnedByKeycloak(realm)` est vrai (`realmRoles`), et les rôles de chaque client de Keycloak (`clientRoles`). Les éléments créés à la main ne sont **jamais** pris (décision de l'utilisateur). Le realm absent de la cible (pas encore importé) : la référence est utilisée, sans avertissement.
- **Cache** : lu à la première question ou règle qui en a besoin ; gardé pour la session ; oublié à `connect`, `disconnect`, `realm open`, `realm create`, `realm extract`, et après un `realm import` appliqué.
- **Échec de lecture** (Keycloak injoignable, refus, nom du realm non résolu) : repli sur la référence, avec une fois par cache l'avertissement `Keycloak built-in roles and clients read from the reference realm: <raison courte sans valeur>` ; la commande continue.
- **Choix et marque** : inchangés (`RoleCatalog`, `AssignableRole.explanation()` : `realm (Keycloak)`, `client <id> (Keycloak)`) ; seule la source change. La marque n'apparaît jamais dans les fichiers.
- **Secrets** : aucune valeur de variable ni secret dans une sortie, un message ou un journal.

## Points de revue

1. **Un rôle créé à la main dans la console** n'apparaît jamais dans les choix ni comme rôle accepté par `group.defined-roles` → tâches 1 et 2.
2. **Les rôles de `realm-management`, `default-roles-<realm>` et `offline_access`** de la cible sont proposés et acceptés, même pour une version de Keycloak sans realm de référence → tâche 2 (IT Keycloak).
3. **Les choix et l'import disent la même chose** : les éléments lus sont exactement ceux que l'import ne supprime jamais (mêmes règles de propriété) → tâche 1.
4. **Une cible injoignable** ne fait pas échouer `group create` : repli sur la référence avec l'avertissement → tâche 2.
5. **Hors connexion**, comportement de l'EPIC-007 inchangé → tâche 2.

---

### Task 1: les éléments créés par Keycloak, lus sur la cible

**Fichiers :**
- Modifier : `.../application/definition/Connection.java` (une méthode), `.../infrastructure/keycloak/connection/TargetConnection.java` (et une petite classe de lecture si utile), les doubles de `Connection`.
- Tests : `TargetBuiltInsIT.java` (Keycloak 26.5.3).

**Interfaces :**
- Produit : `Connection.builtIns(String realm)` → `domain.definition.rules.BuiltIns` (`clientIds`, `realmRoles`, `clientRoles`) selon les contraintes globales, en passant par les mappers de l'import vers `Client` et `Role` puis leurs méthodes `isOwnedByKeycloak` (aucune seconde liste d'éléments de Keycloak) ; realm absent : `RealmNotFoundOnTargetException` (code `4`), que l'appelant traite ; erreurs traduites comme les autres appels (`3`, `4`).

- [ ] **Étape 1 : tests qui échouent** (realm créé par l'API, avec un rôle du realm `manager` et un client `shop` avec un rôle `viewer`, créés à la main) : `keycloakRealmRolesAreRead` (`offline_access`, `uma_authorization`, `default-roles-<realm>`), `keycloakClientsAndTheirRolesAreRead` (`realm-management` et ses rôles `view-users`…, `account`, `broker`), `handMadeElementsAreNotRead` (`manager`, `shop`, `viewer` absents — point de revue 1), `theSameRulesAsTheImport` (pour chaque rôle et client lu, `isOwnedByKeycloak` est vrai ; pour les autres, faux — point de revue 3), `anUnknownRealmFailsWithCode4`.
- [ ] **Étape 2 : lancer** `TargetBuiltInsIT` (Docker) → échec.
- [ ] **Étape 3 : implémenter.**
- [ ] **Étape 4 : relancer** `TargetBuiltInsIT`, `ChildContextKeycloakConnectorIT` et `ArchitectureTest` → verts.
- [ ] **Étape 5 : commit** `feat(shell): read the roles and clients Keycloak creates from the target`.

### Task 2: la source des éléments de Keycloak dans le shell

**Fichiers :**
- Créer : `.../application/definition/TargetBuiltIns.java` (ou un nom équivalent) : un `KeycloakBuiltIns` qui choisit la cible ou la référence.
- Modifier : `ShellSession` (cache et oubli), `ShellCommandConfiguration` / `ShellAdaptersConfiguration` (le `RuleBook` et les cas d'usage reçoivent ce `KeycloakBuiltIns`), les commandes qui vident le cache (`realm open`, `realm create`, `realm extract`, `realm import` appliqué), `documentation/shell/commands.md` et `documentation/shell/rules.md` (d'où viennent les éléments de Keycloak), `CHANGELOG.md` (`Unreleased`).
- Tests : `TargetBuiltInsTest.java` (doubles), `BuiltInsCompletionIT.java` (doubles de `Connection`, par le vrai lanceur en mode script et par `ShellTestClient`), `BuiltInsKeycloakIT.java` (Keycloak, mode script).

**Interfaces :**
- Consomme : `Connection.builtIns` (tâche 1), `BaselineBuiltIns` (référence), `ResolveVariables` (résolution sans question du nom du realm), `ShellSession.connection()`, `openedRealm()`, `variables()`.
- Produit : `KeycloakBuiltIns.builtIns()` qui rend les éléments de la cible (connecté, realm ouvert, realm présent sur la cible), sinon ceux de la référence ; cache et avertissement des contraintes globales.

- [ ] **Étape 1 : tests qui échouent** : `TargetBuiltInsTest` (`offlineUsesTheReference`, `connectedWithoutRealmUsesTheReference`, `connectedUsesTheTarget`, `theTargetIsReadOnceThenCached`, `connectForgetsTheCache`, `realmOpenForgetsTheCache`, `anAppliedImportForgetsTheCache`, `aFailureFallsBackWithOneWarning` (sans valeur dans le message), `aRealmMissingOnTheTargetUsesTheReferenceSilently`) ; `BuiltInsCompletionIT` : `groupCreateOffersTheTargetKeycloakRoles` (un rôle de Keycloak connu de la cible seulement, absent de la référence, est proposé avec `(Keycloak)`), `aHandMadeRoleOfTheTargetIsNotOffered`, `theRuleAcceptsATargetKeycloakRole` (`group.defined-roles`), `roleCreateDoesNotOfferKeycloakClients`, `offlineIsUnchanged`, `anUnreachableTargetFallsBack` (point de revue 4) ; `BuiltInsKeycloakIT` : `aGroupGetsARealmManagementRoleFromTheTarget` (mode script, `--client-roles` avec le rôle `view-users` de `realm-management`, dans la syntaxe de l'option, la règle passe, le groupe est écrit, puis `realm import --apply` réussit), `aHandMadeRoleIsRefusedByTheRule` (un rôle `manager` créé dans la console et absent des fichiers est refusé par `group.defined-roles`).
- [ ] **Étape 2 : lancer** `TargetBuiltInsTest`, `BuiltInsCompletionIT`, puis `BuiltInsKeycloakIT` (Docker) → échec.
- [ ] **Étape 3 : implémenter**, puis documenter (anglais) la source des éléments de Keycloak connecté et hors connexion, le repli et le fait que les éléments faits à la main ne sont jamais proposés.
- [ ] **Étape 4 : relancer** les tests du shell (dont ceux de `RoleCatalog`, `CreateGroup`, `EditGroup`, `CreateRole` et des règles, inchangés), les IT et `ArchitectureTest` → verts.
- [ ] **Étape 5 : commit** `feat(shell): the roles and clients Keycloak creates come from the target when connected`.

Fin de story : « Réalisé » de l'US-008-06, `TASKS.md`, revue finale, `./mvnw -B verify` avec Docker, `./sample/scripts/run-all.sh`, fusion, push sur les remotes du projet.
