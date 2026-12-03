# US-009-04 — Rôle par défaut sans `offline_access` ni `uma_authorization` : plan d'implémentation

> **Pour les agents :** SOUS-SKILL REQUIS : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes utilisent des cases à cocher (`- [ ]`).

**Objectif :** une règle Java `realm.default-roles.no-offline-access` signale un rôle `default-roles-<realm>` qui compose `offline_access` ou `uma_authorization`, et `realm create` écrit ce rôle durci, que l'import applique tel quel dans Keycloak 26.5.3.

**Architecture :** la règle porte sur l'élément `ROLE` (domaine, `domain/definition/rules`), enregistrée avec les autres règles Java dans le bean `ruleBook`. `CreateRealm` demande au moteur si la règle est active et, si oui, passe au port un `DefaultRole` que `RealmDefinitionFiles` écrit dans `30-roles<ext>`, sous `roles.realm`. L'import applique déjà les composites d'un rôle de `roles.realm` en les remplaçant (`RoleCompositeReconciler`) ; aucune modification de l'import n'est prévue.

**Stack :** Java 25, Spring Boot 4, Spring Shell 4.0.4, SnakeYAML/Jackson (fichiers de définition), Testcontainers Keycloak 26.5.3.

**Spec :** [ADR-011](../ADR-011-regles-de-durcissement.md) (ligne `realm.default-roles.no-offline-access`, section « Règle Java du rôle par défaut »), [EPIC-009 US-009-04](../epics/EPIC-009-regles-de-durcissement.md), [ADR-009](../ADR-009-regles-de-configuration.md) (règles Java).

## Constat qui précise l'ADR-011

L'ADR-011 dit que la règle vérifie le rôle « quand les fichiers l'écrivent » et que `realm create` « l'écrit ». Or l'import **ignore la clé `defaultRole` de premier niveau** (`RealmExportReader.IGNORED_SETTINGS`, aucun réconciliateur ne la lit). Les composites de `default-roles-<realm>` ne s'appliquent que par une entrée de `roles.realm` qui porte ce nom (`RealmImportDeclarations` → `RoleCompositeReconciler.update`, remplacement par partie `realm` / `client` ; une partie absente est conservée, `RoleComposites.mergedWith`). Le plan écrit donc le rôle dans `roles.realm` (fichier `30-roles`), et la tâche 3 amende l'ADR-011 en ce sens.

## Contraintes globales

- Identifiant de la règle : `realm.default-roles.no-offline-access` ; gravité `ADVICE` (ADR-011, tableau des règles du realm).
- Rôles interdits dans `composites.realm` : `offline_access`, `uma_authorization`.
- Nom du rôle : `default-roles-` + nom du realm en minuscules (`Locale.ROOT`), comme Keycloak et `Role.isOwnedByKeycloak`.
- Rôle écrit par `realm create` : `name: default-roles-<realm en minuscules>`, `description: "${role_default-roles}"`, `composites.realm: []`, `composites.client.account: [view-profile, manage-account]` (référence 26.5.3, `baseline/26.5.3/realm/realm.json`, sans les deux rôles).
- Le rôle n'est écrit que si la règle est active (non désactivée dans `shell.rules`) et si le nom du realm n'est pas variabilisé.
- Couches : la règle et `DefaultRole` dans `domain` (Java pur) ; `CreateRealm` dans `application` ; l'écriture dans `infrastructure.source` (ArchitectureTest).
- Code, commentaires, messages, documentation utilisateur et commits en anglais ; ADR, EPIC et plans en français. En-tête de licence sur tout nouveau fichier Java. `./mvnw -B -q spotless:apply` avant chaque commit.
- Aucune mention d'une organisation ; exemples sur `example.org`. Auteur des commits : `Dorian GRELU <doriangrelu839@gmail.com>`, avec la ligne `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Mémoire limitée : un seul build Maven à la fois ; tests ciblés pendant les tâches. Pour les IT : `MAVEN_OPTS=-Xmx768m` et `-DargLine="--add-exports=java.base/sun.security.x509=ALL-UNNAMED --add-exports=java.base/sun.security.util=ALL-UNNAMED -Xmx1g"`.

## Points de revue

1. **Liste vide `composites.realm: []`** : elle doit s'écrire telle quelle (YAML et JSON), se relire comme une liste vide et être appliquée par l'import comme « aucun composite de realm » (Keycloak retire `offline_access` et `uma_authorization`). Prouvé par l'IT de la tâche 2.
2. **Nom du realm avec des majuscules** (`realm create --realm Shop`) : le rôle écrit est `default-roles-shop`, et la règle le reconnaît ; un rôle `default-roles-Shop` n'est pas le rôle par défaut et n'est pas vérifié. Tests des tâches 1 et 2.
3. **Nom du realm variabilisé** (`{{realm}}`) : aucun rôle écrit (la casse finale est inconnue), et la règle rend `UNVERIFIABLE` sur un rôle dont le nom ou le realm est variabilisé. Tests des tâches 1 et 2.
4. **Règle désactivée** dans `shell.rules` : `realm create` n'écrit pas `30-roles`. Test de la tâche 2.
5. **Un rôle client nommé `default-roles-<realm>`** (sous `roles.client`) n'est pas concerné. Test de la tâche 1.

---

### Tâche 1 : la règle Java `realm.default-roles.no-offline-access`

**Fichiers :**
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/domain/definition/rules/DefaultRolesRule.java`
- Créer : `src/main/java/io/github/doriangrelu/keycloak/config/domain/definition/DefaultRole.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/cli/ShellAdaptersConfiguration.java` (bean `ruleBook`, ajouter `new DefaultRolesRule()` après `DefinedRolesRule`)
- Tests : `src/test/java/io/github/doriangrelu/keycloak/config/domain/definition/rules/DefaultRolesRuleTest.java`, `src/test/java/io/github/doriangrelu/keycloak/config/infrastructure/keycloak/normalization/DefaultRoleBaselineTest.java`

**Interfaces :**
- Produit : `public final class DefaultRolesRule implements Rule` avec `public static final String ID = "realm.default-roles.no-offline-access"` ; `element()` = `RuleElement.ROLE` ; `severity()` = `Severity.ADVICE` ; `appliesTo(keys)` vrai quand `name` est un scalaire qui commence par `default-roles-` et que la vue n'a pas de clé `client`.
- Produit : `public record DefaultRole(String name, List<String> realmComposites, Map<String, List<String>> clientComposites)` avec `public static String nameOf(String realm)` (= `"default-roles-" + realm.toLowerCase(Locale.ROOT)`) et `public static DefaultRole hardened(String realm)` (valeurs des contraintes globales ; description non portée par le record, écrite par l'adaptateur). Listes et map copiées immuables.
- Message : `"The default role of the realm gives offline_access or uma_authorization to every user: remove them from its composites."`

- [ ] **Étape 1 : tests qui échouent** — `DefaultRolesRuleTest`, avec un `RealmContext` dont le realm vaut `Shop` :
  - `aDefaultRoleWithoutTheTwoRolesPasses` : `name=default-roles-shop`, `composites.realm=[]` → `Outcome.PASSED`.
  - `aDefaultRoleWithOfflineAccessFails` : `composites.realm=[offline_access]` → `FAILED` ; idem `uma_authorization`.
  - `aDefaultRoleWithoutRealmCompositesPasses` : aucune clé `composites.realm` → `PASSED` (la partie non écrite reste celle de Keycloak, ADR-011 : la règle ne vérifie que ce que les fichiers écrivent).
  - `anotherRoleIsNotChecked` : `name=default-roles-Shop` ou `default-roles-other` avec `offline_access` → `PASSED`.
  - `aClientRoleIsNotConcerned` : vue avec `client=web` → `appliesTo` faux.
  - `aTemplatedRealmOrRoleIsUnverifiable` : realm `{{realm}}`, ou `name=default-roles-{{x}}`, ou un composite `{{role}}` → `UNVERIFIABLE`.
  - `theHardenedRoleIsNamedInLowerCase` : `DefaultRole.hardened("Shop").name()` = `default-roles-shop`, `realmComposites()` vide, `clientComposites()` = `{account=[view-profile, manage-account]}`.
- [ ] **Étape 2 : test de la référence** — `DefaultRoleBaselineTest.theHardenedRoleIsTheReferenceWithoutTheTwoRoles` : pour chaque version de `src/main/resources/baseline/*/realm/realm.json`, le rôle `default-roles-…` de `roles.realm` a les composites client égaux (sans ordre) à `DefaultRole.hardened("x").clientComposites()` et les composites realm égaux à `{offline_access, uma_authorization}`. Si une version diffère, la tâche s'arrête et le signale (ruling au ledger) plutôt que d'élargir la constante.
- [ ] **Étape 3 : vérifier l'échec** — `./mvnw -B -q test -Dtest='DefaultRolesRuleTest,DefaultRoleBaselineTest'` → erreurs de compilation (classes absentes).
- [ ] **Étape 4 : implémenter** `DefaultRole`, `DefaultRolesRule`, et l'enregistrer dans `ruleBook`. Le nom du realm vient de `context.realm().realm()` ; un realm absent ou variabilisé rend `UNVERIFIABLE`.
- [ ] **Étape 5 : vérifier** — même commande, puis `-Dtest='RuleSetTest,ArchitectureTest,RealmRulesIT'` → verts.
- [ ] **Étape 6 : commit** — `feat(shell): advise against offline_access and uma_authorization in the default role of the realm`

### Tâche 2 : `realm create` écrit le rôle par défaut durci

**Fichiers :**
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/domain/definition/rules/RuleEngine.java` (ajout `public boolean isActive(String ruleId)` : la règle existe dans le jeu et n'est pas désactivée)
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/CreateRealm.java`
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/application/definition/port/RealmDefinitions.java` (`createRealm(String folder, TemplatedValue realm, DefinitionFormat format, ElementKeys added, Optional<DefaultRole> defaultRole)`, la signature à quatre paramètres disparaît)
- Modifier : `src/main/java/io/github/doriangrelu/keycloak/config/infrastructure/source/definition/RealmDefinitionFiles.java` (écrit `30-roles<ext>` avec `roles.realm: [{name, description: "${role_default-roles}", composites: {realm: [], client: {account: [...]}}}]` quand le rôle est présent)
- Tests : `RuleEngineTest`, `CreateRealmTest`, `src/test/java/io/github/doriangrelu/keycloak/config/infrastructure/cli/shell/RealmCreateIT.java`, nouveau `src/test/java/io/github/doriangrelu/keycloak/config/infrastructure/cli/shell/DefaultRoleKeycloakIT.java`

**Interfaces :**
- Consomme : `DefaultRolesRule.ID`, `DefaultRole.hardened(String)` (tâche 1).
- Produit : `RuleEngine.isActive(String)` ; le fichier `30-roles.yaml` (ou `.json`) dans un realm créé.

- [ ] **Étape 1 : tests qui échouent**
  - `RuleEngineTest.aDisabledRuleIsNotActive` / `anUnknownRuleIsNotActive` / `aRuleOfTheSetIsActive`.
  - `CreateRealmTest` : `theDefaultRoleIsPassedWhenTheRuleIsActive` (realm `Shop` → `Optional.of(DefaultRole.hardened("Shop"))`) ; `noDefaultRoleWhenTheRuleIsDisabled` ; `noDefaultRoleForATemplatedRealm`.
  - `RealmCreateIT` : `aCreatedRealmWritesItsHardenedDefaultRole` (YAML : `30-roles.yaml` contient `name: default-roles-shop`, `description: ${role_default-roles}`, `realm: []`, `account: [view-profile, manage-account]`) ; même cas en JSON (`"realm" : [ ]` relu comme liste vide) ; `noRolesFileWhenTheDefaultRoleRuleIsDisabled` ; à la réouverture du realm, aucun constat sur le rôle (ni `realm.default-roles.no-offline-access`, ni `group.defined-roles`, ni `role.unique-identifier`).
  - `DefaultRoleKeycloakIT.aCreatedRealmHasItsDefaultRoleWithoutOfflineAccess` (même harnais que `RealmDefaultsKeycloakIT` : `realm create --realm Shop --folder shop --format yaml`, `connect local`, `realm import --apply`, `realm dry-run`) : sortie `Dry run: no change pending.` ; via le client d'admin, les composites realm de `default-roles-shop` ne contiennent ni `offline_access` ni `uma_authorization`, et ses composites client `account` sont `view-profile`, `manage-account`.
- [ ] **Étape 2 : vérifier l'échec** — `./mvnw -B -q test -Dtest='RuleEngineTest,CreateRealmTest'` → compilation en échec ; IT ensuite.
- [ ] **Étape 3 : implémenter** `RuleEngine.isActive`, puis `CreateRealm` (rôle si `isActive(DefaultRolesRule.ID)` et realm non variabilisé), puis le port et `RealmDefinitionFiles` (même format que `00-realm`, écrit après lui ; la liste vide reste écrite).
- [ ] **Étape 4 : vérifier** — `./mvnw -B -q test -Dtest='RuleEngineTest,CreateRealmTest,ArchitectureTest'`, puis les IT `RealmCreateIT,RealmRulesIT,DefaultRoleKeycloakIT,RealmDefaultsKeycloakIT,RealmRulesKeycloakIT` (commande IT du tableau d'AGENTS.md, avec les options mémoire des contraintes globales) → verts.
- [ ] **Étape 5 : commit** — `feat(shell): realm create writes the default role without offline_access and uma_authorization`

### Tâche 3 : documentation

**Fichiers :**
- Modifier : `documentation/shell/rules.md` (la règle, sa gravité `advice`, ce qu'elle vérifie, le rôle écrit par `realm create`, la désactivation), `documentation/shell/commands.md` (`realm create` écrit aussi `30-roles`), `documentation/configuration/roles.md` (section « Default Roles » : la clé `defaultRole` de premier niveau n'est pas appliquée par l'import ; écrire le rôle `default-roles-<realm>` sous `roles.realm`, composites remplacés par partie), `CHANGELOG.md` (`Unreleased`)
- Modifier : `documentation/architecture/ADR-011-regles-de-durcissement.md` (en français : la règle porte sur l'élément rôle et `realm create` écrit le rôle sous `roles.realm`, car l'import ignore `defaultRole`)
- Modifier : `documentation/configuration/realms.md` (l'exemple `defaultRole:` devient une entrée de `roles.realm`)

- [ ] **Étape 1 : rédiger** ces changements ; vérifier qu'aucun exemple ne nomme une organisation.
- [ ] **Étape 2 : vérifier** — `grep -rn "defaultRole:" documentation/` ne montre plus d'exemple présenté comme appliqué par l'import.
- [ ] **Étape 3 : commit** — `docs(shell): the default role of the realm and its hardening rule`
