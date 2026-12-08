# ADR-013 — Ergonomie du shell : dossiers de realm, sélection interactive, présentation, URL des clients

## Statut

Accepté le 04/12/2026. Complète l'[ADR-008](ADR-008-shell-edition-des-definitions.md) (shell, questions, dossiers de realm) et l'[ADR-010](ADR-010-shell-mode-connecte.md) (`kcc-targets.yaml` dans `shell.root`). Le §1 est amendé par l'[ADR-014](ADR-014-sous-dossiers-de-realm.md) (07/12/2026) : sous-dossiers d'un dossier de realm, refus du dossier mixte remplacé par « un seul realm par dossier ».

## Contexte

Les premiers essais de la 7.0.0-rc.3 sur un vrai dépôt, depuis Git Bash sous Windows, ont fait remonter :

- **Les dossiers de realm.** `realm list` liste tous les sous-dossiers de `shell.root`, `bin` compris (un dossier de JAR), et `realm open bin` ouvre un realm vide sans rien dire. Les dépôts suivent deux organisations : un dossier avec un sous-dossier par realm, ou un dossier qui **est** le realm (ses JSON directement dedans). Seule la première est prévue ; la seconde oblige à pointer `shell.root` sur le dossier parent.
- **La lecture des choix.** Les choix sont numérotés et se répondent par un numéro ; le libellé et son explication sont séparés par `—`, affiché `�` dans la console Windows. Pas de couleur, peu d'espace, une valeur par défaut écrite `[x] (Enter keeps it, - for none)`. Les libellés des types de client (« API ») ne disent pas ce qu'ils impliquent (un resource server, un secret pour l'introspection).
- **Un défaut.** Chaque question s'affiche deux fois dans certains terminaux (Git Bash) : `ConsoleQuestions.read` écrit l'invite, puis la passe au lecteur de Spring Shell, qui l'écrit à nouveau.
- **Les URL des clients.** L'« Application URL » de `client create` ne sert qu'à proposer les redirect URIs et les web origins : ni `rootUrl` ni `baseUrl` ne sont écrits, aucune variable n'est proposée (il faut taper `{{shopUrl}}` de mémoire), et les URL de déconnexion (`post.logout.redirect.uris`, front-channel, back-channel) et l'`adminUrl` ne se règlent qu'à la main dans les fichiers.

Un essai jetable (JLine 3.30.6, Java 25) a montré qu'une liste parcourue aux flèches fonctionne dans Git Bash (mintty, sans `winpty`) et dans les terminaux Windows, et que JLine retombe sur un terminal « dumb » sans console (entrée redirigée), ce qui permet un repli.

## Décision

### 1. Deux organisations de dossiers, reconnues seules (option A, choix de l'utilisateur)

Un **dossier de realm** est un dossier dont au moins un fichier `.json`, `.yaml` ou `.yml` (fichiers cachés exclus, comme à l'import) déclare la clé `realm` au premier niveau. La clé est lue sans rendre le fichier : un placeholder (`"realm": "{{env}}-shop"`) ou un fichier ouvert en lecture seule compte.

Au démarrage, le shell regarde `shell.root` :

| `shell.root` contient | Le shell |
|---|---|
| des fichiers de realm, et aucun sous-dossier de realm | ouvre `shell.root` lui-même comme le realm, et le dit (« dossier d'un seul realm ») |
| aucun fichier de realm, un seul sous-dossier de realm | l'ouvre |
| aucun fichier de realm, plusieurs sous-dossiers de realm | n'ouvre rien ; `realm list` les liste |
| des fichiers de realm **et** des sous-dossiers de realm | refuse, code `2`, en nommant les deux (aucune devinette) |
| rien de tout cela | n'ouvre rien ; `realm create` ou `realm extract` (connecté) en crée un |

`shell.realm` garde la priorité sur l'ouverture automatique (le refus d'un dossier mixte s'applique quand même : il porte sur `shell.root`). `realm list` et `realm open` ne voient que les dossiers de realm ; un autre dossier est inconnu. Un fichier qui ne se lit pas comme JSON ou YAML avant rendu (sections Mustache) compte s'il contient une ligne `realm` de premier niveau, cherchée dans le texte.

**Dans un dossier de realm, seuls les fichiers qui déclarent `realm` sont des fichiers du realm** pour le shell : chargement, `realm format`, `realm reorganize`, `realm dry-run` et `realm import`. `kcc-targets.yaml` et un fichier de règles posés à côté ne sont donc jamais lus, réécrits ni importés comme un fichier du realm. (Un fichier d'import sans `realm` ne s'importe de toute façon pas.)

En dossier d'un seul realm :
- le realm est identifié par le dossier `.` de `shell.root` ; l'invite montre le nom du dossier (`kcc:mon-realm>`), comme pour un sous-dossier, jamais un nom de realm à placeholder ;
- `kcc-targets.yaml` est lu dans ce dossier ; `realm list` le montre seul ; `realm open` et `shell.realm` acceptent son nom ou `.` ;
- `realm create` et `realm extract` sont refusés (code `2`), avec la consigne de lancer le shell sur le dossier parent.

La lecture de `shell.root` à l'import en ligne de commande ne change pas.

Option écartée : `shell.realm` et `realm open` acceptant un chemin quelconque — plus souple, mais l'utilisateur doit savoir quoi passer, ce qui est justement la difficulté remontée.

### 2. Une vraie sélection dans un terminal, les numéros sinon

Le shell utilise **JLine** pour le terminal d'une session interactive. Le module `spring-shell-jline` (même JLine 3.30.6, sélecteurs déjà écrits) est préféré s'il cohabite avec le lancement actuel du shell (`ShellLauncher`, `ShellInputProvider`) ; sinon, JLine directement, comme l'essai. Le plan de l'US-011-02 commence par ce choix.

- un choix unique se fait aux flèches ↑↓ et Entrée ; un choix multiple coche avec Espace, et une liste longue se filtre en tapant ; Ctrl+C, Ctrl+D ou Échap deux fois abandonnent la commande (`Command cancelled.`) et le shell continue, sans code `130` ni fin du programme ; à l'invite, Ctrl+C efface la ligne et Ctrl+D quitte ; le secret de `shell.target` abandonné au démarrage arrête le lancement avec le code `2`, comme un secret illisible ;
- la saisie de texte (nom, URL, secret masqué) passe par le lecteur de lignes de JLine (flèches, retour arrière, caractères accentués) ;
- l'invite des commandes passe par le même terminal.

Un terminal est **interactif** quand JLine en ouvre un qui n'est pas « dumb » : `System.console()` ne suffit pas, il est absent dans Git Bash. Quand il n'y a pas de terminal interactif (mode script, `shell.command`, `shell.script`, entrée redirigée, terminal « dumb »), le shell garde les **choix numérotés** et la lecture ligne à ligne d'aujourd'hui : les scripts, la CI et les tests ne changent pas de comportement. L'avertissement de JLine quand il ne trouve pas de terminal n'est pas affiché. La sortie utilise l'encodage du terminal, pas un UTF-8 imposé : une session interactive écrit avec l'encodage de son terminal JLine ; les messages du lanceur (démarrage, `shell.command`, `shell.script`) suivent l'encodage de la sortie standard (`stdout.encoding`, c'est-à-dire la page de code d'une console Windows), pour ne pas abîmer les accents d'une console qui n'est pas en UTF-8 ; un terminal qui ne déclare pas d'encodage (Git Bash) se règle avec `-Dstdout.encoding=UTF-8`. Le défaut de l'invite écrite deux fois disparaît.

Tout passe par le port `Questions` de l'application : seul l'adaptateur de la console change, les cas d'usage ne voient pas JLine (ADR-001).

Option écartée : garder les numéros en les rendant lisibles — moins cher, mais ce n'est pas la sélection demandée ; c'est le repli hors terminal.

### 3. Une présentation lisible et des messages explicites

- **Des couleurs partout, à sens fixe** (demande de l'utilisateur : « c'est assez triste ») :

  | Élément | Couleur |
  |---|---|
  | Succès `✔`, création `+` d'un dry-run ou d'un import, « In the files » d'un diff | vert |
  | Avertissement `⚠`, mise à jour `~`, règle `[advice]`, « Different » d'un diff | jaune |
  | Erreur `✖`, suppression `-`, règle `[required]`, « In Keycloak, not in the files » | rouge |
  | Invite : le realm ouvert ; la cible connectée | cyan ; magenta |
  | Élément sélectionné d'une liste, noms d'éléments (client, rôle, groupe) | cyan gras |
  | Titres (`? question`, `Realm 'x': n change(s)`, sections) | gras |
  | Aide, explications, valeurs par défaut, fichier et ligne, `Not compared` | gris |

  Les couleurs concernent le shell seulement (choix de l'utilisateur) : la sortie de l'import et de la normalisation en ligne de commande ne change pas. Le sens ne repose jamais sur la seule couleur : les symboles (`✔ ⚠ ✖ + ~ -`) et les libellés restent. Sans couleur hors terminal interactif, ou quand `NO_COLOR` est défini.
- **Aéré** : une ligne vide avant chaque question et autour d'un résultat.
- **Le défaut dit en clair** : `(default: <valeur>)`, Entrée le garde ; `-` donne « rien » à une réponse facultative, et une ligne d'aide grise sous la question le dit. Une liste de plus de 8 choix se filtre en tapant.
- **Symboles** : `✔ ⚠ ✖ ❯` dans une session interactive (JLine écrit en Unicode) ; la sortie du lanceur (scripts, `shell.command`) qui n'est pas en UTF-8 reçoit `OK ! X >`.
- **Les choix disent ce qu'ils impliquent** : des mots simples, puis le terme technique et la conséquence, par exemple `API (resource server)  logs nobody in, checks the tokens it receives · secret for introspection`. Même règle pour le choix du secret et les autres listes.
- **Règle d'écriture des messages** : ce qui s'est passé, où (fichier et ligne quand il y en a), et quoi faire ensuite ; aucun message qui ne dit que « invalid » sans dire pourquoi. Les messages existants sont revus selon cette règle ; aucune valeur de variable ni secret n'y apparaît (inchangé).

### 4. Les URL d'un client, avec des variables proposées

- `client create` d'une application web (SPA ou avec serveur) demande l'**URL de l'application** par une liste : les variables qui commencent une valeur d'URL du realm (`rootUrl`, `baseUrl`, `redirectUris`, `webOrigins`, `post.logout.redirect.uris` ; `{{shopUrl}}/x` et `{{shopUrl:default}}` comptent pour `shopUrl`), une **nouvelle variable** nommée d'après le client (`shop-web` → `{{shopWebUrl}}`, même règle que les secrets ; un nom déjà pris reçoit un suffixe numéroté), ou une valeur à saisir.
- De ce choix se déduisent, chacun proposé et modifiable : `rootUrl` (l'URL), `baseUrl` (`/`, relatif à `rootUrl`), les redirect URIs et les post logout redirect URIs (`<url>/*` ; écrites dans l'attribut `post.logout.redirect.uris`, séparées par `##`), les web origins (l'URL pour un SPA). Les règles de durcissement s'appliquent comme aujourd'hui.
- **Le mode script ne change pas** : sans `--url`, `rootUrl` et `baseUrl` ne sont pas écrits et rien n'échoue. Nouvelles options : `--root-url`, `--post-logout-redirect-uris` (création et édition), `--frontchannel-logout-url`, `--backchannel-logout-url`, `--admin-url` (édition).
- La création reste courte (choix de l'utilisateur) : `client edit` propose, avec leur valeur actuelle, `rootUrl`, `baseUrl` et les post logout redirect URIs pour un SPA ou une application avec serveur ; l'URL de déconnexion front-channel (qui pose `frontchannelLogout: true`) pour les deux ; l'URL de déconnexion back-channel et l'`adminUrl` pour une application avec serveur seulement. La liste des variables n'est pas reproposée : la valeur actuelle est la proposition.
- Une API ou un service n'a pas de redirect URIs à la création (inchangé) ; `client edit` d'une API ou d'un service qui a des redirect URIs ou des web origins propose de les retirer, en disant pourquoi, **réponse par défaut non** (un script ne retire donc rien sans `--redirect-uris=none`).

## Conséquences

- Nouvelle dépendance JLine (la bibliothèque, avec ses fournisseurs de terminal), et l'accès natif à déclarer pour Java 25 dans le JAR exécutable.
- Les sorties du shell changent : textes des questions, des choix et des messages. Les tests qui citent ces textes et les scénarios du sample sont mis à jour avec le changement, sans être affaiblis ; le mode script garde ses codes de sortie.
- `realm list` et `realm open` deviennent plus stricts : un dossier sans fichier de realm n'est plus un realm (changement visible, documenté).
- Documentation du shell : une section « Two layouts », les nouvelles questions de `client create` et `client edit`, la navigation au clavier, `NO_COLOR`.
- Hors périmètre : les fichiers d'un realm rangés dans des sous-dossiers (comme l'archétype, `realm-config/clients/…`), l'écriture de fichiers d'environnement (lot B de l'EPIC-010), l'édition de la ligne de commande avec complétion.
