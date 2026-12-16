# ADR-015 — Consulter, supprimer et durcir depuis le shell

## Statut

Accepté le 16/12/2026. Complète l'[ADR-008](ADR-008-shell-edition-des-definitions.md) (édition des définitions, première déclaration d'un type), l'[ADR-009](ADR-009-regles-de-configuration.md) (formalisme des règles, vue des clés fournie par le port) et l'[ADR-011](ADR-011-regles-de-durcissement.md) (règles de durcissement intégrées). Respecte l'[ADR-007](ADR-007-fichiers-seule-verite.md) : le shell ne modifie que les fichiers. Cadre l'[EPIC-012](epics/EPIC-012-consulter-supprimer-durcir.md).

## Contexte

Après les EPIC-007 à 011, le shell crée et modifie des clients, des rôles et des groupes, et signale à l'ouverture d'un realm les éléments qui ne respectent pas les règles. Trois manques restent :

1. **Voir un élément.** Seules des commandes `list` et `realm show` existent : elles donnent un nom, un type et une position (`fichier:ligne`). Pour savoir quelles URL a un client, qui donne un rôle ou quels réglages a le realm, il faut ouvrir les fichiers.
2. **Supprimer un élément.** Rien ne le permet. Retirer un client à la main oblige à retrouver chaque citation de ses rôles (groupes, composites, `scopeMappings`, utilisateurs de `50-links`, rôle par défaut), sinon l'import échoue ou laisse des restes. Et retirer le dernier élément d'un type change le sens du fichier : d'après l'ADR-007, `groups: []` supprime tous les groupes de Keycloak, une clé `groups` absente n'en supprime aucun. Supprimer le dernier groupe en retirant la clé laisserait donc le groupe dans Keycloak.
3. **Mettre un realm existant au niveau des règles.** Un realm extrait (`realm extract`) ou écrit à la main n'a pas les valeurs par défaut que les règles posent à la création. Les écarts sont signalés à l'ouverture, mais il faut les corriger un par un, à la main. Une règle porte des `defaults` et des `checks`, mais rien ne dit comment réparer un écart ; et aucune commande n'écrit les réglages du realm (`00-realm`), seul `realm create` les pose.

## Décision

### 1. Le détail d'un élément : le vocabulaire du shell, puis les autres clés

Trois commandes, sur le modèle des `edit` existants et avec la même complétion :

- `client show <clientId>`, `role show <name> [--client <clientId>]`, `group show <path>`.

Le détail affiche, dans cet ordre :

1. **La position** : fichier et ligne (plusieurs fichiers si l'élément est dans des fichiers d'environnement).
2. **Les champs dans le vocabulaire du shell** (choix de l'utilisateur, option A) :
   - client : type d'application, nom, description, URL (racine, base, déconnexion front-channel et back-channel, admin), URI de redirection, URI de redirection après déconnexion, origines web, secret ;
   - rôle : propriétaire (le realm ou un client), description, composites (lus dans les clés `composites.realm` et `composites.client`, que `RoleDefinition` ne modélise pas) ;
   - groupe : chemin, rôles du realm et des clients donnés, sous-groupes.
3. **« Other keys »** : les clés du fichier que le shell ne modélise pas, **avec leurs valeurs** telles qu'elles sont écrites, placeholders compris (choix de l'utilisateur). Une liste d'objets (`protocolMappers`, `authorizationSettings`…) est résumée par son nombre d'éléments ; l'option `--full` l'affiche en entier.
4. **Les références entrantes** : qui cite l'élément. Pour un client : les groupes, composites, utilisateurs, `scopeMappings` et `clientScopeMappings` qui citent ses rôles ; pour un rôle : les groupes, rôles composites, utilisateurs, mappings et le rôle par défaut qui le donnent ; pour un groupe : les utilisateurs, `defaultGroups` et les mappers de fournisseurs d'identité.
5. **Les écarts aux règles** de cet élément, comme à l'ouverture du realm : `[required]`, `[advice]`, valeurs non vérifiables.

Règles d'affichage :

- **Hors ligne** : le détail lit les fichiers seulement, même connecté. L'état sur la cible reste le rôle de la comparaison (ADR-010).
- **Placeholders** jamais rendus : la valeur est montrée telle qu'écrite.
- **Secrets** : une clé de secret (`SecretKeyNames` : fin en `secret`, `password`, `privatekey`, `apikey`) n'affiche sa valeur que si c'est un placeholder ; une valeur en dur est remplacée par `(hidden)`. Cela vaut pour les champs comme pour « Other keys ». À l'affichage seulement, sont aussi masquées une clé dont le nom finit par `token` ou par `credential` (`bindCredential` d'une fédération LDAP) et toute valeur sous une clé `credentials` (mots de passe des utilisateurs) ; `SecretKeyNames`, l'import et `realm extract` ne changent pas.

**Le realm** (choix de l'utilisateur, option A) : `realm show` garde sa liste des clients, rôles et groupes et gagne une section **« Settings »** : les clés de premier niveau du realm, de tous ses fichiers, hors listes d'éléments, avec leurs valeurs (les listes d'objets — `clientScopes`, `authenticationFlows`… — résumées par leur nombre, `--full` pour les afficher), puis les écarts aux règles du realm. Les secrets suivent la même règle (`smtpServer.password`).

### 2. La suppression : en cascade, sur un plan confirmé

Trois commandes : `client delete <clientId>`, `role delete <name> [--client <clientId>]`, `group delete <path>`. Le realm ne se supprime pas depuis le shell.

**Cascade sur plan** (choix de l'utilisateur, option A ; option B, refuser tant que l'élément est cité, écartée : pénible, et bloquante sur des citations que le shell ne sait pas éditer) :

- La commande calcule et affiche **tout ce qu'elle retire**, par fichier et ligne :
  - un **client** : le client, ses rôles (`roles.client.<clientId>`), le compte de service s'il est dans `users` (`serviceAccountClientId`), et chaque citation de ses rôles ou de lui-même : rôles donnés par les groupes (`clientRoles.<clientId>`), composites des rôles (`composites.client.<clientId>`), composites du rôle par défaut, rôles des utilisateurs, `scopeMappings` dont `client` est ce client, `clientScopeMappings.<clientId>` et les entrées de `clientScopeMappings` qui le désignent ;
  - un **rôle** : le rôle, et sa citation dans les groupes, les composites des autres rôles et du rôle par défaut, les utilisateurs, `scopeMappings` et `clientScopeMappings` ;
  - un **groupe** : le groupe, ses sous-groupes (Keycloak les supprime aussi), sa citation (et celle de ses sous-groupes) dans `defaultGroups` et les groupes des utilisateurs.
- Puis la question `Delete these elements?`, **non par défaut**. En script, `--apply` écrit ; sans lui, rien n'est écrit, la commande se termine par `Nothing written: run again with --apply` et le code `0` (comme `realm reorganize`).
- Une citation retirée d'une liste laisse la liste, même vide (un groupe sans rôle garde `realmRoles: []` s'il l'avait) ; une clé d'objet devenue vide (`clientRoles.<clientId>`) est retirée.

**Refus** (code `2`, rien n'est écrit, la liste des citations à traiter à la main est affichée) quand une citation ne se retire pas proprement :

- un mapper de fournisseur d'identité (`identityProviderMappers`) qui donne le rôle ou le groupe ;
- des `authorizationSettings` (politiques, ressources) qui citent le client, le rôle ou le groupe ;
- une valeur qui contient un placeholder et pourrait désigner l'élément : le shell ne peut pas savoir si elle le désigne. La comparaison se fait sur le texte écrit, comme le `for` des désactivations (ADR-009) : une valeur égale au texte écrit de l'élément (placeholders compris) est une citation sûre, retirée. *Choix de conception :* une autre valeur à placeholder ne bloque que si ses parties fixes sont compatibles avec le nom de l'élément, chaque placeholder valant n'importe quel texte, de part et d'autre : `{{env}}-admin` bloque la suppression de `qua-admin`, pas celle de `admin` ni de `viewer` ; `{{role}}` bloque tout rôle du même endroit. Sinon, dans un realm très variabilisé, presque toute suppression serait refusée.

**Autres refus** (code `2`) :

- un élément créé par Keycloak (`realm-management`, `account`, `offline_access`, `default-roles-<realm>`…), connu par le realm de référence ou la cible (ADR-010) ;
- un realm en lecture seule (ADR-008) ;
- un fichier touché qui n'est pas au format de l'outil : même message et même proposition de `realm format` qu'une modification.

**Une clé de type n'est jamais retirée.** *Choix de conception :* une suppression retire l'élément de sa liste, jamais la clé de type (`clients`, `groups`, `roles.realm`), même quand le fichier n'a plus d'élément de ce type. Un fichier commun qui garde `clients: []` alors que les clients restants sont dans des fichiers d'environnement garde ainsi le type nettoyé dans tous les environnements (piège de l'ADR-012).

**Le dernier élément d'un type**, jugé sur tout le realm comme la première déclaration (ADR-008). La suppression du dernier client, rôle du realm, rôle d'un client ou groupe laisse la **liste vide** (`groups: []`), jamais une clé absente : le type reste déclaré, et le prochain import supprime bien l'élément de Keycloak (ADR-007). Le plan le dit : `The groups stay declared (groups: []): at the next import, Keycloak keeps no group missing from the files.` Pour un client, `roles.client.<clientId>` est retiré : Keycloak supprime les rôles avec le client.

**Mode connecté.** Le plan ajoute ce que le prochain import supprimera sur la cible, par le dry-run déjà utilisé pour la première déclaration d'un type (ADR-010, `DeclarationDeletions`) : sur les fichiers tels qu'ils seront après la suppression, avec les seules valeurs de variables que la session connaît, rien demandé, aucune valeur affichée. S'il ne peut pas tourner, la raison est donnée comme pour la première déclaration, et la commande continue.

**Fichiers d'environnement** (ADR-012) : un élément présent dans plusieurs fichiers (`20-clients.yaml` et `20-clients.qua.yaml`) est retiré de chacun, et ses citations dans chacun ; le plan nomme chaque fichier.

### 3. Les recommandations de sécurité : `rules check` et `rules fix`

**`rules check`** affiche, à tout moment, toutes les violations des règles pour le realm ouvert : les règles désactivées et leurs raisons, puis le realm, puis chaque élément (fichier et ligne), `[required]` avant `[advice]`, puis les valeurs non vérifiables. Chaque écart est marqué **`fixable`** ou **`by hand`**. La commande n'écrit rien et rend le code `0` (*choix de conception* : une vérification bloquante pour la CI est un autre sujet, déjà prévu par l'ADR-009).

**Une correction est déduite de la règle** (choix de l'utilisateur, option A ; option B, un champ `fix:` explicite dans le formalisme, écartée : elle change l'ADR-009, oblige à compléter chaque règle et ne corrige rien pour les règles des organisations qui ne l'ont pas). Le formalisme des règles ne change pas. Pour une vérification fausse d'une règle qui s'applique, dans l'ordre :

| Cas | Correction |
|---|---|
| La clé est **absente**, la règle a une valeur par défaut sur cette clé, et cette valeur rend la vérification vraie | poser la valeur par défaut |
| `equals: v` | poser `v` |
| `absent` | retirer la clé |
| `not-one-of` sur une liste | retirer de la liste les valeurs interdites |
| Tout autre cas sur une clé écrite ou sans valeur par défaut qui passe (`matches`, `none-matches`, `one-of`, `at-most`, `at-least`, `not-one-of` sur une valeur simple, `present`) | aucune : `by hand` |

- *Choix de conception :* une valeur par défaut ne remplace jamais une valeur écrite, comme à la création (ADR-009). Une `passwordPolicy` écrite mais trop faible reste `by hand` (ses autres clauses seraient perdues) ; une liste `defaultDefaultClientScopes` écrite perd seulement ses valeurs interdites (`not-one-of`), les scopes propres au realm restent.
- Une règle Java fournit sa propre correction, ou aucune. `realm.default-roles.no-offline-access` retire `offline_access` et `uma_authorization` des composites du rôle par défaut ; les règles de cohérence (identifiant unique, rôles définis) n'en ont pas.
- Retirer une URI de redirection `*` serait mécanique, mais laisserait un client sans URI : `none-matches` reste `by hand`.
- Une valeur qui contient un placeholder n'est jamais corrigée (elle n'est d'ailleurs pas jugée, ADR-009).
- Une règle désactivée, pour tous les éléments ou par `for`, ne propose aucune correction.
- Une correction n'est retenue que si la règle redevient vraie sur la vue des clés corrigée ; sinon l'écart est `by hand`.

**`rules fix`** calcule les corrections et les présente en **liste à cocher** (choix de l'utilisateur, option B), une ligne par correction, **toutes cochées** par défaut, décochées avec Espace (`TerminalSelector`, choix multiple de l'ADR-013) ; hors terminal, choix numérotés comme partout. Chaque ligne dit l'élément, la clé, l'avant et l'après, et la règle : `shop-web  implicitFlowEnabled: true -> false  (client.implicit-flow.off)`. Puis les écarts `by hand`, avec le message de leur règle. Après écriture, les règles sont réévaluées et la commande dit ce qui reste.

- Options `--severity required|advice` et `--rule <id>` (répétable) : elles restreignent les corrections proposées, en session comme en script.
- En script, `--apply` applique toutes les corrections retenues par les options ; sans lui, le plan est affiché, rien n'est écrit, code `0` (`Nothing written: run again with --apply`).
- **Type d'application.** Une correction peut faire correspondre un client « custom » à un type (couper le flow implicite d'un client front-end). La ligne l'annonce (`type: custom -> spa`). *Choix de conception :* les valeurs par défaut du nouveau type ne sont pas ajoutées dans la même passe, pour que le plan reste celui qu'on a vu ; un second `rules fix` les propose.
- **Réglages du realm.** Une clé du realm est écrite dans le fichier qui la porte déjà, sinon dans le fichier qui porte la clé `realm` au premier niveau (`00-realm` dans l'organisation standard, ADR-014).
- **Plusieurs copies.** *Choix de conception :* un élément ou une clé du realm écrit dans plusieurs fichiers (fichier commun et fichiers d'environnement) doit y avoir le même contenu (ADR-004) : la correction est écrite dans chaque copie, et la ligne du plan nomme chaque fichier.
- Mêmes refus qu'une modification : realm en lecture seule, fichier non formaté.

### 4. Construction : un index des références fourni par le port

Choix de l'utilisateur, option 1. Les options écartées :

- **L'adaptateur de fichiers fait toute la suppression** (`delete(folder, ref)` qui cherche et retire dans les arbres) : le moins de code, mais le plan serait calculé deux fois (à blanc puis pour de vrai), la logique de cascade et de refus serait dans l'infrastructure (contre l'ADR-008), et le détail referait sa propre recherche.
- **Modéliser dans le domaine tout ce qui cite** (utilisateurs, mappings, mappers, rôle par défaut) : beaucoup de modèles pour des éléments que le shell n'édite pas, contre le choix de l'ADR-009 de parler en clés pour ce que le shell ne modélise pas.

La décision :

- **Le port `RealmDefinitions` fournit un index des citations** du dossier : pour chaque citation, l'élément cité (client, rôle du realm, rôle d'un client, groupe), l'élément qui cite (son type, son identifiant ou sa position), la clé, le fichier et la ligne, et si elle est **retirable** (une valeur dans une liste ou une clé d'objet) ou non (mapper, `authorizationSettings`, placeholder). L'adaptateur connaît déjà les clés : c'est la seule traduction fichiers → citations.
- **L'application décide** : le détail (`ShowElement`), le plan de suppression (`DeleteElement` : cascade, refus, dernière déclaration) et le plan de corrections (`FixRealm`). Ces cas d'usage se testent sans fichiers.
- **Le domaine** gagne, sur l'interface `Rule`, une méthode qui rend les corrections d'une vérification fausse (`fixes(vue des clés)`) : déduite pour les règles déclaratives (tableau ci-dessus), écrite pour les règles Java. Les objets de plan (`DeletionPlan`, `KeyChange`) sont du domaine, en Java pur.
- **Le port reçoit deux écritures génériques** : retirer (un élément, une valeur d'une liste, une clé) et poser des clés (sur un élément ou sur le realm). Elles passent par la réécriture depuis l'arbre (ADR-008), un fichier écrit une fois par commande.

```text
infrastructure.cli.shell          commandes show, delete, rules check, rules fix ; affichage des plans
        │
application.definition            ShowElement, DeleteElement, CheckRealm, FixRealm ;
        │                         port RealmDefinitions : index des citations, retirer, poser des clés
domain.definition(.rules)         Citation, DeletionPlan, KeyChange ; Rule.fixes, déduction pour DeclarativeRule
        ▲
infrastructure.source.definition  lecture des citations dans les arbres, retrait et écriture de clés
```

## Conséquences

- Un développeur lit un élément, son usage et ses écarts sans ouvrir les fichiers ; les clés non modélisées restent visibles.
- Une suppression ne laisse ni citation orpheline ni type qui cesse d'être déclaré ; ce qui ne se retire pas proprement bloque, avec la liste, plutôt que de laisser un import en échec.
- Un realm extrait ou écrit à la main se met au niveau des règles en une commande, sans changer le formalisme : les règles des organisations corrigent aussitôt ce que leurs `equals`, `absent`, `not-one-of` et valeurs par défaut décrivent.
- Le port `RealmDefinitions` grossit (index, retrait, écriture de clés) ; l'index sert aux trois fonctions.
- Les corrections qui demandent un choix (une vraie URL à la place de `*`, un niveau de `sslRequired`) restent à la main.
- Reportés : la suppression d'un realm, l'édition des citations (composites, mappings) une par une, une vérification des règles bloquante en CI.
