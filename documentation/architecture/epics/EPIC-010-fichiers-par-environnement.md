# EPIC-010 — Fichiers propres à un environnement

**Statut :** En cours
**ADR :** [ADR-012](../ADR-012-fichiers-par-environnement.md), [ADR-007](../ADR-007-fichiers-seule-verite.md), [ADR-010](../ADR-010-shell-mode-connecte.md)

Permettre de déclarer des ressources qui n'existent que dans un environnement (clients de test en `qua`…) par un suffixe dans le nom du fichier, `09-clients-test.qua.json`, l'environnement étant la variable Mustache qui préfixe déjà les noms de realm. Lot A pour la 7.0.0-rc.3 : l'import et le shell retiennent les bons fichiers ; lot B : le shell écrit des fichiers d'environnement.

## Exemple visé

```text
$ java -jar keycloak-config-cli.jar \
    --import.files.locations=shop/ \
    --import.mustache.enabled=true \
    --import.environment.variable=env \
    --import.mustache.variables.env=prod
Skipped for environment 'prod': 09-clients-test.qua.json (environment 'qua')
Skipped for environment 'prod': 09-clients-perf.qa.json (environment 'qa')
...
```

```text
kcc:shop> realm dry-run --var env=qua
Skipped for environment 'qua': 09-clients-perf.qa.json (environment 'qa')
Dry run on 'qua-target': 1 change pending
...
```

## Stories

### US-010-01 — Sélection des fichiers à l'import en ligne de commande (lot A)

**Statut :** Terminé
Règle du domaine : environnement d'un fichier (segment avant l'extension `.json`, `.yaml`, `.yml`), décision retenu ou écarté, comparaison exacte. Propriété `import.environment.variable` ; valeur depuis `import.mustache.variables.<variable>` puis `KCC_VAR_<variable>`, jamais d'un défaut de placeholder ; sans valeur, code `2` avant toute modification. Ligne `Skipped for environment…` par fichier écarté, à l'import et au dry-run. Sans la propriété, comportement inchangé. Tests unitaires de la règle et test d'intégration : un client de `.qua` créé en `qua`, absent et signalé en `prod`.

### US-010-02 — Sélection des fichiers dans le dry-run et l'import du shell (lot A)

**Statut :** Terminé
`realm dry-run` et `realm import` appliquent la même règle, la valeur venant de `--var`, de la session, de `KCC_VAR_<variable>`, puis d'une question ; en script sans valeur, code `2`. Les fichiers écartés sont affichés. Les autres commandes voient tous les fichiers.

### US-010-03 — Documentation et sample (lot A)

**Statut :** Terminé
Page de documentation (convention de nommage, propriété, message, piège du nettoyage d'un type déclaré seulement par des fichiers d'environnement), `configuration.md`, CHANGELOG ; un scénario du sample : même dossier importé en `qua` puis en `prod`.

### US-010-04 — Écriture de fichiers d'environnement par le shell (lot B)

**Statut :** À cadrer
Créer et éditer des éléments dans un fichier d'environnement (`client create --env=qua`). À cadrer avant planification : édition d'un élément qui vit dans un fichier d'environnement, règles, confirmation de première déclaration, éléments présents dans plusieurs environnements.

## Hors périmètre

- Surcharge d'une ressource commune par un fichier d'environnement : les variables Mustache couvrent les valeurs qui changent.
- Liste fermée d'environnements.
- Le `:` comme séparateur (interdit sous Windows).

## Points de vigilance

- Un type déclaré seulement dans des fichiers d'environnement n'est pas nettoyé ailleurs (ADR-007).
- Une fois la propriété posée, un point dans un nom de fichier (`app.v2.json`) en fait un fichier d'environnement : le message le signale.
- Aucune valeur de variable ne doit apparaître ailleurs que dans le message des fichiers écartés, qui ne cite que l'environnement.

## Réalisé

### US-010-01

Branche `feature/US-010-01-environment-files`, plan [2026-12-04-epic-010-selection-import](../plans/2026-12-04-epic-010-selection-import.md).

- `domain.environment.EnvironmentSelection` : environnement d'un fichier tiré de son nom simple (après le dernier `/` ou `\`, query et fragment d'une URL retirés, nom décodé en UTF-8), extension `json`/`yaml`/`yml` sans tenir compte de la casse, environnement comparé tel qu'écrit ; message `Skipped for environment '<env>': <fichier> (environment '<env du fichier>')`.
- `infrastructure.source.EnvironmentVariable` et `ImportFileReader` : valeur depuis `import.mustache.variables.<variable>` puis `KCC_VAR_<variable>`, sinon `InvalidImportException` (code `2`) avant toute modification ; les fichiers écartés sont journalisés en INFO et jamais rendus par Mustache.
- Propriété `import.environment.variable` (`ImportConfigProperties`, `application.properties`, `configuration.md`) ; sans elle, rien ne change.
- Tests : `EnvironmentSelectionTest` (29), `ImportFileReaderTest`, `ImportEnvironmentFilesIT` (même dossier en `qua`, en `prod` et en dry-run `prod`).
- Revue finale : prête à fusionner ; corrigé ensuite : une URL avec query ou fragment, même contenant un `/`, ne masque plus l'environnement du fichier, et le nom est décodé (`%20`, environnement non ASCII).
- Décision : `.qua.json` (base vide) n'a pas d'environnement (fichier caché, ignoré par défaut).
- Verify : 1194 tests unitaires, 655 tests d'intégration, seules les 20 erreurs MockServer connues sous Windows.

Mineurs reportés :
- tous les fichiers écartés : code `0` avec les seules lignes `Skipped` (à documenter dans l'US-010-03) ;
- `import.mustache.variables.env` vide masque `KCC_VAR_env`, et le message dit « no value » (cohérent avec Mustache, libellé seulement) ;
- la Javadoc de `environmentOf` ne mentionne pas le retrait de la query et le décodage ;
- le test d'intégration du dry-run ne vérifie que le journal ;
- CHANGELOG avec l'US-010-03 : pas de release entre les deux.

### US-010-02

Branche `feature/US-010-02-shell-environment-files`, plan [2026-12-04-epic-010-selection-shell](../plans/2026-12-04-epic-010-selection-shell.md).

- `RealmDefinitions.importFiles`/`importFilesWith` et `ImportFileReader.read` acceptent une `EnvironmentSelection` optionnelle ; le filtrage a lieu avant le rendu Mustache, fichier d'élément en mémoire compris.
- `ResolveVariables` : `selection` (valeur depuis `--var`, la session, `KCC_VAR_<variable>`, puis une question ; jamais le défaut d'un placeholder) et `knownSelection` (valeurs connues seulement, pour l'avertissement de première déclaration) ; sans valeur en script, `MissingVariableException` (code `2`) qui nomme la variable. Une valeur vide, donnée par `--var` ou mémorisée, compte comme absente et ne remplace jamais l'environnement de la session.
- `PreparedImport.skipped` : `realm dry-run` et `realm import` affichent une fois chaque fichier écarté après l'en-tête ; le CLI garde son journal INFO, le shell lit sans journaliser (`readQuietly`).
- `ShellCommandConfiguration` lit `import.environment.variable` ; `realm open`, `realm show`, les règles et l'édition voient tous les fichiers.
- Tests : `RealmImportFilesTest`, `RealmImportFilesWithElementTest`, `ResolveVariablesTest`, `ImportOpenedRealmTest`, `DeclarationDeletionsTest`, `RealmImportEnvironmentKeycloakIT` (realm `{{env:dev}}-shop` importé en `qua-shop`).
- Revue finale : trois constats corrigés (environnement vide en code `1` et gardé en session, message sans nom de variable, lignes écartées affichées deux fois), puis un quatrième trouvé à la re-revue : `--var env=` vide écrasait la valeur répondue au rendu.
- Verify : 1219 tests unitaires, 658 tests d'intégration, seules les 20 erreurs MockServer connues sous Windows.

Mineurs reportés :
- le câblage de `sessionDeclarationWarning` et la position des lignes écartées ne sont pas testés ;
- la branche où le fichier d'élément appartient à un autre environnement n'est pas testée ;
- `PreparedImport` garde deux constructeurs ;
- les fichiers d'environnement cachés (`.qua.json`) pourraient être listés comme écartés ;
- `known()` et `resolveWithoutQuestion` : une valeur de session vide n'est pas traitée comme absente dans `known()`, et le filtre de `resolveWithoutQuestion` n'est pas épinglé par un test ;
- `selection` mémorise les valeurs données quand aucune variable d'environnement n'est configurée (sans effet, `resolve` le fait aussi) ;
- `DeclarationDeletionsTest` n'affirme que la sélection.

Note pour le lot B (US-010-04) : `fileOf` prend le premier fichier d'un type dans l'ordre trié, et `20-clients.qa.yaml` précède `20-clients.yaml` ; `client create` pourrait écrire dans un fichier d'environnement.

### US-010-03

Branche `feature/US-010-03-environment-files-docs`, plan [2026-12-04-epic-010-documentation-sample](../plans/2026-12-04-epic-010-documentation-sample.md).

- Page [Environment-Specific Files](../../advanced/environment-files.md) : nommage, propriété, origine de la valeur, fichiers écartés (tous écartés : code `0` ; `20-app.v2.json`), valeur absente ou vide (code `2`, messages exacts), shell, ce que la fonction ne fait pas, piège du nettoyage (`clients: []`). Renvois depuis l'index, `configuration.md`, `templating.md`, `managed-resources.md`, le guide d'usage et `shell/commands.md` (« The files of an environment »). Entrée `Added` du CHANGELOG (`Unreleased`).
- Sample : `18-import-environment-files.sh` et `realms/environment-files` (un fichier commun, un `.qua`, un `.qa` mal orthographié volontairement) : `qua-store` reçoit le client de test, `prod-store` le seul client commun, les fichiers écartés sont affichés, code `2` sans valeur, `realm dry-run --var env=prod` du shell connecté affiche le fichier écarté et aucun changement. `run-all.sh` : 209 vérifications passées.
- Décision : chaque fichier du dossier du sample nomme son realm (`{{env}}-store`), oubli du plan.
- Revue finale : prête à fusionner après corrections ; corrigé ensuite : les réglages du realm lui-même (clés de premier niveau, liaisons de flux) ne sont pas rejetés quand deux fichiers les posent, le dernier fichier l'emporte (page et ADR-012 précisés) ; l'exemple du shell nomme le dossier ; le script `18` est exécutable.
- Pas de `./mvnw verify` : aucune ligne de Java ; le build du JAR et le sample en tiennent lieu.

Mineurs reportés :
- la phrase sur la première déclaration omet `KCC_VAR_<variable>` et le repli « not possible » ;
- « empty » devrait dire « empty or blank » ;
- les lignes `Skipped` sont des journaux INFO, masquées si le groupe `realm-config` est abaissé ;
- le scénario 4 ne vérifie pas la copie du dossier, le titre du scénario 3 dit « changes nothing » sans le vérifier.

Constat hors périmètre : un fichier d'import sans `realm` finit en `NullPointerException` (code `1`) au lieu d'un message et du code `2` (antérieur à l'EPIC).
