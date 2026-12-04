# ADR-012 — Fichiers propres à un environnement

## Statut

Accepté le 04/12/2026. Complète l'[ADR-007](ADR-007-fichiers-seule-verite.md) (les fichiers comme seule vérité, Mustache seul moteur de template) et l'[ADR-010](ADR-010-shell-mode-connecte.md) (import et dry-run du shell).

## Contexte

Les équipes décrivent un même realm pour plusieurs environnements (`dev`, `qua`, `prod`…). Le nom du realm porte déjà l'environnement par une variable Mustache en préfixe, par exemple `realm: "{{env}}-shop"`, et les valeurs qui changent d'un environnement à l'autre (URL, secrets) passent par des variables.

Il manque un moyen de déclarer des ressources qui n'existent **que** dans un environnement : des clients de test en `qua`, et d'autres petites choses propres aux tests. Aujourd'hui, le seul levier est `import.files.excludes` (motifs Ant à ignorer), à maintenir à la main dans chaque pipeline, et qui ne dit pas pourquoi un fichier a été écarté.

Contraintes relevées :

- Le `:` est interdit dans les noms de fichiers sous Windows (flux alternatifs NTFS) : un dépôt qui contient `09-qua:clients.json` ne peut pas être extrait par Git sous Windows. Le séparateur proposé à l'origine est donc écarté.
- Une ressource définie dans deux fichiers d'un realm avec des contenus différents fait échouer l'import (code `2`, ADR-004) : un fichier d'environnement ne peut pas surcharger une ressource d'un fichier commun. Les réglages du realm lui-même (clés de premier niveau, liaisons de flux du realm) ne sont pas des ressources : chaque fichier applique les siens, dans l'ordre des noms, et le dernier qui pose une clé l'emporte (précisé le 04/12/2026, US-010-03).
- Le nettoyage ne touche que les types qu'au moins un fichier déclare (ADR-007).

## Décision

### Un suffixe d'environnement dans le nom du fichier

Un fichier nommé `<nom>.<env>.json`, `<nom>.<env>.yaml` ou `<nom>.<env>.yml` n'est importé que lorsque l'environnement de l'exécution vaut `<env>` (comparaison exacte, casse comprise). L'environnement d'un fichier est le segment entre l'avant-dernier et le dernier point de son nom ; un nom sans ce segment (`09-clients.json`) n'a pas d'environnement et s'importe partout.

Le contenu n'est jamais filtré : le fichier est importé tel quel, ou écarté en entier. Il ne surcharge rien ; une ressource déclarée à la fois dans un fichier commun et dans un fichier d'environnement, avec des contenus différents, reste rejetée. Les réglages du realm lui-même suivent l'ordre des fichiers (voir Contexte) : la documentation conseille de les garder dans un fichier commun.

### L'environnement est une variable Mustache désignée (choix de l'utilisateur)

La nouvelle propriété `import.environment.variable` (aucune valeur par défaut) désigne la variable Mustache qui porte l'environnement, celle qui préfixe déjà les noms de realm : `import.environment.variable=env`. Il n'y a ainsi qu'une valeur, qui ne peut pas diverger entre le nom du realm et le choix des fichiers.

Sa valeur vient de `import.mustache.variables.<variable>`, puis de `KCC_VAR_<variable>`, et **jamais de la valeur par défaut d'un placeholder** : `{{env:dev}}` peut s'écrire avec des défauts différents d'un fichier à l'autre, ce qui ne donne pas un environnement unique. La sélection des fichiers ne dépend pas de `import.mustache.enabled`.

- Propriété absente : la fonction est inactive, les fichiers sont lus comme avant (un `20-app.v2.json` existant reste importé partout).
- Propriété présente et variable sans valeur : l'import échoue avant toute modification, code `2`, avec le nom de la variable et ses deux sources.

### Des environnements libres, des fichiers écartés affichés (choix de l'utilisateur)

L'outil ne connaît pas de liste d'environnements : tout segment est un environnement possible. Pour qu'une faute de frappe (`clients-test.qa.json`) se voie tout de suite, chaque fichier écarté est affiché, à l'import comme au dry-run, avec l'environnement qu'il attend et celui de l'exécution :

```text
Skipped for environment 'prod': 09-clients-test.qua.json (environment 'qua')
```

Conséquence assumée : une fois la fonction activée, un fichier dont le nom porte un point (`20-app.v2.json`) devient propre à l'environnement `v2` ; la ligne ci-dessus le signale.

### Une règle du domaine, partagée par l'import et le shell (option 2)

La décision « ce fichier est-il retenu pour cet environnement ? » est un objet du domaine, pur, sans dépendance (ADR-001). L'import en ligne de commande et le dry-run et l'import du shell l'appellent sur la liste des fichiers, avant le rendu Mustache, et produisent le même message.

Options écartées :

| Option | Raison du rejet |
|---|---|
| Filtrer dans la lecture des fichiers (`FileLocations`) | Le shell lit ses fichiers par un autre chemin : la règle serait écrite deux fois, et enfouie dans l'infrastructure |
| Traduire l'environnement en motifs `import.files.excludes` | Les motifs ne savent pas dire l'environnement attendu par un fichier écarté ; illisibles |
| Liste fermée d'environnements (`import.environment.names`) | Refusée par l'utilisateur : les environnements restent libres, la faute de frappe se voit par l'affichage |

### Le shell

- **Lot A (RC3).** `realm dry-run` et `realm import` retiennent les fichiers de l'environnement : la valeur de la variable vient de `--var`, de la session, de `KCC_VAR_<variable>`, puis d'une question (jamais du défaut d'un placeholder) ; en mode script sans valeur, code `2`. Les fichiers écartés sont affichés. `realm open`, `realm show`, les règles et les commandes d'édition voient tous les fichiers du dossier, comme aujourd'hui.
- **Lot B.** Le shell sait écrire dans un fichier d'environnement (par exemple `client create --env=qua` vers `20-clients.qua.yaml`). À cadrer à part : édition d'un élément qui vit dans un fichier d'environnement, règles, confirmation de première déclaration, éléments présents dans plusieurs environnements.

## Conséquences

- Nouvelle propriété `import.environment.variable` : champ `@ConfigurationProperties`, ligne dans `configuration.md`, défaut vide dans `application.properties`.
- **Piège à documenter.** Un type de ressource déclaré seulement dans des fichiers d'environnement n'est pas nettoyé dans les autres environnements, puisqu'aucun fichier ne l'y déclare (ADR-007). Pour qu'un type soit nettoyé partout, un fichier commun doit le déclarer, au besoin avec une liste vide.
- Pas de changement incompatible : sans la propriété, rien ne change.
- Le dry-run reste exact : il porte sur les fichiers retenus.
