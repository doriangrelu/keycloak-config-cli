# EPIC-012 — Consulter, supprimer et durcir depuis le shell

**Statut :** À faire
**ADR :** [ADR-015](../ADR-015-consulter-supprimer-durcir.md), [ADR-008](../ADR-008-shell-edition-des-definitions.md), [ADR-009](../ADR-009-regles-de-configuration.md), [ADR-011](../ADR-011-regles-de-durcissement.md)

Compléter le shell pour qu'un développeur n'ait plus besoin d'ouvrir les fichiers d'un realm : voir le détail d'un client, d'un rôle, d'un groupe et des réglages du realm ; supprimer un élément avec tout ce qui le cite, sans casser l'import ni cesser de déclarer un type ; mettre un realm extrait ou écrit à la main au niveau des règles de durcissement, en une commande, avec confirmation.

## Exemple visé

```text
kcc:shop> client show shop-web

shop-web  20-clients.yaml:9
  Type             Single-page app (SPA)
  Root URL         {{shopUrl}}
  Redirect URIs    {{shopUrl}}/*
  Web origins      +
Other keys
  attributes."pkce.code.challenge.method"  S256
  protocolMappers                          2 items (--full to show them)
Used by
  group /team               clientRoles."shop-web": manager   40-groups.yaml:4
  role  shop-admin          composites.client."shop-web"      30-roles.yaml:12
Rule findings
  [advice] client.full-scope.off: With the full scope, the tokens carry every role of the user. ...

kcc:shop> client delete shop-web

Will be deleted:
  client shop-web                                   20-clients.yaml:9
  roles of shop-web (2): manager, viewer            30-roles.yaml:20
  /team  clientRoles."shop-web"                     40-groups.yaml:4
  shop-admin  composites.client."shop-web"          30-roles.yaml:12
The clients stay declared (clients: []): at the next import, Keycloak keeps no client missing from the files.

? Delete these elements? [y/N]: y
✔ Client 'shop-web' deleted: 3 files written

kcc:shop> rules fix

? Fixes to apply
  ❯ ◉ realm     bruteForceProtected: false -> true          (realm.brute-force)
    ◉ shop-api  implicitFlowEnabled: true -> false          (client.implicit-flow.off)
    ◉ shop-api  fullScopeAllowed: true -> false             (client.full-scope.off)
  Space toggle · Enter confirm
To fix by hand:
  shop-api  [required] client.redirect-uris.no-wildcard: A redirect URI '*' lets any site receive the tokens. ...

✔ 3 fixes written to 00-realm.yaml, 20-clients.yaml
  Still to fix: 1 (rules check for the details)
```

## Stories

L'US-012-01 pose l'index des citations, dont l'US-012-03 a besoin. L'US-012-02 est indépendante. L'US-012-04 pose la déduction des corrections, dont l'US-012-05 a besoin. Les deux groupes (01 à 03, 04 et 05) sont indépendants.

### US-012-01 — Le détail d'un client, d'un rôle, d'un groupe

**Statut :** À faire
`client show <clientId>`, `role show <name> [--client]`, `group show <path>` : position, champs dans le vocabulaire du shell, « Other keys » avec leurs valeurs (listes d'objets résumées par leur nombre, `--full` pour les afficher), références entrantes, écarts aux règles de l'élément. Hors ligne, placeholders non rendus, secret en dur masqué (`(hidden)`). Pose l'**index des citations** du port `RealmDefinitions` (élément cité, élément qui cite, clé, fichier, ligne, retirable ou non), utilisé ici pour « Used by ». Un élément inconnu : code `2`. Documentation (`shell-commands.md`, shell basics), CHANGELOG, scénario du sample.

### US-012-02 — Les réglages du realm dans `realm show`

**Statut :** À faire
`realm show` garde sa liste et gagne « Settings » : les clés de premier niveau de tous les fichiers du realm, hors listes d'éléments, avec leurs valeurs (listes d'objets résumées, `--full`), puis les écarts aux règles du realm. Secrets masqués comme dans l'US-012-01. Documentation, CHANGELOG.

### US-012-03 — Supprimer un client, un rôle, un groupe

**Statut :** À faire
`client delete`, `role delete [--client]`, `group delete` : plan de tout ce qui est retiré (l'élément, les rôles d'un client, les sous-groupes d'un groupe, le compte de service, chaque citation retirable), par fichier et ligne, puis `Delete these elements?` (non par défaut) ; `--apply` en script, sinon rien n'est écrit, code `0`. Refus, code `2`, avec la liste des citations à traiter à la main : mapper de fournisseur d'identité, `authorizationSettings`, valeur à placeholder compatible avec le nom ; élément créé par Keycloak ; realm en lecture seule ; fichier non formaté. Une clé de type n'est jamais retirée ; dernier élément d'un type (sur tout le realm) : liste vide gardée et annoncée. Connecté : ce que le prochain import supprimera sur la cible (dry-run de la première déclaration). Fichiers d'environnement : retrait dans chacun. Écritures de retrait du port. Documentation (`shell-commands.md`, « The first declaration of a type », `managed-resources.md`), CHANGELOG, scénario du sample qui supprime puis lance un dry-run.

### US-012-04 — Toutes les violations du realm : `rules check`

**Statut :** À faire
`rules check` : règles désactivées et raisons, puis écarts du realm et de chaque élément (fichier, ligne, `[required]` avant `[advice]`), valeurs non vérifiables ; chaque écart marqué `fixable` ou `by hand`. Code `0`. Pose `Rule.fixes` dans le domaine : déduction pour les règles déclaratives (valeur par défaut qui rend la vérification vraie, `equals`, `absent`, `not-one-of` sur une liste ; rien sinon), correction de `realm.default-roles.no-offline-access`, aucune pour les règles de cohérence ; une correction n'est retenue que si la règle redevient vraie. Documentation (`shell-commands.md`, `shell-rules.md`), CHANGELOG.

### US-012-05 — Appliquer les corrections : `rules fix`

**Statut :** À faire
`rules fix` : liste à cocher des corrections (élément, clé, avant → après, règle), toutes cochées, Espace pour décocher ; choix numérotés hors terminal ; puis les écarts `by hand`. `--severity`, `--rule` (répétable) ; `--apply` en script, sinon plan seul, code `0`. Changement de type annoncé (`type: custom -> spa`), sans valeurs par défaut du nouveau type dans la même passe. Clés du realm écrites dans le fichier qui les porte, sinon celui de la clé `realm`. Réévaluation et reste à corriger après écriture. Écriture de clés du port (élément et realm). Mêmes refus qu'une modification. Documentation (`shell-commands.md`, `shell-rules.md`, `hardening` du shell), CHANGELOG, scénario du sample sur un realm extrait.

## Hors périmètre

- Supprimer un realm ; éditer une citation (composite, mapping) une par une.
- Une vérification des règles bloquante pour la CI (prévue par l'ADR-009, à cadrer à part).
- Pistes tirées des mineurs de l'EPIC-011, à cadrer si besoin : une règle `absent` sur les URL d'une API ou d'un service (une application avec serveur devenue API garde ses URL) que `rules fix` corrigerait ; `--admin-url -` écrit tel quel en script.
