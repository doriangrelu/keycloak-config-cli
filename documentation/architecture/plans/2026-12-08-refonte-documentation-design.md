# Refonte de la documentation utilisateur : conception

Date : 2026-12-08. Branche : `docs/user-documentation-overhaul`.

## Intention

La documentation publiée sur GitHub (`README.md` et `documentation/**`, environ 9 000 lignes) perd un nouvel utilisateur : trois pages d'entrée se recouvrent (`quick-start`, `usage-guide`, `concepts/overview`), la page du shell mêle le lancement, les sous-dossiers et tout le mode connecté, et les pages par type de ressource (environ 4 500 lignes avec les exemples) sont remplies de contenu Keycloak générique.

Le but : un parcours de base court et accueillant, de l'installation au premier import puis aux bases du shell, et des sujets avancés rangés à part, que l'on découvre quand on en a besoin.

## Objectifs

- Un parcours « Get started » lisible d'une traite : installer, premier import (avec dry run, mise à jour, suppression), comprendre la règle de nettoyage, bases du shell.
- Une partie « Going further » séparée : variables Mustache, fichiers par environnement, ressources protégées, normalisation, dry run et CI, migration depuis 6.x, et pour le shell : mode connecté, dispositions et sous-dossiers, règles de durcissement.
- Une partie « Reference » : propriétés, types de ressources, commandes du shell, codes de sortie, motifs de fichiers, fonctionnalités, dépannage.
- Des pages plus courtes : contenu propre à keycloak-config-cli conservé, contenu Keycloak générique retiré au profit d'un lien vers la documentation Keycloak.

## Non-objectifs

- Aucun changement de comportement, de propriété ou de code de sortie.
- Pas de générateur de site (MkDocs ou autre) : la doc reste du Markdown lu sur GitHub.
- Pas de traduction ; la doc utilisateur reste en anglais, ce document et la doc d'architecture en français.
- Les ADR, EPICs et plans existants ne sont pas réécrits ; seuls leurs liens vers la doc utilisateur sont corrigés.

## Anti-objectifs (échec même si « ça marche »)

- Perdre une information exacte propre à l'outil : une propriété, une valeur par défaut, un message d'erreur cité, un code de sortie, une règle de nettoyage ou de protection, une limite connue, un comportement du shell.
- Un lien interne cassé (fichier ou ancre), y compris depuis `AGENTS.md`, `CHANGELOG.md`, `SECURITY.md`, `CONTRIBUTING.md`, `archetype/README.md`, `sample/README.md`, la doc d'architecture.
- Un nouvel utilisateur qui doit lire une page « avancée » pour réussir son premier import.
- Une mention d'entreprise, de client ou de projet interne ; un hôte d'exemple autre que `example.org` / `example.com` (ou `localhost`).

## Contraintes

- `DocumentedRulesTest` lit `documentation/shell/rules.md` et compare ses blocs YAML à des fichiers de test : le chemin du test suit la page, et les blocs YAML de la page restent identiques.
- Les sorties de la visite guidée du mode connecté proviennent des scénarios du sample (`sample/README.md` le dit) : elles restent identiques.
- Les messages cités (erreurs, sorties du shell) sont recopiés à l'identique, jamais reformulés.
- Commits `docs: …`, un changement logique par commit ; les déplacements (`git mv`) dans un commit à part, avant toute réécriture, pour que l'historique suive les fichiers.

## Approches envisagées

1. **Garder les chemins actuels**, réorganiser par l'index et découper la page du shell. Liens publiés stables, mais les dossiers ne reflètent pas la séparation base / avancé.
2. **Réorganiser les dossiers selon les trois parties** (`getting-started/`, `advanced/`, `reference/`). Structure lisible sur GitHub ; les URL changent, les liens internes sont tous corrigés, les liens externes déjà publiés cassent.
3. **Site de documentation généré.** Écarté : hors du périmètre « doc sur GitHub », un outil de plus à maintenir.

**Choix de l'utilisateur : approche 2**, l'utilisateur n'étant pas attaché aux chemins actuels. **Condensation : forte** (choix de l'utilisateur), sur les pages par type et les exemples.

## Structure cible

```text
documentation/
├── README.md                      Index : Get started, Going further, Reference
├── getting-started/
│   ├── installation.md            Installer (JAR, sommes de contrôle, Docker, build)
│   ├── first-import.md            Premier import : Keycloak local, un fichier, dry run, import, mise à jour, suppression
│   ├── how-it-works.md            Fichiers seule vérité, règle de nettoyage, trois garanties, ordre et dépendances
│   └── shell-basics.md            Lancer le shell, une session, créer/éditer client, rôle, groupe, clavier, couleurs, mode script
├── advanced/
│   ├── templating.md              Variables Mustache (et secrets)
│   ├── environment-files.md       Fichiers par environnement
│   ├── protected-resources.md     protectedResources et ressources techniques
│   ├── normalization.md           Normaliser un export (+ détails techniques)
│   ├── ci-and-dry-run.md          Dry run détaillé (rapport, JSON, secrets masqués), CI, flux quotidien
│   ├── migration-7.md             Migrer depuis 6.x
│   ├── shell-connected-mode.md    Cibles, secrets, connect, dry-run/import, extract, diff, visite guidée, limites
│   ├── shell-realm-layouts.md     Deux dispositions, realm ouvert au démarrage, sous-dossiers, disposition standard, realm format/reorganize
│   └── shell-rules.md             Règles et durcissement (page lue par DocumentedRulesTest)
└── reference/
    ├── configuration.md           Toutes les propriétés
    ├── resources/                 Une page condensée par type : realms, clients, client-scopes, roles, groups, users, authentication-flows, identity-providers
    ├── example-realm.md           Un exemple complet de realm en plusieurs fichiers
    ├── shell-commands.md          Toutes les commandes du shell
    ├── exit-codes.md
    ├── import-patterns.md
    ├── features.md
    ├── managed-resources.md       Types nettoyés, propriétés retirées, fédération
    ├── troubleshooting.md         Dépannage (usage-guide §9 et sections « Troubleshooting » utiles des pages par type)
    ├── rhsso-compatibility.md
    └── skip-server-info.md
```

Les dossiers `concepts/`, `configuration/`, `examples/` et `shell/` disparaissent. **Rupture nette** (décision de l'utilisateur) : aucune page de redirection aux anciens chemins ; la réorganisation est signalée dans la section `Unreleased` du `CHANGELOG.md`.

## Correspondance des pages actuelles

| Page actuelle | Devient |
|---|---|
| `getting-started/installation.md` | `getting-started/installation.md`, condensée |
| `getting-started/quick-start.md` | `getting-started/first-import.md` |
| `getting-started/usage-guide.md` | Répartie : §1 et §2 → `first-import.md` ; §3 → `advanced/templating.md` et `reference/configuration.md` (secrets) ; §4 et §8 → `advanced/ci-and-dry-run.md` ; §5 → `advanced/normalization.md` ; §6 → `getting-started/shell-basics.md` ; §7 → `advanced/shell-connected-mode.md` ; §9 → `reference/troubleshooting.md`. La page est supprimée. |
| `getting-started/configuration.md` | `reference/configuration.md` |
| `getting-started/migration-7.md` | `advanced/migration-7.md` |
| `concepts/overview.md`, `concepts/managed-resources.md` | `getting-started/how-it-works.md` (l'essentiel) ; les scénarios détaillés condensés |
| `concepts/import-modes.md` | Opérations → `how-it-works.md` ; fichiers, formats, multi-realm → `reference/import-patterns.md` |
| `configuration/*.md` | `reference/resources/*.md`, fortement condensées |
| `examples/full-realm-example.md` | `reference/example-realm.md`, condensée |
| `examples/basic-realm.md`, `groups-and-roles.md`, `client-configuration.md` | Fusionnés dans les pages de `reference/resources/` ou dans `example-realm.md` ; supprimés |
| `advanced/dry-run.md` | `advanced/ci-and-dry-run.md` (l'usage de base est dans `first-import.md`) |
| `advanced/templating.md`, `environment-files.md`, `protected-resources.md`, `normalization.md` | Restent dans `advanced/`, allégées |
| `shell/README.md` | Lancement, session, clavier, couleurs, mode script, codes de sortie → `getting-started/shell-basics.md` ; deux dispositions, realm ouvert, sous-dossiers → `advanced/shell-realm-layouts.md` ; connexion et visite guidée → `advanced/shell-connected-mode.md` |
| `shell/files.md` | `advanced/shell-realm-layouts.md` (disposition standard, `realm format`) ; placeholders → `advanced/templating.md` ; première déclaration d'un type → `advanced/shell-connected-mode.md` ou `how-it-works.md` |
| `shell/commands.md` | `reference/shell-commands.md` |
| `shell/rules.md` | `advanced/shell-rules.md` |
| `reference/*` | Restent dans `reference/` |

## Condensation des pages par type (`reference/resources/`)

Chaque page garde :

- un exemple YAML minimal et un exemple courant ;
- ce que keycloak-config-cli fait de ce type : nettoyage, ce qui est protégé ou technique, références entre types, spécificités (mots de passe initiaux, `authenticationFlowBindingOverrides`, comptes de service, FGAP…) ;
- un lien vers la documentation Keycloak pour les champs.

Elle perd : les catalogues de champs et de fournisseurs (Google, GitHub, Azure, ADFS, Facebook…), les « Best practices » et « Troubleshooting » génériques à Keycloak, les avant/après répétitifs. Un point de dépannage propre à l'outil (ordre des fichiers, rôle non défini, groupe non supprimé parce que protégé) part dans `reference/troubleshooting.md` ou reste dans la page.

## Le README racine

Il devient une vitrine courte : ce que fait l'outil (avec la règle de nettoyage en une phrase), les fonctionnalités, un démarrage rapide en quelques commandes qui renvoie à `first-import.md`, la doc en trois parties, compatibilité, Docker, contribuer, origines, licence. Le tableau des propriétés principales est remplacé par un lien vers `reference/configuration.md`.

## Liens à mettre à jour hors de `documentation/`

`README.md`, `AGENTS.md` (tableaux « Repository map » et « Documentation to keep in sync »), `CHANGELOG.md`, `SECURITY.md`, `CONTRIBUTING.md` (si concerné), `archetype/README.md` (lien absolu GitHub), `sample/README.md`, `DocumentedRulesTest`, ainsi que les liens de `documentation/architecture/**`, `ARCHITECTURE.md` et `TASKS.md` vers la doc utilisateur.

## Décisions de rédaction (choix de Claude, à corriger si besoin)

- **Chemins hors Markdown.** Recherche faite : aucun chemin de la doc dans `src/main` (messages, aide du shell, propriétés), ni dans les scripts du sample, `.github/` ou `pom.xml`. Seuls `DocumentedRulesTest`, des `.md` et le lien absolu de `archetype/README.md` en contiennent. Une recherche est refaite après les déplacements.
- **Liens des documents historiques.** Les entrées publiées du `CHANGELOG.md`, les ADR, EPICs et plans voient leurs liens réécrits vers les nouveaux chemins : aucun lien cassé nulle part. Seul ce document cite encore les anciens chemins.
- **Frontières entre pages.** `getting-started/how-it-works.md` explique (la règle, les garanties, un exemple) ; `reference/managed-resources.md` liste (types nettoyés, propriétés retirées, fédération) ; les scénarios avant/après sont réduits à un ou deux. Les codes de sortie restent dans `reference/exit-codes.md`, les autres pages y renvoient sans les recopier (les codes propres au shell y sont ajoutés s'ils n'y sont pas). `normalization-details.md` est fusionnée dans `advanced/normalization.md`.
- **Ce qui est « générique ».** Un champ ou un exemple reste s'il est traité à part par l'outil (nettoyage, protection, référence entre types, secret, valeur ignorée) ou s'il est nécessaire à un exemple qui fonctionne. Le reste part, avec un lien vers la documentation Keycloak. Pas de cible de taille ; la relecture indépendante reçoit la liste de ce qui a été retiré.
- **Premier import.** Les commandes reprennent celles des pages actuelles et du sample (Keycloak 26.5.3, `admin` / `admin123`), sans changement ; pas d'étape d'exécution, une relecture de bout en bout suffit.
- **Commits.** Un commit de déplacements (`git mv`), avec la correction de tous les liens (internes, externes, test) pour que chaque commit garde des liens valides ; puis un commit par partie (Get started, Going further, Reference, README racine et index) ; puis les corrections de relecture.

## Vérification

- Un script (Python, dans le scratchpad) vérifie que chaque lien Markdown relatif de tous les `.md` du dépôt (hors `target/`, `node_modules/`) pointe vers un fichier existant et, s'il porte une ancre, vers un titre existant (ancres à la GitHub).
- `grep` des anciens chemins (`concepts/`, `configuration/`, `examples/`, `documentation/shell/`, `usage-guide`, `quick-start`) : aucun résultat, hors ce document.
- `DocumentedRulesTest` lancé seul (`./mvnw -B -q test -Dtest=DocumentedRulesTest`, `MAVEN_OPTS=-Xmx768m`).
- Une relecture indépendante (sous-agent) compare l'ancienne et la nouvelle doc, page par page, et liste les informations propres à l'outil qui auraient disparu.

## Laissé au rédacteur

- Le découpage exact des sections dans chaque page, les titres, la longueur finale.
- Les ancres : les liens profonds suivent les nouveaux titres.
