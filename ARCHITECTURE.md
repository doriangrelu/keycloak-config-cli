# Architecture

> Index des décisions d'architecture de keycloak-config-cli. Le détail de chaque choix est dans [`documentation/architecture/`](documentation/architecture/). L'avancement de la refonte est suivi dans [`TASKS.md`](TASKS.md).
>
> Le plan du dépôt, les règles de couches vérifiées par ArchUnit et la méthode de développement (skills SuperPowers : cadrage en ADR et EPIC, plan d'implémentation dans [`documentation/architecture/plans/`](documentation/architecture/plans/), TDD, revue, vérification) sont décrits dans [`AGENTS.md`](AGENTS.md).

## Refonte 7.0.0 en bref

La version 7.0.0 réorganise l'outil autour d'un **moteur de réconciliation** : pour chaque realm, il calcule les différences entre la configuration voulue et l'état de Keycloak, puis les applique. Le domaine est modélisé en Business Objects purs, isolés de Keycloak et de Spring. L'accès à l'API d'administration passe par une couche unique qui traduit les erreurs.

```text
infrastructure  ──▶  application  ──▶  domain
```

## Décisions d'architecture (ADR)

| ADR | Sujet | Statut |
|---|---|---|
| [ADR-001](documentation/architecture/ADR-001-architecture-en-couches.md) | Architecture domain / application / infrastructure, vérifiée par ArchUnit | Accepté |
| [ADR-002](documentation/architecture/ADR-002-business-objects-purs.md) | Modèle du domaine en Business Objects purs | Accepté |
| [ADR-003](documentation/architecture/ADR-003-acces-keycloak-sdk.md) | Accès à Keycloak : couche SDK et traduction des erreurs | Accepté |
| [ADR-004](documentation/architecture/ADR-004-moteur-de-reconciliation.md) | Moteur de réconciliation (plan, ordre par dépendances, contexte par realm, dry-run) | Accepté |
| [ADR-005](documentation/architecture/ADR-005-erreurs-et-codes-de-sortie.md) | Erreurs et codes de sortie | Accepté |
| [ADR-006](documentation/architecture/ADR-006-conversions-mapstruct.md) | Conversions avec MapStruct | Accepté |
| [ADR-007](documentation/architecture/ADR-007-fichiers-seule-verite.md) | Les fichiers d'import comme seule vérité : nettoyage unique, Mustache seul moteur de template, options retirées | Accepté |
| [ADR-008](documentation/architecture/ADR-008-shell-edition-des-definitions.md) | Shell interactif (Spring Shell) et édition guidée des définitions de realm, hors ligne, avec règles de configuration | Accepté |
| [ADR-009](documentation/architecture/ADR-009-regles-de-configuration.md) | Règles de configuration : formalisme déclaratif sur les clés d'export, désactivation explicite, moteur du domaine | Accepté |
| [ADR-010](documentation/architecture/ADR-010-shell-mode-connecte.md) | Shell en mode connecté : cibles nommées, connexion par cible, import et dry-run, extraction normalisée, comparaison | Accepté |
| [ADR-011](documentation/architecture/ADR-011-regles-de-durcissement.md) | Règles de durcissement intégrées : bonnes pratiques générales de Keycloak et d'OAuth 2.1, actives pour tous, défauts posés à la création | Accepté |
| [ADR-012](documentation/architecture/ADR-012-fichiers-par-environnement.md) | Fichiers propres à un environnement : suffixe `.<env>.json`, environnement porté par une variable Mustache désignée, fichiers écartés affichés | Accepté |
| [ADR-013](documentation/architecture/ADR-013-ergonomie-du-shell.md) | Ergonomie du shell : dossiers de realm reconnus seuls, sélection aux flèches (JLine) avec repli numéroté, couleurs et messages, URL des clients tirées de variables | Accepté |
| [ADR-014](documentation/architecture/ADR-014-sous-dossiers-de-realm.md) | Sous-dossiers d'un dossier de realm : lus à toute profondeur, fichier désigné par son chemin relatif, un seul realm par dossier (remplace le refus du dossier mixte) | Accepté |
| [ADR-015](documentation/architecture/ADR-015-consulter-supprimer-durcir.md) | Consulter, supprimer et durcir depuis le shell : détail d'un élément et réglages du realm, suppression en cascade sur plan confirmé, corrections déduites des règles (`rules check`, `rules fix`), index des références fourni par le port | Accepté |

## Décisions du 17/11/2026

| Question | Décision | Où |
|---|---|---|
| Champs Keycloak non modélisés dans les BOs | Transportés tels quels dans `UnmodeledAttributes` | ADR-002 |
| Plusieurs fichiers pour un même realm | Fusionnés en un seul état voulu ; une clé définie deux fois avec des contenus différents est une erreur | ADR-004 |
| Code de sortie du dry-run | `0` sans modification, `10` avec modifications en attente | ADR-004, ADR-005 |
| Mode interactif Spring Shell (branche `feature/1-…`) | Reporté après la refonte, comme nouvel adapter d'entrée dans `infrastructure/cli` | `TASKS.md` |

## Décisions du 20/11/2026

| Question | Décision | Où |
|---|---|---|
| Que supprimer à la fin d'un import ? | Pour un type déclaré, tout ce que les fichiers ne déclarent pas, sauf les utilisateurs, les ressources de Keycloak et les ressources protégées | ADR-007 |
| Cache par checksum, état distant, modes gérés, import parallèle, substitution `$(...)` | Retirés | ADR-007 |
| Variabilisation des fichiers | Mustache seul ; une variable manquante sans valeur par défaut est une erreur | ADR-007 |

## Décisions du 27/11/2026

| Question | Décision | Où |
|---|---|---|
| Secrets que Keycloak masque (`smtpServer`, `config` d'un fournisseur d'identité ou d'un composant) | Non comparés : jamais un changement à eux seuls, envoyés quand l'élément est mis à jour pour une autre raison, notés par le dry-run (`notCompared`) | ADR-007 |
| Secrets des clients après `realm extract` | Lus sur la cible et gardés en mémoire de la session (option A) | ADR-010 |

## Décisions du 02/12/2026

| Question | Décision | Où |
|---|---|---|
| Variables Mustache depuis l'environnement | `KCC_VAR_<nom>` (nom tel qu'écrit), entre `import.mustache.variables.<nom>` et la valeur par défaut ; aucune autre variable d'environnement | ADR-007 |
| Règles de durcissement | Intégrées et actives pour tous (option A) ; un écart se désactive dans `shell.rules` avec une raison | ADR-011 |
| URI de redirection | Pas de joker dans le nom d'hôte ; un `/*` en fin de chemin reste permis | ADR-011 |
| Scopes `offline_access` et `web-origins`, jeton d'accès léger | Retirés des scopes par défaut et des clients ; jeton léger exigé sur chaque client | ADR-011 |

## Décisions du 04/12/2026

| Question | Décision | Où |
|---|---|---|
| Fichiers propres à un environnement | Suffixe `<nom>.<env>.json` (le `:` est interdit sous Windows) ; contenu jamais filtré, pas de surcharge | ADR-012 |
| Source de l'environnement | La variable Mustache désignée par `import.environment.variable`, depuis `import.mustache.variables` ou `KCC_VAR_`, jamais d'un défaut de placeholder | ADR-012 |
| Liste des environnements | Libre ; chaque fichier écarté est affiché avec l'environnement attendu et celui de l'exécution | ADR-012 |
| Shell | Lot A (rc.3) : dry-run et import filtrent ; lot B : écriture de fichiers d'environnement, à cadrer | ADR-012 |
| Dossiers du shell | Deux organisations reconnues seules : un sous-dossier par realm, ou `shell.root` qui est le realm ; un dossier de realm a un fichier qui déclare `realm` ; dossier mixte refusé (option A) | ADR-013 |
| Questions du shell | Sélection aux flèches avec JLine dans un terminal interactif, Git Bash compris ; choix numérotés hors terminal | ADR-013 |
| Couleurs | Dans le shell seulement, à sens fixe, absentes hors terminal ou avec `NO_COLOR` | ADR-013 |
| URL des clients | URL de l'application choisie parmi les variables du realm ; URL de déconnexion et `adminUrl` dans `client edit` seulement | ADR-013 |

## Décisions du 07/12/2026

| Question | Décision | Où |
|---|---|---|
| Sous-dossiers d'un dossier de realm | Lus à toute profondeur par le shell, cachés exclus, liens non suivis ; détection d'un realm inchangée (un fichier au premier niveau) | ADR-014 |
| Dossier mixte | Refus retiré ; tous les fichiers d'un dossier de realm déclarent la même valeur de `realm` avant rendu, contrôlé à l'ouverture | ADR-014 |
| Écriture et réorganisation | Nouvel élément dans le premier fichier qui déclare son type, sinon fichier standard à la racine ; `realm reorganize` ramène tout à la racine, sauf les fichiers d'environnement laissés à leur place | ADR-014 |
| Import en ligne de commande | Inchangé : motif `<dossier>/**/*` documenté, utilisé par l'archétype | ADR-014 |

## Décisions du 16/12/2026

| Question | Décision | Où |
|---|---|---|
| Détail d'un élément | Vocabulaire du shell, puis les clés non modélisées avec leurs valeurs, les références entrantes et les écarts aux règles ; `realm show` gagne les réglages du realm (option A) | ADR-015 |
| Suppression d'un élément cité ailleurs | En cascade, sur un plan confirmé (`--apply` en script) ; refus quand une citation ne se retire pas proprement ; dernier élément d'un type : liste vide gardée (option A) | ADR-015 |
| Correction d'un écart aux règles | Déduite de la règle (valeur par défaut, `equals`, `absent`, `not-one-of` sur une liste), sans changer le formalisme (option A) | ADR-015 |
| Corrections appliquées par `rules fix` | Liste à cocher, tout coché par défaut (option B) | ADR-015 |
| Construction | Index des citations fourni par le port `RealmDefinitions`, plans calculés dans l'application (option 1) | ADR-015 |

## Changements incompatibles de la 7.0.0

Repris dans le [CHANGELOG](CHANGELOG.md) et le [guide de migration](documentation/advanced/migration-7.md) :

- fusion des fichiers d'un même realm (le dernier fichier ne l'emporte plus) ;
- codes de sortie distincts (seul `1` existait) ;
- tous les fichiers lus et analysés avant toute modification ;
- règle de suppression unique, sans état distant ni modes gérés ; options retirées : cache par checksum, état distant, modes gérés, import parallèle, substitution `$(...)` (ADR-007) ;
- Mustache seul moteur de template : une variable manquante sans valeur par défaut fait échouer l'import, plus d'échappement HTML.
