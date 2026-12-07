# ADR-014 — Sous-dossiers d'un dossier de realm

## Statut

Accepté le 07/12/2026. Amende le §1 de l'[ADR-013](ADR-013-ergonomie-du-shell.md) (deux organisations de dossiers, refus du dossier mixte) et lève sa limite « fichiers d'un realm rangés dans des sous-dossiers ». S'appuie sur l'[ADR-004](ADR-004-moteur-de-reconciliation.md) (fusion des fichiers d'un realm) et l'[ADR-012](ADR-012-fichiers-par-environnement.md) (fichiers d'environnement).

## Contexte

Les équipes rangent les fichiers d'un realm dans des sous-dossiers, par type ou par application : l'archétype lui-même a `realm-config/clients/04-my-backend-client.yaml` et `realm-config/identity-providers/06-corporate-saml-idp.yaml`. Depuis l'US-011-01 (7.0.0-rc.4) :

- **L'import en ligne de commande** ne connaît pas les dossiers de realm : il lit `import.files.locations`, et un motif `realm-config/**/*` parcourt déjà les sous-dossiers (fichiers et dossiers cachés exclus), regroupe les fichiers par valeur de `realm` et les trie par chemin. Il n'y a rien à changer, sinon la documentation et le `kc-config.sh` de l'archétype, qui énumère ses sous-dossiers à la main.
- **Le shell** (`RealmFiles`, `RealmDefinitionFiles`, `Reorganization`) ne lit que le premier niveau d'un dossier de realm, et identifie partout un fichier par son **seul nom** : deux `clients.yaml` rangés dans deux sous-dossiers seraient confondus.
- **Le refus du dossier mixte** (ADR-013 §1) : une racine qui contient des fichiers de realm **et** des sous-dossiers qui en contiennent est refusée (`MixedRealmLayoutException`, code `2`). C'est exactement l'allure d'un dossier d'un seul realm qui range ses clients dans `clients/` : la règle doit changer.
- **La normalisation** écrit un fichier par realm et lit son entrée par `import.files.locations` : elle n'est pas concernée.

## Décision

### 1. Un dossier de realm possède tout son arbre (récursif)

Les fichiers d'un realm sont les fichiers `.json`, `.yaml` et `.yml` qui déclarent `realm` au premier niveau (règle de l'ADR-013, inchangée), **dans le dossier de realm et dans tous ses sous-dossiers, à toute profondeur**. Ils sont chargés, formatés, réorganisés, soumis au dry-run et importés par le shell exactement comme ceux du premier niveau.

- **Cachés exclus à toute profondeur**, comme à l'import : un fichier ou un dossier dont le nom commence par `.` ou que le système marque caché (`.git/`, `.idea/`, `.brouillon.yaml`) n'est jamais lu.
- **Les dossiers liés (liens symboliques) ne sont pas parcourus** : ni boucle, ni arbre pris hors du dossier. Un fichier lié se lit comme aujourd'hui, au premier niveau comme en profondeur (choix de l'architecte : le premier niveau ne change pas).
- Un fichier sans clé `realm` dans un sous-dossier (notes, `kcc-targets.yaml`) reste ignoré, comme au premier niveau.

### 2. La détection d'un dossier de realm ne change pas (choix de l'utilisateur)

Un dossier est un dossier de realm quand **au moins un fichier de son premier niveau** déclare `realm`. Les sous-dossiers ajoutent des fichiers au realm ; ils ne font pas d'un dossier un realm. `realm list` reste un coup d'œil au premier niveau de chaque sous-dossier de `shell.root` ; un dossier de regroupement (`team-a/shop/`, `team-a/billing/`) n'est pas pris pour un realm.

Option écartée : un fichier de realm n'importe où dans l'arbre suffit — plus souple, mais ambigu avec les dossiers de regroupement, et lister les realms demanderait de parcourir des arbres entiers.

### 3. Le refus du dossier mixte devient « un seul realm par dossier » (choix de l'utilisateur)

Le refus de l'ADR-013 (« des fichiers de realm et des sous-dossiers de realm ») est **retiré** : une racine qui contient des fichiers de realm est le dossier d'un seul realm, et ses sous-dossiers en font partie.

À la place : **tous les fichiers d'un dossier de realm, sous-dossiers compris, déclarent la même valeur de `realm`**, comparée telle qu'elle est écrite, avant rendu (`{{env}}-shop` égale `{{env}}-shop`, pas `shop`). Sinon, le realm n'est pas ouvert : code `2`, avec chaque valeur et les fichiers qui la déclarent. L'erreur que le refus du dossier mixte attrapait (un realm `billing` rangé sous la racine du realm `shop`) reste donc attrapée.

- Le contrôle a lieu quand un realm est **chargé** : `realm open`, ouverture automatique au démarrage (qui s'arrête alors, code `2`, comme aujourd'hui pour un dossier mixte), `shell.realm`, et toute commande qui relit le realm (`realm dry-run`, `realm import`, édition). `realm list` ne lit pas les arbres et ne le fait pas.
- Un fichier dont la valeur de `realm` ne se lit pas avant rendu (sections Mustache, reconnu par son texte, ADR-013) n'entre pas dans la comparaison.
- `MixedRealmLayoutException` disparaît, remplacée par une exception de l'application qui porte les valeurs et les fichiers (code `2`).

### 4. Un fichier est identifié par son chemin relatif

Dans le shell, un fichier du realm est désigné par son **chemin relatif au dossier de realm, avec des `/`** quel que soit le système : `00-realm.yaml`, `clients/04-my-backend-client.yaml`. C'est le nom que montrent les origines (`clients/04-my-backend-client.yaml:12`), les messages de `realm format`, le plan de `realm reorganize`, `variables list`, les constats des règles et les fichiers écartés pour l'environnement.

- **Ordre** : les fichiers sont triés **exactement comme l'import en ligne de commande** avec un motif `**`, c'est-à-dire par leur URI `file:` encodée (un dossier `équipe/` ou `mes clients/` prend le même rang des deux côtés). L'ordre compte : pour les réglages du realm, le dernier fichier l'emporte. Le même ordre sert à l'affichage et au choix du « premier fichier » du §5. Cela corrige aussi l'écart d'ordre sous Windows reporté après l'US-011-01 (choix de l'architecte).
- **Fusion et conflits inchangés** (ADR-004, ADR-012) : une ressource déclarée dans deux fichiers avec des contenus différents fait échouer l'import (code `2`) ; pour les réglages du realm lui-même, le dernier fichier dans cet ordre l'emporte.
- **Environnement** : il se lit sur le nom du fichier seul (`clients/09-test.qua.yaml` est propre à `qua`), jamais sur un nom de dossier ; un dossier `v1.2/` ne porte pas d'environnement.

Option écartée : garder le nom seul et refuser deux fichiers de même nom dans l'arbre — moins de retouches, mais deux `clients.yaml` dans deux sous-dossiers seraient refusés, et les messages ne diraient pas dans quel sous-dossier chercher.

### 5. Où le shell écrit (choix de l'utilisateur)

La règle de l'ADR-008 s'étend à l'arbre :

- un élément existant est modifié **dans son fichier**, où qu'il soit ;
- un nouvel élément va dans **le premier fichier, dans l'ordre du §4, qui déclare déjà son type et n'est pas propre à un environnement** (ADR-012) ; à défaut, dans le fichier standard (`20-clients`, `30-roles`, `40-groups`…) **à la racine du dossier de realm**, que le shell crée.

Avec l'archétype, un nouveau client va donc dans `clients/04-my-backend-client.yaml`. Un fichier par élément (`clients/<clientId>.yaml`) n'est pas déduit : hors périmètre.

`realm create` et `realm extract` écrivent comme aujourd'hui la disposition standard au premier niveau d'un nouveau dossier.

### 6. `realm reorganize` ramène tout à la racine (choix de l'utilisateur)

`realm reorganize` amène **tous** les fichiers du realm, sous-dossiers compris, à la disposition standard au premier niveau du dossier de realm. Le plan le montre (`clients/04-my-backend-client.yaml → 20-clients.yaml`) ; les fichiers vidés sont supprimés, puis les sous-dossiers devenus vides. Un sous-dossier qui garde un autre fichier (notes, fichier sans `realm`, fichier d'environnement) reste, avec ce fichier.

**Les fichiers propres à un environnement restent à leur place** (choix de l'utilisateur) : `realm reorganize` ne les fusionne, ne les déplace ni ne les renomme, où qu'ils soient (`09-test.qua.yaml`, `clients/09-test.qua.yaml`), et le plan le dit. Fondre un tel fichier dans `20-clients.yaml` l'importerait dans tous les environnements ; le risque existait déjà au premier niveau et disparaît. L'écriture dans ces fichiers relève du lot B de l'EPIC-010.

Options écartées : réorganiser le premier niveau seulement (le résultat n'est plus la disposition standard) ; refuser tant qu'un sous-dossier contient des fichiers du realm.

### 7. L'import en ligne de commande et la normalisation

- **Import** : aucun changement de code. La documentation des motifs (`import-patterns.md`) montre le motif d'un dossier de realm avec ses sous-dossiers, `realm-config/**/*` ; le `kc-config.sh` de l'archétype l'utilise au lieu d'énumérer ses sous-dossiers.
- **Normalisation** : aucun changement ; elle écrit toujours un fichier par realm.

## Conséquences

- Visible : un dossier d'un seul realm qui contient des sous-dossiers de fichiers de realm, refusé en rc.4, s'ouvre ; un dossier de realm dont les fichiers déclarent des realms différents est refusé à l'ouverture (CHANGELOG, documentation « Two layouts » et `files.md`).
- Toutes les retouches restent dans `infrastructure.source.definition` et dans l'exception de l'application ; les ports gardent leurs signatures (des chaînes dont le contenu s'élargit à un chemin relatif).
- Les tests qui attendent `MixedRealmLayoutException` changent de sens (le cas est maintenant accepté, ou refusé pour des realms différents) : modification assumée, pas affaiblissement.
- Le critère « même plan que l'import en ligne de commande » exclut les arbres qui contiennent des liens symboliques.
- Hors périmètre : un fichier par élément déduit d'un sous-dossier ; un environnement porté par un nom de dossier ; l'écriture de fichiers d'environnement (lot B de l'EPIC-010) ; la détection d'un realm par un fichier en profondeur.
