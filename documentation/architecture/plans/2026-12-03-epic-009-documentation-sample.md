# US-009-05 — Documentation et sample des règles de durcissement : plan d'implémentation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans, tâche par tâche. Les étapes sont des cases à cocher (`- [ ]`).

**Objectif :** prouver de bout en bout, dans le sample, qu'un realm et un client créés par le shell sont durcis une fois importés dans Keycloak 26.5.3, qu'un dry-run qui suit est vide, et qu'un realm écrit à la main sans durcissement est signalé à l'ouverture ; finir la documentation de l'EPIC-009.

**Architecture :** aucun code de production. Un scénario Bash du sample (`17-shell-hardened-realm.sh`) lance le shell en mode script, importe par le mode connecté (cible `sample`, comme le scénario 13), puis lit Keycloak avec `kcadm`. Le reste est de la documentation.

**Stack :** Bash (Git Bash sous Windows), Docker Compose du sample, `kcadm.sh`, Markdown.

**Spec :** [EPIC-009](../epics/EPIC-009-regles-de-durcissement.md) (US-009-05), [ADR-011](../ADR-011-regles-de-durcissement.md).

## Contraintes globales

- Nom du realm durci : `hardened` ; dossier `shell/work/hardened`, format YAML ; client `portal`, type `spa`, `--url=https://app.example.org`.
- Realm écrit à la main : `legacy`, fichier source `sample/shell/legacy/00-realm.yaml`, copié par le scénario dans `shell/work/legacy` ; il n'écrit ni `bruteForceProtected`, ni `eventsEnabled`, ni les scopes par défaut du realm.
- Le scénario n'utilise que les fonctions de `sample/scripts/lib.sh` (`scenario`, `shell_cli`, `shell_cli_connected`, `kcadm`, `client_id_of`, `expect_exit`, `expect_output`, `expect_in`, `pass`, `fail`, `summary`) ; il remet `REALM` à sa valeur à la fin, comme les scénarios 10 et 13.
- `00-up.sh` supprime le realm `hardened` d'un run précédent (liste `for extra in …`).
- Aucun mot de passe dans la sortie : même contrôle que le scénario 13 (`(password|secret)[=: "]+admin`).
- Valeurs attendues dans Keycloak, copiées de `rules/base-rules.yaml` : `bruteForceProtected: true`, `failureFactor: 5`, `passwordPolicy` contient `length(12)` et `passwordHistory(3)`, `revokeRefreshToken: true`, `offlineSessionMaxLifespanEnabled: true`, `eventsEnabled: true`, `adminEventsEnabled: true` ; scopes par défaut et optionnels du realm sans `offline_access` ni `web-origins` ; `default-roles-hardened` ne compose ni `offline_access` ni `uma_authorization` ; client `portal` : `fullScopeAllowed: false`, attribut `client.use.lightweight.access.token.enabled` = `true`, `pkce.code.challenge.method` = `S256`, scopes par défaut sans `web-origins`.
- Langue : scripts, commentaires et documentation utilisateur en anglais ; EPIC, TASKS.md en français.
- `documentation/shell/rules.md` : aucun nouveau bloc ```` ```yaml ```` (`DocumentedRulesTest` exige que chaque bloc YAML soit un fichier de test) ; les sorties sont en ```` ```text ````.
- Commits : auteur `Dorian GRELU <doriangrelu839@gmail.com>`, fin `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Points de revue

1. L'API d'administration ne rend pas les scopes par défaut du realm dans `GET realms/<realm>` : ils se lisent par `realms/<realm>/default-default-client-scopes` et `default-optional-client-scopes` ; un contrôle qui chercherait dans la représentation du realm passerait à tort.
2. Un contrôle « ne contient pas » doit échouer si la lecture elle-même échoue (sortie vide) : chaque `doesNotContain` vérifie d'abord qu'on a lu une liste non vide.
3. Le realm `legacy` n'est jamais importé : seul `realm open` le lit ; il ne doit pas rester dans Keycloak.
4. Sous Git Bash, `MSYS_NO_PATHCONV=1` (posé par `lib.sh`) et les `\r` de `kcadm` : filtrer avec `tr -d '\r'` comme les autres scénarios.
5. Le scénario s'exécute seul (`bash sample/scripts/17-shell-hardened-realm.sh` après `00-up.sh`) et dans `run-all.sh`.

---

### Task 1: Scénario 17 du sample — realm et client durcis, realm à la main signalé

**Fichiers :**
- Créer : `sample/scripts/17-shell-hardened-realm.sh` (exécutable, `git update-index --chmod=+x`)
- Créer : `sample/shell/hardened.kcc`
- Créer : `sample/shell/legacy/00-realm.yaml`
- Modifier : `sample/scripts/00-up.sh` (ajouter `hardened` à `for extra in connected handmade diffed fromenv`)
- Modifier : `sample/README.md` (ligne du tableau des scénarios, liste des realms supprimés par `00-up.sh`, phrase sur les fichiers de `shell/`)

**Interfaces :** aucune.

- [ ] **Étape 1 : écrire `sample/shell/hardened.kcc`**

```text
# Creates the realm 'hardened' with the shell: the built-in rules harden the realm and the client
realm create --folder=hardened --realm=hardened --format=yaml
client create --id=portal --type=spa --url=https://app.example.org --declare-type
```

- [ ] **Étape 2 : écrire `sample/shell/legacy/00-realm.yaml`** : `realm: legacy`, `enabled: true`, `sslRequired: external`, rien d'autre.

- [ ] **Étape 3 : écrire le scénario, contrôles dans cet ordre**

1. `rm -rf "$WORK/hardened" "$WORK/legacy"`, copie de `shell/legacy` dans `$WORK/legacy` et de `kcc-targets.yaml` dans `$WORK`.
2. `shell_cli --shell.script=/shell/hardened.kcc` → `expect_exit 0`.
3. `shell_cli --shell.command="realm open legacy"` → `expect_exit 0` ; `expect_output "still to fix"`, `expect_output "realm.brute-force"`, `expect_output "realm.default-scopes.no-offline-or-web-origins"`, `expect_output "realm.events"`.
4. `REALM=hardened` ; `shell_cli_connected --shell.realm=hardened --shell.command="realm import --apply"` → `expect_exit 0`, `expect_output "imported on sample"`, contrôle « pas de mot de passe ».
5. `kcadm get realms/hardened` (sans `\r`, sans espaces) : une ligne `pass`/`fail` par valeur des contraintes globales.
6. `kcadm get realms/hardened/default-default-client-scopes -r hardened` et `default-optional-client-scopes` : non vide (`"name"` présent), puis ni `offline_access` ni `web-origins`.
7. `kcadm get roles/default-roles-hardened/composites -r hardened` : non vide, puis ni `offline_access` ni `uma_authorization`.
8. Client `portal` (`client_id_of portal`) : `fullScopeAllowed` faux, attribut du jeton léger `true`, PKCE `S256` ; `clients/<id>/default-client-scopes` non vide et sans `web-origins`.
9. `shell_cli_connected --shell.realm=hardened --shell.command="realm dry-run"` → `expect_exit 0`, `expect_output "Dry run: no change pending."`.
10. `realm legacy` absent de Keycloak (`kcadm get realms/legacy` échoue) ; `REALM` restauré ; `summary` si lancé seul.

- [ ] **Étape 4 : lancer le scénario et le voir passer**

Pré-requis : JAR construit (`./mvnw -B -q clean package -DskipTests`), Docker démarré.
Commande : `bash sample/scripts/00-up.sh && bash sample/scripts/17-shell-hardened-realm.sh`
Attendu : tous les contrôles `PASS`, `0 failed`.
Pour prouver que les contrôles mordent : remplacer temporairement `S256` attendu par `plain` et voir un `FAIL`, puis remettre.

- [ ] **Étape 5 : `00-up.sh` et `sample/README.md`**, puis `bash sample/scripts/run-all.sh` : tout vert.

- [ ] **Étape 6 : commit**

```bash
git add sample
git commit -m "test(sample): a realm and a client created by the shell are hardened once imported"
```

### Task 2: Documentation et suivi

**Fichiers :**
- Modifier : `documentation/shell/rules.md` (fin de la section « The built-in rules », avant « The format of a rules file »)
- Modifier : `CHANGELOG.md` (`Unreleased`)
- Modifier : `documentation/architecture/epics/EPIC-009-regles-de-durcissement.md`

**Interfaces :** consomme les sorties réelles du scénario 17 (Task 1).

- [ ] **Étape 1 : `rules.md`, sous-section `### A hardened realm, end to end`** : ce que donnent `realm create` puis `client create --type=spa` (les clés écrites par les règles, en une liste), ce que Keycloak contient après l'import, le dry-run vide, et un extrait ```` ```text ```` de `realm open legacy` copié de la sortie réelle du scénario (aucune valeur inventée) ; lien vers `sample/scripts/17-shell-hardened-realm.sh`.

- [ ] **Étape 2 : vérifier la page contre l'EPIC** : chaque règle a sa gravité, son défaut et, quand elle en a, ses conséquences (`allowed-origins`, jeton léger, `offline_access`) ; la désactivation (`disable`, `for`, `reason`) est expliquée. Corriger seulement ce qui manque.

- [ ] **Étape 3 : CHANGELOG** : une ligne `Unreleased` pour le scénario du sample n'est pas utile à l'utilisateur ; ne l'ajouter que si `rules.md` change de façon visible (nouvelle section) : « Documentation: a hardened realm, end to end… ».

- [ ] **Étape 4 : EPIC-009** : intro « 14 règles de realm » → « 16 règles de realm » ; statuts d'US-009-03 et 04 → « Terminé ».

- [ ] **Étape 5 : `./mvnw -B -q test -Dtest=DocumentedRulesTest`** → vert.

- [ ] **Étape 6 : commit**

```bash
git add documentation CHANGELOG.md
git commit -m "docs(shell): a hardened realm, end to end"
```
