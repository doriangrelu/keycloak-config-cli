# EPIC-011 — Ergonomie du shell

**Statut :** Terminée
**ADR :** [ADR-013](../ADR-013-ergonomie-du-shell.md), [ADR-014](../ADR-014-sous-dossiers-de-realm.md), [ADR-008](../ADR-008-shell-edition-des-definitions.md), [ADR-010](../ADR-010-shell-mode-connecte.md)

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

L'US-011-01 est indépendante. L'US-011-02 précède l'US-011-03 et l'US-011-04, qui s'appuient sur son terminal. L'US-011-05 (7.0.0-rc.5) prolonge l'US-011-01 et ne touche pas au terminal : elle est indépendante des US-011-02 à 04.

### US-011-01 — Les dossiers de realm reconnus seuls

**Statut :** Terminée
Un dossier de realm est un dossier dont un fichier `.json`, `.yaml` ou `.yml` déclare la clé `realm` au premier niveau, lue sans rendu ; seuls ces fichiers sont ceux du realm pour le shell (`kcc-targets.yaml` posé à côté n'est jamais lu comme tel). `realm list` et `realm open` ne voient que ceux-là. Au démarrage : `shell.root` qui contient des fichiers de realm est ouvert comme le realm (dossier d'un seul realm, `kcc-targets.yaml` lu dedans, `realm create` et `realm extract` refusés) ; un seul sous-dossier de realm est ouvert ; un dossier mixte est refusé (code `2`). `shell.realm` garde la priorité. Documentation « Two layouts », CHANGELOG, scénario du sample sur un dossier d'un seul realm et sur une racine qui contient un dossier `bin`.

### US-011-02 — Le terminal interactif : sélection aux flèches, saisie, repli

**Statut :** Terminée
JLine pour une session interactive : choix unique aux flèches, choix multiple avec Espace et filtre, saisie de texte et de secret, invite des commandes ; Ctrl+C abandonne la commande en cours. Sans terminal interactif : choix numérotés et lecture ligne à ligne inchangés, avertissement de JLine masqué. Correction de l'invite écrite deux fois ; sortie en UTF-8. Tests de l'adaptateur sur un terminal simulé, et non-régression du mode script (tests et sample).

### US-011-03 — Couleurs, aération et messages explicites

**Statut :** Terminée
La palette de l'ADR-013 sur toute la sortie (questions, choix, résultats, invite, dry-run et import, diff, constats des règles), sans couleur hors terminal ou avec `NO_COLOR`. Une ligne vide avant chaque question et autour d'un résultat ; `(default: …)` ; libellés des types de client et du choix du secret avec le terme technique et la conséquence ; revue des messages selon la règle « quoi, où, que faire ». Documentation du shell et CHANGELOG.

### US-011-04 — Les URL d'un client, avec des variables proposées

**Statut :** Terminée
`client create` (SPA, application avec serveur) : l'URL de l'application choisie parmi les variables d'URL du realm, une nouvelle variable nommée d'après le client, ou une valeur ; `rootUrl`, `baseUrl`, redirect URIs, post logout redirect URIs et web origins en découlent, proposés et modifiables. `client edit` : URL de déconnexion front-channel et back-channel et `adminUrl` ; une API qui a des redirect URIs se voit proposer de les retirer. Règles de durcissement inchangées. Documentation et sample.

### US-011-05 — Les sous-dossiers d'un dossier de realm

**Statut :** Terminée (7.0.0-rc.5)
Décision : [ADR-014](../ADR-014-sous-dossiers-de-realm.md). Les fichiers de realm des sous-dossiers d'un dossier de realm, à toute profondeur (cachés exclus, dossiers liés non parcourus), sont chargés, formatés, réorganisés, soumis au dry-run et importés par le shell comme ceux du premier niveau. La détection d'un dossier de realm reste au premier niveau. Un fichier est désigné par son chemin relatif avec des `/` (origines, messages, plan de réorganisation, fichiers écartés pour l'environnement), dans l'ordre de l'import en ligne de commande. Le refus du dossier mixte est retiré ; à la place, tous les fichiers d'un dossier de realm déclarent la même valeur de `realm` avant rendu, sinon refus à l'ouverture (code `2`, valeurs et fichiers nommés). Un nouvel élément va dans le premier fichier qui déclare son type et n'est pas propre à un environnement, sinon dans le fichier standard à la racine du realm ; `realm reorganize` ramène tout à la racine, sauf les fichiers d'environnement laissés à leur place, et supprime les sous-dossiers vidés. Import en ligne de commande : documentation du motif `**` et `kc-config.sh` de l'archétype. Documentation du shell (« Two layouts », `files.md`), CHANGELOG, scénario du sample avec des sous-dossiers.

Critères d'acceptation :

- Un dossier d'un seul realm avec `clients/` et `identity-providers/` (l'archétype) s'ouvre ; `realm show`, `realm dry-run` et `realm import` voient les éléments des sous-dossiers, avec leur chemin relatif.
- Deux fichiers de même nom dans deux sous-dossiers sont deux fichiers distincts, chacun modifié à sa place.
- Un fichier ou un dossier caché, un fichier sans `realm` dans un sous-dossier, ne sont jamais lus, réécrits ni importés.
- Un sous-dossier dont les fichiers déclarent un autre realm fait refuser l'ouverture (code `2`), au démarrage comme par `realm open` ; `realm list` reste au premier niveau.
- `client edit` modifie un client dans son fichier de sous-dossier ; `client create` écrit dans le premier fichier des clients, dans l'ordre des chemins.
- `realm reorganize` montre et applique le passage des fichiers des sous-dossiers vers la disposition standard ; un sous-dossier qui garde un fichier sans `realm` ou un fichier d'environnement reste, et ce fichier n'est pas touché.
- `client create` n'écrit jamais dans un fichier d'environnement.
- `clients/09-test.qua.yaml` est écarté hors de `qua` par le dry-run du shell, avec son chemin relatif dans le message.
- Le dry-run du shell et l'import en ligne de commande avec `<dossier>/**/*` donnent le même plan, dans le même ordre de fichiers, y compris avec un dossier `équipe/` ou `mes clients/` (hors liens symboliques).

## Hors périmètre

- Un fichier par élément déduit d'un sous-dossier (`clients/<clientId>.yaml`) ; un environnement porté par un nom de dossier (ADR-014).
- L'écriture de fichiers d'environnement par le shell (lot B de l'EPIC-010).
- La complétion des commandes et de leurs options.

## Points de vigilance

- Le mode script ne doit changer ni de comportement ni de codes de sortie ; ses textes peuvent changer avec l'US-011-03, tests et sample mis à jour sans être affaiblis.
- Git Bash (mintty) est le terminal de référence de l'utilisateur ; Windows Terminal, PowerShell, cmd, Linux et macOS doivent aussi fonctionner.
- Aucune valeur de variable ni secret à l'écran, couleurs ou pas.

## Réalisé

### US-011-01

Branche `feature/US-011-01-realm-folders`, plan [2026-12-04-epic-011-dossiers-de-realm](../plans/2026-12-04-epic-011-dossiers-de-realm.md).

- `infrastructure.source.definition.RealmFiles` : un fichier `.json`, `.yaml` ou `.yml` non caché est un fichier de realm s'il déclare `realm` au premier niveau, lu sans rendu ; un fichier qui ne se lit pas avant rendu est reconnu par son texte (`realm:` en colonne 0 en YAML, `"realm":` quelle que soit l'indentation ou sur la ligne d'ouverture en JSON). Chargement, `realm format`, `realm reorganize`, `realm dry-run` et `realm import` ne voient que ces fichiers : `kcc-targets.yaml` n'est jamais lu comme un fichier du realm.
- `RealmDefinitionFiles` : `realm list` et `realm open` ne voient que les dossiers de realm (un sous-dossier illisible n'en est pas un) ; une racine qui contient des fichiers de realm est le dossier d'un seul realm (nom du dossier ou `.`, remplacé par le nom du dossier dans l'invite et les messages) ; une racine mixte est refusée (`MixedRealmLayoutException`, code `2`).
- `realm create` et `realm extract` refusent dès le départ, avant toute question et avant l'appel à Keycloak, un nom déjà pris à la racine (sans tenir compte de la casse, même un dossier vide) et la racine d'un seul realm (`SingleRealmFolderException`, code `2`).
- `ReadRealms.startingFolder` et `ShellLauncher` : au démarrage, la racine d'un seul realm est ouverte dans tous les modes, le seul sous-dossier de realm en session interactive seulement ; `shell.realm` garde la priorité, une racine mixte arrête le lancement.
- Documentation : section « Two layouts » du shell, `files.md`, `commands.md`, CHANGELOG ; sample `sample/shell/single-realm/` et scénario `19-shell-realm-folders.sh`.
- Revue finale : prête à fusionner avec corrections ; corrigés ensuite le refus tardif de `realm create`/`realm extract`, les parcours répétés des dossiers, un sous-dossier illisible, `.` affiché dans l'invite, les fichiers de realm cachés ; le verify complet a ensuite révélé un JSON dont la clé `realm` est sur la ligne d'ouverture, corrigé.
- Décisions : un dossier existant vide n'est pas accepté par `realm create` (comportement de la rc.3) ; la recherche de `"realm"` dans le texte d'un JSON accepte toute indentation.
- Verify : 1258 tests unitaires, 670 tests d'intégration, seules les 20 erreurs MockServer connues sous Windows.

Mineurs reportés :

- L'ordre d'import du shell peut différer de celui de l'import en ligne de commande sous Windows.
- Un fichier sans clé `realm` portant un nom standard peut être écrasé par `realm reorganize` ou recevoir un élément lors d'une édition.
- L'ouverture automatique ne signale pas un realm en lecture seule.
- Un JSON sur une ligne, illisible avant rendu, dont la première clé n'est pas `realm`, n'est pas reconnu par la recherche dans le texte.
- Le test d'un sous-dossier illisible ne s'exécute que sous POSIX ; un test de script vérifie le code `2` de façon indirecte.

### US-011-02

Branche `feature/US-011-02-terminal`, plan [2026-12-07-epic-011-terminal-interactif](../plans/2026-12-07-epic-011-terminal-interactif.md).

- JLine 3.30.6 utilisé directement (pas `spring-shell-jline`) ; `NoSpringShellJLine` écarte l'autoconfiguration JLine de Spring Shell, si bien qu'aucun terminal n'est ouvert hors d'une session interactive (import, normalisation, `shell.command`, `shell.script`). `org.jline..` n'est vu que d'`infrastructure.cli.shell` (`ArchitectureTest`).
- `ShellTerminal` : terminal système cherché d'abord avec les fournisseurs natifs (`ffm`, `jni`), puis, s'ils ne donnent pas de terminal, avec ceux par défaut de JLine (`exec`, nécessaire à Git Bash/mintty) ; repli sur un terminal `dumb`, sans jamais lever d'exception. Une session est interactive quand le terminal n'est ni `dumb` ni `dumb-color`.
- `TerminalSelector` : choix unique aux flèches, choix multiple avec Espace, filtre au-delà de 8 choix, fenêtre qui suit la taille réelle du terminal ; Ctrl+C, Ctrl+D ou Échap deux fois annulent la commande (`Command cancelled.`), le shell continue. Les attributs du terminal (mode brut, ISIG) sont toujours rendus.
- `TerminalInputReader`, `TerminalInputProvider`, `TerminalShellRunner`, `InteractiveRunners` : invite et saisie par JLine, secret masqué, expansion des événements désactivée (`\` et `!` lus tels quels) ; Ctrl+D à l'invite quitte le shell. La connexion au démarrage (`shell.target`) écrit dans le terminal ; Ctrl+C sur son secret arrête le lancement avec le code `2`, sans trace.
- `ConsoleQuestions` : liste aux flèches avec un `SelectingReader`, choix numérotés inchangés sinon ; l'invite n'est écrite qu'une fois ; un `%` n'est échappé qu'une fois ; un secret qui ne peut pas être masqué avertit sur sa ligne puis pose sa question une fois ; une annulation n'est jamais prise pour une réponse vide.
- La sortie du lanceur suit l'encodage de la sortie standard (ADR-013 §2 amendé) ; le terminal JLine garde le sien.
- Documentation : section « Keyboard » du shell, `commands.md`, CHANGELOG ; ADR-013 §2 amendé (encodage, Ctrl+C sans code 130).
- Revue finale : prête à fusionner avec corrections ; corrigés ensuite Ctrl+C dans une liste qui fermait le shell, les antislashs retirés et `!` interprété par JLine, Ctrl+C sur le secret du démarrage, l'encodage forcé en UTF-8, la sonde `exec` à chaque démarrage, une invite de secret laissée en mode script.
- Décisions : un test existant de `ConsoleQuestionsTest` adapté à l'invite écrite par `ConsoleQuestions` ; le fournisseur `exec` reste en production pour Git Bash, les tests n'utilisent que des terminaux simulés.
- Verify : 1316 tests unitaires, 676 tests d'intégration, seules les 20 erreurs MockServer connues sous Windows ; sample : 222 contrôles. Essai manuel de l'utilisateur concluant (terminal de l'application et Git Bash).

Mineurs reportés :

- À l'annulation, la liste reste affichée au-dessus de `Command cancelled.`.
- Dans Git Bash, `shell.command` et `shell.script` écrivent dans l'encodage de la sortie standard (un tube, donc Cp1252) : accents mal affichés sans `-Dstdout.encoding=UTF-8`.
- `exit-codes.md` ne cite pas le secret du démarrage du shell pour le code `2`.
- La détection d'un lecteur qui masque la saisie repose sur la réflexion ; un lecteur qui en enveloppe un autre pourrait lire un secret en clair sans avertir (aucun cas aujourd'hui).
- Le repli `dumb` de `ShellTerminal` lit et écrit directement `System.in`/`System.out`.

### US-011-03

Branche `feature/US-011-03-colours`, plan [2026-12-07-epic-011-couleurs-et-messages](../plans/2026-12-07-epic-011-couleurs-et-messages.md).

- `ShellStyle` et `Tone` : la palette de l'ADR-013 (titres en gras, noms en cyan gras, succès en vert, avertissements en jaune, erreurs en rouge, détails en gris) dans une session JLine colorée ; aucune couleur hors terminal, avec `NO_COLOR` ou un terminal `dumb`. Symboles `✔ ⚠ ✖ ❯` dans une session ; `OK ! X >` seulement pour la sortie du lanceur (scripts, `shell.command`) quand elle n'est pas en UTF-8.
- Aération : une ligne vide avant chaque question et autour d'un résultat dans une session colorée ; une session sans couleur reste compacte. `(default: …)` sur les questions, libellés des types de client et du choix du secret avec le terme technique et sa conséquence.
- Couleurs du dry-run, de l'import, de la comparaison et des constats des règles (`ReportColours`) ; messages revus selon la règle « quoi, où, que faire » (realm absent de la cible, rôle inconnu, nom déjà pris, échec d'authentification).
- Erreurs : une commande en échec s'affiche `✖ <message>` en rouge, sans « Unable to run command » ; une commande inconnue s'affiche `✖ Command x not found`, suivie de la liste colorée des commandes.
- Aide : `ShellHelp` remplace l'aide de Spring Shell au lancement (même nom, groupe et description, texte identique sans couleur) ; `HelpColours` met en gras les titres et les groupes (une ligne vide avant chaque groupe), en cyan gras les commandes et les options, en gris les types et `[Optional…]`, en jaune `[Mandatory]`.
- Retour arrière sous Windows : avec `TERM=xterm-256color` (Git Bash/mintty, terminal de l'application), JLine 3.30 traduit Backspace en U+FFFF au lieu de DEL, affiché en carrés. `ShellTerminal.erasingWithWindowsBackspace` enveloppe le widget `self-insert` des lecteurs de l'invite et des questions ; le filtre des listes efface aussi. Vérifié dans mintty avec le JAR final.
- Documentation : section « Colours » du shell, `commands.md`, `rules.md`, CHANGELOG ; ADR-013 §3 (symboles dans une session JLine).
- Revue finale : prête avec corrections ; corrigés le message d'authentification qui citait `kcc-targets.yaml` pour le secret, l'indication de `realm extract` sur un realm inconnu, le double marqueur « ⚠ Warning: », des citations de la documentation. Décision : les symboles Unicode restent dans une session JLine, le terminal étant forcé en UTF-8.
- Retours de l'essai manuel : Backspace et aide colorée corrigés, revus (aucun constat important), essai de l'utilisateur concluant dans Git Bash.
- Verify : 1405 tests unitaires, 690 tests d'intégration, seules les 20 erreurs MockServer connues sous Windows ; sample : 225 contrôles.

Mineurs reportés :

- `<commande> --help` est écrit par Spring Shell, sans couleur.
- `ShellTerminal` passe `ffm,jni` à `TerminalBuilder.provider`, qui n'attend qu'un nom : il faudrait `providers` (le repli vers les fournisseurs par défaut masque l'erreur).
- `HelpColours` : une description sur plusieurs lignes dans la liste serait prise pour un groupe ; pas d'exemple de section ARGUMENTS ni de fin de ligne CRLF dans les tests.
- L'aide est remplacée avant le contrôle commande/script du lanceur (sans effet, l'opération étant idempotente).
- La ligne de démarrage n'a pas de `✔` ; la connexion au démarrage reste sans symbole en cas d'échec ou d'annulation.
- Une question à choix numérotés affiche `(current)` et non `(default: n)`.
- Les préfixes `Realm '` et `Dry run:` de `ReportColours` dépendent du texte de `DryRunReport`, la section de comparaison est reconnue par son titre exact.
- L'indication d'un realm absent de la cible s'affiche aussi pour `realm extract` ; la suite d'un rôle client inconnu renvoie aux rôles du realm ; un nom déjà pris ne dit pas d'en choisir un autre.
- Aucun test ne fixe le chemin du jeu de caractères du terminal (`OK ! X >` sur un terminal US-ASCII) ni les tons de `[advice]`, `[required]` et `Not checked`.

### US-011-04

Branche `feature/US-011-04-client-urls`, plan [2026-12-09-epic-011-url-des-clients](../plans/2026-12-09-epic-011-url-des-clients.md).

- Domaine : `ClientUrls` (`rootUrl`, `baseUrl`, `adminUrl`, post logout redirect URIs, URL de déconnexion front-channel et back-channel), composant de `ClientDefinition` ; `SecretVariableNames.clientUrl` (`shop-web` → `shopWebUrl`).
- Fichiers : `ClientKeys` lit et écrit ces URL ; les attributs `post.logout.redirect.uris` (séparés par `##`, un `##` dans un placeholder ne coupe pas), `frontchannel.logout.url` et `backchannel.logout.url` ne sont plus dans la map des attributs ; `frontchannelLogout: true` n'est écrit que si l'URL front-channel est nouvelle ou changée, un fichier inchangé reste identique ; un objet `attributes` vidé est retiré.
- `client create` : liste `Application URL` (`ClientUrlChoices`) — variables qui commencent une URL d'un client du realm, triées, nouvelle variable numérotée si le nom est pris, autre valeur — sans choix proposé, pour qu'un script sans `--url` ni les deux listes échoue comme avant ; valeurs proposées : root URL, base URL `/`, redirect et post logout `<url>/*`, web origins pour un SPA. `--root-url` seul tient lieu d'URL. Options `--root-url`, `--post-logout-redirect-uris` (`ClientUrlAnswers`).
- `client edit` : root URL, base URL, post logout, front-channel pour un SPA ou une application avec serveur, plus back-channel et `adminUrl` pour cette dernière ; un service ou une API avec redirect URIs ou web origins se voit proposer leur retrait (non par défaut) ; un client personnalisé garde ses URL. Options `--base-url`, `--frontchannel-logout-url`, `--backchannel-logout-url`, `--admin-url`.
- Documentation (`shell-commands.md`), CHANGELOG, sample : `create-realm.kcc` et scénario `10-shell-create-and-import.sh` (URL proposées et URL front-channel vérifiées dans Keycloak).
- Revue finale : non prête, trois constats importants corrigés avec un test chacun : un `##` dans la valeur par défaut d'un placeholder rendait le realm illisible, un script sans `--url` écrivait une variable que personne n'avait nommée (contraire à l'ADR-013 §4 : la liste ne propose plus rien), `--root-url` sans `--url` donnait des URL incohérentes.
- Verify : 1469 tests unitaires, 697 tests d'intégration, seules les 20 erreurs MockServer connues sous Windows ; sample : 226 contrôles.

Mineurs reportés :

- `client edit` normalise `a####b`, `a##` et un attribut de post logout vide.
- En script, `--admin-url -` (et les autres options d'une URL seule) écrit `-` tel quel : on ne peut pas retirer une URL par option.
- Une application avec serveur devenue API ou service garde root URL, base URL, post logout et URL front-channel ; des post logout seuls ne déclenchent pas la proposition de retrait.
- Les options d'URL sur un client personnalisé sont ignorées sans être refusées.
- Le contrôle de `frontchannelLogout` du sample peut passer par la valeur par défaut de Keycloak.
- Une API devenue SPA ne se voit pas proposer d'URL ; `{{scheme}}://{{host}}` propose `{{scheme}}`.

### US-011-05

Branche `feature/US-011-05-realm-subfolders`, plan [2026-12-07-epic-011-sous-dossiers-de-realm](../plans/2026-12-07-epic-011-sous-dossiers-de-realm.md).

- `RealmFiles.realmFiles` parcourt l'arbre du dossier de realm (cachés exclus, dossiers liés non parcourus, racine liée lue, sous-dossier illisible en erreur) et trie par l'URI `File.toURI()`, la forme que donne Spring 7.0.3 à l'import en ligne de commande ; `RealmFiles.relativeName` désigne un fichier par son chemin relatif avec des `/`.
- `RealmDefinitionFiles` : origines, sources, `realm format`, écriture et fichiers d'import par chemin relatif ; un nouvel élément ne va jamais dans un fichier d'environnement ; le fichier écarté pour l'environnement est montré avec son chemin (`EnvironmentSelection.skippedMessage(fileName, shownName)`).
- `DifferentRealmsInFolderException` (code `2`) remplace `MixedRealmLayoutException` : contrôle au chargement et à la lecture des fichiers d'import, jamais à `realm list` ; l'ouverture au démarrage s'arrête sur un dossier dont les fichiers déclarent des realms différents.
- `Reorganization` : seuls les fichiers du premier niveau ont un rang standard ; les fichiers des sous-dossiers vont à la racine, puis sont supprimés avec les sous-dossiers vidés (un échec de suppression d'un dossier vide est ignoré) ; les fichiers d'environnement restent en place (`ReorganizationPlan.kept`, ligne `Kept for its environment`).
- Documentation (« Two layouts », `files.md`, `commands.md`, `import-patterns.md`), CHANGELOG, `kc-config.sh` de l'archétype en `realm-config/**/*.yaml`, sample `sample/shell/sub-folders/` et scénario `20-shell-realm-sub-folders.sh` (passé seul, 8 contrôles).
- Revue finale : prête avec corrections ; corrigés un test d'intégration de `ShellLauncher` resté sur l'ancien message, l'échec après une réorganisation réussie, la ligne du sample, la double lecture de l'arbre, la clé d'insertion d'un nouveau fichier, et ajoutés les tests de deux fichiers de même nom, des sous-dossiers imbriqués et de l'ordre du dernier fichier.
- Verify : 1286 tests unitaires, 673 tests d'intégration, seules les 20 erreurs MockServer connues sous Windows.

Mineurs reportés :

- Le message des realms différents liste tous les fichiers : long pour un export égaré à la racine d'une organisation rc.4.
- Un sous-dossier illisible donne un message brut (`UncheckedIOException`, code `1`), au démarrage comme dans une commande.
- Les jonctions NTFS ne sont pas des liens pour Java : elles pourraient être parcourues (non vérifié sous Windows).
- Les tests des liens et des dossiers illisibles ne s'exécutent que sous POSIX.
- L'import en ligne de commande avec `**` suit les sous-dossiers liés, le shell non (documenté).
