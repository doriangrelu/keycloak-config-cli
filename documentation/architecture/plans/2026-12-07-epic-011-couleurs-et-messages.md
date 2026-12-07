# US-011-03 — Couleurs, aération et messages explicites : plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes sont des cases à cocher (`- [ ]`).

**But :** dans une session interactive, une sortie en couleurs à sens fixe, aérée, avec des défauts écrits en clair, des choix qui disent ce qu'ils impliquent et des messages qui disent quoi, où et que faire ; hors terminal ou avec `NO_COLOR`, la même sortie sans aucune séquence de couleur.

**Architecture :** un objet de présentation, `ShellStyle`, décide une fois par session des couleurs, des symboles et de l'aération ; `ShellLauncher` le pose dans la `ShellSession` au lancement, et tout ce qui écrit pour le shell le lit là. Les textes propres au shell (résultats, listes, questions, diff, constats des règles) sont colorés là où ils sont construits ; les textes partagés avec la ligne de commande (`DryRunReport`) sont colorés côté shell, ligne par ligne, sans toucher à leur source. Le domaine et l'application ne voient aucune couleur (ADR-001) ; seuls changent leurs libellés et leurs messages.

**Stack :** Java 25, Spring Boot 4, Spring Shell 4.0.4 (core), JLine 3.30.6.

**Spec :** [ADR-013](../ADR-013-ergonomie-du-shell.md) §3 ; [EPIC-011](../epics/EPIC-011-ergonomie-du-shell.md), US-011-03.

**Branche :** `feature/US-011-03-colours`, depuis `main` (US-011-02 fusionnée). L'US-011-05 (sous-dossiers de realm) avance sur sa propre branche ; elle touche la lecture des fichiers, peu les textes : un conflit éventuel dans `RealmCommands` se résout à la fusion de la seconde.

## Contraintes globales

- **Palette** (ADR-013 §3), séquences SGR : vert `32`, jaune `33`, rouge `31`, cyan `36`, magenta `35`, gras `1`, gris `90`, cyan gras `1;36`, remise à zéro `0` après chaque segment coloré (aucune couleur ne déborde sur la suite de la ligne).

  | Élément | Couleur |
  |---|---|
  | Succès `✔`, création `+` d'un dry-run ou d'un import, « In the files » d'un diff | vert |
  | Avertissement `⚠`, mise à jour `~`, règle `[advice]`, « Different » d'un diff | jaune |
  | Erreur `✖`, suppression `-`, règle `[required]`, « In Keycloak, not in the files » | rouge |
  | Invite : le realm ouvert ; la cible connectée | cyan ; magenta |
  | Élément sélectionné d'une liste, noms d'éléments (client, rôle, groupe) | cyan gras |
  | Titres (`? question`, `Realm 'x': n change(s)`, sections) | gras |
  | Aide, explications, valeurs par défaut, fichier et ligne, `Not compared` | gris |

- **Quand colorer :** seulement dans une session interactive sur un terminal JLine (le runner de l'US-011-02) et quand la variable d'environnement `NO_COLOR` n'est pas définie ou est vide (lue par `EnvironmentVariables`). Partout ailleurs (mode script, `shell.command`, `shell.script`, terminal « dumb », entrée redirigée, import et normalisation en ligne de commande) : **aucun octet `ESC`** dans la sortie.
- **Symboles :** `✔ ⚠ ✖ ❯` quand l'encodage de la sortie est UTF-8 (terminal JLine : `terminal.encoding()` ; lanceur : `System.out.charset()`), sinon `OK ! X >`. Les symboles sont écrits dans tous les modes, couleurs ou pas : le sens ne repose jamais sur la seule couleur.
- **Aération :** dans une session interactive seulement (couleurs ou pas), une ligne vide avant chaque question et avant et après chaque résultat de commande. Le mode script garde une sortie compacte.
- **Défaut :** `(default: <valeur>)` après la question, en gris ; Entrée le garde. Une réponse facultative a, sous la question, une ligne d'aide grise : `  Enter keeps the default · - for none` (avec défaut) ou `  Enter for none` (sans défaut). Choix multiple avec défaut : `  Enter keeps the default · - for none` aussi.
- **La sortie de l'import et de la normalisation en ligne de commande ne change pas** : `DryRunReport.toText()` et `changesText()`, `EnvironmentSelection.skippedMessage` gardent leur texte octet pour octet (`DryRunReportTest` inchangé).
- **Règle des messages :** ce qui s'est passé, où (fichier et ligne quand il y en a), quoi faire ensuite. Aucune valeur de variable ni secret dans un message, une invite ou une erreur, colorés ou pas.
- **Mode script :** mêmes comportements et codes de sortie ; ses textes peuvent changer (symboles, libellés, messages) : les tests et le sample qui les citent sont mis à jour avec le changement, **jamais affaiblis** (une assertion `isEqualTo` reste une égalité, avec le nouveau texte).
- Code, messages, documentation utilisateur et commits en anglais ; en-tête de licence sur chaque nouveau fichier Java ; `ArchitectureTest` vert (aucune couleur dans `domain` ni `application`).

## Points de revue

1. **Une sortie redirigée** (`kcc … | tee log`, CI) **ou `NO_COLOR=1`** : aucun `ESC` dans l'invite, les questions, les résultats, les erreurs, le rapport de dry-run ; test en Tâche 1 (`ShellStyle`) et en Tâche 6 (`ShellLauncherIT` : aucune séquence dans la sortie d'un script).
2. **Une console qui n'est pas en UTF-8** (PowerShell en page de code 850, Git Bash avec une sortie en tube) : `OK ! X >`, jamais `?` ni des caractères abîmés ; test en Tâche 1.
3. **Un texte de l'utilisateur ou d'un fichier qui contient `%`, `\u001b[` ou un symbole** (nom de dossier, description) : écrit tel quel, sans que sa couleur déborde ni qu'il soit pris pour un format ; test en Tâche 1 (`paint` remet à zéro) et Tâche 2 (invite et sélecteur).
4. **Un libellé coloré dans une liste ou un terminal étroit** : la largeur se calcule sur le texte visible (styles JLine, pas de séquences brutes dans le sélecteur) ; l'alignement des libellés ne bouge pas ; test en Tâche 2.
5. **Ctrl+C au milieu d'une question colorée** : le terminal n'est pas laissé en couleur, la ligne suivante est normale ; test en Tâche 2.

---

### Task 1: `ShellStyle`, posé une fois par session

**Fichiers :**
- Créer : `infrastructure/cli/shell/ShellStyle.java`, `infrastructure/cli/shell/Tone.java`
- Modifier : `ShellSession.java` (`style()`, `useStyle(ShellStyle)`), `ShellLauncher.java` (pose le style au lancement), `InteractiveRunners.java` si le choix du runner y est fait, `EnvironmentVariables.java` (lecture de `NO_COLOR` si nécessaire)
- Test : `ShellStyleTest.java`, `ShellLauncherTest.java`

**Interfaces :**
- Produit :
  - `enum Tone { SUCCESS, WARNING, ERROR, REALM, TARGET, NAME, TITLE, MUTED }` (vert, jaune, rouge, cyan, magenta, cyan gras, gras, gris).
  - `final class ShellStyle` : `static ShellStyle of(boolean interactive, boolean noColor, Charset charset)` ; `static ShellStyle plain()` (= `of(false, true, UTF_8)`, le défaut de la `ShellSession`) ; `String paint(Tone tone, String text)` (texte inchangé sans couleurs ; sinon `ESC[<code>m` + texte + `ESC[0m`) ; `AttributedStyle attributes(Tone tone)` (`AttributedStyle.DEFAULT` sans couleurs) ; `boolean colours()` ; `boolean airy()` (= interactive) ; `String ok()`, `String warn()`, `String fail()`, `String pointer()` (`✔ ⚠ ✖ ❯` ou `OK ! X >`).
  - `ShellSession.style()` (défaut `ShellStyle.plain()`), `ShellSession.useStyle(ShellStyle)`.
- Décision : `ShellLauncher` appelle `useStyle` avant la première commande, dans tous les modes : `of(true, noColor, terminal.encoding())` quand le runner est le `TerminalShellRunner`, sinon `of(false, noColor, System.out.charset())`.

- [ ] **Étape 1 : tests** — `ShellStyleTest` : `plainNeverWritesAnEscape` (chaque `Tone` : `paint` rend le texte exact) ; `noColorWins` (`of(true, true, UTF_8)` : aucun `\u001b`) ; `aPaintedTextEndsWithAReset` (`of(true,false,UTF_8).paint(SUCCESS, "x")` = `"\u001b[32mx\u001b[0m"`, `NAME` → `"\u001b[1;36m…"`, `MUTED` → `"\u001b[90m…"`) ; `aPercentOrAnEscapeInTheTextIsKept` ; `symbolsFollowTheCharset` (UTF-8 → `✔ ⚠ ✖ ❯` ; `Charset.forName("IBM850")` et `windows-1252` → `OK ! X >`) ; `attributesAreDefaultWithoutColours`. `ShellLauncherTest` : un lancement en mode script laisse dans la session un style sans couleurs et non aéré ; un lancement interactif sur un terminal simulé (fabrique de terminal déjà utilisée par les tests de l'US-011-02, `ExternalTerminal`) pose un style coloré, et non coloré avec `NO_COLOR=1` (via `EnvironmentVariables` injectable).
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter.**
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='ShellStyleTest,ShellLauncherTest,ArchitectureTest'`.
- [ ] **Étape 5 : commit** `feat(shell): a style chosen once per session, coloured only in an interactive terminal`

### Task 2: l'invite, les questions et la liste

**Fichiers :**
- Modifier : `ShellPrompt.java`, `TerminalInputProvider.java` (si l'invite doit passer par le style), `ConsoleQuestions.java`, `TerminalSelector.java`, `TerminalShellRunner.java` (lignes vides autour d'un résultat, erreurs)
- Test : `ShellPromptTest.java`, `ConsoleQuestionsTest.java`, `TerminalSelectorTest.java`, `InteractiveShellSessionIT.java`, `InteractiveRunnersTest.java`

**Interfaces :**
- Consomme : `ShellSession.style()`, `ShellStyle`, `Tone` (Tâche 1).
- Produit : `ConsoleQuestions(InputReader, PrintWriter, ShellStyle)` (le constructeur à deux arguments garde `ShellStyle.plain()`) ; les commandes passent `session.style()`. `TerminalSelector(Terminal, ShellStyle)`.

- [ ] **Étape 1 : tests**
  - Invite : `kcc:` puis le dossier en `REALM` et `@<cible>` en `TARGET` ; sans couleurs, `kcc:shop@dev>` exact (inchangé).
  - Questions (`ConsoleQuestionsTest`, style aéré et coloré, puis plain) : une ligne vide avant chaque question en style aéré, aucune en plain ; `? Name (default: Shop): ` (le `?` et la question en `TITLE`, `(default: Shop)` en `MUTED`) ; réponse facultative avec défaut : `? Description (default: Shop front)` puis `  Enter keeps the default · - for none` (MUTED) avant la lecture ; sans défaut : `? Description` puis `  Enter for none` ; choix multiple numéroté avec défaut : `  Numbers (default: 1, 3)` + la même ligne d'aide ; `[y/N]` inchangé ; Entrée garde le défaut, `-` donne rien (comportement inchangé). Les messages de relance (`  An answer is required.` …) en `WARNING` précédés de `warn()`.
  - Liste (`TerminalSelectorTest`) : la question en `TITLE`, l'élément courant `pointer()` et libellé en `NAME`, les explications et la ligne d'aide en `MUTED`, `[x]` en `SUCCESS` ; la ligne de résumé `? <question>: <libellé>` avec le libellé en `NAME` ; la largeur d'alignement des libellés est celle du texte visible (même colonne d'explication qu'en plain) ; après Ctrl+C, la dernière séquence écrite est une remise à zéro.
  - Runner (`InteractiveShellSessionIT`, `InteractiveRunnersTest`) : un résultat est entouré d'une ligne vide ; une erreur s'affiche `✖ <message>` en `ERROR` à la place de `Unable to run command <commande> : <message>` ; l'abandon s'affiche `Command cancelled.` en `MUTED`, sans `✖` ; aucune séquence avec `NO_COLOR`.
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter.** Le sélecteur colore avec `AttributedStringBuilder` et `ShellStyle.attributes` (JLine calcule la largeur visible), et écrit le résumé avec `toAnsi(terminal)`. L'erreur de Spring Shell se reconnaît dans `TerminalShellRunner.print` au préfixe `Unable to run command ` ; le message suit le premier ` : ` ou `: ` après le nom de la commande.
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='ShellPromptTest,ConsoleQuestionsTest,TerminalSelectorTest,InteractiveRunnersTest'`, puis les IT `InteractiveShellSessionIT,ShellLauncherIT,ClientCommandsIT,RealmCreateIT`.
- [ ] **Étape 5 : commit** `feat(shell): coloured prompt, questions and lists, a blank line around each answer`

### Task 3: les résultats et les listes des commandes

**Fichiers :**
- Modifier : `SaveResultLines.java`, `ClientCommands.java`, `RoleCommands.java`, `GroupCommands.java`, `RealmCommands.java`, `RealmExtractCommands.java`, `ConnectionCommands.java`, `VariableCommands.java`, `RuleCommands.java`, `DisabledRules.java`
- Test : les `*CommandsIT` correspondants, `RealmCreateIT`, `RealmReorganizeIT`, `ClientRulesIT`, `RealmRulesIT`

**Interfaces :**
- Consomme : `ShellSession.style()` (Tâche 1).

- [ ] **Étape 1 : tests** (en style plain, textes exacts ; un test par commande en style coloré, qui vérifie les `Tone`)
  - Résultat d'écriture : `✔ Client 'shop-web' written to demo/20-clients.yaml` (`ok()` et la ligne en `SUCCESS`, le nom en `NAME`) ; puis `  Set by the rules: <clé> = <valeur>` en `MUTED` ; `  [advice] <id>: <message>` en `WARNING` ; `  [required] <id>: <message> (still to fix)` en `ERROR` ; `  Not checked (placeholders): a, b` en `MUTED`.
  - Les autres succès (`Realm 'x' created`, `opened`, `extracted`, `reorganized`, `imported`, `Formatted`, `Connected to`, `Disconnected from`) commencent par `ok()` ; `Nothing to move`, `Already formatted`, `Nothing written: …` restent sans symbole, en `MUTED`.
  - Avertissements (`Comments around moved elements may be lost…`, `Warning: the previous connection…`, le realm en lecture seule, l'avertissement de `FirstDeclarationException` posé par `tell`) : `warn()` puis le texte, en `WARNING`.
  - Listes (`client list`, `role list`, `group list`, `target list`, `variables list`, `rules list`, `realm list`, `realm show`) : nom en `NAME`, fichier et ligne et colonnes secondaires en `MUTED` ; les titres de `realm show` (`Clients:`, `Roles:`, `Groups:`) et `Rule findings:`, `Disabled rules:` en `TITLE` ; constats `[required]` en `ERROR`, `[advice]` en `WARNING`. Cas vides (`No client` …) en `MUTED`, texte inchangé.
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter.** Les tests existants qui citent un texte changé sont mis à jour avec le nouveau texte exact, dans le même commit.
- [ ] **Étape 4 : vérifier** — les tests unitaires du package shell, puis les IT nommées ci-dessus.
- [ ] **Étape 5 : commit** `feat(shell): results and lists in colour, with a symbol for each outcome`

### Task 4: dry-run, import et diff colorés côté shell

**Fichiers :**
- Créer : `infrastructure/cli/shell/ReportColours.java`
- Modifier : `RealmImportCommands.java`, `DiffCommands.java`
- Test : `ReportColoursTest.java`, `RealmImportCommandsIT.java`, `DiffCommandsIT.java`

**Interfaces :**
- Consomme : `ShellStyle`, `Tone`.
- Produit : `final class ReportColours` : `static String dryRun(String text, ShellStyle style)` et `static String diff(List<String> lines, ShellStyle style)`, qui colorent ligne par ligne un texte déjà construit.

- [ ] **Étape 1 : tests** (`ReportColoursTest`)
  - Dry-run : `Realm '…': n change(s)` en `TITLE` ; une ligne qui commence par `  + ` en `SUCCESS`, `  ~ ` en `WARNING`, `  - ` en `ERROR` ; `  (not compared: …)` en `MUTED` ; `Dry run: …` en `TITLE` ; une autre ligne inchangée ; un style plain rend le texte **identique** (égalité) ; un nom d'élément qui contient `  + ` au milieu d'une ligne ne change pas la couleur de la ligne (seul le début compte).
  - Diff : la ligne d'en-tête `… compared with the files of '…':` en `TITLE` ; `In the files, not in Keycloak:` en `SUCCESS`, `Different:` en `WARNING`, `In Keycloak, not in the files:` en `ERROR`, `Not compared:` et ses lignes en `MUTED` ; les lignes d'éléments d'une section prennent la couleur de leur section ; `No difference` précédé de `ok()`.
  - `RealmImportCommandsIT` : en style coloré, l'en-tête `Dry run of 'demo' on local (…)` en `TITLE`, `Nothing to import` en `MUTED`, `✔ Realm 'demo' imported on local: 1 change(s) applied` ; en plain, les textes d'aujourd'hui, avec `✔ ` devant le succès. `DryRunReportTest` **inchangé et vert** (la ligne de commande ne change pas).
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter** — `DryRunReport` et `ElementDiff` ne changent pas.
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='ReportColoursTest,DryRunReportTest'`, puis les IT `RealmImportCommandsIT,DiffCommandsIT`.
- [ ] **Étape 5 : commit** `feat(shell): dry run, import and diff in colour, the command-line report unchanged`

### Task 5: des choix qui disent ce qu'ils impliquent, des messages qui disent quoi faire

**Fichiers :**
- Modifier : `application/definition/ClientQuestions.java` (types et choix du secret), les exceptions listées ci-dessous
- Test : les tests unitaires de ces classes et les IT qui citent ces textes

- [ ] **Étape 1 : tests** — libellés et explications exacts :

  | Valeur | Libellé | Explication |
  |---|---|---|
  | `spa` | `Front-end application (SPA, public client)` | `runs in the browser, cannot keep a secret · PKCE, no client secret` |
  | `web-application` | `Web application with a server (confidential client)` | `logs users in, the secret stays on the server · authorization code flow` |
  | `service` | `Service to service (client credentials)` | `calls other services with its own rights, no user · service account with a secret` |
  | `api` | `API (resource server)` | `logs nobody in, checks the tokens it receives · secret for introspection` |
  | secret variable | `A variable (recommended)` | `the secret is given at import, never written in the files · {{name}} in the file` |
  | secret généré | `None, Keycloak generates it` | `read it in the Keycloak console · each environment gets its own` |

  Messages (le texte après `:` est ajouté ; le début reste) :
  - `ClientExistsException` : `Client 'x' already exists: use 'client edit x' to change it` ; idem `Role` (`role edit`) et `Group` (`group edit`).
  - `UnknownClientException` : `Client 'x' does not exist: 'client list' shows the clients of the realm` ; idem `UnknownGroupException` (`group list`), `UnknownRoleException` (`role list`).
  - `RealmNotFoundOnTargetException` : `Realm 'r' not found on <target>: check the 'realm' key of the files, or run 'realm import' to create it`.
  - `ElementNotFoundException` (`<ref> is not on <target>`) : `…: it is only in the files; 'realm dry-run' shows what an import would create`.
  - `KeycloakAuthenticationException` (connexion d'une cible du shell) : `… (HTTP <n>): check the account and its secret for target '<t>' in kcc-targets.yaml`. Aucune valeur de secret ; la variante utilisée par l'import en ligne de commande ne change pas si elle est distincte (sinon, vérifier les IT de l'import qui la citent et les mettre à jour).
  - `InvalidVariableOptionException` : `Invalid --var: write it as name=value, for example --var shopUrl=https://shop.example.org` (la valeur donnée n'est jamais répétée).
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter**, et mettre à jour avec le texte exact les tests et le sample qui citent ces textes.
- [ ] **Étape 4 : vérifier** — tests unitaires des classes modifiées, puis `ClientCommandsIT,RoleCommandsIT,GroupCommandsIT,ConnectionCommandsIT,DiffCommandsIT`.
- [ ] **Étape 5 : commit** `feat(shell): choices that say what they imply, messages that say what to do`

### Task 6: non-régression, documentation, sample

**Fichiers :**
- Modifier : `documentation/shell/README.md` (section « Colours » : palette, symboles et repli `OK ! X >`, `NO_COLOR`, sortie redirigée ; exemples de sortie mis à jour), `documentation/shell/commands.md` (textes cités), `documentation/getting-started/configuration.md` (`NO_COLOR`), `CHANGELOG.md` (`Unreleased` : `Added` couleurs et aération ; `Changed` défauts `(default: …)`, libellés des choix, messages, erreurs `✖` du shell), les scénarios de `sample/scripts/` qui citent un texte changé
- Test : `ShellLauncherIT.java`

- [ ] **Étape 1 : test** `aScriptWritesNoEscapeSequence` (`ShellLauncherIT`) : un script qui crée un client, liste, fait une erreur → la sortie ne contient aucun `\u001b`, contient `✔ ` (sortie UTF-8 du test) et le message d'erreur sans `Unable to run command`.
- [ ] **Étape 2 : le voir échouer ou passer** (s'il passe déjà grâce aux Tâches 1-3, le garder comme garde et le noter dans le rapport).
- [ ] **Étape 3 : documentation et CHANGELOG ;** liens relatifs des pages modifiées résolus.
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q clean package -DskipTests`, `./sample/scripts/00-up.sh` puis les scénarios du shell (10 à 19) ; `run-all.sh` se lance en fin d'US.
- [ ] **Étape 5 : commit** `docs(shell): colours, NO_COLOR and the new texts`

### Fin de l'US

- `./mvnw -B verify` : seules les 20 erreurs MockServer connues sous Windows ; `./sample/scripts/run-all.sh` → `0 failed`.
- **Essai manuel par l'utilisateur** : Git Bash et le terminal de l'application (PowerShell) ; `client create`, `role list`, `realm dry-run` connecté, une erreur (`client edit inconnu`), puis la même session avec `NO_COLOR=1`, puis une commande `--shell.command` redirigée vers un fichier (aucune séquence).
- EPIC-011 « Réalisé US-011-03 », `TASKS.md`.
