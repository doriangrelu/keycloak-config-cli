# Variables Mustache lues dans l'environnement (`KCC_VAR_<nom>`) — plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans pour exécuter ce plan tâche par tâche. Les étapes utilisent des cases à cocher (`- [ ]`).

**Objectif :** à l'import en ligne de commande, une variable Mustache sans valeur dans `import.mustache.variables.<nom>` prend celle de la variable d'environnement `KCC_VAR_<nom>`, le nom étant écrit tel quel (casse comprise), comme le shell le fait déjà (US-008-02).

**Conception (approuvée par l'utilisateur le 02/12/2026) :**
- Pourquoi : Spring accepte déjà `IMPORT_MUSTACHE_VARIABLES_<NOM>`, mais une variable d'environnement donne la clé en minuscules (`IMPORT_MUSTACHE_VARIABLES_SHOPSECRET` règle `{{shopsecret}}`) ; les noms en camelCase que propose le shell (`shopSecret`, `googleClientSecret`…) ne peuvent donc pas venir de l'environnement. `KCC_VAR_<nom>` garde la casse et sert au shell comme au pipeline.
- Ordre : `import.mustache.variables.<nom>` (arguments, fichier de configuration, `IMPORT_MUSTACHE_VARIABLES_*`), puis `KCC_VAR_<nom>`, puis la valeur par défaut `{{nom:défaut}}` ; sinon l'import échoue avec le code `2`.
- Seules les variables préfixées `KCC_VAR_` sont lues (aucune autre variable d'environnement n'entre dans un rendu).
- Rien ne change sans `import.mustache.enabled=true`.
- Approches écartées : lire toute variable d'environnement sous son nom brut (fuite possible de variables du système dans Keycloak, collisions) ; seulement documenter `IMPORT_MUSTACHE_VARIABLES_*` (ne règle pas le camelCase).

**Architecture :** `MustacheTemplates` reçoit une recherche dans l'environnement (`Function<String, Optional<String>>`), utilisée par son contexte (`MustacheContextWithDefaults`) entre les variables données et la valeur par défaut. L'import en ligne de commande lui passe `System.getenv` ; le shell (`RealmDefinitionFiles`), qui résout déjà ses valeurs lui-même (mémoire de session, `KCC_VAR_`), garde un rendu sans environnement.

**Stack :** Java 25, Spring Boot 4.0.2, JMustache ; Bash et Docker pour le sample.

**Spec :** cette conception ; [ADR-007](../ADR-007-fichiers-seule-verite.md) (Mustache, seul moteur de gabarits) ; [ADR-010](../ADR-010-shell-mode-connecte.md) (« Précisions », point « Variables » : `KCC_VAR_<NOM>`).

Package racine : `io.github.doriangrelu.keycloak.config` (`...` ci-dessous).

## Contraintes globales

- Celles du projet (AGENTS.md) : licence, `spotless:apply`, ArchUnit, anglais pour le code et la doc utilisateur, français pour l'architecture, aucune mention d'organisation ni de projet interne, fins de ligne LF, scripts du sample en `100755`.
- Branche `feature/mustache-environment`. Commits au nom de `Dorian GRELU <doriangrelu839@gmail.com>`, avec la ligne `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Fin : `./mvnw -B verify` vert avec Docker (hors les 20 erreurs MockServer connues), `./sample/scripts/run-all.sh` vert, fusion, push sur les remotes du projet.
- Nom de la variable d'environnement : exactement `KCC_VAR_` suivi du nom tel qu'écrit dans le placeholder (`{{shopSecret}}` → `KCC_VAR_shopSecret`), sans changement de casse ; une valeur vide (`KCC_VAR_x=`) est une valeur.
- Message d'une variable manquante : `Undefined variable '<nom>' in file '<fichier>' at line <n>: set import.mustache.variables.<nom> or KCC_VAR_<nom>, or give it a default value with {{<nom>:default}}` (le message actuel complété ; aucune valeur jamais dans un message ni un journal).
- Le shell garde exactement son comportement (`RealmDefinitionFiles` et ses tests inchangés).
- Documentation : `documentation/advanced/templating.md` (tableau des propriétés, ordre, exemple CI), `documentation/getting-started/usage-guide.md` (parcours 3 : remplacer le conseil `'${SHOP_API_SECRET}'` par `KCC_VAR_shopApiSecret` comme voie principale, garder l'autre en alternative), `documentation/getting-started/configuration.md` (section Mustache), `CHANGELOG.md` (`Unreleased`), et une ligne en français dans l'ADR-007 (point Mustache) qui renvoie à `KCC_VAR_<nom>`.

## Points de revue

1. **Une variable camelCase** (`{{shopSecret}}`) prend la valeur de `KCC_VAR_shopSecret` → tâche 1 (unitaire) et tâche 2 (sample).
2. **L'ordre** : `import.mustache.variables` l'emporte sur `KCC_VAR_`, qui l'emporte sur la valeur par défaut → tâche 1.
3. **Aucune autre variable d'environnement** n'entre dans le rendu (`{{HOME}}` sans valeur reste une variable manquante) → tâche 1.
4. **Le shell** n'a aucun changement de comportement → tâche 1 (tests du shell inchangés et verts).
5. **Aucune valeur** dans un message d'erreur ou un journal → tâche 1.

---

### Task 1: lire `KCC_VAR_<nom>` au rendu de l'import

**Fichiers :**
- Modifier : `.../infrastructure/source/MustacheTemplates.java`, `.../infrastructure/source/MustacheContextWithDefaults.java`, `.../infrastructure/cli/ImportCommandConfiguration.java` (passe `System::getenv` enveloppé en `Optional`), les fichiers de documentation des contraintes globales, `CHANGELOG.md`, `documentation/architecture/ADR-007-fichiers-seule-verite.md`.
- Tests : `MustacheTemplatesTest.java` (cas ajoutés), `ImportCommandConfigurationTest` ou équivalent si un câblage se teste simplement.

**Interfaces :**
- Produit : `MustacheTemplates(Map<String, String> variables, Function<String, Optional<String>> environment)` (le constructeur actuel à un argument reste, sans environnement, pour le shell et les tests existants) ; constante `ENVIRONMENT_PREFIX = "KCC_VAR_"` (réutiliser celle de `ResolveVariables` si l'emplacement le permet sans casser ArchUnit, sinon la dupliquer avec un commentaire qui renvoie à l'autre).

- [ ] **Étape 1 : tests qui échouent** (`MustacheTemplatesTest`, environnement simulé par une `Map`) : `aCamelCaseVariableComesFromTheEnvironment` (`{{shopSecret}}` + `KCC_VAR_shopSecret`), `aGivenVariableWinsOverTheEnvironment`, `theEnvironmentWinsOverTheDefault`, `theDefaultAppliesWithoutEnvironment`, `onlyPrefixedVariablesAreRead` (`HOME` présent, `{{HOME}}` sans valeur → `InvalidImportException`), `theNameKeepsItsCase` (`KCC_VAR_shopsecret` ne règle pas `{{shopSecret}}`), `anEmptyEnvironmentValueIsAValue`, `theMissingVariableMessageNamesKccVar` (message exact des contraintes globales, sans valeur), `withoutEnvironmentNothingChanges` (constructeur à un argument).
- [ ] **Étape 2 : lancer** `./mvnw -B -q test -Dtest='MustacheTemplatesTest,ImportFileReaderTest' -Djacoco.skip=true` → échec.
- [ ] **Étape 3 : implémenter**, câbler l'import, puis mettre à jour la documentation, le CHANGELOG et l'ADR-007.
- [ ] **Étape 4 : relancer** les tests de `infrastructure.source` (dont ceux de `RealmDefinitionFiles` et du shell, inchangés), `ArchitectureTest`, et les IT de templating existants (`grep -l mustache src/test/java/**/service/*IT.java`) → verts.
- [ ] **Étape 5 : commit** `feat(import): Mustache variables from KCC_VAR_<name> environment variables`.

### Task 2: le scénario du sample

**Fichiers :**
- Créer : `sample/scripts/16-import-environment-variables.sh` (mode `100755`, LF) et, si utile, un dossier `sample/realms/environment/` avec un placeholder camelCase.
- Modifier : `sample/scripts/lib.sh` si un helper doit passer `-e KCC_VAR_…` au conteneur, `sample/scripts/00-up.sh` (nettoyage du realm du scénario), `sample/README.md` (une ligne au tableau).

**Interfaces :**
- Consomme : la tâche 1.

- [ ] **Étape 1 :** le scénario importe un realm dont un client a `"{{appSecret}}"` comme secret et `"{{appUrl}}/*"` comme URI de redirection, avec `-e KCC_VAR_appSecret=…` et `-e KCC_VAR_appUrl=…` passés au conteneur (aucun `--import.mustache.variables`) → code `0` ; vérifie par `kcadm` l'URI de redirection et que le secret du client vaut la valeur donnée (comparaison silencieuse, jamais affichée) ; relance sans `KCC_VAR_appSecret` → code `2` et le message cite `KCC_VAR_appSecret`.
- [ ] **Étape 2 :** construire le JAR (`./mvnw -B -q clean package -DskipTests`) puis `./sample/scripts/run-all.sh` → tous les contrôles passent.
- [ ] **Étape 3 : commit** `test(sample): Mustache variables from the environment`.

Fin : revue finale, `./mvnw -B verify` avec Docker, `./sample/scripts/run-all.sh`, fusion, push sur les remotes du projet.
