# EPIC-009, règles de durcissement du realm (US-009-03) — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans pour exécuter ce plan tâche par tâche. Les étapes utilisent des cases à cocher (`- [ ]`).

**Objectif :** les règles de realm de l'ADR-011 (hors rôle par défaut, US-009-04) rejoignent les règles de base du shell, avec leurs valeurs par défaut posées par `realm create`, pour qu'un realm créé par le shell soit durci, et qu'un realm existant non conforme soit signalé à l'ouverture sans être bloqué.

**Architecture :** des règles déclaratives `element: realm` dans `src/main/resources/rules/base-rules.yaml`, vérifiées à l'ouverture et à `realm create` (ADR-009), avec les opérateurs de l'US-009-01. Les défauts du realm passent par le chemin prouvé à l'US-009-01 (`CreateRealm` → `RuleEngine.defaults(REALM)` → écriture typée).

**Stack :** Java 25, Spring Boot 4.0.2, Spring Shell 4.0.4, SnakeYAML 2.5, Keycloak 26.5.3, Testcontainers ; Bash et Docker pour le sample.

**Spec :** [ADR-011](../ADR-011-regles-de-durcissement.md) (tableau du realm, « Valeurs par défaut de Keycloak et clé absente »), [ADR-009](../ADR-009-regles-de-configuration.md), [EPIC-009](../epics/EPIC-009-regles-de-durcissement.md) (US-009-03 ; note de l'US-009-01 : une règle par clé quand une clé absente doit passer).

Package racine : `io.github.doriangrelu.keycloak.config` (`...` ci-dessous).

## Contraintes globales

- Celles du projet (AGENTS.md) : licence, `spotless:apply`, ArchUnit, anglais pour le code, les messages et la doc utilisateur, français pour l'architecture, aucune mention d'organisation ni de projet interne, fins de ligne LF.
- Branche `feature/US-009-03-realm-rules`. Commits au nom de `Dorian GRELU <doriangrelu839@gmail.com>`, avec la ligne `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Fin : `./mvnw -B verify` vert avec Docker (hors les 20 erreurs MockServer connues), `./sample/scripts/run-all.sh` vert, fusion, push sur les remotes du projet, « Réalisé » dans l'EPIC.
- **Découpage décidé à la rédaction** (ruling) : une clé dont le défaut de Keycloak est conforme ne doit rien signaler quand elle est absente ; une règle ayant un seul `when` pour toutes ses vérifications, ces clés ont chacune leur règle (`realm.sso-session-lifespans` devient `realm.sso-session-idle` et `realm.sso-session-max` ; `realm.security-headers` devient trois règles). L'ADR-011 est mise à jour avec ces identifiants (tâche 1).
- **Les règles**, à ajouter à `base-rules.yaml` après les règles des clients (identifiants, opérateurs, gravités, défauts fixés ; messages reformulables s'ils restent courts, en anglais, et disent pourquoi) :

```yaml
  - id: realm.ssl-required
    element: realm
    checks:
      - key: sslRequired
        not-one-of: [none]
    message: "With sslRequired 'none', passwords and tokens may travel in clear. Use 'external' or 'all'."

  - id: realm.brute-force
    element: realm
    defaults:
      bruteForceProtected: "true"
    checks:
      - key: bruteForceProtected
        equals: "true"
    message: "Turn the brute force protection on: without it, passwords can be guessed."

  - id: realm.brute-force.failure-factor
    element: realm
    when:
      checks:
        - key: bruteForceProtected
          equals: "true"
    defaults:
      failureFactor: "5"
    checks:
      - key: failureFactor
        at-most: 10
    severity: advice
    message: "Lock an account after at most 10 failed logins (Keycloak's default is 30)."

  - id: realm.password-policy
    element: realm
    defaults:
      passwordPolicy: "length(12) and upperCase(1) and lowerCase(1) and digits(1) and specialChars(1) and notUsername(undefined) and notEmail(undefined) and passwordHistory(3)"
    checks:
      - key: passwordPolicy
        matches: '.*\blength\((1[2-9]|[2-9][0-9]|[1-9][0-9]{2,})\).*'
      - key: passwordPolicy
        matches: '.*\bupperCase\([1-9][0-9]*\).*'
      - key: passwordPolicy
        matches: '.*\blowerCase\([1-9][0-9]*\).*'
      - key: passwordPolicy
        matches: '.*\bdigits\([1-9][0-9]*\).*'
      - key: passwordPolicy
        matches: '.*\bspecialChars\([1-9][0-9]*\).*'
      - key: passwordPolicy
        matches: '.*\bnotUsername\b.*'
      - key: passwordPolicy
        matches: '.*\bnotEmail\b.*'
      - key: passwordPolicy
        matches: '.*\bpasswordHistory\(([3-9]|[1-9][0-9]+)\).*'
    severity: advice
    message: "Require passwords of at least 12 characters with upper and lower case letters, digits and special characters, different from the username, the email and the last 3 passwords."

  - id: realm.access-token-lifespan
    element: realm
    when:
      checks:
        - key: accessTokenLifespan
          present: true
    checks:
      - key: accessTokenLifespan
        at-most: 300
    severity: advice
    message: "Keep access tokens short-lived: at most 300 seconds."

  - id: realm.sso-session-idle
    element: realm
    when:
      checks:
        - key: ssoSessionIdleTimeout
          present: true
    checks:
      - key: ssoSessionIdleTimeout
        at-most: 1800
    severity: advice
    message: "End an idle session after at most 1800 seconds."

  - id: realm.sso-session-max
    element: realm
    when:
      checks:
        - key: ssoSessionMaxLifespan
          present: true
    checks:
      - key: ssoSessionMaxLifespan
        at-most: 36000
    severity: advice
    message: "End a session after at most 36000 seconds (10 hours)."

  - id: realm.refresh-token-rotation
    element: realm
    defaults:
      revokeRefreshToken: "true"
    checks:
      - key: revokeRefreshToken
        equals: "true"
    severity: advice
    message: "Revoke refresh tokens on use: a stolen refresh token then works at most once."

  - id: realm.offline-session-lifespan
    element: realm
    defaults:
      offlineSessionMaxLifespanEnabled: "true"
    checks:
      - key: offlineSessionMaxLifespanEnabled
        equals: "true"
    severity: advice
    message: "Bound the lifespan of offline sessions: otherwise an offline token never expires."

  - id: realm.security-headers.x-frame-options
    element: realm
    when:
      checks:
        - key: browserSecurityHeaders.xFrameOptions
          present: true
    checks:
      - key: browserSecurityHeaders.xFrameOptions
        one-of: [DENY, SAMEORIGIN]
    severity: advice
    message: "X-Frame-Options must be DENY or SAMEORIGIN, so that the login pages cannot be framed."

  - id: realm.security-headers.content-security-policy
    element: realm
    when:
      checks:
        - key: browserSecurityHeaders.contentSecurityPolicy
          present: true
    checks:
      - key: browserSecurityHeaders.contentSecurityPolicy
        matches: '.*\bframe-ancestors\b.*'
    severity: advice
    message: "The Content-Security-Policy must set frame-ancestors, so that the login pages cannot be framed."

  - id: realm.security-headers.strict-transport-security
    element: realm
    when:
      checks:
        - key: browserSecurityHeaders.strictTransportSecurity
          present: true
    checks:
      - key: browserSecurityHeaders.strictTransportSecurity
        matches: '.*\bmax-age=[1-9][0-9]*.*'
    severity: advice
    message: "Strict-Transport-Security must set a positive max-age, so that browsers keep to https."

  - id: realm.events
    element: realm
    defaults:
      eventsEnabled: "true"
      adminEventsEnabled: "true"
    checks:
      - key: eventsEnabled
        equals: "true"
      - key: adminEventsEnabled
        equals: "true"
    severity: advice
    message: "Record login and admin events, to investigate an incident."

  - id: realm.registration.off
    element: realm
    checks:
      - key: registrationAllowed
        not-one-of: ["true"]
    severity: advice
    message: "Open registration lets anyone create an account. Turn it on only when the realm needs it."

  - id: realm.duplicate-emails.off
    element: realm
    checks:
      - key: duplicateEmailsAllowed
        not-one-of: ["true"]
    severity: advice
    message: "Duplicate emails make an email ambiguous for login and password reset."

  - id: realm.default-scopes.no-offline-or-web-origins
    element: realm
    defaults:
      defaultDefaultClientScopes: [role_list, saml_organization, profile, email, roles, acr, basic]
      defaultOptionalClientScopes: [address, phone, microprofile-jwt, organization]
    checks:
      - key: defaultDefaultClientScopes
        present: true
      - key: defaultDefaultClientScopes
        not-one-of: [offline_access, web-origins]
      - key: defaultOptionalClientScopes
        present: true
      - key: defaultOptionalClientScopes
        not-one-of: [offline_access, web-origins]
    message: "Write the default client scopes of the realm without offline_access and web-origins: otherwise Keycloak gives them to every new client."
```

- **Comportement attendu** : un realm qui n'écrit pas une clé au défaut conforme (`sslRequired`, durées, en-têtes, inscription, e-mails) n'est pas signalé ; une clé au défaut non conforme (force brute, rotation, sessions hors ligne, événements, politique de mots de passe, scopes par défaut) doit être écrite, et `realm create` l'écrit ; un realm existant qui ne l'écrit pas est signalé à l'ouverture (`still to fix` pour `required`, avertissement pour `advice`), jamais bloqué. Une valeur variabilisée n'est pas jugée.
- **Vue du realm** : les clés de premier niveau de tous les fichiers du dossier, hors listes d'éléments (ADR-009) ; `browserSecurityHeaders` est un objet aplati en `browserSecurityHeaders.xFrameOptions`… — à vérifier en premier (si l'objet n'est pas aplati, adapter la vue du realm comme celle des clients, et le dire).
- **Valeurs écrites** : les scopes par défaut sont les listes de la référence 26.5.3 sans `offline_access` ni `web-origins` ; `failureFactor` est écrit comme nombre ; tout s'importe dans Keycloak 26.5.3 et le dry-run suivant est vide.
- **Tests existants** : un test qui affirme le contenu exact d'un `00-realm` créé par le shell change (nouveaux défauts) ; le mettre à jour en le citant. Les scénarios du sample qui créent un realm par le shell (10, 13, 15) doivent rester verts.
- **Documentation** : `documentation/shell/rules.md` (tableau des règles du realm : identifiant, gravité, défaut ; la règle « clé absente » selon le défaut de Keycloak ; la ligne de l'US-009-02 sur les scopes par défaut du realm devient : `realm create` écrit des listes sans `offline_access` ni `web-origins`, et un realm existant est signalé), `CHANGELOG.md`, et l'ADR-011 (identifiants découpés).

## Points de revue

1. **Un realm créé par le shell** n'a aucun constat de règle, s'importe dans Keycloak 26.5.3, et un dry-run juste après est vide → tâche 2.
2. **Un realm qui n'écrit rien d'autre que `realm`** est signalé seulement pour les clés au défaut non conforme (force brute, rotation, sessions hors ligne, événements, politique, scopes), jamais pour `sslRequired`, les durées, les en-têtes, l'inscription ou les e-mails → tâches 1 et 2.
3. **La politique de mots de passe** : la politique par défaut passe ; `length(8)`, l'absence de `notEmail`, `passwordHistory(2)` sont signalés → tâche 1.
4. **Les seuils** : `failureFactor: 10` passe, `11` est signalé ; sans protection contre la force brute, `failureFactor` n'est pas jugé ; `accessTokenLifespan: 300` passe, `301` est signalé → tâche 1.
5. **Les scopes par défaut** existent tous dans Keycloak 26.5.3 (l'import ne casse pas) → tâche 2.

---

### Task 1: les règles du realm et leurs tests unitaires

**Fichiers :**
- Modifier : `src/main/resources/rules/base-rules.yaml`, `documentation/shell/rules.md`, `CHANGELOG.md`, `documentation/architecture/ADR-011-regles-de-durcissement.md` (identifiants découpés, en français), et la vue du realm (`KeyViews` ou équivalent) seulement si `browserSecurityHeaders` n'est pas aplati.
- Tests : `BaseRealmRulesTest.java` (nouveau, sur la vraie ressource `base-rules.yaml`, comme `BaseClientRulesTest`) ; `RuleFileReaderTest` (nombre de règles de base).

**Interfaces :**
- Produit : les règles des contraintes globales, chargées comme règles de base.

- [ ] **Étape 1 : tests qui échouent** : pour chaque règle, un cas conforme et un cas non conforme (identifiant et gravité attendus), plus `anEmptyRealmIsReportedOnlyForTheNonCompliantDefaults` (point de revue 2), `thePasswordPolicy` (point de revue 3), `theThresholds` (point de revue 4), `defaultsAtRealmCreation` (`RuleEngine.defaults(REALM, …)` donne toutes les valeurs des contraintes globales, et le realm avec ces valeurs n'a aucun constat).
- [ ] **Étape 2 : lancer** `./mvnw -B -q test -Dtest='BaseRealmRulesTest' -Djacoco.skip=true` → échec.
- [ ] **Étape 3 : ajouter les règles**, mettre à jour l'ADR-011, documenter (anglais) dans `rules.md`, le `CHANGELOG`.
- [ ] **Étape 4 : relancer** les tests de `domain.definition.rules`, `infrastructure.source.rules`, `application.definition` (`CreateRealmTest` et les tests qui créent un realm), `ArchitectureTest` ; mettre à jour les tests qui affirment le contenu exact d'un `00-realm` créé, en les citant → verts.
- [ ] **Étape 5 : commit** `feat(shell): built-in hardening rules for the realm`.

### Task 2: de bout en bout dans le shell et dans Keycloak

**Fichiers :**
- Tests : `RealmRulesIT.java` (shell en mode script), `RealmRulesKeycloakIT.java` (Keycloak 26.5.3) ; mises à jour des IT du shell qui affirment le contenu d'un `00-realm` créé.

**Interfaces :**
- Consomme : les règles de la tâche 1.

- [ ] **Étape 1 : tests** — `RealmRulesIT` : `aCreatedRealmHasNoFinding` (`realm create` puis `realm open` : aucun constat du realm), `aMinimalRealmIsReportedForTheNonCompliantDefaultsOnly` (un `00-realm.yaml` écrit à la main avec seulement `realm` et `enabled` : `realm open` liste les constats attendus et rien sur `sslRequired`, les durées, les en-têtes), `aRealmWithWeakSettingsIsReported` (`sslRequired: none`, `failureFactor: 30` avec la protection active, `accessTokenLifespan: 3600`, `registrationAllowed: true`) ; `RealmRulesKeycloakIT` : `aCreatedRealmImportsWithoutChange` (realm créé par le shell en mode script, un client `spa` ajouté, import → code `0` ; Keycloak a la protection contre la force brute, `failureFactor` 5, la politique de mots de passe, la rotation, les événements et des scopes par défaut sans `offline_access` ni `web-origins` ; un client créé ensuite par l'API n'a ni `offline_access` ni `web-origins` dans ses scopes ; dry-run → `Dry run: no change pending.`).
- [ ] **Étape 2 : lancer** `RealmRulesIT`, puis `RealmRulesKeycloakIT` (Docker) → corriger les règles ou les valeurs écrites selon ce que montrent les tests (sans affaiblir une assertion).
- [ ] **Étape 3 : relancer** les tests du shell, les IT existantes du shell qui créent un realm, `ArchitectureTest` → verts ; construire le JAR et lancer `./sample/scripts/run-all.sh` (les scénarios 10, 13 et 15 créent un realm par le shell) → vert.
- [ ] **Étape 4 : commit** `test(shell): realm hardening rules end to end, with Keycloak`.

Fin de story : « Réalisé » de l'US-009-03, `TASKS.md`, revue finale, `./mvnw -B verify` avec Docker, `./sample/scripts/run-all.sh`, fusion, push sur les remotes du projet.
