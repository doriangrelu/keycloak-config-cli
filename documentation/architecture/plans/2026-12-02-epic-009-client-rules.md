# EPIC-009, règles de durcissement des clients (US-009-02) — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans pour exécuter ce plan tâche par tâche. Les étapes utilisent des cases à cocher (`- [ ]`).

**Objectif :** les 11 règles de clients de l'ADR-011 rejoignent les règles de base du shell, avec leurs valeurs par défaut posées à la création d'un client, pour que tout client créé par le shell soit durci, et qu'un client existant non conforme soit signalé sans être bloqué.

**Architecture :** aucune nouvelle mécanique : des règles déclaratives dans `src/main/resources/rules/base-rules.yaml` (format de l'ADR-009, opérateurs de l'US-009-01), évaluées par le moteur existant à la création, à l'édition et à l'ouverture d'un realm. Les tests vérifient chaque règle sur un cas conforme et un cas non conforme, puis de bout en bout : clients créés par le shell, importés dans Keycloak 26.5.3, dry-run vide.

**Stack :** Java 25, Spring Boot 4.0.2, Spring Shell 4.0.4, SnakeYAML 2.5, Keycloak 26.5.3, Testcontainers ; Bash et Docker pour le sample.

**Spec :** [ADR-011](../ADR-011-regles-de-durcissement.md) (« Les règles », tableau des clients ; décisions de l'utilisateur sur `/*`, le jeton léger et les scopes), [ADR-009](../ADR-009-regles-de-configuration.md), [EPIC-009](../epics/EPIC-009-regles-de-durcissement.md) (US-009-02).

Package racine : `io.github.doriangrelu.keycloak.config` (`...` ci-dessous).

## Contraintes globales

- Celles du projet (AGENTS.md) : licence, `spotless:apply`, ArchUnit, anglais pour le code, les messages et la doc utilisateur, français pour l'architecture, aucune mention d'organisation ni de projet interne, fins de ligne LF.
- Branche `feature/US-009-02-client-rules`. Commits au nom de `Dorian GRELU <doriangrelu839@gmail.com>`, avec la ligne `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Fin : `./mvnw -B verify` vert avec Docker (hors les 20 erreurs MockServer connues), `./sample/scripts/run-all.sh` vert, fusion, push sur les remotes du projet, « Réalisé » dans l'EPIC.
- **Les règles**, à ajouter telles quelles à `base-rules.yaml` après les deux règles existantes (identifiants, opérateurs, gravités et défauts fixés ; les messages peuvent être reformulés s'ils restent courts, en anglais, et disent pourquoi) :

```yaml
  - id: client.implicit-flow.off
    element: client
    checks:
      - key: implicitFlowEnabled
        equals: "false"
    message: "The implicit flow puts tokens in the URL; OAuth 2.1 removed it. Use the standard flow with PKCE."

  - id: client.password-grant.off
    element: client
    checks:
      - key: directAccessGrantsEnabled
        equals: "false"
    message: "The password grant hands the user's password to the client; OAuth 2.1 removed it."

  - id: client.web-application.pkce
    element: client
    when:
      application-type: web-application
    defaults:
      attributes."pkce.code.challenge.method": S256
    checks:
      - key: attributes."pkce.code.challenge.method"
        equals: S256
    severity: advice
    message: "OAuth 2.1 recommends PKCE with S256 for every client using the standard flow, confidential ones included."

  - id: client.redirect-uris.no-wildcard-host
    element: client
    checks:
      - key: redirectUris
        none-matches: '^[A-Za-z][A-Za-z0-9+.-]*://[^/]*\*.*$'
    message: "A wildcard in the host name of a redirect URI lets other hosts receive the tokens. A '/*' at the end of the path stays allowed."

  - id: client.redirect-uris.https
    element: client
    checks:
      - key: redirectUris
        matches: '^(https://.+|http://(localhost|127\.0\.0\.1)(:[0-9]+)?(/.*)?|/.*|[A-Za-z][A-Za-z0-9+-]*\.[A-Za-z0-9+.-]+:.+)$'
    message: "A redirect URI must use https (http is allowed for localhost and 127.0.0.1, and a private scheme such as com.example.app:/ for a mobile application)."

  - id: client.web-origins.no-wildcard
    element: client
    checks:
      - key: webOrigins
        none-matches: '^\*$'
    message: "A web origin '*' lets any site call Keycloak in the name of this client. List the origins, or use '+' for those of the redirect URIs."

  - id: client.post-logout-redirect-uris.no-wildcard
    element: client
    checks:
      - key: attributes."post.logout.redirect.uris"
        none-matches: '^(.*##)?\*(##.*)?$'
    message: "A post logout redirect URI '*' turns Keycloak into an open redirector. List the URIs, or use '+' for those of the redirect URIs."

  - id: client.full-scope.off
    element: client
    defaults:
      fullScopeAllowed: "false"
    checks:
      - key: fullScopeAllowed
        equals: "false"
    severity: advice
    message: "With the full scope, the tokens carry every role of the user. Give the client the scope of the roles it needs."

  - id: client.device-and-ciba-grants.off
    element: client
    checks:
      - key: attributes."oauth2.device.authorization.grant.enabled"
        not-one-of: ["true"]
      - key: attributes."oidc.ciba.grant.enabled"
        not-one-of: ["true"]
    severity: advice
    message: "Turn the device and CIBA grants on only for a client that needs them."

  - id: client.lightweight-access-token
    element: client
    defaults:
      attributes."client.use.lightweight.access.token.enabled": "true"
    checks:
      - key: attributes."client.use.lightweight.access.token.enabled"
        equals: "true"
    message: "Use a lightweight access token: the token then carries only what it needs, not every claim of the user."

  - id: client.scopes.no-offline-or-web-origins
    element: client
    checks:
      - key: defaultClientScopes
        not-one-of: [offline_access, web-origins]
      - key: optionalClientScopes
        not-one-of: [offline_access, web-origins]
    message: "The offline_access and web-origins scopes are not given to clients: offline tokens outlive the session, and allowed origins belong to the client's web origins."
```

- **Comportement attendu** : une règle `required` ne refuse que ce qu'un changement introduit ; un client existant non conforme est signalé `still to fix` à l'ouverture du realm et à son édition, sans blocage (ADR-009). Une valeur variabilisée (`{{appUrl}}/*`) n'est pas jugée.
- **Valeurs écrites** : `fullScopeAllowed: false` (booléen) et les attributs `pkce.code.challenge.method: S256` et `client.use.lightweight.access.token.enabled` à `"true"` doivent s'importer dans Keycloak 26.5.3 et produire un dry-run vide juste après (si l'attribut est écrit comme booléen YAML et que Keycloak le rejette ou le relit autrement, écrire l'attribut entre guillemets — et le dire dans le rapport).
- **Noms des clés** à confirmer contre Keycloak 26.5.3 dans l'IT (un client créé par l'API avec les grants device et CIBA, le jeton léger et des URI de redirection après déconnexion) : `client.use.lightweight.access.token.enabled`, `oauth2.device.authorization.grant.enabled`, `oidc.ciba.grant.enabled`, `post.logout.redirect.uris`. Un nom faux est corrigé dans `base-rules.yaml`, dans l'ADR-011 et dans la doc.
- **Tests existants** : un test qui affirme le contenu exact d'un client écrit par le shell change désormais (nouveaux défauts) ; le mettre à jour en le citant dans le rapport. Le scénario `11-shell-rule-refusal.sh` du sample (URI `*`) doit rester refusé par la règle existante.
- **Documentation** : `documentation/shell/rules.md` (tableau des règles de base : identifiant, gravité, ce qu'elle fait, défaut ; conséquences du jeton léger et du retrait de `web-origins` ; comment désactiver), `DocumentedRulesTest` à jour s'il compte les règles, `CHANGELOG.md` (`Unreleased`).

## Points de revue

1. **Chaque type d'application** créé par le shell (`spa`, `web-application`, `service`, `api`) est écrit sans aucun constat de règle → tâche 2.
2. **Un client existant non conforme** (grant password, URI `http://`, scope `offline_access`…) est signalé à l'ouverture, et son édition n'est pas bloquée tant qu'elle n'introduit rien → tâche 2.
3. **Les URI permises** : `https://app.example.org/*`, `/*`, `http://localhost:8080/*`, `com.example.app:/callback`, `{{appUrl}}/*` passent ; `https://*.example.org/*`, `http://app.example.org/*`, `*` sont refusées → tâche 1.
4. **Les clients créés s'importent** dans Keycloak 26.5.3 et un dry-run juste après est vide → tâche 2.
5. **Les noms des attributs** sont ceux de Keycloak 26.5.3 → tâche 2.

---

### Task 1: les règles et leurs tests unitaires

**Fichiers :**
- Modifier : `src/main/resources/rules/base-rules.yaml`, `documentation/shell/rules.md`, `CHANGELOG.md`, et `DocumentedRulesTest` / `documented-rules.yaml` si nécessaire.
- Tests : `BaseClientRulesTest.java` (nouveau, à côté de `RuleFileReaderTest` ou dans `domain.definition.rules` selon ce que permet le chargement des règles de base ; évaluation des règles chargées depuis la vraie ressource `base-rules.yaml`).

**Interfaces :**
- Produit : les 11 règles des contraintes globales, chargées comme règles de base.

- [ ] **Étape 1 : tests qui échouent** — pour chaque règle, un cas conforme (aucun constat) et un cas non conforme (constat avec l'identifiant et la gravité attendus) : `implicitFlowIsRefused`, `passwordGrantIsRefused`, `aWebApplicationWithoutPkceIsAdvised` (et une SPA n'est pas concernée par cette règle), `aWildcardHostIsRefusedButAPathWildcardIsAllowed`, `redirectUrisMustUseHttps` (tous les cas du point de revue 3, dont `{{appUrl}}/*` non vérifiable), `aWildcardWebOriginIsRefused` (et `+` passe), `aWildcardPostLogoutUriIsRefused` (`*`, `a##*`, `*##b` refusés ; `https://x/##+` passe), `fullScopeIsAdvised` (clé absente = constat `advice`), `deviceAndCibaGrantsAreAdvised`, `theLightweightTokenIsRequired` (clé absente = constat), `offlineAndWebOriginsScopesAreRefused` (clés absentes = conformes), `defaultsAtCreation` (une création reçoit `fullScopeAllowed`, le jeton léger et, pour `web-application`, PKCE).
- [ ] **Étape 2 : lancer** `./mvnw -B -q test -Dtest='BaseClientRulesTest' -Djacoco.skip=true` → échec.
- [ ] **Étape 3 : ajouter les règles**, documenter (anglais) dans `rules.md`, le `CHANGELOG`.
- [ ] **Étape 4 : relancer** les tests de `domain.definition.rules`, `infrastructure.source.rules`, `application.definition` (créations et éditions de clients) et `ArchitectureTest` ; mettre à jour les tests qui affirment le contenu exact d'un client écrit, en les citant → verts.
- [ ] **Étape 5 : commit** `feat(shell): built-in hardening rules for clients`.

### Task 2: de bout en bout dans le shell et dans Keycloak

**Fichiers :**
- Tests : `ClientRulesIT.java` (shell en mode script et `ShellTestClient`), `ClientRulesKeycloakIT.java` (Keycloak 26.5.3) ; mises à jour des IT du shell qui affirment le contenu d'un client écrit.
- Modifier si besoin : `base-rules.yaml` (nom d'attribut), `documentation/architecture/ADR-011-regles-de-durcissement.md` (même correction), `documentation/shell/rules.md`.

**Interfaces :**
- Consomme : les règles de la tâche 1.

- [ ] **Étape 1 : tests** — `ClientRulesIT` : `everyApplicationTypeIsCreatedWithoutFinding` (`spa`, `web-application`, `service`, `api` : `realm open` ne liste aucun constat de ces clients), `anExistingNonCompliantClientIsReportedNotBlocked` (fichier écrit à la main avec `directAccessGrantsEnabled: true`, une URI `http://app.example.org/*` et `offline_access` en scope par défaut : `realm open` liste les trois constats ; `client edit` d'une autre clé du client réussit avec `still to fix`), `aChangeThatIntroducesAFailureIsRefused` (`client edit` qui ajoute une URI `https://*.example.org/*` → code `2`, la règle nommée), `aDisabledRuleIsReported` (fichier `shell.rules` qui désactive `client.password-grant.off` pour un client, avec une raison) ; `ClientRulesKeycloakIT` : `theAttributeNamesAreKeycloaks` (un client créé par l'API avec les grants device et CIBA, le jeton léger et une URI après déconnexion : relu par l'API, les clés d'attributs sont celles des règles), `createdClientsImportWithoutChange` (un realm et un client de chaque type créés par le shell en mode script, importés → code `0`, puis dry-run → `Dry run: no change pending.` ; Keycloak a `fullScopeAllowed` faux et le jeton léger activé).
- [ ] **Étape 2 : lancer** `ClientRulesIT`, puis `ClientRulesKeycloakIT` (Docker) → corriger les règles ou les valeurs écrites selon ce que montrent les tests.
- [ ] **Étape 3 : relancer** les tests du shell, les IT existantes du shell (création et édition de clients) et `ArchitectureTest` → verts.
- [ ] **Étape 4 : commit** `test(shell): client hardening rules end to end, with Keycloak`.

Fin de story : « Réalisé » de l'US-009-02, `TASKS.md`, revue finale, `./mvnw -B verify` avec Docker, `./sample/scripts/run-all.sh`, fusion, push sur les remotes du projet.
