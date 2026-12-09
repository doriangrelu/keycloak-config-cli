# US-011-04 — Les URL d'un client, avec des variables proposées — plan d'implémentation

> **Pour les agents :** exécution avec superpowers:executing-plans (ou subagent-driven-development), tâche par tâche, cases `- [ ]`.

**But :** `client create` propose l'URL d'une application web parmi les variables d'URL du realm, une nouvelle variable ou une valeur, et en déduit `rootUrl`, `baseUrl`, redirect URIs, post logout redirect URIs et web origins ; `client edit` gère ces URL et celles de déconnexion et d'administration.

**Architecture :** le domaine gagne `ClientUrls` (les URL d'un client), composant de `ClientDefinition`, lu et écrit par `ClientKeys` ; l'application gagne `ClientUrlChoices` (la liste proposée pour l'URL) et étend `CreateClient`, `EditClient` et `ClientAnswers` ; le shell ajoute les options de `client create` et `client edit`.

**Pile :** Java 25, Spring Shell 4, JUnit 5, AssertJ.

**Spec :** [ADR-013 §4](../ADR-013-ergonomie-du-shell.md), [EPIC-011, US-011-04](../epics/EPIC-011-ergonomie-du-shell.md).

## Contraintes globales

- Champs Keycloak : `rootUrl`, `baseUrl`, `adminUrl` (premier niveau) ; attributs `post.logout.redirect.uris` (valeurs séparées par `##`), `frontchannel.logout.url`, `backchannel.logout.url` ; `frontchannelLogout: true` est posé quand une URL de déconnexion front-channel est écrite.
- Variable nouvelle : parties littérales de l'id en camel case suivies de `Url` (`shop-web` → `{{shopWebUrl}}`, `{{env}}-web` → `{{webUrl}}`), suffixe numéroté (`shopWebUrl2`) si le nom est déjà une variable du realm (`SecretVariableNames.unique`).
- Variables proposées : celles qui **commencent** une valeur `rootUrl`, `baseUrl`, `redirectUris`, `webOrigins` ou `post.logout.redirect.uris` d'un client du realm ; `{{shopUrl}}/x` et `{{shopUrl:https://shop.example.org}}` comptent pour `shopUrl` ; triées par nom, sans doublon ; proposées sous la forme `{{nom}}`.
- Textes des questions : `Application URL` (liste), `Root URL`, `Base URL`, `Redirect URIs`, `Post logout redirect URIs`, `Web origins`, `Front-channel logout URL`, `Back-channel logout URL`, `Admin URL`.
- Choix de la liste `Application URL` : une variable existante (libellé `{{shopUrl}}`, détail `a variable of the realm`), la nouvelle variable (libellé `{{shopWebUrl}}`, détail `a new variable, given at import`, proposée par défaut), `Another value` (détail `typed now: a URL, or a value with variables`), suivie de la question libre `Application URL`.
- Valeurs proposées à la création : `Root URL` = l'URL, `Base URL` = `/`, `Redirect URIs` = `<url>/*`, `Post logout redirect URIs` = `<url>/*`, `Web origins` = l'URL pour un SPA, rien sinon.
- Mode script inchangé : sans `--url` et avec `--redirect-uris` et `--web-origins`, l'URL n'est pas demandée, `rootUrl`, `baseUrl` et les post logout redirect URIs ne sont pas écrits (sauf options), rien n'échoue. Avec `--url`, les valeurs proposées sont prises.
- Nouvelles options : `--root-url`, `--post-logout-redirect-uris` (création et édition) ; `--base-url`, `--frontchannel-logout-url`, `--backchannel-logout-url`, `--admin-url` (édition). `none` vide une liste ; une valeur optionnelle se retire par `-` à la question.
- Édition : la question `Remove its redirect URIs and web origins? A service or an API logs nobody in through a browser` (réponse par défaut **non**) remplace les questions des URI pour une API ou un service qui en a ; `--redirect-uris=none` les retire en script.
- Les règles de durcissement s'appliquent sans changement.

## Points de revue

- Un realm sans aucune variable d'URL : la liste ne propose que la nouvelle variable et `Another value`.
- Le nom proposé est déjà une variable du realm (`shopWebUrl` utilisée ailleurs) : `shopWebUrl2`.
- `client edit` d'un client personnalisé (`CUSTOM`) : ses URL restent telles quelles, aucune question nouvelle.
- `client edit` qui retire l'URL front-channel (`-`) : l'attribut disparaît, `frontchannelLogout` reste tel qu'il est.
- Un fichier existant avec des post logout redirect URIs `a##b` : relues en deux valeurs, réécrites à l'identique.

---

### Task 1 : les URL d'un client dans le modèle et les fichiers

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/domain/definition/ClientUrls.java`
- Modifier : `domain/definition/ClientDefinition.java`, `domain/definition/SecretVariableNames.java`, `infrastructure/source/definition/ClientKeys.java`
- Tests : `src/test/java/.../domain/definition/ClientUrlsTest.java`, `SecretVariableNamesTest`, le test de `ClientKeys` (ou `RealmDefinitionFilesTest`/`SaveTest` s'il n'existe pas de test dédié)

**Interfaces :**
- Produit : `record ClientUrls(Optional<TemplatedValue> rootUrl, Optional<TemplatedValue> baseUrl, Optional<TemplatedValue> adminUrl, List<TemplatedValue> postLogoutRedirectUris, Optional<TemplatedValue> frontchannelLogoutUrl, Optional<TemplatedValue> backchannelLogoutUrl)` avec `static ClientUrls none()` ; `ClientDefinition` gagne le composant final `ClientUrls urls` et garde son constructeur à 8 arguments (`ClientUrls.none()`) ; `SecretVariableNames.clientUrl(String clientId)`.

- [ ] Tests rouges : `clientUrl` (`shop-web` → `shopWebUrl`, `{{env}}-web` → `webUrl`, `{{env}}` → `clientUrl`) ; lecture d'un client avec `rootUrl`, `baseUrl`, `adminUrl` et les trois attributs (`a##b` → deux valeurs) ; écriture : chaque champ posé ou retiré, `frontchannelLogout: true` posé avec l'URL front-channel, les autres clés et attributs gardés, une relecture-réécriture inchangée.
- [ ] Implémentation ; `ClientKeys.write` écrit les attributs du map puis les trois attributs des URL (posés ou retirés).
- [ ] `./mvnw -B -q test -Dtest='ClientUrlsTest,SecretVariableNamesTest,RealmDefinitionFilesTest,SaveTest,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): the URLs of a client in the definition files`.

### Task 2 : la création d'un client

**Fichiers :**
- Créer : `application/definition/ClientUrlChoices.java`
- Modifier : `application/definition/ClientAnswers.java`, `CreateClient.java`
- Tests : `ClientUrlChoicesTest`, `CreateClientTest`

**Interfaces :**
- Consomme : `ClientUrls`, `SecretVariableNames.clientUrl`, `SecretVariableNames.unique`.
- Produit : `ClientUrlChoices.of(RealmDefinition realm, Set<String> realmVariables, TemplatedValue clientId) : List<Choice<Optional<TemplatedValue>>>` (vide = `Another value`), `ClientUrlChoices.proposed(...)` = la nouvelle variable ; `ClientAnswers` gagne `Optional<TemplatedValue> rootUrl, baseUrl, adminUrl, frontchannelLogoutUrl, backchannelLogoutUrl` et `Optional<List<TemplatedValue>> postLogoutRedirectUris`, avec un constructeur à 9 arguments conservé.
- Les variables du realm viennent de `Variables.of(definitions.sources(folder))`.

- [ ] Tests rouges : la liste (variables qui commencent une URL, avec ou sans défaut, triées, sans doublon ; une variable au milieu d'une valeur n'est pas proposée ; nom pris → suffixe) ; `CreateClient` d'un SPA : choix d'une variable existante → `rootUrl` `{{shopUrl}}`, `baseUrl` `/`, redirect et post logout `{{shopUrl}}/*`, web origins `{{shopUrl}}` ; choix `Another value` → la valeur saisie ; une application avec serveur n'a pas de web origins proposées ; un service ou une API : aucune question d'URL ; script avec `--redirect-uris` et `--web-origins` sans `--url` : aucune URL demandée, ni `rootUrl` ni `baseUrl` écrits.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='ClientUrlChoicesTest,CreateClientTest,ClientAnswers*'` vert.
- [ ] Commit `feat(shell): client create proposes the URL of the application from the variables of the realm`.

### Task 3 : l'édition d'un client

**Fichiers :** modifier `application/definition/EditClient.java` ; tests `EditClientTest`.

- [ ] Tests rouges : SPA → `Root URL`, `Base URL`, `Post logout redirect URIs`, `Front-channel logout URL` proposés avec leur valeur actuelle, ni back-channel ni admin ; application avec serveur → les six ; API avec redirect URIs → question de retrait, défaut non garde, oui retire ; `--redirect-uris=none` retire sans question ; client `CUSTOM` → URL inchangées, aucune question nouvelle ; réponse `-` sur front-channel → retirée.
- [ ] Implémentation (les valeurs données par `ClientAnswers` ne sont pas demandées).
- [ ] `./mvnw -B -q test -Dtest='EditClientTest'` vert.
- [ ] Commit `feat(shell): client edit asks the URLs of a client and removes the URIs of an API`.

### Task 4 : options du shell, documentation, sample

**Fichiers :** `infrastructure/cli/shell/ClientCommands.java` et ses tests (`ClientCommandsIT` ou équivalent) ; `documentation/reference/shell-commands.md`, `documentation/getting-started/shell-basics.md` (exemple de `client create`), `CHANGELOG.md` (`Unreleased`, Added) ; un contrôle ajouté au scénario shell du sample qui crée un client avec `--url` (ou un nouveau scénario `21-shell-client-urls.sh` inscrit dans `run-all.sh`).

- [ ] Tests rouges : `client create --url https://shop.example.org --type spa ...` en script écrit `rootUrl`, `baseUrl`, post logout ; `client edit x --frontchannel-logout-url ... --admin-url ...` écrit les valeurs et `frontchannelLogout: true`.
- [ ] Options et documentation.
- [ ] Tests ciblés verts, puis `./mvnw -B verify` (seules les 20 erreurs MockServer connues) et `./sample/scripts/run-all.sh`.
- [ ] Commits `feat(shell): options for the URLs of a client`, `docs(shell): the URLs of a client`.
