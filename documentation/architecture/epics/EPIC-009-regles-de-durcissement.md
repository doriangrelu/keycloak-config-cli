# EPIC-009 — Règles de durcissement intégrées

**Statut :** Terminé
**ADR :** [ADR-011](../ADR-011-regles-de-durcissement.md), [ADR-009](../ADR-009-regles-de-configuration.md)

Livrer dans le shell, actives pour tous, les bonnes pratiques générales de sécurité de Keycloak et d'OAuth 2.1 : 11 règles de clients, 16 règles de realm et une règle Java pour le rôle par défaut, avec des valeurs par défaut posées à la création, pour que tout realm et tout client créés par le shell soient durcis ; un écart se désactive dans le fichier `shell.rules`, avec une raison.

## Exemple visé

```text
kcc> realm create --folder=shop --realm=shop
Realm 'shop' created: shop/00-realm.yaml
The realm roles are declared in 30-roles.yaml: an import deletes the realm roles the files do not declare.
kcc:shop> client create --id=shop-web --type=web-application --url=https://shop.example.org
Client 'shop-web' written to shop/20-clients.yaml
  set by the rules: attributes."pkce.code.challenge.method" = S256
  set by the rules: attributes."client.use.lightweight.access.token.enabled" = true
  set by the rules: fullScopeAllowed = false
kcc:shop> realm open legacy
Realm 'legacy' opened (1 clients, 0 roles, 0 groups)
Rule findings:
  20-clients.yaml:12 old-portal
    [required] client.password-grant.off: The password grant hands the user's password to the client; OAuth 2.1 removed it.
  realm
    [required] realm.brute-force: Turn the brute force protection on: without it, passwords can be guessed.
    [advice] realm.events: Record login and admin events, to investigate an incident.
```

## Stories

Ordre proposé : le formalisme d'abord, puis les règles des clients, celles du realm, la règle Java, et la documentation.

### US-009-01 — Opérateurs numériques et valeurs par défaut du realm

**Statut :** Terminé
Opérateurs `at-most` et `at-least` dans le formalisme (valeur entière, clé absente fausse, valeur non numérique non vérifiable) ; `realm create` pose les `defaults` des règles `element: realm` dans le fichier `00-realm` créé. Tests sur le moteur et sur `realm create`.

### US-009-02 — Règles des clients

**Statut :** Terminé
Les 11 règles de clients de l'ADR-011 dans `rules/base-rules.yaml`, avec leurs défauts à la création (`client.web-application.pkce`, `client.full-scope.off`, `client.lightweight-access-token`). Chaque règle a un cas conforme et un cas refusé ou averti, à la création, à l'édition et à l'ouverture d'un realm ; un client existant non conforme est rappelé sans blocage.

### US-009-03 — Règles du realm

**Statut :** Terminé
Les règles de realm de l'ADR-011 (sauf le rôle par défaut), avec leurs défauts à `realm create` : force brute, politique de mots de passe, rotation des refresh tokens, sessions hors ligne, événements, scopes par défaut sans `offline_access` ni `web-origins`. Les règles dont le défaut de Keycloak est conforme ne signalent rien sur une clé absente. Un realm créé par le shell s'importe dans Keycloak 26.5.3 avec ces réglages (test d'intégration).

### US-009-04 — Rôle par défaut sans `offline_access` ni `uma_authorization`

**Statut :** Terminé
Règle Java `realm.default-roles.no-offline-access` sur les composites de `default-roles-<realm>` quand les fichiers l'écrivent ; `realm create` écrit ce rôle avec les composites de la référence, sans ces deux rôles. Test d'intégration : l'import applique les composites voulus et un second import n'annonce aucun changement.

### US-009-05 — Documentation et sample

**Statut :** Terminé
`documentation/shell/rules.md` : chaque règle, sa gravité, son défaut, ses conséquences (`allowed-origins` sans le scope `web-origins`, jeton d'accès léger), et comment désactiver une règle ; CHANGELOG ; un scénario du sample : un realm et un client créés par le shell, durcis, importés, puis un dry-run sans changement.

## Hors périmètre

- La vérification des règles par l'import en ligne de commande (une commande `rules check` pour la CI) : à cadrer si le besoin se confirme.
- Les règles propres à une organisation : elles restent dans son fichier `shell.rules`.
- L'édition des réglages du realm par le shell : les règles du realm sont vérifiées à l'ouverture et à la création.

## Points de vigilance

- Une règle `required` ne doit jamais bloquer un défaut déjà présent dans un fichier : seuls les changements qui l'introduisent sont refusés (ADR-009).
- Les valeurs par défaut posées à la création doivent s'importer telles quelles dans Keycloak 26.5.3, et un dry-run juste après doit être vide.
- Les noms exacts des clés et des attributs de Keycloak (jeton léger, grants device et CIBA, URI de redirection après déconnexion) sont vérifiés contre Keycloak 26.5.3 dans les tests d'intégration.

## Réalisé

### US-009-01

- Opérateurs `at-most` et `at-least` (`Operator`, `Check`, `RuleFileReader`) : un seul opérande entier, éventuellement négatif ; comparaison en `BigInteger` ; une valeur non entière ou variabilisée n'est pas vérifiable ; pour une liste, chaque élément doit passer ; une clé absente échoue. Un entier écrit avec un zéro en tête (`011`) n'est pas vérifiable et un tel opérande est refusé à la lecture : l'import lit le YAML 1.1, où `011` est octal (trouvé par la revue finale).
- Valeurs par défaut du realm : `realm create` les posait déjà, typées (booléen, entier, texte, liste ; YAML et JSON), et vérifiait le realm avec elles ; des tests le prouvent désormais jusqu'à Keycloak (`RealmDefaultsKeycloakIT` : import puis dry-run sans changement). Aucun code de production n'a changé pour cette partie.
- Documentation : `documentation/shell/rules.md` (opérateurs, clé absente, zéro en tête, exemple) et CHANGELOG.
- Points reportés : le rédacteur des défauts écrit un défaut texte `"010"` sans guillemets (lu comme 8 à l'import), code antérieur ; la règle `realm.sso-session-lifespans` de l'ADR-011 couvre deux clés et devra être écrite en une règle par clé (une clé absente échoue).

### US-009-02

- Les 11 règles de clients de l'ADR-011 dans `rules/base-rules.yaml`, avec leurs défauts à la création (`fullScopeAllowed: false`, jeton d'accès léger, PKCE `S256` pour une application web). Écart au plan : `client.redirect-uris.https` ne s'applique que si `redirectUris` est écrit (sinon tout client de service ou d'API était refusé).
- Noms d'attributs confirmés contre Keycloak 26.5.3 (`client.use.lightweight.access.token.enabled`, `oauth2.device.authorization.grant.enabled`, `oidc.ciba.grant.enabled`, `post.logout.redirect.uris`) ; les clients créés par le shell s'importent et le dry-run suivant est vide.
- Décisions de l'utilisateur (02/12/2026) : un changement de type d'application pose les défauts de toutes les règles qui s'appliquent (documenté, testé) ; le jeton d'accès léger vaut pour tous les clients, services compris : les jetons d'accès sont traités comme opaques et validés par introspection. Consignées dans l'ADR-011.
- Tests : `BaseClientRulesTest`, `ClientRulesIT` (chaque type sans constat, client existant non conforme signalé sans blocage, changement qui introduit un défaut refusé, règle désactivée, changement de type), `ClientRulesKeycloakIT`.
- Documentation : `documentation/shell/rules.md` (règles, défauts, conséquences : rôles absents du jeton léger, introspection, `allowed-origins`, scopes par défaut du realm jusqu'à l'US-009-03), `commands.md`, CHANGELOG.
- Points reportés : la branche « schéma privé » de `client.redirect-uris.https` accepte tout `nom.pointé:reste` (sans risque de fuite de jeton) ; `RuleFileReaderTest` compte les règles de base (à revoir à chaque ajout).

### US-009-03

- Les règles de realm de l'ADR-011 dans `rules/base-rules.yaml`, une règle par clé (16 règles) : SSL, protection contre la force brute et son facteur d'échec (`at-most: 10`), politique de mots de passe (8 conditions `matches`, dont `passwordHistory(3)`), durées des jetons et des sessions (`when present`, `at-most`), rotation des jetons de rafraîchissement, sessions hors ligne, en-têtes de sécurité, événements, inscription et e-mails en double désactivés, scopes par défaut sans `offline_access` ni `web-origins`. Le découpage en une règle par clé est consigné dans l'ADR-011.
- Correction du moteur (`RuleEngine.defaults`) : les défauts se calculent en passes successives jusqu'à un point fixe, pour qu'une règle dont le `when` dépend d'un défaut (facteur d'échec, sous `bruteForceProtected`) s'applique dès `realm create` ; à chaque passe, la dernière règle l'emporte (base, Java, organisation), et un défaut dont le `when` ne tient plus est retiré (trouvé par la revue de la tâche 1).
- Correction du diff connecté : `client diff` ne signale plus les scopes par défaut et optionnels du realm qu'un client reçoit de Keycloak à sa création ; seuls ceux du protocole du client sont retirés, d'après `clientScopes[].protocol` (trouvé par le sample, puis par la revue finale pour les clients SAML).
- Tests : `BaseRealmRulesTest`, `RuleEngineTest` (passes, précédence, cycle), `RealmRulesIT`, `RealmRulesKeycloakIT` (realm créé par le shell importé puis dry-run vide), `RealmExtractionTest`.
- Documentation : `documentation/shell/rules.md`, `commands.md`, ADR-010, ADR-011, CHANGELOG.
- Points reportés : un cas d'intégration avec un objet `browserSecurityHeaders` imbriqué ; les cas limites optionnels de la politique de mots de passe.

### US-009-04

- Règle Java `realm.default-roles.no-offline-access` (`DefaultRolesRule`, gravité `advice`, élément `role`) : le rôle `default-roles-<realm en minuscules>` écrit sous `roles.realm` ne compose ni `offline_access` ni `uma_authorization` dans `composites.realm`. La clé `defaultRole` de premier niveau n'est pas vérifiée : l'import en ligne de commande l'ignore. Un rôle sans `composites.realm` n'est pas vérifié ; un nom de realm, de rôle ou un composite variabilisé n'est pas vérifiable.
- `realm create` écrit ce rôle dans `30-roles` (description `${role_default-roles}`, `composites.realm: []`, `composites.client.account: [view-profile, manage-account]`), sauf si la règle est désactivée (globalement ou avec `for` sur ce rôle, `RuleEngine.isActive(ruleId, elementId)`) ou si le nom du realm est une variable, et indique que les rôles du realm sont déclarés (`CreatedRealm`).
- Décision de l'utilisateur (03/12/2026) : les rôles du realm sont déclarés dès `realm create` ; `role create` ne demande plus la confirmation de première déclaration pour les rôles de realm d'un realm créé par le shell, les suppressions restant visibles dans `realm dry-run`. Consignée dans l'ADR-011.
- Tests : `DefaultRolesRuleTest`, `DefaultRoleBaselineTest`, `RealmCreateIT`, `DefaultRoleKeycloakIT` (realm créé par le shell importé : le rôle par défaut ne compose plus `offline_access` ni `uma_authorization`, dry-run suivant vide). Les tests du shell qui vérifient la première déclaration des rôles désactivent la règle (`rules/disable-default-roles.yaml`).
- Documentation : `documentation/shell/rules.md`, `commands.md`, `files.md`, `documentation/configuration/roles.md`, `realms.md`, exemples, ADR-011, CHANGELOG.
- Points reportés : le préfixe `default-roles-` est écrit à plusieurs endroits ; la branche du realm absent et un composite littéral à côté d'un composite variabilisé ne sont pas testés ; pas de test d'adaptateur pour l'écriture du rôle ; `00-realm` et `30-roles` sont écrits l'un après l'autre, sans atomicité.

### US-009-05

- Scénario 17 du sample (`17-shell-hardened-realm.sh`) : le shell crée le realm `hardened` et le client `spa` `portal`, les importe en mode connecté ; Keycloak 26.5.3 contient les réglages durcis (force brute et `failureFactor: 5`, politique de mots de passe, rotation des jetons de rafraîchissement, sessions hors ligne bornées, événements, scopes par défaut et optionnels du realm sans `offline_access` ni `web-origins`, rôle par défaut sans `offline_access` ni `uma_authorization`, client sans portée complète, avec jeton léger et PKCE `S256`, sans scope `web-origins`) ; le dry-run qui suit est vide ; un realm `legacy` écrit à la main est signalé à l'ouverture.
- Le scénario a révélé une erreur de documentation : à l'ouverture d'un realm, le shell liste les constats sous `Rule findings:` avec `[required]` ou `[advice]` ; « still to fix » ne sert qu'aux résultats d'écriture. Corrigé dans `documentation/shell/rules.md`, l'ADR-011 et l'exemple de cette EPIC.
- Documentation : section « A hardened realm, end to end » de `documentation/shell/rules.md`, README du sample, CHANGELOG.
- Points reportés : contrôles du scénario par sous-chaîne non ancrée (`failureFactor` 5 accepterait 50) ; absence du realm `legacy` non distinguée d'une erreur de `kcadm` ; le scénario, comme les autres, ne se relance qu'après `00-up.sh` ; ordre des lignes `set by the rules` de l'exemple de l'EPIC non vérifié.
