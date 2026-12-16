# US-012-04 — Toutes les violations du realm : `rules check` — plan d'implémentation

> **Pour les agents :** exécution avec superpowers:executing-plans (ou subagent-driven-development), tâche par tâche, cases `- [ ]`. Branche `feature/US-012-04-rules-check`, depuis `feature/US-012-02-realm-settings` (empilée : `FindingLines` et `RuleEngine.unverifiable` viennent de l'US-012-01).

**But :** `rules check` affiche toutes les violations des règles pour le realm ouvert, chaque écart marqué `fixable` ou `by hand`, sans rien écrire (code `0`) ; le domaine sait déduire la correction d'une règle (`Rule.fixes`), que l'US-012-05 appliquera.

**Architecture :** le domaine gagne `KeyChange` (une clé posée ou retirée), `ElementKeys.changed`, `Rule.fixes` (déduite par `DeclarativeRule`, écrite par `DefaultRolesRule`, aucune ailleurs), `Fix` (un écart et sa correction) et `RuleEngine.examine`, qui ne garde une correction que si la règle redevient vraie ; l'application gagne `CheckRealm` (l'examen de tout le realm) ; le shell ajoute `rules check` à `RuleCommands` et partage l'affichage des écarts avec `realm open` (`FindingLines`).

**Pile :** Java 25, Spring Shell 4, JUnit 5, AssertJ.

**Spec :** [ADR-015 §3 et §4](../ADR-015-consulter-supprimer-durcir.md), [EPIC-012, US-012-04](../epics/EPIC-012-consulter-supprimer-durcir.md), [ADR-009](../ADR-009-regles-de-configuration.md) (formalisme, vue des clés), [ADR-011](../ADR-011-regles-de-durcissement.md).

## Contraintes globales

- Le formalisme des règles ne change pas (`base-rules.yaml`, fichiers d'organisation) ; aucune règle de base n'est modifiée.
- Déduction pour une vérification **fausse** (`Outcome.FAILED`) d'une règle déclarative qui s'applique, chaque vérification de `checks` dans l'ordre, sur la vue déjà corrigée par les précédentes : (1) clé absente, la règle a une valeur par défaut sur cette clé (`defaults()` de la règle elle-même), et la vue complétée de cette valeur fait passer la vérification → poser la valeur par défaut ; (2) `equals: v` → poser `Scalar(v)` ; (3) `absent` → retirer la clé ; (4) `not-one-of` sur une valeur `Listed` → la liste sans les valeurs interdites ; (5) sinon (`matches`, `none-matches`, `one-of`, `at-most`, `at-least`, `present` sans défaut, `not-one-of` sur un `Scalar`) → aucune. Une seule vérification sans correction rend toute la règle `by hand` (correction vide).
- Une valeur par défaut ne remplace jamais une valeur écrite. Une valeur avec placeholder n'est jamais corrigée : elle n'est pas jugée (`UNVERIFIABLE`).
- `realm.default-roles.no-offline-access` : retire `offline_access` et `uma_authorization` de `composites.realm`. `UniqueIdentifierRule`, `DefinedRolesRule` : aucune correction (défaut de l'interface).
- Une correction n'est retenue que si `rule.check(keys.changed(changes), context) == Outcome.PASSED` ; sinon l'écart est `by hand`. Une règle désactivée (pour tous ou par `for`) n'est pas examinée : ni écart, ni correction.
- `rules check` : realm ouvert requis (`NoRealmOpenedException`, code `2`), lit les fichiers seulement, même un realm en lecture seule, n'écrit rien, code `0` même avec des écarts `[required]`.
- Ordre d'affichage : `Disabled rules:` (`DisabledRules.lines`), puis `Rule findings:` avec `  realm` puis chaque élément (`  <fichier>:<ligne> <identifiant>`, dans l'ordre des fichiers), `[required]` avant `[advice]`, puis `Not checked (placeholders):` (`  <fichier>:<ligne> <identifiant>  <ruleId>`, `  realm  <ruleId>`), puis le bilan `<n> findings: <x> fixable, <y> by hand` ; sans écart : `No rule finding`.
- Ligne d'un écart : `    [required] client.implicit-flow.off (fixable): <message>` ou `(by hand)`, couleurs de `realm open` (rouge `[required]`, jaune `[advice]`, gris pour la marque).
- `realm open` affiche exactement ce qu'il affiche aujourd'hui (`RealmCommandsIT`, `RealmRulesIT` inchangés et verts).

## Points de revue

- Une règle à plusieurs vérifications sur la même clé (`realm.password-policy`, huit `matches`) : clé absente → la valeur par défaut est posée une fois et toutes passent → `fixable` ; écrite mais trop faible → `by hand`.
- `realm.default-scopes.no-offline-or-web-origins` sur une liste écrite avec `offline_access` et des scopes propres au realm : seuls les interdits partent, l'ordre des autres est gardé.
- Une liste `not-one-of` qui mêle une valeur interdite et une valeur à placeholder : la liste corrigée reste non vérifiable → `by hand`.
- `realm.brute-force.failure-factor` sur un realm sans `bruteForceProtected` : la règle ne s'applique pas, aucun écart ; elle apparaîtra après correction de `realm.brute-force` (seconde passe, US-012-05).
- Un élément présent dans un fichier commun et un fichier d'environnement : un bloc par copie, chacun avec sa position.

---

### Task 1 : la correction déduite d'une règle

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/domain/definition/rules/KeyChange.java`
- Modifier : `domain/definition/rules/ElementKeys.java`, `Rule.java`, `DeclarativeRule.java`, `DefaultRolesRule.java`
- Tests : `src/test/java/.../domain/definition/rules/ElementKeysTest.java` (nouveau), `DeclarativeRuleTest`, `DefaultRolesRuleTest`, `UniqueIdentifierRuleTest`, `DefinedRolesRuleTest`

**Interfaces :**
- Produit : `record KeyChange(KeyPath key, Optional<KeyValue> before, Optional<KeyValue> after)` (`after` vide = clé retirée ; `before` vide = clé absente), fabriques `static KeyChange set(KeyPath key, Optional<KeyValue> before, KeyValue after)` et `static KeyChange remove(KeyPath key, KeyValue before)` ; `ElementKeys ElementKeys.changed(List<KeyChange> changes)` ; `default List<KeyChange> Rule.fixes(ElementKeys keys)` → `List.of()` ; `DeclarativeRule.fixes` et `DefaultRolesRule.fixes` redéfinis.

- [ ] Tests rouges, `ElementKeysTest` : `changed` pose, remplace, retire, et laisse les autres clés.
- [ ] Tests rouges, `DeclarativeRuleTest` : `aMissingKeyTakesTheDefaultThatPasses` (pkce absent, défaut `S256` → `set(pkce, empty, S256)`) ; `aDefaultNeverReplacesAWrittenValue` (`passwordPolicy: length(8)` → vide) ; `equalsSetsTheValue` (`implicitFlowEnabled: true` → `set(..., Scalar(true), Scalar(false))`) ; `absentRemovesTheKey` ; `notOneOfRemovesTheForbiddenValuesOfAList` (`[profile, offline_access, web-origins, custom]` → `[profile, custom]`) ; `notOneOfOnAScalarHasNoFix` ; `matchesNoneMatchesOneOfAndPresentWithoutDefaultHaveNoFix` ; `oneCheckWithoutFixLeavesTheWholeRuleByHand` ; `aPresentCheckIsFixedByTheDefault` (règle `default-scopes` réduite : clé absente → défaut posé, la vérification `not-one-of` suivante passe sans autre changement) ; `aPassingRuleHasNoFix`.
- [ ] Tests rouges, `DefaultRolesRuleTest` : `theFixRemovesOfflineAccessAndUmaAuthorization` (les autres composites gardés, dans l'ordre) ; `aTemplatedCompositeIsKept` ; les deux règles de cohérence : `fixes` vide.
- [ ] Implémentation : `DeclarativeRule.fixes` parcourt `checks` sur une vue de travail (`keys.changed(acquis)`) ; un `KeyChange` par vérification fausse, regroupé par clé (une clé changée deux fois garde le dernier `after` et le premier `before`).
- [ ] `./mvnw -B -q test -Dtest='ElementKeysTest,DeclarativeRuleTest,DefaultRolesRuleTest,UniqueIdentifierRuleTest,DefinedRolesRuleTest,ArchitectureTest'` vert.
- [ ] Commit `feat(rules): deduce the fix of a rule from its checks and defaults`.

### Task 2 : l'examen d'un élément par le moteur

**Fichiers :**
- Créer : `domain/definition/rules/Fix.java`
- Modifier : `domain/definition/rules/RuleEngine.java`
- Tests : `RuleEngineTest`

**Interfaces :**
- Consomme : `Rule.fixes`, `ElementKeys.changed`.
- Existant (US-012-01) : `RuleEngine.unverifiable(RuleElement, ElementKeys, RealmContext)` ; `examine` le réutilise pour les non vérifiables au lieu de dupliquer le calcul.
- Produit : `record Fix(Finding finding, List<KeyChange> changes)` avec `boolean fixable()` (= `finding.outcome() == FAILED && !changes.isEmpty()`) ; `List<Fix> RuleEngine.examine(RuleElement element, ElementKeys keys, RealmContext context)` : les écarts `FAILED` `[required]`, puis `[advice]`, puis les `UNVERIFIABLE` (correction vide), dans l'ordre du jeu de règles ; `report` reste tel quel.

- [ ] Tests rouges : `examineGivesTheFixOfAFailedRule` ; `aFixThatDoesNotMakeTheRulePassIsDropped` (règle Java de test dont `fixes` rend une valeur qui échoue encore → correction vide) ; `aDisabledRuleGivesNeitherFindingNorFix` (désactivation globale et par `for`) ; `unverifiableRulesComeLastWithoutFix` ; `requiredComesBeforeAdvice` ; `aPassingRuleIsNotListed`.
- [ ] Implémentation (réutiliser `active` et `identifierOf`).
- [ ] `./mvnw -B -q test -Dtest='RuleEngineTest'` vert.
- [ ] Commit `feat(rules): examine an element with the fix of each finding`.

### Task 3 : l'examen du realm

**Fichiers :**
- Créer : `application/definition/CheckRealm.java`, `application/definition/RealmExamination.java`, `application/definition/ElementExamination.java`
- Modifier : `infrastructure/cli/ShellAdaptersConfiguration.java` (bean `CheckRealm`)
- Tests : `src/test/java/.../application/definition/CheckRealmTest.java` (avec `FakeRealmDefinitions` et `Rules`)

**Interfaces :**
- Consomme : `RuleEngine.examine`, `RealmDefinitions.elementKeys`, `RealmDefinitions.realmKeys`, `RuleBook`.
- Produit : `CheckRealm(RealmDefinitions definitions, RuleBook rules)` ; `RealmExamination check(String folder, Consumer<String> warnings)` (lève `UnknownRealmFolderException`) ; `record ElementExamination(Origin origin, RuleElement element, String identifier, List<Fix> fixes)` — identifiant : `clientId` d'un client, nom d'un rôle du realm, `<nom> (client <clientId>)` d'un rôle de client, chemin d'un groupe, tels qu'écrits ; `record RealmExamination(List<Disablement> disabled, List<Fix> realm, List<ElementExamination> elements)` avec `int failures()` (écarts `FAILED`) et `int fixable()` ; seuls les éléments qui ont un écart ou une valeur non vérifiable y figurent.
- `ReadRealms.check` et `RealmCheck` ne changent pas.

- [ ] Tests rouges : `aRealmWithoutFindingIsClean` ; `theRealmAndEachElementAreExamined` (ordre des origines de `elementKeys`) ; `anElementInTwoFilesIsExaminedInEach` ; `aReadOnlyRealmIsStillChecked` ; `theWarningsOfTheBuiltInsArePassedOn` ; `failuresAndFixableAreCounted`.
- [ ] Implémentation (même parcours que `ReadRealms.checkWith`, `RealmContext` par origine).
- [ ] `./mvnw -B -q test -Dtest='CheckRealmTest,ArchitectureTest'` vert.
- [ ] Commit `feat(shell): examine every rule finding of a realm`.

### Task 4 : la commande `rules check`

**Fichiers :**
- Modifier : `infrastructure/cli/shell/FindingLines.java`, déjà créé par l'US-012-01 (`FindingLines.finding(ShellStyle, Finding, Optional<String>)`) : le compléter (en-tête d'élément, marque `fixable`/`by hand`) sans changer la sortie de `realm open`, `client show` ni `realm show`
- Modifier : `infrastructure/cli/shell/RuleCommands.java` (constructeur `RuleCommands(RuleBook ruleBook, ShellSession session, CheckRealm checkRealm)`), `RealmCommands.java` (utilise `FindingLines`), `ShellCommandConfiguration.java`
- Tests : `src/test/java/.../infrastructure/cli/shell/RulesCheckIT.java` (sur le modèle de `RealmRulesIT`, en script), `RuleCommandsIT` inchangé

**Interfaces :**
- Produit : `@Command(name = {"rules", "check"}, group = "Rules", description = "Show every rule finding of the opened realm, each one fixable or by hand") String RuleCommands.check()` ; `FindingLines.element(ShellStyle, Origin, String identifier)`, `FindingLines.finding(ShellStyle, Finding, Optional<String> mark)`.

- [ ] Tests rouges : `aMinimalRealmListsItsFindingsWithTheirMarks` (`realm: demo\nenabled: true\n` → `[required] realm.brute-force (fixable)`, `[required] realm.default-scopes.no-offline-or-web-origins (fixable)`, code `0`, fichier inchangé octet pour octet) ; `aWildcardRedirectUriIsByHand` (`[required] client.redirect-uris.no-wildcard (by hand)` sous `20-clients.yaml:<ligne> shop-web`) ; `aWeakPasswordPolicyIsByHand` ; `theDisabledRulesComeFirst` ; `aPlaceholderIsListedAsNotChecked` ; `aCompliantRealmSaysNoRuleFinding` (realm créé par `realm create`) ; `theSummaryCountsFixableAndByHand` ; `withoutAnOpenedRealmTheCommandFails` (code `2`).
- [ ] Implémentation ; `realm open` garde sa sortie.
- [ ] `./mvnw -B -q verify -Dtest=NoUnit -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='RulesCheckIT,RealmRulesIT,RealmCommandsIT,RuleCommandsIT' -Dfailsafe.failIfNoSpecifiedTests=false` vert.
- [ ] Commit `feat(shell): rules check lists every finding of the realm, fixable or by hand`.

### Task 5 : documentation, sample, build complet

**Fichiers :** `documentation/reference/shell-commands.md` (section `### rules check` sous « Rules », exemple de sortie) ; `documentation/advanced/shell-rules.md` (nouvelle section « Checking a realm » : le tableau des corrections déduites, la règle « une valeur par défaut ne remplace pas une valeur écrite », placeholders, règles désactivées, correction gardée seulement si la règle passe ; lien depuis « A hardened realm, end to end ») ; `documentation/getting-started/shell-basics.md` si elle liste les commandes `rules` ; `CHANGELOG.md` (`Unreleased`, Added) ; sample : `sample/shell/rules-check.kcc` (`realm open legacy`, `rules check`) joué par `17-shell-hardened-realm.sh` (attendus `(fixable)` sur `realm.brute-force`, code `0`, `legacy/00-realm.yaml` inchangé).

- [ ] Documentation et sample.
- [ ] `./mvnw -B verify` (seules les ~20 erreurs MockServer connues sous Windows), puis `./sample/scripts/run-all.sh`.
- [ ] Commit `docs(shell): rules check`.
