# EPIC-009, opérateurs numériques et valeurs par défaut du realm (US-009-01) — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans pour exécuter ce plan tâche par tâche. Les étapes utilisent des cases à cocher (`- [ ]`).

**Objectif :** le formalisme des règles gagne `at-most: n` et `at-least: n`, et l'on prouve que les valeurs par défaut des règles `element: realm` (booléens, entiers, textes, listes) sont écrites typées par `realm create` et s'importent dans Keycloak sans changement au dry-run suivant — le socle des règles de durcissement des stories suivantes.

**Architecture :** l'opérateur est une valeur du domaine (`Operator`), évaluée par `Check` sur la vue en clés ; le lecteur du fichier de règles (`RuleFileReader`) le lit et le valide. Les valeurs par défaut du realm passent déjà par `CreateRealm` → `RuleEngine.defaults(REALM, …)` → `RealmDefinitions.createRealm(…, added)` → `KeyViews.write` (texte, booléen, entier, liste) : la tâche 2 le prouve et corrige ce qui manquerait.

**Stack :** Java 25, Spring Boot 4.0.2, SnakeYAML 2.5, Jackson 2.20, Keycloak 26.5.3, Testcontainers.

**Spec :** [ADR-011](../ADR-011-regles-de-durcissement.md) (« Extensions du formalisme »), [ADR-009](../ADR-009-regles-de-configuration.md) (opérateurs, clé absente, valeurs non vérifiables), [EPIC-009](../epics/EPIC-009-regles-de-durcissement.md) (US-009-01).

Package racine : `io.github.doriangrelu.keycloak.config` (`...` ci-dessous).

## Contraintes globales

- Celles du projet (AGENTS.md) : licence, `spotless:apply`, ArchUnit, anglais pour le code et la doc utilisateur, français pour l'architecture, aucune mention d'organisation ni de projet interne, fins de ligne LF.
- Branche `feature/US-009-01-numeric-operators`. Commits au nom de `Dorian GRELU <doriangrelu839@gmail.com>`, avec la ligne `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Fin : `./mvnw -B verify` vert avec Docker (hors les 20 erreurs MockServer connues), `./sample/scripts/run-all.sh` vert, fusion, push sur les remotes du projet, « Réalisé » dans l'EPIC.
- **Opérateurs** (noms écrits `at-most` et `at-least`, comme les autres en kebab-case) :
  - un seul opérande, un entier (éventuellement négatif), écrit en YAML comme nombre ou comme texte (`at-most: 300` ou `at-most: "300"`) ; tout autre opérande → `InvalidRulesException` à la lecture du fichier, avec un message qui nomme la règle, la clé et l'opérande ;
  - valeur simple : comparée comme un entier (`at-most: 300` passe pour `300`, échoue pour `301`) ; une valeur qui n'est pas un entier (`5m`, `3.5`, `abc`) → non vérifiable (`UNVERIFIABLE`), comme une forme qui ne convient pas à l'opérateur (ADR-009) ;
  - liste de valeurs : chaque élément doit passer (même règle que `one-of`, `matches`) ;
  - valeur variabilisée (`{{ttl}}`) → non vérifiable, comme les autres opérateurs ;
  - clé absente → faux, comme `equals` (une règle qui ne veut juger qu'une clé écrite passe par `when` avec `present`).
- **Valeurs par défaut du realm** : une règle `element: realm` qui donne `defaults` voit ces valeurs écrites dans le `00-realm` créé par `realm create`, typées : `true`/`false` → booléen, un entier → nombre, une liste → liste de textes, le reste → texte (YAML et JSON). Rien ne change pour les clients, les rôles et les groupes.

## Points de revue

1. **Une valeur non entière** (`at-most: 300` sur `"5m"`) n'est jamais refusée : elle est listée comme non vérifiable → tâche 1.
2. **Un opérande invalide** (`at-most: abc`, `at-most: [1, 2]`, `at-most:` vide) arrête la lecture du fichier de règles avec un message clair → tâche 1.
3. **Une clé absente** fait échouer `at-most` / `at-least`, et une règle avec `when: … present` ne signale rien quand la clé manque → tâche 1.
4. **Un realm créé avec des valeurs par défaut** booléennes, entières et en liste s'importe dans Keycloak, puis un dry-run n'annonce aucun changement → tâche 2.

---

### Task 1: les opérateurs `at-most` et `at-least`

**Fichiers :**
- Modifier : `.../domain/definition/rules/{Operator, Check}.java`, `.../infrastructure/source/rules/RuleFileReader.java`, `documentation/shell/rules.md` (tableau des opérateurs, tableau « When the key is absent », un exemple), `CHANGELOG.md` (`Unreleased`).
- Tests : `CheckTest.java` (cas ajoutés), `RuleFileReaderTest.java` (cas ajoutés).

**Interfaces :**
- Produit : `Operator.AT_MOST`, `Operator.AT_LEAST` (noms écrits `at-most`, `at-least`), évalués par `Check.evaluate(ElementKeys)` selon les contraintes globales ; l'opérande entier est validé à la construction du `Check` (comme le motif d'une expression régulière).

- [ ] **Étape 1 : tests qui échouent** : `CheckTest` — `atMostPassesAtTheLimit`, `atMostFailsAboveTheLimit`, `atLeastPassesAtTheLimit`, `atLeastFailsBelowTheLimit`, `aNegativeLimitIsAllowed`, `aNonIntegerValueIsUnverifiable` (`5m`, `3.5`), `aTemplatedValueIsUnverifiable`, `everyItemOfAListMustPass`, `anAbsentKeyFails`, `aNonIntegerOperandIsRefused` ; `RuleFileReaderTest` — `atMostIsRead` (opérande nombre et texte), `anInvalidAtMostOperandIsRefused` (texte, liste, vide : message avec la règle, la clé et l'opérande), `aWhenPresentConditionSkipsAnAbsentKey`.
- [ ] **Étape 2 : lancer** `./mvnw -B -q test -Dtest='CheckTest,RuleFileReaderTest' -Djacoco.skip=true` → échec.
- [ ] **Étape 3 : implémenter**, puis documenter les deux opérateurs (anglais) dans `rules.md` et le `CHANGELOG`.
- [ ] **Étape 4 : relancer** les tests de `domain.definition.rules`, `infrastructure.source.rules`, `ArchitectureTest` → verts.
- [ ] **Étape 5 : commit** `feat(shell): at-most and at-least operators in the rules`.

### Task 2: les valeurs par défaut du realm, de la règle à Keycloak

**Fichiers :**
- Modifier (seulement si un test révèle un manque) : `.../application/definition/CreateRealm.java`, `.../infrastructure/source/definition/{KeyViews, RealmDefinitionFiles, YamlDocumentTree, JsonDocumentTree}.java`.
- Tests : `CreateRealmTest.java` ou `RealmCreateIT.java` (cas ajoutés), `RealmDefaultsKeycloakIT.java` (Keycloak 26.5.3, mode script).

**Interfaces :**
- Consomme : la tâche 1 (une règle de test peut utiliser `at-most`).

- [ ] **Étape 1 : tests qui échouent ou qui prouvent** — avec un fichier de règles d'organisation de test (`shell.rules`) qui donne à `element: realm` des défauts `bruteForceProtected: true`, `failureFactor: 5`, `passwordPolicy: "length(12) and notUsername(undefined)"`, `defaultOptionalClientScopes: [address, phone]`, et une vérification `failureFactor` `at-most: 10` : `realmCreateWritesTypedDefaults` (YAML : booléen, nombre, texte, liste ; JSON : idem), `realmCreateChecksTheRealmWithItsDefaults` (une règle `required` sur le realm que les défauts satisfont ne bloque pas ; une qu'ils ne satisfont pas bloque avec le code `2`) ; `RealmDefaultsKeycloakIT.aRealmCreatedWithDefaultsImportsWithoutChange` (`realm create` en mode script avec ces règles, import du dossier → code `0`, Keycloak a `bruteForceProtected`, `failureFactor`, `passwordPolicy` et les scopes optionnels voulus, puis un dry-run → `Dry run: no change pending.`).
- [ ] **Étape 2 : lancer** les tests unitaires, puis l'IT (Docker) → échec ou vert selon ce qui existe déjà ; noter dans le rapport ce qui marchait déjà.
- [ ] **Étape 3 : corriger** ce qui manque (sans changer le comportement pour les clients, rôles et groupes).
- [ ] **Étape 4 : relancer** les tests de `application.definition`, `infrastructure.source.definition`, les IT du shell et `ArchitectureTest` → verts.
- [ ] **Étape 5 : commit** `test(shell): realm defaults from the rules, written typed and imported`.

Fin de story : « Réalisé » de l'US-009-01 dans l'EPIC-009 (statut de l'EPIC « En cours »), `TASKS.md`, revue finale, `./mvnw -B verify` avec Docker, `./sample/scripts/run-all.sh`, fusion, push sur les remotes du projet.
