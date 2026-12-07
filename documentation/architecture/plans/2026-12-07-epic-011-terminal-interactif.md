# US-011-02 — Le terminal interactif : plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes sont des cases à cocher (`- [ ]`).

**But :** dans une session interactive, choisir aux flèches dans une vraie liste, cocher avec Espace, saisir texte et secret avec l'édition de ligne de JLine, et abandonner une commande avec Ctrl+C ; hors terminal, garder les choix numérotés d'aujourd'hui ; ne plus écrire l'invite deux fois ; sortir en UTF-8.

**Architecture :** JLine est utilisé **directement** (bibliothèque `org.jline:jline`), pas par `spring-shell-jline`. Le shell ouvre un terminal JLine seulement au lancement d'une session interactive ; s'il n'est pas « dumb », la session passe par un runner et un lecteur JLine, et `ConsoleQuestions` (le seul adaptateur du port `Questions`) choisit la sélection aux flèches quand son lecteur sait la faire. Les cas d'usage ne voient pas JLine (ADR-001).

**Choix `spring-shell-jline` ou JLine (demandé par l'ADR-013 §2) :** JLine directement. Raisons, constatées dans les sources de Spring Shell 4.0.4 :
- `JLineShellAutoConfiguration` (importée par `SpringShellAutoConfiguration`) construit un `Terminal` système dès le démarrage de **tout** contexte, import en ligne de commande et mode script compris : avertissement de JLine en CI et lecture de l'entrée standard qui ne sont pas voulus.
- Ses beans remplacent le runner de la console (`systemShellRunner` disparaît dès que `spring-shell-jline` est présent) et imposent `JLineShellRunner`, alors que `ShellLauncher` et `ShellInputProvider` pilotent la session.
- Le module tire `reactor-core`, `ST4` et `spring-messaging`, et ses sélecteurs suivent ses thèmes, pas la présentation de l'ADR-013 §3 (US-011-03).
- L'essai jetable de JLine 3.30.6 (même version que Spring Shell 4.0.4) fonctionne dans Git Bash.

Conséquence : `JLineShellAutoConfiguration` est exclue (`spring.autoconfigure.exclude`), car la présence de `org.jline` sur le classpath l'active (`@ConditionalOnClass(org.jline.reader.History)`).

**Stack :** Java 25, Spring Boot 4, Spring Shell 4.0.4 (core), JLine 3.30.6.

**Spec :** [ADR-013](../ADR-013-ergonomie-du-shell.md) §2 ; [EPIC-011](../epics/EPIC-011-ergonomie-du-shell.md), US-011-02.

**Branche :** `feature/US-011-02-terminal`.

## Contraintes globales

- Une session est **interactive** quand ni `shell.command` ni `shell.script` n'est donné ; elle utilise JLine quand le terminal ouvert par JLine n'est ni `dumb` ni `dumb-color` (`Terminal.TYPE_DUMB`, `Terminal.TYPE_DUMB_COLOR`). `System.console()` n'entre pas dans cette décision.
- Sans terminal JLine (mode script, `shell.command`, `shell.script`, entrée redirigée, terminal « dumb ») : choix numérotés et lecture ligne à ligne **inchangés** ; mêmes codes de sortie ; aucun avertissement de JLine affiché.
- Choix unique : ↑↓ et Entrée, départ sur la valeur proposée (sinon la première). Choix multiple : ↑↓, Espace coche ou décoche, Entrée valide, cases cochées au départ = valeurs proposées. Une liste de plus de 8 choix se filtre en tapant (Retour arrière efface) et n'affiche que 8 lignes à la fois.
- Aide sous une liste : `  ↑↓ choose · Enter confirm` (choix unique) ; `  ↑↓ move · Space check · Enter confirm` (choix multiple), suivie de ` · type to filter` pour une liste filtrable. Après la réponse, la liste est remplacée par une ligne : `? <question>: <libellé>` (choix unique) ; `? <question>: <libellés séparés par ", ">` ou `? <question>: none` (choix multiple).
- Ligne d'un choix : `  ❯ ` devant l'élément courant, `    ` sinon ; en choix multiple `[x] ` ou `[ ] ` ; puis le libellé, aligné sur le plus long, deux espaces, l'explication. Couleurs et symboles de repli : US-011-03, hors périmètre.
- Ctrl+C pendant une question abandonne la commande : la question ne prend aucune valeur proposée, le message de l'abandon (`Command cancelled.`) apparaît dans la ligne d'erreur de Spring Shell (`Unable to run command <commande>: Command cancelled.`) et la session continue. Le code `130` de l'ADR ne s'applique pas : sans terminal (script), Ctrl+C n'est pas lu par le shell. Ctrl+C pendant qu'une commande travaille (appel à Keycloak) garde le comportement d'aujourd'hui. Ctrl+C à l'invite efface la ligne ; Ctrl+D à l'invite quitte le shell ; Ctrl+D pendant une question abandonne la commande comme Ctrl+C.
- Un secret se tape sans écho (JLine, masque nul) ; il n'apparaît jamais dans l'historique, la sortie ni un message.
- La sortie d'une session JLine passe par le `writer()` du terminal ; hors JLine, la sortie du shell est écrite en UTF-8.
- L'invite des questions n'est écrite qu'une fois, dans tous les modes.
- Le JAR exécutable déclare `Enable-Native-Access: ALL-UNNAMED` (accès natif de JLine sous Java 25, sans avertissement).
- Code, messages, documentation utilisateur et commits en anglais ; en-tête de licence sur chaque nouveau fichier Java ; couches vérifiées par `ArchitectureTest`, qui gagne la règle « `org.jline..` n'est utilisé que dans `infrastructure.cli.shell` » (Tâche 1).

## Points de revue

1. **Un script ou une CI qui redirige l'entrée** (`kcc … < answers.txt`, ou `shell.command`) doit garder exactement la sortie et les codes d'aujourd'hui, sans la ligne d'avertissement de JLine : test de non-régression en Tâche 1 (contexte en mode script, aucun bean `Terminal`) et en Tâche 5 (`ShellLauncherIT` et `InteractiveShellSessionIT` inchangés et verts).
2. **Ctrl+C au milieu de `client create`** ne doit ni prendre les valeurs proposées ni écrire un fichier à moitié : tests en Tâche 4 (`ConsoleQuestions` propage l'abandon) et Tâche 3 (le runner affiche le message et lit la commande suivante).
3. **Une liste d'un seul élément, un départ hors de la liste, une valeur proposée absente de la liste** : pas d'exception, départ sur le premier élément (tests en Tâche 2 et Tâche 4) ; **une liste vide** n'appelle jamais le sélecteur : `choose` rend la proposition ou lève `MissingAnswerException`, `chooseMany` rend une liste vide (test en Tâche 4).
4. **Un filtre qui ne garde rien** : Entrée ne choisit rien et la liste reste affichée, avec la ligne `    (no match)` ; test en Tâche 2.
5. **Un libellé ou une question qui contient `%`** (nom de dossier) : aucune exception de format, ni dans l'invite ni dans la liste ; test en Tâche 4.

---

### Tâche 1 : JLine sur le classpath, sans terminal hors session

**Fichiers :**
- Modifier : `pom.xml` (propriété `jline.version` = `3.30.6`, dépendance `org.jline:jline` ; `maven-jar-plugin` : `<manifestEntries><Enable-Native-Access>ALL-UNNAMED</Enable-Native-Access></manifestEntries>`)
- Modifier : `src/main/resources/application.properties` (ajouter `org.springframework.shell.core.autoconfigure.JLineShellAutoConfiguration` à `spring.autoconfigure.exclude`, séparé par une virgule ; `logging.level.org.jline=off`)
- Créer : `src/main/java/.../infrastructure/cli/shell/ShellTerminal.java`
- Test : `src/test/java/.../infrastructure/cli/shell/ShellTerminalTest.java`, `src/test/java/.../infrastructure/cli/shell/NoTerminalOutsideASessionIT.java`

**Interfaces :**
- Produit : `final class ShellTerminal implements AutoCloseable` ; `static ShellTerminal system()` (terminal système JLine, `dumb(true)`, encodage UTF-8, jamais d'exception : un échec donne un terminal « dumb » ; JLine journalise par `java.util.logging` : le logger `org.jline` est mis à `Level.OFF` avant la construction, en plus de `logging.level.org.jline=off`) ; `static ShellTerminal of(Terminal terminal)` (tests) ; `boolean interactive()` ; `Terminal terminal()` ; `void close()`.

- [ ] **Étape 1 : tests.** `ArchitectureTest` : nouvelle règle, aucune classe hors de `..infrastructure.cli.shell..` ne dépend de `org.jline..`. `ShellTerminalTest` : `ShellTerminal.of(new DumbTerminal(in, out))` → `interactive()` faux ; un `Terminal` construit par `TerminalBuilder.builder().system(false).streams(in, out).type("xterm-256color").build()` → `interactive()` vrai. `NoTerminalOutsideASessionIT` : le contexte de l'application en mode script (`shell.command="realm list"`, racine temporaire vide) démarre, ne contient aucun bean `org.jline.terminal.Terminal` ni `LineReader`, et la sortie ne contient pas `Unable to create a system terminal`.
- [ ] **Étape 2 : les voir échouer** (`ShellTerminal` absent ; sans l'exclusion, le contexte échoue ou crée un `Terminal`).
- [ ] **Étape 3 : implémenter** la dépendance, l'exclusion, le niveau de log et `ShellTerminal`. **Si l'exclusion par propriété ne retire pas `JLineShellAutoConfiguration`** (elle est importée par `@ImportAutoConfiguration`), s'arrêter et le signaler (NEEDS_CONTEXT) : ne pas ajouter `spring-shell-jline`.
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='ShellTerminalTest,ArchitectureTest'` puis `./mvnw -B -q verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='NoTerminalOutsideASessionIT,ShellLauncherIT,InteractiveShellSessionIT' -Dfailsafe.failIfNoSpecifiedTests=false` ; `./mvnw -B -q clean package -DskipTests` puis `unzip -p target/keycloak-config-cli.jar META-INF/MANIFEST.MF` montre `Enable-Native-Access: ALL-UNNAMED`.
- [ ] **Étape 5 : commit** `feat(shell): JLine on the classpath, a terminal only for an interactive session`

### Tâche 2 : la sélection aux flèches

**Fichiers :**
- Créer : `src/main/java/.../infrastructure/cli/shell/TerminalSelector.java`, `SelectorOption.java`, `CommandCancelledException.java`
- Test : `src/test/java/.../infrastructure/cli/shell/TerminalSelectorTest.java`

**Interfaces :**
- Consomme : `ShellTerminal.terminal()` (Tâche 1).
- Produit : `record SelectorOption(String label, String explanation)` ; `final class TerminalSelector` : `TerminalSelector(Terminal terminal)` ; `int selectOne(String question, List<SelectorOption> options, int start)` ; `Set<Integer> selectMany(String question, List<SelectorOption> options, Set<Integer> checked)` (indices, dans l'ordre de la liste) ; les deux lèvent `CommandCancelledException` (Tâche 2 la crée : `final class CommandCancelledException extends RuntimeException`, message `Command cancelled.`) sur Ctrl+C, Échap Échap ou fin d'entrée.

- [ ] **Étape 1 : tests** sur un terminal externe (`TerminalBuilder.builder().system(false).streams(in, out).type("xterm-256color").build()`, entrée pré-remplie) :
  - `downThenEnterChoosesTheSecond` : `"\033[B\r"` → `1` ; la sortie contient `? Application type: Web application with a server`.
  - `enterChoosesTheStart` : `"\r"` avec `start = 2` → `2`.
  - `upFromTheFirstGoesToTheLast` : `"\033[A\r"` → dernier indice.
  - `spaceChecksAndUnchecks` : `selectMany` avec `checked = {0}`, `" \033[B \r"` → `{1}` ; sortie `? Roles: manager`.
  - `noneCheckedSaysNone` : `selectMany` avec `checked = {}`, `"\r"` → `{}` ; sortie `? Roles: none`.
  - `aLongListFiltersByTyping` : 12 options dont une seule contient `audit` ; `"audit\r"` → son indice ; avec `"zzz\r\177\177\177\r"` la sortie contient `(no match)` et le résultat est le premier élément.
  - `ctrlCCancels` : `"\003"` → `CommandCancelledException` ; `endOfInputCancels` : entrée vide → `CommandCancelledException`.
  - `aSingleOptionAndAnOutOfRangeStart` : une option, `start = 5` → `0` sans exception.
  - `theHelpLineIsShown` : la sortie contient `↑↓ choose · Enter confirm` ; pour 12 options en choix multiple `↑↓ move · Space check · Enter confirm · type to filter`.
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter** sur le modèle de l'essai jetable (`Display`, `BindingReader`, `KeyMap` ; mode brut restauré et curseur rendu dans un `finally`) : mêmes touches que l'essai (`key_up`/`key_down` du terminal et `\033[A`, `\033[B`, `\033OA`, `\033OB` ; Entrée `\r`, `\n` ; Espace ; Retour arrière `\177`, `\b` ; annulation `Ctrl+C`, `\033\033`), filtre insensible à la casse sur le libellé, fenêtre de 8 lignes centrée sur l'élément courant.
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='TerminalSelectorTest,ArchitectureTest'`.
- [ ] **Étape 5 : commit** `feat(shell): choose in a list with the arrow keys`

### Tâche 3 : le lecteur et le runner JLine

**Fichiers :**
- Créer : `src/main/java/.../infrastructure/cli/shell/SelectingReader.java`, `TerminalInputReader.java`, `TerminalInputProvider.java`, `TerminalShellRunner.java`, `InteractiveRunners.java`
- Modifier : `ShellLauncher.java` (`ObjectProvider<ShellRunner>` remplacé par `InteractiveRunners`), `ShellCommandConfiguration.java` (bean `InteractiveRunners`), `ShellPrompt.java` seulement si un accès au texte manque
- Test : `TerminalInputReaderTest.java`, `TerminalInputProviderTest.java`, `InteractiveRunnersTest.java` ; `InteractiveShellSessionIT` reste vert sans changement d'assertion

**Interfaces :**
- Consomme : `ShellTerminal`, `TerminalSelector`, `SelectorOption`, `CommandCancelledException` (Tâches 1-2) ; `ShellPrompt.text()`.
- Produit :
  - `interface SelectingReader extends InputReader` : `int selectOne(String question, List<SelectorOption> options, int start)` ; `Set<Integer> selectMany(String question, List<SelectorOption> options, Set<Integer> checked)`.
  - `final class TerminalInputReader implements SelectingReader` : `readInput(prompt)` par un `LineReader` sans historique, qui écrit l'invite lui-même ; `readPassword(prompt)` sans écho (masque `'\0'`) ; Ctrl+C (`UserInterruptException`) et Ctrl+D (`EndOfFileException`) → `CommandCancelledException`.
  - `final class TerminalInputProvider implements InputProvider` : invite `ShellPrompt.text() + " "` relue à chaque ligne, historique en mémoire ; Ctrl+C → `""` (ligne effacée, la boucle l'ignore) ; Ctrl+D → `null` (quitte).
  - `final class TerminalShellRunner extends InteractiveShellRunner` : `print`, `flush` et `getWriter()` par `terminal.writer()`, `getReader()` = le `TerminalInputReader` ; l'abandon est rapporté par la boucle de Spring Shell (`Unable to run command …: Command cancelled.`), sans traitement propre.
  - `final class InteractiveRunners` : `ShellRunner open()` — ouvre `ShellTerminal.system()` ; interactif → `TerminalShellRunner` ; sinon ferme le terminal et rend le runner de Spring Shell (`ObjectProvider<ShellRunner>.getObject()`, inchangé). Appelé seulement quand ni `shell.command` ni `shell.script` n'est donné ; le terminal est fermé à la fin de la session (`ShellLauncher.run`, bloc `finally`).

- [ ] **Étape 1 : tests.**
  - `TerminalInputReaderTest` (terminal externe) : `"shop-web\r"` → `shop-web`, et l'invite `? Client id: ` apparaît **une seule fois** dans la sortie ; `readPassword` de `"s3cret\r"` → `s3cret` et la sortie ne contient pas `s3cret` ; `"\003"` → `CommandCancelledException`.
  - `TerminalInputProviderTest` : l'invite suit `ShellPrompt` (changer le realm ouvert entre deux lectures change l'invite) ; `"\003"` → `""` ; entrée vide (fin) → `null`.
  - `InteractiveRunnersTest` : avec un `ShellTerminal` dumb → le runner de Spring Shell fourni ; avec un terminal externe `xterm-256color` → un `TerminalShellRunner` dont le lecteur est un `SelectingReader`.
  - Un runner `TerminalShellRunner` qui exécute une commande de test levant `CommandCancelledException` affiche une ligne contenant `Command cancelled.` puis lit la commande suivante.
  - `InteractiveShellSessionIT` : seule la construction de `ShellLauncher` change (`InteractiveRunners` au lieu du fournisseur de `ShellRunner`), ses assertions restent.
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter.** `ShellLauncher.readerOf` reste valable (`TerminalShellRunner` est un `InteractiveShellRunner`). `InteractiveRunners.open()` reçoit en paramètre une fabrique de `ShellTerminal` (`Supplier<ShellTerminal>`, `ShellTerminal::system` en production) pour les tests.
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='TerminalInputReaderTest,TerminalInputProviderTest,InteractiveRunnersTest,ShellLauncherTest,ArchitectureTest'` puis les IT `ShellLauncherIT,InteractiveShellSessionIT,ConnectionCommandsIT`.
- [ ] **Étape 5 : commit** `feat(shell): an interactive session reads through JLine when a terminal is there`

### Tâche 4 : `ConsoleQuestions` choisit aux flèches et n'écrit l'invite qu'une fois

**Fichiers :**
- Modifier : `ConsoleQuestions.java`, `RealmImportCommands.java` (`WatchedReader` : ne pas envelopper un `SelectingReader`, qui ne rend jamais `null`)
- Test : `ConsoleQuestionsTest.java`

**Interfaces :**
- Consomme : `SelectingReader`, `SelectorOption`, `CommandCancelledException` (Tâches 2-3).
- Produit : rien de nouveau pour les commandes : toutes construisent déjà `new ConsoleQuestions(context.inputReader(), context.outputWriter())`.

- [ ] **Étape 1 : tests** (les tests existants de `ConsoleQuestionsTest` restent inchangés et verts) :
  - `aSelectingReaderChoosesWithTheArrows` : un faux `SelectingReader` qui rend `1` → `choose` rend la 2e valeur ; la sortie ne contient pas `Number:`.
  - `theProposalIsTheStartOfTheList` : `choose` avec proposition `service` → `selectOne` reçoit `start = 2` ; sans proposition, `0`.
  - `theProposalsAreChecked` : `chooseMany` avec `web, service` → `selectMany` reçoit `{1, 2}` ; les valeurs rendues suivent l'ordre de la liste.
  - `optionsCarryTheLabelAndTheExplanation` : `selectOne` reçoit `SelectorOption("Web application with a server", "the secret stays on the server")`.
  - `aCancelledQuestionIsNotAnEmptyAnswer` : un lecteur qui lève `CommandCancelledException` → l'exception sort de `ask`, `askOptionalValue`, `choose` et `confirm` (aucune proposition prise).
  - `thePromptIsWrittenOnce` : avec un lecteur qui **écrit** l'invite reçue (comme `ConsoleInputReader`), `ask("Client id", empty)` laisse `? Client id: ` une seule fois dans la sortie commune.
  - `aPercentInAQuestionOrALabel` : question `Folder 100%` et libellé `50% off` → aucune exception, en numéroté comme avec un `SelectingReader`.
  - `anEmptyListNeverReachesTheSelector` : avec un `SelectingReader`, `choose` sur une liste vide rend la proposition (ou lève `MissingAnswerException` sans proposition) et `chooseMany` rend une liste vide, sans appel à `selectOne`/`selectMany`.
  - `aProposalOutsideTheListStartsAtTheFirst` : proposition absente de la liste → `selectOne` reçoit `start = 0`.
- [ ] **Étape 2 : les voir échouer.**
- [ ] **Étape 3 : implémenter.** Avec un `SelectingReader` : `choose`/`chooseMany` passent par `selectOne`/`selectMany`, et les questions de texte appellent `reader.readInput(prompt)` sans écrire l'invite (le lecteur JLine l'écrit). Sinon : l'invite est écrite par `ConsoleQuestions` et le lecteur est appelé avec une invite vide (`readInput("")`, `readPassword("")`) ; c'est la correction de l'invite écrite deux fois. `CommandCancelledException` n'est jamais convertie en réponse vide (`read` et `readSecret` la relancent). Le texte des choix numérotés ne change pas.
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='ConsoleQuestionsTest,ArchitectureTest'` puis les IT `RealmImportCommandsIT,ClientCommandsIT,RealmCreateIT,InteractiveShellSessionIT`.
- [ ] **Étape 5 : commit** `feat(shell): questions use the arrow keys in a terminal and write their prompt once`

### Tâche 5 : sortie en UTF-8, non-régression, documentation

**Fichiers :**
- Modifier : `ShellCommandConfiguration.java` (méthode `static PrintWriter shellOutput(OutputStream out)` = `new PrintWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), true)`, utilisée avec `System.out` pour `ShellLauncher`)
- Modifier : `documentation/shell/README.md` (section `## Keyboard` : flèches, Espace, filtre, Entrée, Ctrl+C, Ctrl+D ; sans terminal, les numéros ; Git Bash sans `winpty`), `documentation/shell/commands.md` si une commande cite les numéros, `CHANGELOG.md` (`Unreleased` : `Added` sélection aux flèches et Ctrl+C ; `Fixed` invite écrite deux fois et caractères non ASCII mal affichés)
- Test : `ShellCommandConfigurationTest.java`

- [ ] **Étape 1 : test** `theOutputIsUtf8` : `shellOutput(bytes)` puis `println("réviseur — ✔")` → les octets écrits sont exactement `"réviseur — ✔\n"` (séparateur de ligne de la plateforme) encodé en UTF-8.
- [ ] **Étape 2 : le voir échouer** (méthode absente).
- [ ] **Étape 3 : implémenter**, puis la documentation et le CHANGELOG.
- [ ] **Étape 4 : vérifier** — l'IT ; `./mvnw -B -q clean package -DskipTests` ; `./sample/scripts/00-up.sh` puis les scénarios du shell du sample (`./sample/scripts/run-all.sh` se lance en fin d'US) ; liens relatifs des pages modifiées résolus.
- [ ] **Étape 5 : commit** `docs(shell): keyboard of an interactive session` (le changement de `ShellCommandConfiguration` et son test peuvent faire un commit `fix(shell): the output of the shell is UTF-8` séparé).

### Fin de l'US

- `./mvnw -B verify` : seules les 20 erreurs MockServer connues sous Windows ; `./sample/scripts/run-all.sh` → `0 failed`.
- **Essai manuel par l'utilisateur**, que les tests ne remplacent pas : `java -jar target/keycloak-config-cli.jar --run.operation=SHELL --shell.root=<dossier>` dans Git Bash (mintty), Windows Terminal (PowerShell) et un terminal Linux ou macOS si possible : `client create` (choix aux flèches, Ctrl+C au milieu), `role create` sur une liste de plus de 8 rôles (filtre), `connect` (secret masqué), accents tapés dans un nom.
- EPIC-011 « Réalisé US-011-02 », `TASKS.md`.
