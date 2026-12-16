# US-012-05 — Appliquer les corrections : `rules fix` — plan d'implémentation

> **Pour les agents :** exécution avec superpowers:executing-plans (ou subagent-driven-development), tâche par tâche, cases `- [ ]`. Branche `feature/US-012-05-rules-fix`, **empilée sur** `feature/US-012-04-rules-check` (elle consomme `KeyChange`, `Fix`, `RuleEngine.examine`, `CheckRealm`).

**But :** `rules fix` calcule les corrections des écarts aux règles du realm ouvert, les présente en liste à cocher (toutes cochées), écrit celles qui restent cochées dans chaque fichier concerné, puis réévalue les règles et dit ce qui reste ; en script, `--apply` écrit, sinon le plan seul est affiché (code `0`).

**Architecture :** le domaine gagne `KeyTarget` (un élément par sa position, ou le realm dans un fichier) ; le port `RealmDefinitions` gagne une écriture générique de clés (`changeKeys`) et deux lectures pour placer les clés du realm (`realmKeysByFile`, `realmFile`), réalisées par `RealmDefinitionFiles`/`KeyViews` ; l'application gagne `FixRealm` (plan, refus, application, réévaluation) et ses objets de plan ; le shell ajoute `rules fix` à `RuleCommands` et l'affichage des lignes (`FixLines`).

**Pile :** Java 25, Spring Shell 4, JUnit 5, AssertJ.

**Spec :** [ADR-015 §3 et §4](../ADR-015-consulter-supprimer-durcir.md), [EPIC-012, US-012-05](../epics/EPIC-012-consulter-supprimer-durcir.md), [ADR-008](../ADR-008-shell-edition-des-definitions.md) (refus d'une modification, réécriture depuis l'arbre), [ADR-009](../ADR-009-regles-de-configuration.md), [ADR-012](../ADR-012-fichiers-par-environnement.md) (fichiers d'environnement).

## Contraintes globales

- Corrections : celles de `CheckRealm` (US-012-04), `Fix.fixable()` seulement ; les écarts non corrigeables sont les « by hand » ; les valeurs non vérifiables ne sont pas listées.
- Liste à cocher : question `Fixes to apply`, `Questions.chooseMany` avec **toutes** les corrections proposées (cochées) ; Espace décoche (`TerminalSelector`), choix numérotés hors terminal. Puis `To fix by hand:` et une ligne `  <identifiant>  [<severity>] <ruleId>: <message>` par écart.
- Ligne d'une correction : `<identifiant>  <clé>: <avant> -> <après>[, <clé>: …]  (<ruleId>)`, identifiants alignés ; valeur absente `(absent)`, clé retirée `(removed)`, liste `[a, b]` ; suffixe `  type: custom -> spa` quand la correction change le type d'application (`ApplicationType.optionName()`), suffixe `  in <f1>, <f2>` quand elle écrit plus d'un fichier. Identifiant du realm : `realm`.
- Options : `--severity required|advice` (exacte ; autre valeur → `UnknownSeverityException`, code `2`) ; `--rule <id>` répétable et/ou séparé par des virgules (identifiant inconnu des règles en vigueur → `UnknownRuleException`, code `2`) ; filtres appliqués aux corrections **et** aux écarts « by hand ».
- Sans `--apply` et sans lecteur de réponses (script, `shell.command`) : les lignes du plan, puis `Nothing written: run again with --apply`, code `0`. Avec `--apply` : les lignes du plan, puis tout est écrit sans question, en session comme en script.
- Après écriture : `✔ <n> fixes written to <f1>, <f2>` puis `  Still to fix: <m> (rules check for the details)` ou `  Nothing left to fix` (`m` = `RealmExamination.failures()` après réévaluation, tous filtres ignorés). Aucune correction cochée : `Nothing written`. Plan vide : `Nothing to fix`, puis les « by hand ».
- Type d'application : la correction est écrite telle quelle ; **aucune** valeur par défaut du nouveau type n'est ajoutée dans la même passe (pas d'appel à `RuleEngine.defaults`).
- Clés du realm : chaque clé changée est écrite dans **chaque** fichier dont les clés de premier niveau la portent (`realmKeysByFile`), sinon dans `realmFile` (le premier fichier par nom, hors fichiers d'environnement, qui porte la clé `realm` au premier niveau).
- Copies d'un élément (même type et même identifiant dans plusieurs fichiers) : chaque copie est examinée ; les corrections identiques (même règle, mêmes `KeyChange`) sont fusionnées en une ligne qui écrit chaque copie ; des corrections différentes restent des lignes distinctes.
- Refus, rien n'est écrit, code `2` : realm en lecture seule (`ReadOnlyRealmException`), un fichier à écrire non formaté (`UnformattedFileException`, même message et même proposition de `realm format` qu'une modification) ; vérifiés par `plan` (avant la liste) et à nouveau par `apply`.
- Écriture : chaque fichier lu, changé en mémoire puis écrit **une fois** ; poser remplace une valeur écrite et crée les objets parents ; retirer ne retire que la clé (l'objet parent reste, même vide) ; une liste vidée reste `[]` ; une clé dont un parent n'est pas un objet est laissée (la réévaluation la montre). Commentaires et autres clés gardés.

## Points de revue

- Un client `custom` (`publicClient: true`, `standardFlowEnabled: true`, `implicitFlowEnabled: true`) : la ligne annonce `type: custom -> spa` ; après écriture, PKCE n'est pas posé ; un second `rules fix` propose `client.spa.pkce`.
- `realm.brute-force` corrigé : `realm.brute-force.failure-factor` apparaît au second `rules fix`, pas au premier.
- `realm.events` sur un realm qui écrit `eventsEnabled: false` dans `00-realm.yaml` et pas `adminEventsEnabled` : les deux clés vont dans `00-realm.yaml`.
- Un client présent dans `20-clients.yaml` et `20-clients.qua.yaml` avec le même `implicitFlowEnabled: true` : une ligne, deux fichiers écrits, `in 20-clients.yaml, 20-clients.qua.yaml`.
- Tout décoché dans la liste : `Nothing written`, aucun fichier touché (date de modification inchangée).

---

### Task 1 : l'écriture générique de clés

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/domain/definition/KeyTarget.java`
- Modifier : `application/definition/port/RealmDefinitions.java`, `infrastructure/source/definition/RealmDefinitionFiles.java`, `infrastructure/source/definition/KeyViews.java`, `src/test/java/.../application/definition/FakeRealmDefinitions.java`
- Tests : `src/test/java/.../infrastructure/source/definition/ChangeKeysTest.java` (nouveau, sur le modèle de `SaveTest`), `KeyViewsTest`

**Interfaces :**
- Consomme : `KeyChange` (US-012-04).
- Produit : `sealed interface KeyTarget` avec `record Element(Origin origin)` et `record Realm(String file)` ; dans le port : `List<String> changeKeys(String folder, Map<KeyTarget, List<KeyChange>> changes)` (fichiers écrits, dans l'ordre des fichiers ; `IllegalStateException` quand aucun élément n'est à l'origine donnée) ; `Map<String, ElementKeys> realmKeysByFile(String folder)` (même aplatissement que `realmKeys`, fichiers illisibles ignorés) ; `Optional<String> realmFile(String folder)` ; dans `KeyViews` : `static Optional<TreeObject> objectAt(TreeObject document, Origin origin)` (clients, `roles.realm`, `roles.client.*`, groupes et sous-groupes ; réutiliser la recherche équivalente si l'US-012-03 en a déjà posé une) et `static void change(TreeObject holder, KeyChange change)`.

- [ ] Tests rouges : `aScalarIsReplaced` (`implicitFlowEnabled: true` → `false`, écrit en booléen) ; `aMissingNestedKeyCreatesItsParents` (`attributes."pkce.code.challenge.method"`) ; `aListKeepsItsStyle` ; `aRemovedKeyLeavesItsParent` ; `aListEmptiedStaysEmpty` ; `aKeyUnderANonObjectIsLeftOut` ; `aRoleOfAClientAndASubGroupAreFoundByTheirOrigin` ; `aRealmKeyIsWrittenAtTheTopLevel` ; `eachFileIsWrittenOnce` (deux cibles dans le même fichier) ; `commentsAndOtherKeysAreKept` (YAML et JSON) ; `realmFileSkipsEnvironmentFiles` ; `realmKeysByFileGivesTheKeysOfEachFile`.
- [ ] Implémentation ; `FakeRealmDefinitions` enregistre les appels à `changeKeys`.
- [ ] `./mvnw -B -q test -Dtest='ChangeKeysTest,KeyViewsTest,SaveTest,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): write and remove keys of an element or of the realm in the definition files`.

### Task 2 : le plan et l'application des corrections

**Fichiers :**
- Créer dans `application/definition/` : `FixRealm.java`, `FixFilter.java`, `FixPlan.java`, `PlannedFix.java`, `ByHand.java`, `TypeChange.java`, `FixResult.java`, `UnknownRuleException.java`, `UnknownSeverityException.java`
- Modifier : `infrastructure/cli/ShellAdaptersConfiguration.java` (bean `FixRealm`)
- Tests : `src/test/java/.../application/definition/FixRealmTest.java` (avec `FakeRealmDefinitions` et `Rules`)

**Interfaces :**
- Consomme : `CheckRealm.check`, `RealmExamination`, `ElementExamination`, `Fix`, `KeyTarget`, `RealmDefinitions.changeKeys/realmKeysByFile/realmFile/elementKeys/unformattedFiles/load`, `DeclarativeRule.applicationTypeOf`.
- Produit :
  - `record FixFilter(Optional<Severity> severity, Set<String> ruleIds)` avec `static FixFilter all()` et `static Severity severityOf(String text)` (lève `UnknownSeverityException`) ;
  - `record TypeChange(ApplicationType before, ApplicationType after)` ;
  - `record PlannedFix(String identifier, String ruleId, Severity severity, List<KeyChange> changes, Map<KeyTarget, List<KeyChange>> writes, Optional<TypeChange> typeChange)` avec `List<String> files()` ;
  - `record ByHand(String identifier, Finding finding)` ; `record FixPlan(List<PlannedFix> fixes, List<ByHand> byHand)` ; `record FixResult(List<String> files, int written, int remaining)` ;
  - `FixRealm(RealmDefinitions definitions, CheckRealm checkRealm, RuleBook rules)` ; `FixPlan plan(String folder, FixFilter filter)` ; `FixResult apply(String folder, List<PlannedFix> chosen)` (liste vide : rien d'écrit, `written` `0`) ;
  - `UnknownRuleException(String ruleId)` : `Rule '<id>' does not exist: 'rules list' shows the rules in force` ; `UnknownSeverityException(String text)` : `Severity '<text>' is not known: required or advice`.

- [ ] Tests rouges : `aRealmFixGoesToTheFileThatHoldsTheKey` ; `aMissingRealmKeyGoesToTheRealmFile` ; `aRealmKeyInTwoFilesIsWrittenInBoth` ; `identicalFixesOfTwoCopiesAreMerged` ; `differentFixesOfTwoCopiesStaySeparate` ; `aClientBecomingASpaAnnouncesItsTypeWithoutItsDefaults` ; `findingsWithoutFixAreByHand` ; `theSeverityFilterKeepsOneSeverity` ; `theRuleFilterKeepsTheGivenRules` (corrections et « by hand ») ; `anUnknownRuleIsRefused` ; `aDisabledRuleIsKnownButGivesNothing` ; `aReadOnlyRealmIsRefused` ; `anUnformattedTargetFileIsRefusedBeforeAnything` ; `applyWritesOnlyTheChosenFixes` (un seul `changeKeys`) ; `applyCountsWhatRemains` (réévaluation par `CheckRealm`) ; `nothingChosenWritesNothing`.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='FixRealmTest,CheckRealmTest,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): plan and apply the fixes of the rule findings of a realm`.

### Task 3 : la commande `rules fix`

**Fichiers :**
- Créer : `infrastructure/cli/shell/FixLines.java` (lignes du plan, des « by hand » et du résultat)
- Modifier : `infrastructure/cli/shell/RuleCommands.java` (constructeur `RuleCommands(RuleBook ruleBook, ShellSession session, CheckRealm checkRealm, FixRealm fixRealm)`), `ConsoleQuestions.java` (`boolean canAnswer()`, faux pour `NoAnswerReader`), `ShellCommandConfiguration.java`
- Tests : `src/test/java/.../infrastructure/cli/shell/RulesFixIT.java` (script, sur le modèle de `RealmRulesIT`), `ConsoleQuestionsTest` (`canAnswer`), `FixLinesTest`

**Interfaces :**
- Consomme : `FixRealm.plan/apply`, `FixFilter`, `Questions.chooseMany`, `Choice(value, label, "")`.
- Produit : `@Command(name = {"rules", "fix"}, group = "Rules", description = "Fix the rule findings of the opened realm: the fixes are shown, then chosen unless --apply is given") String RuleCommands.fix(CommandContext context, @Option(longName = "severity", required = false) String severity, @Option(longName = "rule", required = false) String[] rules, @Option(longName = "apply", required = false, defaultValue = "false") boolean apply)` ; si Spring Shell 4 ne lie pas une option répétée à un tableau, `--rule` reste une chaîne séparée par des virgules et la documentation le dit.

- [ ] Tests rouges, `RulesFixIT` : `withoutApplyTheScriptShowsThePlanAndWritesNothing` (code `0`, `Nothing written: run again with --apply`, fichiers inchangés) ; `applyWritesTheFixesAndSaysWhatRemains` (`realm: demo\nenabled: true\n` → `bruteForceProtected: true` et les scopes par défaut dans `00-realm.yaml`, `Still to fix:`) ; `theLineAnnouncesTheTypeChange` ; `aWildcardRedirectUriIsListedByHand` ; `severityAndRepeatedRuleRestrictTheFixes` (`--rule a --rule b` et `--rule a,b`) ; `anUnknownRuleOrSeverityFails` (code `2`) ; `anUnformattedFileIsRefused` (code `2`, `realm format` proposé) ; `aCompliantRealmSaysNothingToFix`.
- [ ] Tests rouges, session : la liste numérotée hors terminal (réponse `1` → seule la première correction écrite ; `-` → `Nothing written`), via le lecteur de réponses de `ConsoleQuestionsTest`.
- [ ] Implémentation.
- [ ] `./mvnw -B -q test -Dtest='ConsoleQuestionsTest,FixLinesTest'` puis `./mvnw -B -q verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='RulesFixIT,RulesCheckIT,RuleCommandsIT' -Dfailsafe.failIfNoSpecifiedTests=false` verts.
- [ ] Commit `feat(shell): rules fix applies the chosen fixes of the rule findings`.

### Task 4 : documentation, sample, build complet

**Fichiers :** `documentation/reference/shell-commands.md` (`### rules fix` : liste à cocher, options, script, refus) ; `documentation/advanced/shell-rules.md` (« Fixing a realm » à la suite de « Checking a realm » : où vont les clés du realm, les copies, le changement de type et la seconde passe ; « A hardened realm, end to end » mentionne `rules fix` pour un realm écrit à la main) ; `documentation/getting-started/shell-basics.md` si elle liste les commandes `rules` ; `CHANGELOG.md` (`Unreleased`, Added) ; sample : un realm écrit à la main `sample/shell/to-harden/` (`00-realm.yaml` comme `legacy`, `20-clients.yaml` avec un client `custom` à flow implicite et une redirect URI `*`), le script `sample/shell/rules-fix.kcc` et le scénario `sample/scripts/23-shell-rules-fix.sh` (21 et 22 sont pris par les US-012-01 à 03), inscrit dans `run-all.sh` : `rules fix` sans `--apply` (rien d'écrit, code `0`), `rules fix --apply` (`type: custom -> spa`, `Still to fix:`), `rules fix --apply` à nouveau (PKCE, failure factor), `rules check` (seuls les écarts de la redirect URI `*` restent, `by hand`), puis `realm import --apply` sur la cible et contrôle `kcadm` de `bruteForceProtected: true` et `implicitFlowEnabled: false`.

- [ ] Documentation et sample.
- [ ] `./mvnw -B verify` (seules les ~20 erreurs MockServer connues sous Windows), puis `./sample/scripts/run-all.sh`.
- [ ] Commit `docs(shell): rules fix`.
