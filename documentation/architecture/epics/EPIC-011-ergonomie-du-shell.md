# EPIC-011 — Ergonomie du shell

**Statut :** À faire
**ADR :** [ADR-013](../ADR-013-ergonomie-du-shell.md), [ADR-008](../ADR-008-shell-edition-des-definitions.md), [ADR-010](../ADR-010-shell-mode-connecte.md)

Rendre le shell agréable et clair dès la première session, à partir des retours des essais de la 7.0.0-rc.3 depuis Git Bash : reconnaître seul les dossiers de realm (un dossier par realm, ou un dossier qui est le realm), choisir aux flèches dans une vraie liste, une sortie en couleurs, aérée, avec des défauts et des messages explicites, et des URL de client tirées de variables.

## Exemple visé

```text
$ kcc --shell.root=./mon-realm
✔ Single realm folder: ./mon-realm (8 files)
✔ Realm 'shop' opened (1 client, 3 roles, 6 groups)

kcc:mon-realm> client create

? Client id › shop-web

? What kind of application is it?
  ❯ Single-page app (SPA)        runs in the browser · public client, login with PKCE, no secret
    Web app with a backend       logs users in, keeps a secret on its server · confidential client
    Service calling other APIs   no user, acts on its own · client credentials, secret
    API (resource server)        logs nobody in, checks the tokens it receives · secret for introspection
  ↑↓ choose · Enter confirm

? Application URL
  ❯ {{shopUrl}}                  variable already used by 'shop-api'
    New variable {{shopWebUrl}}
    Type a value

? Redirect URIs  (default: {{shopUrl}}/*)

✔ Client 'shop-web' written to 20-clients.yaml
  Set by the rules: PKCE with S256 · lightweight access token · fullScopeAllowed: false
```

## Stories

L'US-011-01 est indépendante. L'US-011-02 précède l'US-011-03 et l'US-011-04, qui s'appuient sur son terminal.

### US-011-01 — Les dossiers de realm reconnus seuls

**Statut :** À faire
Un dossier de realm est un dossier dont un fichier `.json`, `.yaml` ou `.yml` déclare la clé `realm` au premier niveau, lue sans rendu ; seuls ces fichiers sont ceux du realm pour le shell (`kcc-targets.yaml` posé à côté n'est jamais lu comme tel). `realm list` et `realm open` ne voient que ceux-là. Au démarrage : `shell.root` qui contient des fichiers de realm est ouvert comme le realm (dossier d'un seul realm, `kcc-targets.yaml` lu dedans, `realm create` et `realm extract` refusés) ; un seul sous-dossier de realm est ouvert ; un dossier mixte est refusé (code `2`). `shell.realm` garde la priorité. Documentation « Two layouts », CHANGELOG, scénario du sample sur un dossier d'un seul realm et sur une racine qui contient un dossier `bin`.

### US-011-02 — Le terminal interactif : sélection aux flèches, saisie, repli

**Statut :** À faire
JLine pour une session interactive : choix unique aux flèches, choix multiple avec Espace et filtre, saisie de texte et de secret, invite des commandes ; Ctrl+C abandonne la commande en cours. Sans terminal interactif : choix numérotés et lecture ligne à ligne inchangés, avertissement de JLine masqué. Correction de l'invite écrite deux fois ; sortie en UTF-8. Tests de l'adaptateur sur un terminal simulé, et non-régression du mode script (tests et sample).

### US-011-03 — Couleurs, aération et messages explicites

**Statut :** À faire
La palette de l'ADR-013 sur toute la sortie (questions, choix, résultats, invite, dry-run et import, diff, constats des règles), sans couleur hors terminal ou avec `NO_COLOR`. Une ligne vide avant chaque question et autour d'un résultat ; `(default: …)` ; libellés des types de client et du choix du secret avec le terme technique et la conséquence ; revue des messages selon la règle « quoi, où, que faire ». Documentation du shell et CHANGELOG.

### US-011-04 — Les URL d'un client, avec des variables proposées

**Statut :** À faire
`client create` (SPA, application avec serveur) : l'URL de l'application choisie parmi les variables d'URL du realm, une nouvelle variable nommée d'après le client, ou une valeur ; `rootUrl`, `baseUrl`, redirect URIs, post logout redirect URIs et web origins en découlent, proposés et modifiables. `client edit` : URL de déconnexion front-channel et back-channel et `adminUrl` ; une API qui a des redirect URIs se voit proposer de les retirer. Règles de durcissement inchangées. Documentation et sample.

## Hors périmètre

- Les fichiers d'un realm rangés dans des sous-dossiers (`realm-config/clients/…` de l'archétype).
- L'écriture de fichiers d'environnement par le shell (lot B de l'EPIC-010).
- La complétion des commandes et de leurs options.

## Points de vigilance

- Le mode script ne doit changer ni de comportement ni de codes de sortie ; ses textes peuvent changer avec l'US-011-03, tests et sample mis à jour sans être affaiblis.
- Git Bash (mintty) est le terminal de référence de l'utilisateur ; Windows Terminal, PowerShell, cmd, Linux et macOS doivent aussi fonctionner.
- Aucune valeur de variable ni secret à l'écran, couleurs ou pas.
