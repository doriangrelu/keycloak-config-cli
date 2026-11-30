# Correctifs : protocole par défaut des client scopes et mappers, flux par défaut des règles — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:executing-plans (trois correctifs courts, exécutés en séquence dans la session) ; chaque correctif suit superpowers:test-driven-development. Les étapes utilisent des cases à cocher (`- [ ]`).

**Objectif :** corriger trois défauts relevés pendant US-008-05 (`diff`), indépendants du shell connecté :

1. un client scope écrit sans `protocol` fait échouer l'import (HTTP 400, « Unexpected protocol ») ;
2. un protocol mapper de client écrit sans `protocol` fait échouer l'import ;
3. les règles du shell (`ClientFlows.KEYCLOAK_DEFAULTS`) supposent `directAccessGrantsEnabled: true` pour un client qui n'écrit pas la clé, alors que Keycloak (API d'administration et toutes les baselines, 19.0.3 à 26.5.3) la met à `false`.

**Architecture :** dans le modèle, un champ `null` d'une ressource désirée signifie « non précisé, garder la valeur actuelle ». Le protocole par défaut n'a donc de sens qu'à la **création** : un client scope créé sans protocole prend `openid-connect` (défaut de Keycloak) ; un mapper créé sans protocole prend le protocole de son client scope ou de son client (`openid-connect` quand il n'est pas écrit). Une ressource existante garde son protocole. La règle vit dans le domaine (`ClientScope`, `Client`, `ProtocolMapper`), les passerelles n'ont rien à décider.

**Branche :** `fix/missing-protocol-and-flow-defaults`. Commits au nom de `Dorian GRELU <doriangrelu839@gmail.com>`, avec la ligne `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Contraintes globales

- Licence en tête des nouveaux fichiers Java, `spotless:apply`, anglais pour le code et la doc utilisateur, français pour ce plan, aucune mention d'organisation.
- Les tests existants restent verts sans être affaiblis ; seul `ApplicationTypeTest.anyOtherCombinationIsCustom`, qui fixe le défaut erroné, change.
- Fin : `./mvnw -B verify` avec Docker (hors les 20 erreurs MockServer connues sous Windows), `./sample/scripts/run-all.sh` vert, `CHANGELOG.md` (`Unreleased`), fusion dans `main`, push après accord de l'utilisateur.

## Points de revue

- Un client scope ou un mapper **existant** sans protocole dans les fichiers garde son protocole (pas de passage forcé à `openid-connect` d'un scope SAML).
- Une seconde importation des mêmes fichiers ne planifie rien.
- Conséquence du correctif 3 : un client sans aucune clé de flux est déduit `web-application` (et non plus `custom`) ; `client set --type web-application` n'écrit plus `directAccessGrantsEnabled: false`, devenu la valeur par défaut.

## Tâche 1 — client scope sans protocole

- [x] IT `service/ImportMissingProtocolIT` (fichiers `import-files/missing-protocol/`) : création d'un client scope et de son mapper sans protocole, réimport sans changement planifié. Constater l'échec (HTTP 400).
- [x] Test unitaire `ClientScopeTest` : `forCreation()` complète le protocole (`openid-connect`) et celui des mappers (protocole du scope) ; `mergedWith` donne au mapper ajouté le protocole du scope.
- [x] `ClientScope.forCreation()`, appelé par `ClientScopeReconciler.create` ; `mergedWith` complète les nouveaux mappers.
- [x] Commit commun aux tâches 1 et 2 (le même IT les couvre) : `fix(import): give a protocol to client scopes and protocol mappers written without one`.

## Tâche 2 — protocol mapper de client sans protocole

- [x] Même IT : client créé avec un mapper sans protocole, mapper ajouté à un client existant, réimport sans changement. Constater l'échec.
- [x] Test unitaire `ClientTest` : `forCreation()` et `mergedWith` complètent le protocole des mappers avec celui du client.
- [x] `Client.forCreation()`, appelé par `ClientReconciler.create` ; `mergedWith` complète les nouveaux mappers.
- [x] Constat : sans le correctif, la création du client répond HTTP 500, puis 409 « Duplicate resource » aux imports suivants (client resté à moitié créé).

## Tâche 3 — `directAccessGrantsEnabled` par défaut

- [x] Tests : `ApplicationTypeTest` (les défauts de Keycloak sont ceux d'une `web-application`), `ClientFlowsTest`/`KeyViewsTest`/`SaveTest` selon ce qui fixe la valeur par défaut. Constater l'échec.
- [x] `ClientFlows.KEYCLOAK_DEFAULTS = (false, true, false, false, false)`.
- [x] Vérifier `rules/base-rules.yaml` et `documentation/shell/` (valeur effective des flux).
- [x] Commit `fix(shell): a client that does not write directAccessGrantsEnabled does not allow the password grant`.

## Tâche 4 — documentation et vérification

- [x] `documentation/configuration/client-scopes.md`, `clients.md` (protocole par défaut), `documentation/shell/rules.md` (défauts des flux), `CHANGELOG.md`.
- [x] `./mvnw -B verify`, `./sample/scripts/run-all.sh`.
- [x] Commit `docs: default protocol of client scopes and mappers, default flows of the rules`.

## Réalisé

- `ImportMissingProtocolIT` (5 tests) : en échec avant correctif (HTTP 400 pour le scope ; HTTP 500 puis 409 pour le client), vert après.
- `ApplicationTypeTest`, `KeyViewsTest`, `SaveTest` : en échec avec l'ancien défaut, verts avec `directAccessGrants=false`.
- `./mvnw -B verify` : 1049 tests unitaires verts ; 612 IT, seules les 20 erreurs MockServer connues sous Windows (`ImportFileReaderIT`, `CookieMockIT`). `./sample/scripts/run-all.sh` : 106 vérifications passées.
