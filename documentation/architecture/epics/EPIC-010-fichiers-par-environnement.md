# EPIC-010 — Fichiers propres à un environnement

**Statut :** À faire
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

**Statut :** À faire
Règle du domaine : environnement d'un fichier (segment avant l'extension `.json`, `.yaml`, `.yml`), décision retenu ou écarté, comparaison exacte. Propriété `import.environment.variable` ; valeur depuis `import.mustache.variables.<variable>` puis `KCC_VAR_<variable>`, jamais d'un défaut de placeholder ; sans valeur, code `2` avant toute modification. Ligne `Skipped for environment…` par fichier écarté, à l'import et au dry-run. Sans la propriété, comportement inchangé. Tests unitaires de la règle et test d'intégration : un client de `.qua` créé en `qua`, absent et signalé en `prod`.

### US-010-02 — Sélection des fichiers dans le dry-run et l'import du shell (lot A)

**Statut :** À faire
`realm dry-run` et `realm import` appliquent la même règle, la valeur venant de `--var`, de la session, de `KCC_VAR_<variable>`, puis d'une question ; en script sans valeur, code `2`. Les fichiers écartés sont affichés. Les autres commandes voient tous les fichiers.

### US-010-03 — Documentation et sample (lot A)

**Statut :** À faire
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
