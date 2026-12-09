# EPIC-008 — Shell en mode connecté

**Statut :** Terminé
**ADR :** [ADR-010](../ADR-010-shell-mode-connecte.md), [ADR-008](../ADR-008-shell-edition-des-definitions.md), [ADR-004](../ADR-004-moteur-de-reconciliation.md), [ADR-007](../ADR-007-fichiers-seule-verite.md)

Connecter le shell à un Keycloak local, de développement ou de qualification (jamais la production) pour appliquer et simuler le realm ouvert, extraire un realm configuré à la main en fichiers découpés et nettoyés, comparer un élément entre Keycloak et les fichiers, et proposer dans les questions ce que Keycloak contient.

## Exemple de session

Session réelle, relevée sur le Keycloak du sample (realm du scénario 14, modifié dans la console comme le scénario 15 modifie le sien ; cible `sample`, mot de passe dans `KCC_SAMPLE_PASSWORD`) : un realm `handmade` fait à la main est extrait, vérifié par un dry-run sans changement, modifié ensuite dans la console (front-channel logout activé, une URI de redirection ajoutée), puis ramené aux fichiers par l'import. La clé que les fichiers n'écrivent pas (`frontchannelLogout`) reste telle que la console l'a posée : l'import garde ce que les fichiers ne déclarent pas. Parcours détaillé dans la [documentation du shell](../../advanced/shell-connected-mode.md#the-connected-mode-end-to-end).

```text
kcc> connect sample
Connected to sample (http://keycloak:8080, Keycloak 26.5.3)
kcc@sample> realm extract handmade
Realm 'handmade' extracted to handmade/: 00-realm.yaml, 20-clients.yaml, 30-roles.yaml, 40-groups.yaml
(client secrets read from sample and kept for this session)
Realm 'handmade' opened (2 clients, 2 roles, 1 groups)
Rule findings:
  20-clients.yaml:13 web
    [required] client.spa.pkce: A front-end application must use PKCE with S256: the browser cannot keep a secret.
kcc:handmade@sample> realm dry-run
Dry run of 'handmade' on sample (http://keycloak:8080)
Realm 'handmade': 0 change(s)
Dry run: no change pending.
kcc:handmade@sample> client diff shop
Client 'shop' on sample, compared with the files of 'handmade':
In Keycloak, not in the files:
  frontchannelLogout: true
Different:
  redirectUris: files [https://shop.example.org/*] | Keycloak [http://localhost:3000/*, https://shop.example.org/*]
Not compared:
  secret (a secret)
kcc:handmade@sample> realm import --apply
Import of 'handmade' on sample (http://keycloak:8080)
Realm 'handmade': 1 change(s)
  ~ Client 'shop' (redirectUris)
Realm 'handmade' imported on sample: 1 change(s) applied
kcc:handmade@sample> client diff shop
Client 'shop' on sample, compared with the files of 'handmade':
In Keycloak, not in the files:
  frontchannelLogout: true
Not compared:
  secret (a secret)
```

## Stories

Ordre décidé avec l'utilisateur : connexion, dry-run et import, extraction, comparaison, complétion.

### US-008-01 — Cibles et connexion

**Statut :** Terminé
Fichier `kcc-targets.yaml` (cibles nommées, sans secret), `connect <cible>`, `disconnect`, cible affichée dans le prompt, `shell.target` pour les scripts, secret demandé sans écho ou lu dans `KCC_<CIBLE>_PASSWORD` / `KCC_<CIBLE>_SECRET`. Client Keycloak construit par cible, derrière un port de l'application.

### US-008-02 — Dry-run et import du realm ouvert

**Statut :** Terminé
`realm dry-run` et `realm import` (confirmation, `--apply` en script) sur la cible, avec le plan de l'EPIC-004 ; variables par `--var`, `KCC_VAR_<NOM>` ou demandées (sans écho pour les secrets).

### US-008-03 — Première déclaration précise

**Statut :** Terminé
Connecté, la confirmation de première déclaration d'un type liste ce que le prochain import supprimerait sur la cible.

### US-008-04 — Extraction d'un realm

**Statut :** Terminé
`realm extract <realm> [--folder] [--format] [--with-users]` : nouveau dossier, contenu normalisé (EPIC-005), découpé (`StandardLayout`), secrets en variables, liste des variables à fournir. Critère : un dry-run juste après n'annonce aucun changement.

### US-008-05 — Comparaison d'un élément

**Statut :** Terminé
`client diff`, `role diff`, `group diff`, `realm diff` : clés présentes d'un seul côté et valeurs différentes, entre l'élément normalisé sur la cible et sa vue dans les fichiers ; rien n'est écrit.

### US-008-06 — Complétion depuis Keycloak

**Statut :** Terminé
Connecté, les rôles et clients créés par Keycloak lui-même (ceux que l'import ne supprime jamais) sont lus sur la cible plutôt que dans le realm de référence, pour les choix du shell et la règle `group.defined-roles`. Recentrée le 30/11/2026 avec l'utilisateur : les éléments faits à la main dans la console ne sont pas proposés (les fichiers sont la seule vérité).

### US-008-07 — Documentation et sample

**Statut :** Terminé
Documentation utilisateur (anglais) du mode connecté ; scénarios du sample : connexion à la cible du sample, extraction d'un realm, dry-run sans changement, import, `diff` après une modification dans Keycloak.

## Hors périmètre

- La production, et toute protection par liste d'URL interdites (décision de l'utilisateur).
- La fusion de Keycloak vers des fichiers existants (aller-retour) : à cadrer si le besoin se confirme.
- Toute écriture sur Keycloak autre que l'import.

## Points de vigilance

- Le client Keycloak par cible touche l'adaptateur Keycloak (fabrique ou contexte par connexion) : à préparer dès l'US-008-01, sans casser l'import en ligne de commande.
- Les secrets ne doivent jamais apparaître dans un fichier écrit, une sortie ou un journal.
- L'extraction doit être vérifiée de bout en bout (sample) : un dry-run juste après n'annonce aucun changement.

## Réalisé

### US-008-01

- Domaine : `Target` (nom, url, realm de login, client, type de grant, utilisateur, `ssl-verify`, `connect-timeout`) et `GrantType` (`password`, `client_credentials`). Ports `Targets` et `KeycloakConnector` dans `application.definition.port` ; cas d'usage `ConnectTarget` et `Connection` (cible, url, version de Keycloak, fermeture).
- `kcc-targets.yaml` lu par `TargetsFile` (`infrastructure.source.targets`) à la racine des dossiers de realms ; un fichier invalide fait échouer la commande (code 2) sans recopier le contenu du fichier. Les durées exigent une unité.
- Secret : `KCC_<CIBLE>_PASSWORD` ou `KCC_<CIBLE>_SECRET`, sinon demandé sans écho (`Questions.askSecret`) ; en mode script, seulement la variable d'environnement. Quand la console ne peut pas masquer l'écho, le secret est lu en clair après un avertissement (décision consignée dans le contrat de `askSecret`).
- Client Keycloak par cible : `ChildContextKeycloakConnector` construit un contexte Spring autonome par connexion (`TargetConnectionConfiguration`, importé et non scanné), qui reprend l'environnement principal sans aucune clé `keycloak*` puis pose celles de la cible ; version lue sur le serveur, pas d'attente de disponibilité, `read-timeout` jamais plus court que `connect-timeout`, pas de proxy pour une cible (amendé le 2026-12-09, voir ci-dessous). L'import en ligne de commande garde ses beans. `KeycloakProvider.close()` libère désormais le client HTTP.
- Erreurs : `KeycloakUnreachableException` (code 3) et `KeycloakAuthenticationException` (code 4), sans l'erreur HTTP en cause (gardée en exception supprimée) pour que la session affiche un message clair ; un login refusé n'est jamais pris pour une connexion.
- Commandes `connect <cible>`, `disconnect`, `target list` (`ConnectionCommands`) ; prompt `kcc@cible>` ou `kcc:realm@cible>` (`ShellInputProvider`) ; `shell.target` connecte au démarrage, en script comme en session. Une nouvelle connexion remplace la précédente ; un échec de fermeture de l'ancienne devient un avertissement.
- Tests : `TargetsFileTest`, `ChildContextKeycloakConnectorTest` (Keycloak simulé), `ChildContextKeycloakConnectorIT` et `ConnectionCommandsKeycloakIT` (Keycloak 26.5.3, cibles `password` et `client_credentials`), `ConnectTargetTest`, `ConnectionCommandsIT`, `InteractiveShellSessionIT` (vrai lanceur de Spring Shell, console simulée), `MainContextWiringTest`. Aucun secret dans une sortie ni dans une trace.
- Exécutée par des sous-agents ; la revue finale a relevé un point critique (login refusé avalé par le repli de version) et deux points importants (erreur HTTP brute affichée en session, `shell.target` sans lecteur en session), corrigés avant la fusion.
- Points mineurs reportés : pas de test du code 2 d'une cible inconnue ; les messages d'erreur de `ssl-verify`, `connect-timeout` et `grant-type` recopient la valeur fautive ; `ConsoleQuestions.read` reste sensible à un `%` dans une question qui n'est pas un secret ; pas de test d'un `connect-timeout` vers une adresse qui ne répond jamais ; console simulée par Mockito dans le test de session ; les arguments de ligne de commande qui ne sont pas des options ne sont pas transmis au contexte d'une cible. Saisie réelle (prompt, Ctrl-D, secret sans écho) à vérifier à la main sur un vrai terminal.

### US-008-02

- `realm dry-run [--var nom=valeur]…` affiche le plan de l'EPIC-004 pour le realm ouvert sur la cible connectée ; `realm import [--var …] [--apply]` simule, affiche la cible et le plan, demande `Apply these <n> change(s) to <cible>?` (non par défaut), puis applique **les fichiers rendus qu'il a montrés** (`ImportOpenedRealm.prepare` puis `apply(PreparedImport)`). Plan vide : `Nothing to import`. En script sans `--apply` : `Nothing written: run again with --apply`, code 0. Commandes dans `RealmImportCommands`.
- Variables (`ResolveVariables`) : `--var`, puis la valeur gardée par la session (`VariableValues`, décision de l'utilisateur : option A), puis `KCC_VAR_<nom>`, puis la valeur par défaut, puis la question (sans écho quand le nom contient `secret` ou `password`). Une variable utilisée au moins une fois sans valeur par défaut doit recevoir une valeur. La mémoire est oubliée à `realm open`, `realm create`, `connect`, `disconnect` et à la sortie. ADR-010 complété en conséquence.
- Fichiers : ceux que lirait l'import de `<dossier>/*`, rendus par `RealmDefinitions.importFiles` (réutilise `ImportFileReader` et `MustacheTemplates`), avec les options d'import par défaut.
- Contexte de la cible : il porte désormais l'import (gestionnaires Keycloak, moteur de réconciliation, analyseur), sans runner, normalisation ni shell ; `ImportRealms` est construit à chaque appel. Un refus pendant un import dit « refused an operation of the import (missing rights?) », code 4.
- Codes : `realm dry-run` en script rend 10 s'il reste des changements ; dans un `shell.script`, 10 n'arrête pas le script et devient le code final si rien n'échoue (marque de session lue par `ShellLauncher`).
- Secrets : aucune valeur de variable dans une sortie ou un message. L'écho des scripts et les erreurs d'analyse de Spring Shell masquent `--var` (`SafeCommandParser`, `--var nom=***`) ; un fichier invalide après rendu ne donne que le fichier et la ligne ; `ShellLogLevels` plafonne à INFO les journaux qui montreraient une valeur (seule exception documentée : le journal HTTP brut).
- Tests : `ResolveVariablesTest`, `VariableValuesTest`, `RealmImportFilesTest`, `TargetImportIT`, `KeycloakFailuresTest`, `ImportOpenedRealmTest`, `RealmImportCommandsIT`, `RealmImportKeycloakIT`, `ShellLauncherTest`, `SafeCommandParserTest`. Documentation : `documentation/shell/`, CHANGELOG, codes de sortie.
- Exécutée par des sous-agents ; les revues ont relevé, et fait corriger avant la fusion, trois fuites possibles de valeurs (écho des scripts, erreur d'analyse, message d'un fichier invalide), un import qui relisait les fichiers après la confirmation, et une variable à valeur par défaut partielle jamais résolue.
- Points mineurs reportés : `variables list` affiche `default:` pour une variable dont un usage n'a pas de valeur par défaut ; `--var nom valeur` (espace, sans `=`) ne masque que le premier mot ; un dry-run avec changements suivi d'un import dans le même script garde le code 10 ; un `--var` inutilisé est accepté sans avertissement ; une `PreparedImport` reste utilisable après `disconnect` ; le corps de la réponse de Keycloak est repris sans limite dans le message d'un refus ; un dossier dont le nom contient `*`, `?` ou `{}` est lu comme un motif ; chaque `connect` démarre un contexte plus gros.

### US-008-03

- Connecté, la confirmation du premier client, du premier groupe, des premiers rôles du realm ou d'un client liste ce que le prochain import supprimerait sur la cible : `At the next import, these <type> of Keycloak missing from the files will be deleted on <cible> (<n>): …` (10 noms au plus, puis `and <m> more`), ou `No <type> of Keycloak would be deleted on <cible> now, …`. Hors connexion, rien ne change.
- La liste vient d'une **simulation de l'import** (`DeclarationDeletions`) : les fichiers tels qu'ils seraient après l'enregistrement de l'élément, calculés en mémoire par le code d'enregistrement (`RealmDefinitions.importFilesWith`, `sourcesWith`), simulés par la `Connection` ; seules les suppressions du type déclaré sont gardées (pour un rôle de client, celles de ce client, identifiant rendu avec les variables). Les éléments que l'import épargne (créés par Keycloak, rôles par défaut, protégés) n'y figurent donc pas.
- Variables (décision de l'utilisateur, option A) : seulement les valeurs déjà connues (mémoire de la session, `KCC_VAR_<nom>`, valeur par défaut), y compris pour un placeholder du nouvel élément ; aucune question.
- La simulation est indicative : si elle est impossible (variable sans valeur, Keycloak injoignable ou qui refuse, fichier invalide, autre échec), l'avertissement générique est affiché avec la raison, sans jamais reprendre le message d'origine, et la commande continue.
- Script : sans `--declare-type`, l'échec (code 2) porte le même texte ; avec `--declare-type`, connecté, la liste est affichée pour information.
- Tests : `RealmImportFilesWithElementTest`, `DeclarationDeletionsTest`, `ResolveVariablesTest`, `TemplatedValueTest`, `FirstDeclarationConnectedIT`, `FirstDeclarationKeycloakIT` (la liste est celle du `realm dry-run` lancé ensuite ; les clients créés par Keycloak n'y figurent pas).
- Exécutée par des sous-agents ; les revues ont fait corriger avant la fusion : un client à l'identifiant variabilisé comparé sans rendu, une simulation en échec qui faisait échouer la création, une variable propre au nouvel élément jamais résolue, un fichier au nom contenant une espace dupliqué en mémoire.
- Points mineurs reportés : le texte d'échec en script se lit « …Confirm? In a script, add --declare-type. » ; la méthode `save` à cinq arguments de `SaveElement` est publique ; l'ancien `resolveKnown(folder, remembered)` n'est plus utilisé que par les tests ; la simulation a lieu avant les vérifications de lecture seule et des règles ; `TemplatedValue.rendered` gère mal `{{{x}}}` ; les sous-groupes retirés par mise à jour d'un groupe existant ne sont pas listés ; pas de test Keycloak montrant que les rôles par défaut du realm sont écartés.

### US-008-04

- `realm extract <realm> [--folder] [--format yaml|json] [--with-users]` : export partiel du realm sur la cible, normalisé par le moteur de l'EPIC-005 (realm de référence de la version de la cible, sinon le plus proche), découpé selon `StandardLayout` dans un nouveau dossier (refusé s'il existe), puis le realm est ouvert. Realm absent : code 4.
- Secrets → variables (`SecretVariableNames`) : secret d'un client (`{{shopSecret}}`), toute valeur masquée ou de nom secret (`…secret`, `…password`, `…privateKey`, `…apiKey`) de la configuration d'un fournisseur d'identité, du serveur SMTP et des authentificateurs, identifiant LDAP, clés privées des clients SAML. **Keycloak 26.5.3 rend en clair, dans l'export partiel, les clés privées SAML et les secrets reCAPTCHA** : ils sont variabilisés. `client.secret.rotated` est écarté avec un avertissement. Les variables restant à fournir sont listées.
- Décision de l'utilisateur (option A) : les secrets actuels des clients sont lus par l'API et gardés dans la mémoire de la session pour le realm ouvert ; ils ne sont jamais écrits ni affichés.
- Décisions de l'utilisateur prises en cours de story :
  - **l'import ne compte plus comme un changement un secret que Keycloak masque** (`**********` : mot de passe SMTP, configuration d'un fournisseur d'identité ou d'un composant) ; il l'envoie quand l'élément est mis à jour pour une autre raison ; le plan affiche une note « not compared ». Exception consignée dans l'ADR-007 ; vaut aussi pour l'import en ligne de commande (CHANGELOG) ;
  - **le profil utilisateur est extrait** quand il diffère de celui d'un nouveau realm (référence `baseline/26.5.3/user-profile`).
- Les attributs du realm sont écrits en entier (l'import remplace la table entière). Utilisateurs avec `--with-users` seulement, sans identifiants ni mots de passe, hors annuaire.
- Critère de l'ADR vérifié contre Keycloak : `realm extract` puis `realm dry-run` (secrets des clients pris dans la mémoire, autres variables par `--var`) annonce `Dry run: no change pending.`, y compris avec `frontendUrl`, un client SAML et des utilisateurs.
- Tests : `SecretVariableNamesTest`, `ExtractedRealmFilesTest`, `TargetExtractIT`, `ImportHiddenValuesIT`, `RealmExtractionTest`, `ExtractRealmTest`, `RealmExtractCommandsIT`, `RealmExtractKeycloakIT`.
- Exécutée par des sous-agents ; les revues ont fait corriger avant la fusion : un message d'erreur qui citait le document, des secrets masqués retirés au lieu d'être variabilisés, des attributs du realm écrits partiellement, et des secrets que Keycloak exporte en clair (SAML, reCAPTCHA).
- Limites connues (documentées) : le premier import d'un realm extrait avec un profil personnalisé ajoute le marqueur `userProfileEnabled` (un changement, une fois) ; un fournisseur d'identité sans flux de première connexion (`null`) est mis à jour une fois par l'import ; un client avec Authorization Services a une fois été annoncé modifié sans cause trouvée (25 essais sans) ; la règle des noms de secrets est heuristique ; les comptes de service ne sont pas extraits ; un changement du seul secret masqué n'est ni annoncé ni appliqué.
- Points mineurs reportés : l'échec de lecture des secrets des clients n'a pas de raison affichée ; pas de test d'un client confidentiel sans secret rendu ; un échec de `realm open` après l'écriture perd le résumé ; un document `null` donne une NullPointerException ; `dry-run.md` et `commands.md` divergent sur le libellé de la limite Authorization Services.

### US-008-05

- `client diff <clientId>`, `role diff <nom> [--client]`, `group diff <chemin>`, `realm diff` (avec `--var`) comparent l'élément sur la cible connectée et sa vue dans les fichiers du realm ouvert ; rien n'est écrit ; code 0 ; élément absent d'un côté : code 2.
- Règle (domaine, `ElementDiff`) : « In Keycloak, not in the files » vient de la vue **normalisée** de la cible (ce qui est configuré, sans les valeurs par défaut de référence : attributs du realm égaux à la référence, protocole `openid-connect`) ; « In the files, not in Keycloak » et « Different » comparent les clés des fichiers à la vue **brute** (export partiel sans identifiants générés) ; « Not compared » : secrets et variables sans valeur. Les listes que Keycloak garde comme des ensembles sont comparées sans ordre ; les listes d'objets nommés sont comparées objet par objet, **sur les seules feuilles que les fichiers écrivent** (un changement fait dans la console sur un champ que les fichiers n'écrivent pas n'est pas signalé : limite documentée).
- Vues comparables : même aplatissement que les règles de l'ADR-009 (`KeyViews`/`ComparableViews`), placeholders rendus (`--var`, mémoire, `KCC_VAR_`, défaut ; aucune question) ; clés dérivées d'un rôle (`clientRole`, `composite`) écartées. Documents de la cible par `Connection.snapshot` (même traitement des secrets que `realm extract`, liaisons de flux par alias).
- Tests : `ElementDiffTest`, `ComparableValueTest`, `ComparableKeyViewsTest`, `TargetSnapshotIT`, `DiffElementTest`, `DiffCommandsIT`, `DiffKeycloakIT` (modification faite dans la console, valeurs par défaut écrites dans les fichiers, realm écrit à la main puis importé, et juste après `realm extract` : chaque diff annonce `No difference`).
- Plan et ADR-010 (« Comparaison ») alignés sur ce qui a été construit.
- Exécutée par des sous-agents ; les revues ont fait corriger avant la fusion : le nom d'une variable affiché côté Keycloak, des placeholders non rendus dans les objets et leurs noms, des identifiants générés dans le document brut, les valeurs par défaut de référence listées comme configurées, les objets écrits à la main toujours annoncés différents, les clés dérivées des rôles.
- Points reportés : la règle de l'US-007 suppose `directAccessGrants` activé par défaut alors que Keycloak le désactive ; l'import refuse un client scope sans `protocol` (HTTP 400) et un protocol mapper de client sans `protocol` (HTTP 409) ; un objet vide écrit dans les fichiers (`config: {}`) n'est jamais comparé ; un secret variabilisé par l'extraction sous un nom non secret rend son bloc « different » ou non comparé.

### US-008-06

- Recentrée avec l'utilisateur le 30/11/2026 : connecté, les rôles et clients **que l'import ne supprime jamais** (clients de Keycloak et tous leurs rôles, rôles par défaut du realm, rôles à description traduite `${role_…}`) sont lus sur la cible plutôt que dans le realm de référence ; les éléments faits à la main ailleurs ne sont pas proposés (les fichiers sont la seule vérité). ADR-010 mis à jour.
- `Connection.builtIns(realm)` (`BuiltInsReading`) : mappers de l'import et règles `Client.isOwnedByKeycloak` / `Role.isOwnedByKeycloak`, aucune seconde liste ; les choix du shell et la règle `group.defined-roles` disent donc la même chose que l'import.
- Dans le shell, `TargetBuiltIns` choisit la cible (connexion, realm ouvert et présent sur la cible) ou la référence ; cache par cible, dossier et nom de realm rendu, oublié à `connect`, `disconnect`, `realm open`, `realm create`, `realm extract` et après un `realm import` appliqué ; échec de lecture → référence avec un avertissement sans valeur ; realm absent de la cible → référence sans avertissement. Avec un nom de realm variabilisé, `default-roles-<nom rendu>` n'est pas proposé (comme hors connexion).
- Tests : `TargetBuiltInsIT`, `TargetBuiltInsTest`, `BuiltInsCompletionIT`, `BuiltInsKeycloakIT` (avec une référence vide : un rôle de `realm-management` et `offline_access` viennent de la cible ; un rôle fait à la main est refusé par la règle).
- Exécutée par des sous-agents ; la revue finale a fait corriger avant la fusion le rôle par défaut rendu proposé pour un realm variabilisé et la documentation qui annonçait à tort « jamais » pour les rôles faits à la main.
- Points reportés : l'avertissement de repli n'apparaît qu'avec une commande qui écrit une sortie (`group create` / `edit`, `role create`, `realm open`) ; un rôle ajouté à la main à un client de Keycloak est proposé (l'import le protège).

### US-008-07

- Sample : cible `sample` (`sample/shell/kcc-targets.yaml`, sans secret ; mot de passe de test par `KCC_SAMPLE_PASSWORD`, helper `shell_cli_connected`) ; scénarios `13-shell-connected-import.sh` (dry-run 10, import, dry-run sans changement), `14-shell-extract.sh` (realm fait à la main par `kcadm`, `realm extract` puis dry-run sans changement dans la même session, aucun secret dans les fichiers, import sans effet), `15-shell-diff.sh` (changement dans la console visible dans `client diff`, puis retiré de « Different » par l'import). `00-up.sh` supprime les realms `connected`, `handmade`, `diffed`. 149 contrôles.
- Écart accepté au plan : après l'import, une clé que les fichiers ne déclarent pas (`frontchannelLogout`) reste listée par `client diff` : l'import ne retire que ce que les fichiers déclarent (ADR-007), comportement documenté.
- Défaut trouvé par le sample et corrigé : `realm extract` (et la normalisation en ligne de commande) annonçait à chaque fois la suppression de `default-roles-realm_name_placeholder` ; le rôle par défaut de la référence est maintenant nommé d'après le realm en minuscules, pour toutes les versions de référence. Conséquence (CHANGELOG) : un rôle par défaut inchangé n'est plus écrit.
- Documentation : parcours complet du mode connecté avec de vraies sorties et section « Known limits » dans `documentation/shell/README.md`, relecture de `commands.md`, limite Authorization Services précisée dans `documentation/advanced/dry-run.md`, session d'exemple de l'EPIC remplacée par une vraie session.
- Points mineurs reportés : les scénarios 13 et 15 ne se relancent pas seuls sans `00-up.sh` ; un contrôle en échec du scénario 14 affiche la fin de la sortie de l'outil avant le contrôle de fuite du secret.

## Bilan de l'EPIC

Le shell se connecte à une cible locale, de développement ou de qualification, simule et applique le realm ouvert, liste ce qu'une première déclaration supprimerait, extrait un realm fait à la main en fichiers normalisés et découpés (dry-run sans changement juste après), compare un élément entre Keycloak et les fichiers, et lit sur la cible les éléments que Keycloak crée. Décisions de l'utilisateur prises en cours d'EPIC : mémoire des valeurs de variables dans la session ; la première déclaration n'utilise que les valeurs connues ; l'extraction ouvre le realm et garde les secrets des clients en mémoire ; l'import ne compte plus un secret masqué par Keycloak comme un changement (exception à l'ADR-007) ; le profil utilisateur est extrait ; la complétion se limite aux éléments créés par Keycloak.

## Amendement du 2026-12-09 : le proxy d'une cible

La décision « pas de proxy pour une cible » empêchait le mode connecté derrière un proxy, alors que l'import en ligne de commande en accepte un. Une cible passe désormais par le proxy donné à l'application (`keycloak.http-proxy`, `KEYCLOAK_HTTPPROXY`), comme l'import ; le champ `http-proxy` d'une cible dans `kcc-targets.yaml` le remplace par le sien, ou par `none` pour joindre le serveur sans ce proxy (les propriétés Java `-Dhttp.proxyHost` et `-Dhttp.proxyPort` s'appliquent toujours, comme pour l'import) ; un proxy avec un utilisateur ou un mot de passe est refusé, sans recopier la valeur. Les autres réglages `keycloak.*` de l'application n'atteignent toujours pas une cible. Plan : [2026-12-09-proxy-des-cibles-du-shell](../plans/2026-12-09-proxy-des-cibles-du-shell.md).
