# ADR-011 — Règles de durcissement intégrées

## Statut

Accepté le 02/12/2026. Complète l'[ADR-009](ADR-009-regles-de-configuration.md) (formalisme des règles, désactivation explicite) en livrant les règles de durcissement que l'ADR annonçait, et en étendant le formalisme là où elles l'exigent.

## Contexte

Le shell applique aujourd'hui six règles intégrées : PKCE pour une SPA, pas d'URI de redirection `*`, et quatre règles de cohérence (identifiants uniques, rôles d'un groupe définis). Les bonnes pratiques de sécurité de Keycloak et d'OAuth 2.1 vont bien au-delà, et l'utilisateur veut que le shell les applique à tous, par défaut.

Ces règles sont **générales** : elles viennent d'OAuth 2.1, des guides de sécurité de Keycloak et de l'OWASP, pas d'une organisation. Une règle propre à une organisation reste dans son fichier `shell.rules`, hors du dépôt.

Valeurs par défaut de Keycloak 26.5.3 (realm de référence) qui comptent pour ces règles :

| Clé | Défaut | Conforme |
|---|---|---|
| `sslRequired` | `external` | oui |
| `accessTokenLifespan` / `ssoSessionIdleTimeout` / `ssoSessionMaxLifespan` | 300 / 1800 / 36000 s | oui |
| `registrationAllowed`, `duplicateEmailsAllowed` | `false` | oui |
| `browserSecurityHeaders` | `xFrameOptions: SAMEORIGIN`, CSP `frame-ancestors 'self'`, HSTS | oui |
| `bruteForceProtected` (`failureFactor` 30) | `false` | non |
| `revokeRefreshToken`, `offlineSessionMaxLifespanEnabled` | `false` | non |
| `eventsEnabled`, `adminEventsEnabled` | `false` | non |
| `passwordPolicy` | aucune | non |
| `defaultDefaultClientScopes` / `defaultOptionalClientScopes` | contiennent `web-origins` / `offline_access` | non |

## Décision

### Des règles intégrées, actives pour tous (option A, choisie par l'utilisateur)

Les règles rejoignent les règles de base de l'outil (`rules/base-rules.yaml`, et une règle Java pour le rôle par défaut). Une organisation qui a besoin d'un écart désactive la règle dans son fichier `shell.rules`, avec une raison, visible à chaque ouverture de realm (ADR-009). Rien ne bloque l'existant : une règle `required` ne refuse que ce qu'un changement introduit ; un défaut déjà présent dans un fichier est signalé à l'ouverture du realm (`Rule findings:`) et rappelé (`still to fix`) à l'écriture.

Options écartées : un profil optionnel activé par une propriété (qui ne l'active pas n'a aucune protection, le cas le plus fréquent) ; des règles données seulement en exemple dans la documentation (personne ne les aurait).

### Les règles

Identifiants préfixés par l'élément (convention de l'ADR-009). Gravité : `required` refuse, `advice` avertit.

**Clients**

| Id | Règle | Gravité | Défaut posé à la création |
|---|---|---|---|
| `client.implicit-flow.off` | `implicitFlowEnabled` faux (retiré par OAuth 2.1) | required | — (le shell ne l'active jamais) |
| `client.password-grant.off` | `directAccessGrantsEnabled` faux (retiré par OAuth 2.1) | required | — |
| `client.web-application.pkce` | PKCE `S256` aussi pour une application web confidentielle | advice | `S256` |
| `client.redirect-uris.no-wildcard-host` | aucun joker dans le nom d'hôte d'une URI de redirection (`https://*.example.org/…`) ; un `/*` en fin de chemin **reste permis** (décision de l'utilisateur : encore utilisé pour des raisons techniques) | required | — |
| `client.redirect-uris.https` | URI de redirection en `https`, sauf `localhost`, `127.0.0.1` et les schémas d'applications mobiles (`com.example.app:/…`) | required | — |
| `client.web-origins.no-wildcard` | pas de `*` dans `webOrigins` (`+` permis) | required | — |
| `client.post-logout-redirect-uris.no-wildcard` | pas de `*` dans `attributes."post.logout.redirect.uris"` (une seule chaîne, séparateur `##`) | required | — |
| `client.full-scope.off` | `fullScopeAllowed` faux : le jeton ne porte que les rôles utiles | advice | `false` |
| `client.device-and-ciba-grants.off` | grants device (`oauth2.device.authorization.grant.enabled`) et CIBA (`oidc.ciba.grant.enabled`) désactivés | advice | — |
| `client.lightweight-access-token` | `attributes."client.use.lightweight.access.token.enabled"` vrai : le jeton d'accès ne porte que l'essentiel (demande de l'utilisateur) | required | `true` |
| `client.scopes.no-offline-or-web-origins` | ni `offline_access` ni `web-origins` dans `defaultClientScopes` / `optionalClientScopes` (demande de l'utilisateur) | required | — |

La règle existante `client.redirect-uris.no-wildcard` (URI `*` seule) reste.

**Realm** (vérifiées à l'ouverture du realm et à `realm create`, le shell n'éditant pas les réglages du realm)

| Id | Règle | Gravité | Défaut posé à `realm create` |
|---|---|---|---|
| `realm.ssl-required` | `sslRequired` vaut `external` ou `all`, jamais `none` | required | — (défaut de Keycloak conforme) |
| `realm.brute-force` | `bruteForceProtected` vrai | required | `true` |
| `realm.brute-force.failure-factor` | `failureFactor` ≤ 10 quand la protection est active | advice | `5` |
| `realm.password-policy` | `passwordPolicy` contient `length(≥ 12)`, `upperCase`, `lowerCase`, `digits`, `specialChars`, `notUsername`, `notEmail`, `passwordHistory(≥ 3)` | advice | `length(12) and upperCase(1) and lowerCase(1) and digits(1) and specialChars(1) and notUsername(undefined) and notEmail(undefined) and passwordHistory(3)` |
| `realm.access-token-lifespan` | `accessTokenLifespan` ≤ 300 s | advice | — (défaut conforme) |
| `realm.sso-session-idle` | `ssoSessionIdleTimeout` ≤ 1800 s | advice | — (défaut conforme) |
| `realm.sso-session-max` | `ssoSessionMaxLifespan` ≤ 36000 s | advice | — (défaut conforme) |
| `realm.refresh-token-rotation` | `revokeRefreshToken` vrai | advice | `true` |
| `realm.offline-session-lifespan` | `offlineSessionMaxLifespanEnabled` vrai | advice | `true` |
| `realm.security-headers.x-frame-options` | `browserSecurityHeaders.xFrameOptions` vaut `DENY` ou `SAMEORIGIN` | advice | — (défaut conforme) |
| `realm.security-headers.content-security-policy` | `browserSecurityHeaders.contentSecurityPolicy` contient `frame-ancestors` | advice | — (défaut conforme) |
| `realm.security-headers.strict-transport-security` | `browserSecurityHeaders.strictTransportSecurity` a un `max-age` positif | advice | — (défaut conforme) |
| `realm.events` | `eventsEnabled` et `adminEventsEnabled` vrais | advice | `true`, `true` |
| `realm.registration.off` | `registrationAllowed` faux | advice | — (défaut conforme) |
| `realm.duplicate-emails.off` | `duplicateEmailsAllowed` faux | advice | — (défaut conforme) |
| `realm.default-scopes.no-offline-or-web-origins` | `defaultDefaultClientScopes` et `defaultOptionalClientScopes` écrites, sans `offline_access` ni `web-origins` (demande de l'utilisateur) | required | les listes de la référence sans ces deux scopes |
| `realm.default-roles.no-offline-access` | le rôle `default-roles-<realm>`, écrit sous `roles.realm`, ne compose ni `offline_access` ni `uma_authorization` dans `composites.realm` (élément `role`) | advice | le rôle écrit sous `roles.realm` avec `composites.realm: []` |

### Valeurs par défaut de Keycloak et clé absente

Une clé absente du fichier prend, à l'import, la valeur de Keycloak. Deux cas :

- **défaut de Keycloak conforme** (`sslRequired`, durées, en-têtes, inscription, e-mails) : la règle n'est vérifiée que si la clé est écrite (`when` sur la présence de la clé, ou un opérateur vrai sur une clé absente comme `not-one-of`). Un realm qui n'écrit rien n'est pas signalé ;
- **défaut non conforme** (force brute, rotation, événements, politique de mots de passe, scopes par défaut) : la règle exige que la clé soit écrite, et `realm create` l'écrit par défaut. Un realm existant qui ne l'écrit pas est signalé à l'ouverture (`Rule findings:`, `[required]`). Exception, le rôle par défaut : `realm create` l'écrit, mais la règle ne vérifie que le rôle écrit avec `composites.realm` ; un realm qui ne l'écrit pas n'est pas signalé (voir la règle Java du rôle par défaut ci-dessous).

### Extensions du formalisme

- **Opérateurs numériques** `at-most: n` et `at-least: n` (valeur entière, comparée comme un nombre ; une valeur non numérique n'est pas vérifiable ; clé absente : faux, comme `equals`).
- **Défauts qui dépendent d'un autre défaut** : `RuleEngine.defaults` recalcule les défauts, sur l'élément complété des défauts du tour précédent, jusqu'à ce qu'ils ne changent plus (`failureFactor` n'a de sens que si `bruteForceProtected` est écrit). Chaque tour applique toutes les règles applicables dans l'ordre (base, Java, organisation), la dernière l'emporte, comme au premier tour : une organisation peut donc surcharger un défaut enchaîné ; un défaut dont la condition cesse d'être vraie est retiré. Les tours sont bornés (nombre de règles + 1) ; sur un cycle, le résultat du dernier tour est gardé.
- **Découpage** : une règle n'a qu'un seul `when` pour toutes ses vérifications ; les clés de défaut conforme dont la condition diffère ont donc chacune leur règle (`realm.sso-session-idle` et `realm.sso-session-max`, trois règles `realm.security-headers.*`).
- **Valeurs par défaut du realm à `realm create`** : les règles `element: realm` posent leurs `defaults` dans le fichier `00-realm` créé, comme les règles des clients le font à la création d'un client.
- **Règle Java du rôle par défaut** : `realm.default-roles.no-offline-access` porte sur une liste d'objets (les composites), que le formalisme n'adresse pas (ADR-009). Son élément est le `role` : elle vérifie le rôle nommé `default-roles-<realm en minuscules>` écrit sous `roles.realm`, et non la clé `defaultRole` de premier niveau, que l'import en ligne de commande ignore (`RealmExportReader`). Un rôle sans `composites.realm` n'est pas vérifié (la part de Keycloak reste) ; elle n'est pas vérifiable quand le nom du realm, celui du rôle ou un composite est une variable. Elle se désactive comme les autres, dans `shell.rules` (`disable`, avec `reason`, globalement ou avec `for: [default-roles-<realm>]`). `realm create` écrit ce rôle dans `30-roles` (description `${role_default-roles}`, `composites.realm: []`, `composites.client.account: [view-profile, manage-account]`), sauf si la règle est désactivée ou si le nom du realm est variabilisé, et indique que les rôles du realm sont déclarés. Les composites d'un rôle écrit sous `roles.realm` sont remplacés par part (`realm`, `client`) à l'import, `[]` retirant toute la part. Conséquence : les rôles du realm sont déclarés dès la création, donc `role create` ne demande plus `--declare-type` sur un realm neuf, et créer des fichiers par `realm create` pour un realm déjà présent dans Keycloak ferait supprimer par l'import ses rôles de realm absents des fichiers (visibles dans `realm dry-run` ; `realm extract` pour un realm existant). *Décision de l'utilisateur du 2026-12-03 : les rôles du realm sont déclarés dès `realm create` ; la confirmation de première déclaration ne s'applique plus aux rôles de realm d'un realm créé par le shell.*

### Précisions

*Choix de conception*, faits à la rédaction :

- Les règles sont vérifiées dans le shell seulement (ADR-009) : l'import en ligne de commande ne les applique pas. Une commande de vérification utilisable en CI (`rules check`) est hors périmètre, à cadrer si le besoin se confirme.
- Les conséquences des règles demandées par l'utilisateur sont documentées : sans le scope `web-origins`, la claim `allowed-origins` disparaît des jetons (un serveur de ressources qui s'en servait pour le CORS, comme les anciens adaptateurs, cesse de fonctionner ; le CORS des endpoints de Keycloak dépend des web origins du client et ne change pas) ; avec le jeton d'accès léger, un serveur de ressources qui a besoin des rôles passe par l'introspection ou par des mappers marqués « Add to lightweight access token ».
- Décision de l'utilisateur du 2026-12-02 : un changement de type d'application (`client edit --type`) applique les défauts de toutes les règles qui s'appliquent, y compris à un client écrit à la main (il reçoit `fullScopeAllowed: false` et le jeton léger, listés « set by the rules »).
- Décision de l'utilisateur du 2026-12-02 : le jeton d'accès léger s'applique à tous les clients, `service` compris. Les jetons d'accès sont traités comme opaques et les serveurs de ressources, appels de service à service compris, les valident par introspection ; le JWT porte le minimum (plus de `realm_access` ni `resource_access`), sauf les mappers marqués « Add to lightweight access token ». Tant que la règle de realm de l'US-009-03 n'est pas livrée, Keycloak rattache encore les scopes par défaut du realm (`web-origins`, `offline_access`) aux clients créés par le shell, sauf si le realm écrit ses listes de scopes par défaut.
- Une valeur variabilisée n'est jamais refusée (ADR-009) : la vérification complète d'un realm variabilisé passe par l'import.
- Les seuils (12 caractères, 300 s, 1800 s, 36000 s, 10 échecs, 3 mots de passe) sont ceux de cette ADR ; une organisation qui en veut d'autres désactive la règle intégrée et écrit la sienne.

## Conséquences

- Tout realm et tout client créés par le shell sont durcis par défaut ; un écart est écrit et justifié.
- À l'ouverture d'un realm existant, les nouvelles règles signalent ce qui reste à corriger, sans rien bloquer.
- Le formalisme gagne deux opérateurs ; la règle Java montre l'usage prévu par l'ADR-009 pour une liste d'objets.
- La documentation des règles (`documentation/advanced/shell-rules.md`) liste chaque règle, sa gravité, son défaut et ses conséquences.
