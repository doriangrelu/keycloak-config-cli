# Tasks

> Index des EPICs de la refonte 7.0.0. Le détail des stories et leur avancement est dans [`documentation/architecture/epics/`](documentation/architecture/epics/). Les décisions sont dans [`ARCHITECTURE.md`](ARCHITECTURE.md).

## EPICs

| EPIC | Sujet | Statut |
|---|---|---|
| [EPIC-001](documentation/architecture/epics/EPIC-001-socle.md) | Socle : outillage, dépendances, couches, couche SDK, codes de sortie | Terminé |
| [EPIC-002](documentation/architecture/epics/EPIC-002-moteur-et-roles.md) | Moteur de réconciliation et migration des rôles | Terminé |
| [EPIC-003](documentation/architecture/epics/EPIC-003-migration-ressources.md) | Migration des autres types de ressources | Terminé |
| [EPIC-004](documentation/architecture/epics/EPIC-004-dry-run.md) | Dry-run et rapport des changements | Terminé |
| [EPIC-005](documentation/architecture/epics/EPIC-005-normalisation.md) | Normalisation sur le nouveau socle | Terminé |
| [EPIC-006](documentation/architecture/epics/EPIC-006-simplification.md) | Simplification : les fichiers comme seule vérité, Mustache seul moteur de template | Terminé |
| [EPIC-007](documentation/architecture/epics/EPIC-007-shell-edition.md) | Shell interactif : édition guidée des définitions de realm (clients, rôles, groupes), hors ligne | Terminé |
| [EPIC-008](documentation/architecture/epics/EPIC-008-shell-connecte.md) | Shell en mode connecté : connexion, dry-run et import, extraction d'un realm, comparaison, complétion depuis Keycloak | Terminé |
| [EPIC-009](documentation/architecture/epics/EPIC-009-regles-de-durcissement.md) | Règles de durcissement intégrées : clients, realm, rôle par défaut, défauts posés à la création | Terminé |
| [EPIC-010](documentation/architecture/epics/EPIC-010-fichiers-par-environnement.md) | Fichiers propres à un environnement : sélection à l'import et dans le shell (lot A, 7.0.0-rc.3), écriture par le shell (lot B) | En cours (lot A terminé, US-010-04 à cadrer) |
| [EPIC-011](documentation/architecture/epics/EPIC-011-ergonomie-du-shell.md) | Ergonomie du shell : dossiers de realm reconnus seuls et leurs sous-dossiers, sélection aux flèches, couleurs et messages, URL des clients avec variables | Terminée |
| [EPIC-012](documentation/architecture/epics/EPIC-012-consulter-supprimer-durcir.md) | Consulter, supprimer et durcir depuis le shell : détail des éléments et du realm, suppression en cascade, `rules check` et `rules fix` | En cours (US-012-01, US-012-02 et US-012-03 terminées) |

## Après la refonte

| Sujet | Origine |
|---|---|
| Normalisation : ignorer d'autres valeurs par défaut que celles de la référence | `TODO` de l'ancien `RealmNormalizationService` (EPIC-005) |
| Normalisation : ignorer des clients par expression régulière | `TODO` de l'ancien `RealmNormalizationService` (EPIC-005) |
| Normalisation : profil utilisateur et utilisateurs | Limites de l'EPIC-005 |
| Shell : autres types d'éléments (client scopes, policies, flows, fournisseurs d'identité, protocol mappers, attributs utilisateur, thèmes, brute force, options de connexion, required actions) | Hors périmètre de l'EPIC-007 (ADR-008) |

## Principe de migration

La refonte avance type de ressource par type de ressource, sans rupture : à chaque étape, le build et les tests d'intégration existants (Testcontainers) restent verts. L'ancien code et le nouveau cohabitent jusqu'à la fin de l'EPIC-003.
