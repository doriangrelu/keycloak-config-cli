# EPIC-012 — Consulter, supprimer et durcir depuis le shell

**Statut :** Terminé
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

**Statut :** Terminée
`client show <clientId>`, `role show <name> [--client]`, `group show <path>` : position, champs dans le vocabulaire du shell, « Other keys » avec leurs valeurs (listes d'objets résumées par leur nombre, `--full` pour les afficher), références entrantes, écarts aux règles de l'élément. Hors ligne, placeholders non rendus, secret en dur masqué (`(hidden)`). Pose l'**index des citations** du port `RealmDefinitions` (élément cité, élément qui cite, clé, fichier, ligne, retirable ou non), utilisé ici pour « Used by ». Un élément inconnu : code `2`. Documentation (`shell-commands.md`, shell basics), CHANGELOG, scénario du sample.

### US-012-02 — Les réglages du realm dans `realm show`

**Statut :** Terminée
`realm show` garde sa liste et gagne « Settings » : les clés de premier niveau de tous les fichiers du realm, hors listes d'éléments, avec leurs valeurs (listes d'objets résumées, `--full`), puis les écarts aux règles du realm. Secrets masqués comme dans l'US-012-01. Documentation, CHANGELOG.

### US-012-03 — Supprimer un client, un rôle, un groupe

**Statut :** Terminée
`client delete`, `role delete [--client]`, `group delete` : plan de tout ce qui est retiré (l'élément, les rôles d'un client, les sous-groupes d'un groupe, le compte de service, chaque citation retirable), par fichier et ligne, puis `Delete these elements?` (non par défaut) ; `--apply` en script, sinon rien n'est écrit, code `0`. Refus, code `2`, avec la liste des citations à traiter à la main : mapper de fournisseur d'identité, `authorizationSettings`, valeur à placeholder compatible avec le nom ; élément créé par Keycloak ; realm en lecture seule ; fichier non formaté. Une clé de type n'est jamais retirée ; dernier élément d'un type (sur tout le realm) : liste vide gardée et annoncée. Connecté : ce que le prochain import supprimera sur la cible (dry-run de la première déclaration). Fichiers d'environnement : retrait dans chacun. Écritures de retrait du port. Documentation (`shell-commands.md`, « The first declaration of a type », `managed-resources.md`), CHANGELOG, scénario du sample qui supprime puis lance un dry-run.

### US-012-04 — Toutes les violations du realm : `rules check`

**Statut :** Terminée
`rules check` : règles désactivées et raisons, puis écarts du realm et de chaque élément (fichier, ligne, `[required]` avant `[advice]`), valeurs non vérifiables ; chaque écart marqué `fixable` ou `by hand`. Code `0`. Pose `Rule.fixes` dans le domaine : déduction pour les règles déclaratives (valeur par défaut qui rend la vérification vraie, `equals`, `absent`, `not-one-of` sur une liste ; rien sinon), correction de `realm.default-roles.no-offline-access`, aucune pour les règles de cohérence ; une correction n'est retenue que si la règle redevient vraie. Documentation (`shell-commands.md`, `shell-rules.md`), CHANGELOG.

### US-012-05 — Appliquer les corrections : `rules fix`

**Statut :** Terminée
`rules fix` : liste à cocher des corrections (élément, clé, avant → après, règle), toutes cochées, Espace pour décocher ; choix numérotés hors terminal ; puis les écarts `by hand`. `--severity`, `--rule` (répétable) ; `--apply` en script, sinon plan seul, code `0`. Changement de type annoncé (`type: custom -> spa`), sans valeurs par défaut du nouveau type dans la même passe. Clés du realm écrites dans le fichier qui les porte, sinon celui de la clé `realm`. Réévaluation et reste à corriger après écriture. Écriture de clés du port (élément et realm). Mêmes refus qu'une modification. Documentation (`shell-commands.md`, `shell-rules.md`, `hardening` du shell), CHANGELOG, scénario du sample sur un realm extrait.

## Hors périmètre

- Supprimer un realm ; éditer une citation (composite, mapping) une par une.
- Une vérification des règles bloquante pour la CI (prévue par l'ADR-009, à cadrer à part).
- Pistes tirées des mineurs de l'EPIC-011, à cadrer si besoin : une règle `absent` sur les URL d'une API ou d'un service (une application avec serveur devenue API garde ses URL) que `rules fix` corrigerait ; `--admin-url -` écrit tel quel en script.

## Réalisé

### US-012-01

Branche `feature/US-012-01-detail`, plan [2026-12-16-epic-012-detail-des-elements](../plans/2026-12-16-epic-012-detail-des-elements.md).

- Domaine : modèle des citations (`domain/definition/citation/` : `Citation`, `Citing`, `CitingKind`, `Removal` — `Entry`, `Key`, `Value` —, `Mention`, `Citations`), valeurs écrites (`WrittenValue`, `WrittenKeys`), `TemplatedValue.mayEqual` (intersection de deux motifs à joker), `ApplicationType.label()`, `RuleEngine.unverifiable`.
- Port `RealmDefinitions` : `citations(folder)` (index lu par `CitationKeys` : groupes, rôles composites, utilisateurs, `scopeMappings`, `clientScopeMappings`, `defaultGroups`, mappers de fournisseurs d'identité non retirables, mentions des `authorizationSettings`) et `writtenKeys(folder)` (même parcours que `elementKeys`).
- Application : `ShowElement`, `ElementDetail`, `ShownValues` (masquage) ; shell : `client show`, `role show`, `group show` avec `--full`, `DetailLines`, `ValueLines`, `FindingLines` extrait de `realm open` sans changer sa sortie.
- Documentation `shell-commands.md`, `shell-basics.md`, CHANGELOG ; sample `sample/shell/catalog/`, `show.kcc`, scénario `21-shell-show.sh`.
- Décisions :
  - un élément présent dans plusieurs fichiers est lu dans la première copie qui n'est pas un fichier d'environnement (l'ordre des noms met `20-clients.qua.yaml` avant `20-clients.yaml`) ;
  - les écarts aux règles utilisent les rôles et clients de Keycloak comme à l'ouverture du realm (la cible en mode connecté) ; les valeurs de l'élément ne viennent que des fichiers ;
  - colonnes alignées comme dans l'exemple de l'EPIC ; un même rendu des clés dans « Other keys » et « Used by » (segment hors `[A-Za-z0-9_]` entre guillemets) ;
  - affichage : une clé dont le nom finit par `token` est masquée en plus de `SecretKeyNames` (AGENTS.md : jamais de jeton en sortie), `SecretKeyNames` et `realm extract` inchangés ; une valeur secrète n'est montrée que si elle est entièrement un placeholder ;
  - le nom de l'objet qui cite pour un rôle de client est `<client>/<rôle>` ; les citations à la racine d'un fichier (`defaultGroups`, `clientScopeMappings."<c>"`) n'ont pas de ligne ; les composites du rôle par défaut sont lus comme ceux de tout rôle du realm.
- Revue finale : prête avec corrections ; corrigés ensuite les jetons et les secrets partiellement variables affichés, l'indentation des non vérifiables, quatre trous de test de l'index.
- Verify : 1527 tests unitaires, 707 tests d'intégration, seules les 2 erreurs MockServer connues sous Windows (`ImportFileReaderIT$HiddenFilesTrue`) ; scénario 21 du sample vert.

Mineurs reportés :

- `UniqueIdentifierRule` signale comme doublon un élément recopié dans un fichier d'environnement ; `client show` le montre désormais (antérieur à l'EPIC-012).
- À vérifier : `realm diff` et `realm extract` ne traitent pas les clés en `token` comme des secrets (`ComparableViews`, `RealmExtraction`) ; sans conséquence s'ils n'affichent jamais leur valeur.
- `writtenKeys` lu deux fois pour un rôle ou un groupe ; `WrittenValue` refuse un élément `null` (l'adaptateur les écarte).

### US-012-03

Branche `feature/US-012-03-delete` (empilée sur l'US-012-01), plan [2026-12-16-epic-012-suppression](../plans/2026-12-16-epic-012-suppression.md).

- Port `RealmDefinitions` : `remove(folder, removals)` (calcule tous les fichiers avant d'en écrire un, ne réécrit pas un fichier inchangé, rend les fichiers écrits), `importFilesWithout(...)` (les fichiers d'import en mémoire après les retraits) ; `Removals`, `TreeObject.removeObject`.
- Domaine `DeletionPlan` ; application `DeleteElement` (cascade, refus, élément créé par Keycloak, dernier élément d'un type jugé sur tout le realm), `DeclarationDeletions.afterDeletion` (dry-run de ce que le prochain import supprime, raisons partagées avec la première déclaration).
- Shell : `client delete`, `role delete [--client]`, `group delete`, `ElementDeletion` (le déroulé commun), `DeletionLines` (plan et refus alignés comme `show`).
- Documentation `shell-commands.md`, `shell-basics.md`, `managed-resources.md`, CHANGELOG ; sample `delete.kcc`, scénario `22-shell-delete.sh` (connecté : suppression puis dry-run, code `10`).
- Décisions :
  - l'index des citations cite aussi le client pour chaque liste vide sous sa clé (`roles.client."<c>": []`, `clientRoles."<c>": []`, `composites.client."<c>": []`) : un client supprimé ne laisse aucune clé qui le nomme ; ces citations apparaissent dans « Used by » de `client show` ;
  - supprimer le dernier rôle d'un client garde `roles.client."<c>": []` (la clé de type n'est jamais retirée) ; seule la suppression du client la retire ;
  - un refus est affiché comme le plan (`<Élément> cannot be deleted: handle these citations by hand first`) ; le message « stay declared » est un avertissement `⚠` ; `1 file written` au singulier ;
  - avant d'écrire, le plan est recalculé et comparé en entier au plan montré : s'il diffère (fichier modifié pendant la question), refus code `2`, rien n'est écrit.
- Revue finale : prête avec corrections ; corrigés ensuite le plan périmé, la place du paragraphe dans `managed-resources.md`, le cas « 0 fichier écrit ».
- Verify : 1602 tests unitaires, 717 tests d'intégration, seules les 2 erreurs MockServer connues sous Windows ; `run-all.sh` complet vert (262 vérifications).

Mineurs reportés :

- Les écritures de plusieurs fichiers ne sont pas atomiques (même schéma que `realm reorganize`) : un échec d'écriture au milieu laisse les premiers fichiers écrits.
- Un parent vidé reste écrit (`clientRoles: {}`, `roles.client: {}`) ; la citation racine `roles.client."<c>": []` est libellée « role <c> » dans « Used by ».
- `DeletionRefusedException.message()` garde l'ancien format, que le shell n'utilise plus ; le commentaire d'un élément unique de liste YAML est perdu au retrait d'une valeur ; `requireFolder` appelé deux fois.

### US-012-02

Branche `feature/US-012-02-realm-settings` (empilée sur l'US-012-03), plan [2026-12-16-epic-012-reglages-du-realm](../plans/2026-12-16-epic-012-reglages-du-realm.md).

- Port `RealmDefinitions.realmWrittenKeys(folder)` : par fichier, dans l'ordre de lecture, les clés de premier niveau hors `clients`, `roles`, `groups` ; un fichier illisible est ignoré.
- Application : `RealmSettings`, `ShowElement.realm` (valeurs masquées avant d'être réunies, règles du realm et non vérifiables) ; shell : `realm show [--full]`, section `Settings:` puis `Rule findings:`, `DetailLines.unchecked` partagé avec `client show`, `role show`, `group show`.
- Documentation `shell-commands.md`, `shell-basics.md`, CHANGELOG ; sample : le realm `catalog` gagne `displayName` et un `smtpServer` à mot de passe `{{smtpPassword}}`, contrôles `Settings:` dans `21-shell-show.sh`.
- Décisions :
  - deux secrets en dur différents d'une copie à l'autre donnent une seule ligne `(hidden)` : la différence n'est pas montrée, plutôt que de laisser deviner une valeur ;
  - un fichier d'environnement n'est lu que s'il déclare `realm:` (comportement existant de la lecture des fichiers d'un realm) ;
  - masquage à l'affichage étendu (ADR-015 amendé) : clés finissant par `credential` (`bindCredential`) et toute valeur sous `credentials` (mots de passe des utilisateurs), en plus de `token` ; `SecretKeyNames`, l'import et `realm extract` inchangés.
- Revue finale : prête avec corrections ; corrigé ensuite l'affichage des `credentials` et de `bindCredential` avec `--full`.
- Verify : 1612 tests unitaires, 721 tests d'intégration, seules les 2 erreurs MockServer connues sous Windows (avant la correction des `credentials`, vérifiée par ses tests ciblés ; le verify complet de l'US-012-04 la couvre) ; sample : 21 et 22 verts après l'ajout de `--var smtpPassword`.

Mineurs reportés :

- `ShowElement.realm` lit les fichiers trois fois ; la largeur de colonne compte aussi les clés affichées sur plusieurs lignes avec `--full`.
- Sous `credentials`, le `type` (non secret) est aussi masqué.

### US-012-04

Branche `feature/US-012-04-rules-check` (empilée sur l'US-012-02), plan [2026-12-16-epic-012-rules-check](../plans/2026-12-16-epic-012-rules-check.md).

- Domaine : `KeyChange`, `ElementKeys.changed`, `Rule.fixes` (déduite par `DeclarativeRule`, écrite par `DefaultRolesRule`, aucune pour les règles de cohérence), `Fix`, `RuleEngine.examine` (une correction n'est gardée que si la règle passe ensuite ; une règle qui ne s'applique pas ou désactivée ne donne rien).
- Application `CheckRealm`, `RealmExamination`, `ElementExamination` ; le port précise que `elementKeys` suit l'ordre des fichiers.
- Shell : `rules check` (realm ouvert requis, rien n'est écrit, code `0`), marque `(fixable)` / `(by hand)` dans `FindingLines` sans changer `realm open` ni les `show`.
- Documentation `shell-commands.md`, section « Checking a realm » de `shell-rules.md`, `shell-basics.md`, CHANGELOG ; sample `rules-check.kcc` joué par `17-shell-hardened-realm.sh`.
- Décisions :
  - `realm.password-policy` est `[advice]` (comme dans `base-rules.yaml`) ; bilan au singulier pour un écart ; sous « Not checked », le realm avant les éléments ; un realm qui n'a que des valeurs non vérifiables finit par `No rule finding` ;
  - le tableau des corrections de l'ADR-015 liste tous les opérateurs sans correction (`at-most`, `at-least`) ;
  - le realm reste jugé sur la vue fusionnée de ses fichiers, la première valeur lue l'emportant (comportement existant de `realm open`) : un fichier d'environnement peut masquer une valeur non conforme du fichier commun. Les corrections écrites restent justes (US-012-05 écrit chaque fichier qui porte la clé) ; le risque est un écart non signalé. Suite proposée : examiner le realm par environnement.
- Revue finale : prête à fusionner.
- Verify : 1653 tests unitaires ; tests d'intégration : seules les 2 erreurs MockServer connues sous Windows, après relance des 23 classes d'import dont le conteneur Keycloak avait été arrêté par Docker pendant le build (274 tests relancés, tous verts) ; `run-all.sh` complet vert (273 vérifications).

Mineurs reportés :

- Les règles `not-one-of` sur une valeur simple (`device-and-ciba-grants.off`, `realm.registration.off`, `realm.duplicate-emails.off`, `realm.ssl-required`) restent `by hand` : une correction qui retire la clé ou pose une valeur permise serait à décider.
- La ligne d'un élément sous « Not checked » n'a pas les couleurs de `FindingLines.element` ; pas de test moteur d'une liste mêlant valeur interdite et placeholder.
- Une clé posée puis retirée dans une même règle donne un `KeyChange` sans effet (écarté par la réévaluation).

### US-012-05

Branche `feature/US-012-05-rules-fix` (empilée sur l'US-012-04), plan [2026-12-16-epic-012-rules-fix](../plans/2026-12-16-epic-012-rules-fix.md).

- Domaine `KeyTarget` ; port `changeKeys` (tous les fichiers calculés avant d'en écrire un), `realmKeysByFile`, `realmFile` ; `KeyViews.objectAt` (recherche par position de l'US-012-03) et `KeyViews.change`.
- Application `FixRealm` (plan, filtres, refus, application, réévaluation) et ses objets (`FixFilter`, `PlannedFix`, `ByHand`, `FixPlan`, `FixResult`, `TypeChange`), `UnknownRuleException`, `UnknownSeverityException` ; `ShownValues.shownText`.
- Shell : `rules fix [--severity] [--rule]... [--apply]`, liste à cocher `Fixes to apply`, `FixLines`, `ConsoleQuestions.canAnswer`.
- Documentation `shell-commands.md`, « Fixing a realm » de `shell-rules.md`, `shell-basics.md`, CHANGELOG ; sample : realm `to-harden`, `rules-fix.kcc`, scénario `23-shell-rules-fix.sh` (deux passes, `rules check`, import et contrôle sur Keycloak).
- Décisions :
  - une clé du realm posée va dans chaque fichier qui la porte (une clé imbriquée : le fichier qui porte son objet de premier niveau), fichiers d'environnement compris, et aussi dans le fichier du realm quand aucun fichier commun ne la porte ; une correction du realm n'est gardée que si la valeur de chaque fichier qui porte la clé est celle du plan : un placeholder ou une autre valeur dans un autre fichier la rend `by hand` ;
  - avant d'écrire, le plan est recalculé ; une correction choisie qui n'y est plus telle quelle : refus code `2`, rien n'est écrit (comme `client delete`) ; un changement sans effet (avant = après) est écarté ;
  - les valeurs d'une ligne de correction sont masquées comme dans `show` (placeholders et booléens montrés) ;
  - `1 fix written` au singulier, fichiers de `in …` dans l'ordre des noms, titre `Fixes:` en script, objet affiché `(object)` ; `in <fichier>` aussi quand deux lignes d'un même identifiant écrivent des fichiers différents ; deux copies aux corrections identiques mais au changement de type différent restent deux lignes ;
  - une chaîne à zéro initial (`"0755"`) est écrite comme du texte, plus comme un nombre.
- Revue finale : prête avec corrections ; corrigés ensuite les valeurs d'autres fichiers écrasées, le zéro initial, le fichier des copies.
- Verify : 1710 tests unitaires, 744 tests d'intégration, seules les 2 erreurs MockServer connues sous Windows ; `run-all.sh` complet vert (302 vérifications, avant la dernière vague de corrections, couverte par ses tests ciblés et `RulesFixIT`).

Mineurs reportés :

- `written` compte aussi une clé laissée parce que son parent n'est pas un objet (la réévaluation la montre) ; `--severity` n'accepte que les minuscules ; deux corrections choisies sur une même clé : la dernière l'emporte.
- Une écriture interrompue au milieu (erreur d'entrée-sortie) laisse les premiers fichiers écrits, comme `client delete`.
- Non testés : un retrait qui ne va qu'aux fichiers qui portent la clé, un changement du realm sans fichier cible (`by hand`), un écart « by hand » identique sur deux copies montré une fois.

Suites proposées :

- Examiner le realm par environnement (fichiers communs, puis chacun recouvert d'un fichier d'environnement) : `realm open`, `rules check` et `rules fix` ne masqueraient plus une valeur non conforme du fichier commun.
- `UniqueIdentifierRule` signale comme doublon un élément recopié dans un fichier d'environnement.
