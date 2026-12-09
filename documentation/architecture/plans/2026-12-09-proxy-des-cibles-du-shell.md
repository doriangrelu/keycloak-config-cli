# Proxy des cibles du shell — plan d'implémentation

> **Pour les agents :** exécution avec superpowers:executing-plans, tâche par tâche, cases `- [ ]`.

**But :** une cible du shell passe par le même proxy que l'import (`keycloak.http-proxy`, `KEYCLOAK_HTTPPROXY`), et peut le remplacer par son propre proxy ou s'en passer dans `kcc-targets.yaml`.

**Architecture :** `Target` gagne un champ facultatif `httpProxy` (texte : une URL ou `none`) ; `TargetsFile` lit et valide le champ `http-proxy` ; `ChildContextKeycloakConnector` lit le proxy de l'application dans son environnement et le passe à `TargetConnectionConfiguration.propertiesOf`, qui pose `keycloak.http-proxy` dans le contexte de la cible.

**Pile :** Java 25, Spring Boot 4, SnakeYAML, Resteasy (client Keycloak), JUnit 5, AssertJ.

**Spec :** conception validée par l'utilisateur le 2026-12-09 (conversation) :

1. Par défaut, une cible reprend `keycloak.http-proxy` de l'application, sous toutes ses formes (`--keycloak.http-proxy`, `KEYCLOAK_HTTPPROXY`).
2. `http-proxy` dans une cible de `kcc-targets.yaml` l'emporte : une URL `scheme://hôte:port`, ou `none` pour joindre le serveur sans le proxy de l'application.
3. Une valeur invalide est refusée avec le code `2`, le message nomme la cible et le champ.
4. Amende la décision « pas de proxy pour une cible » de l'EPIC-008.

## Contraintes globales

- Message d'erreur exact : `kcc-targets.yaml: target '<nom>': 'http-proxy' must be a URL such as http://proxy.example.org:3128, or none, not '<valeur>'`.
- URL acceptée : schéma `http` ou `https`, hôte présent, port présent (le client Resteasy lit `URL.getPort()`).
- `none` pose `keycloak.http-proxy` vide dans le contexte de la cible : le repli existant sur `-Dhttp.proxyHost` / `-Dhttp.proxyPort` reste inchangé.
- Les autres réglages `keycloak.*` de l'application n'atteignent toujours pas une cible.
- Aucun secret dans les messages ; exemples avec `example.org`.

## Points de revue

- Un proxy de l'application donné par variable d'environnement (`KEYCLOAK_HTTPPROXY`) est repris comme `--keycloak.http-proxy` : test du connecteur.
- `none` avec un proxy d'application injoignable : la cible joint le serveur en direct, test du connecteur.
- Une URL de proxy sans port (`http://proxy.example.org`) est refusée à la lecture du fichier et non à la connexion.
- Un `http-proxy` vide (`http-proxy:`) vaut absence du champ : la cible reprend le proxy de l'application.
- Les tests qui vérifiaient l'absence de proxy dans une cible ne posent plus de proxy injoignable dans l'environnement principal.

---

### Task 1 : le champ `http-proxy` d'une cible

**Fichiers :**
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/domain/definition/Target.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/targets/TargetsFile.java`
- Tests : `src/test/java/.../infrastructure/source/targets/TargetsFileTest.java`

**Interfaces :**
- Produit : composant `Optional<String> httpProxy` en dernier dans `Target`, constructeur à 8 arguments conservé (proxy vide) ; constante `Target.NO_PROXY = "none"`.

- [ ] Tests (rouges) : `aTargetHasItsOwnProxy` (`http-proxy: http://proxy.example.org:3128` → `Optional.of(...)`), `noneIsKept` (`none` → `Optional.of("none")`), `withoutHttpProxyTheTargetHasNone` (champ absent → vide), `anInvalidProxyNamesTheTargetAndTheField` (`proxy.example.org:3128`, `http://proxy.example.org`, `ftp://proxy.example.org:21` → message exact ci-dessus).
- [ ] `Target` : nouveau composant, constructeur compatible, javadoc.
- [ ] `TargetsFile` : `http-proxy` dans `FIELDS`, méthode `httpProxy(fields, where)` (validation par `java.net.URI`).
- [ ] Tests verts : `./mvnw -B -q test -Dtest='TargetsFileTest,TargetTest'`.
- [ ] Commit `feat(shell): an http-proxy field for a target of kcc-targets.yaml`.

### Task 2 : le proxy dans le contexte d'une cible

**Fichiers :**
- Modifier : `.../infrastructure/keycloak/connection/ChildContextKeycloakConnector.java`, `TargetConnectionConfiguration.java`
- Modifier : `src/test/java/.../test/util/StubKeycloak.java` (une requête en forme absolue, envoyée à un proxy, est routée par son chemin ; `proxiedHosts()` liste les hôtes demandés ainsi)
- Tests : `.../keycloak/connection/ChildContextKeycloakConnectorTest.java`

**Interfaces :**
- Consomme : `Target.httpProxy()`, `Target.NO_PROXY`.
- Produit : `TargetConnectionConfiguration.propertiesOf(Target target, String secret, Optional<String> applicationProxy)`.

- [ ] Tests (rouges), le stub servant de proxy, la cible sur `http://keycloak.example.org` :
  - `aTargetGoesThroughTheProxyOfTheApplication` (`keycloak.http-proxy` = stub) : connexion réussie, `proxiedHosts()` contient `keycloak.example.org`.
  - `aTargetGoesThroughTheProxyGivenByAnEnvironmentVariable` (`KEYCLOAK_HTTPPROXY` = stub) : idem.
  - `theProxyOfATargetWinsOverTheOneOfTheApplication` (application `http://localhost:2`, cible = stub) : connexion réussie.
  - `aTargetWithoutProxyReachesTheServerDirectly` (application `http://localhost:2`, cible `none`, url = stub) : connexion réussie.
- [ ] Les tests existants retirent `keycloak.http-proxy` / `KEYCLOAK_HTTPPROXY` de l'environnement principal et n'affirment plus l'absence de proxy.
- [ ] Implémentation : le connecteur lit `mainEnvironment.getProperty("keycloak.http-proxy")` ; `propertiesOf` pose la valeur de la cible, sinon celle de l'application, `""` pour `none`.
- [ ] Tests verts : `./mvnw -B -q test -Dtest='ChildContextKeycloakConnectorTest,TargetsFileTest'`.
- [ ] Commit `fix(shell): a target goes through the proxy of keycloak.http-proxy or its own`.

### Task 3 : documentation

**Fichiers :** `documentation/shell/README.md` (champ `http-proxy` du fichier des cibles, phrase « A target does not use `keycloak.http-proxy` » remplacée), `CHANGELOG.md` (`Unreleased`, Fixed), `documentation/architecture/epics/EPIC-008-shell-connecte.md` (amendement daté).

- [ ] Rédaction, commit `docs(shell): the proxy of a target`.
- [ ] `./mvnw -B verify` (seules les 20 erreurs MockServer connues sous Windows).
