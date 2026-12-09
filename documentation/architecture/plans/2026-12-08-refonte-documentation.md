# Refonte de la documentation utilisateur : plan de réalisation

> **Pour les agents :** sous-skill requis : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans pour exécuter ce plan tâche par tâche. Les étapes utilisent la syntaxe à cases (`- [ ]`).

**Objectif :** réorganiser `documentation/` en trois parties (Get started, Going further, Reference), condenser fortement les pages, sans perdre d'information exacte propre à l'outil ni casser de lien.

**Architecture :** d'abord un vérificateur de liens, puis un commit de déplacements pur (`git mv`) qui garde tous les liens valides, puis une réécriture partie par partie, chaque commit repassant le vérificateur.

**Outils :** Markdown (GitHub), Python 3 pour le vérificateur (dans le scratchpad, non commité), Maven pour `DocumentedRulesTest`.

**Spec :** [2026-12-08-refonte-documentation-design.md](2026-12-08-refonte-documentation-design.md)

## Contraintes globales

- Doc utilisateur en anglais ; ce plan et la doc d'architecture en français.
- Aucune mention d'entreprise, de client, de projet interne ni du second remote ; hôtes d'exemple `example.org`, `example.com` ou `localhost`.
- Messages cités (erreurs, sorties du shell), noms de propriétés, valeurs par défaut et codes de sortie recopiés à l'identique.
- Les blocs ```` ```yaml ```` de la page des règles du shell ne changent pas (`DocumentedRulesTest`).
- Les sorties de la visite guidée du mode connecté ne changent pas (elles viennent du sample).
- Rupture nette : pas de page de redirection aux anciens chemins.
- Commits `docs: …` (sauf mention), auteur `git -c user.email=doriangrelu839@gmail.com -c user.name="Dorian GRELU" commit`, message terminé par `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Ne rien pousser, ne rien fusionner dans `main`.
- Maven : `MAVEN_OPTS=-Xmx768m`, un seul build à la fois.
- Règle de condensation : un champ ou un exemple reste s'il est traité à part par l'outil (nettoyage, protection, référence entre types, secret, valeur ignorée) ou s'il est nécessaire à un exemple qui fonctionne ; le reste part, remplacé par un lien vers la documentation Keycloak (`https://www.keycloak.org/docs/latest/server_admin/`).

## Points de relecture

1. Une ancre profonde (`page.md#titre`) qui suivait un ancien titre : le fichier existe, l'ancre n'existe plus. Le vérificateur contrôle les ancres, pas seulement les fichiers.
2. Une information propre à l'outil supprimée avec le contenu générique (un message d'erreur cité dans un paragraphe « Troubleshooting », une limite du shell). Chaque tâche de réécriture liste ce qu'elle retire dans son rapport ; la tâche 8 confronte l'ancienne et la nouvelle doc.
3. Une même règle décrite à deux endroits qui divergent après condensation (nettoyage dans `how-it-works` et `reference/managed-resources`, codes de sortie). Une seule page fait foi, les autres renvoient.
4. Un lien absolu GitHub (`https://github.com/doriangrelu/keycloak-config-cli/blob/main/documentation/...`) que le vérificateur relatif ne voit pas : il les résout aussi.
5. Le parcours de base qui renvoie à une page avancée pour réussir le premier import : `first-import.md` et `shell-basics.md` se suffisent.

---

### Tâche 1 : vérificateur de liens

**Fichiers :**
- Créer : `<scratchpad>/check_links.py` (hors dépôt)

- [ ] **Étape 1 : écrire `check_links.py <racine du dépôt>`**
  - Parcourt tous les `*.md` du dépôt, sauf `target/`, `node_modules/`, `.git/`, `.claude/`, `.superpowers/`.
  - Liens `[texte](cible)` hors blocs de code : ignore `http(s)://` sauf `https://github.com/doriangrelu/keycloak-config-cli/blob/main/<chemin>` (résolu en chemin local), ignore `mailto:`.
  - Vérifie que le fichier existe (relatif au fichier source) ; si la cible est un `.md` avec `#ancre` (ou `#ancre` seul), vérifie l'ancre parmi les titres du fichier, slug GitHub : minuscules, suppression de tout sauf lettres, chiffres, espaces, `-` et `_`, espaces → `-`, doublons suffixés `-1`, `-2`.
  - Affiche `fichier:ligne: cible` pour chaque lien cassé, code de sortie 1 s'il y en a.
- [ ] **Étape 2 : le lancer sur `main` tel quel.** Attendu : 0 lien cassé, ou une liste de liens déjà cassés à noter dans le rapport (ils seront corrigés par la refonte). Un faux positif (slug mal calculé) se corrige dans le script, pas dans la doc.

### Tâche 2 : déplacements et liens

**Fichiers :** `git mv` selon le tableau, puis correction des liens dans tout le dépôt.

| Avant | Après |
|---|---|
| `getting-started/quick-start.md` | `getting-started/first-import.md` |
| `getting-started/usage-guide.md` | `getting-started/usage-guide.md` (inchangé, réparti puis supprimé aux tâches 3 à 5) |
| `getting-started/configuration.md` | `reference/configuration.md` |
| `getting-started/migration-7.md` | `advanced/migration-7.md` |
| `concepts/managed-resources.md` | `getting-started/how-it-works.md` |
| `concepts/overview.md` | `getting-started/overview.md` (temporaire, fusionné tâche 4) |
| `concepts/import-modes.md` | `reference/import-modes.md` (temporaire, fusionné tâches 4 et 6) |
| `configuration/<type>.md` | `reference/resources/<type>.md` |
| `examples/full-realm-example.md` | `reference/example-realm.md` |
| `examples/{basic-realm,groups-and-roles,client-configuration}.md` | `reference/examples/…` (temporaire, supprimé tâche 6) |
| `advanced/dry-run.md` | `advanced/ci-and-dry-run.md` |
| `shell/README.md` | `getting-started/shell-basics.md` |
| `shell/files.md` | `advanced/shell-realm-layouts.md` |
| `shell/commands.md` | `reference/shell-commands.md` |
| `shell/rules.md` | `advanced/shell-rules.md` |

- [ ] **Étape 1 :** `git mv` de chaque ligne.
- [ ] **Étape 2 :** corriger tous les liens vers ces pages et depuis ces pages (leurs liens relatifs changent de profondeur) : `documentation/**`, `README.md`, `AGENTS.md`, `CHANGELOG.md`, `SECURITY.md`, `CONTRIBUTING.md`, `archetype/README.md`, `sample/README.md`, `ARCHITECTURE.md`, `TASKS.md`. `AGENTS.md` : la ligne « A shell command, a rule or a file layout » pointe vers les nouvelles pages du shell.
- [ ] **Étape 3 :** `DocumentedRulesTest` : `PAGE = Path.of("documentation/advanced/shell-rules.md")`.
- [ ] **Étape 4 : vérifier.** `python check_links.py .` → 0 lien cassé. `grep -rnE 'documentation/(concepts|configuration|examples|shell)/|quick-start\.md|getting-started/(configuration|migration-7)\.md|advanced/dry-run\.md' --include='*.md' --include='*.java' . | grep -v 2026-12-08-refonte-documentation` → vide. `MAVEN_OPTS=-Xmx768m ./mvnw -B -q test -Dtest=DocumentedRulesTest` → vert.
- [ ] **Étape 5 : commit** `docs: move the user documentation into getting-started, advanced and reference` (le test et le design inclus).

### Tâche 3 : le shell en trois pages

**Fichiers :** `getting-started/shell-basics.md`, `advanced/shell-connected-mode.md` (créer), `advanced/shell-realm-layouts.md`, `getting-started/usage-guide.md` (§6, §7 retirés).

- [ ] **Étape 1 :** `shell-basics.md` garde : ce qu'est le shell (un paragraphe), lancement et tableau des propriétés, une session type (création d'un realm, d'un client, d'un rôle, d'un groupe), clavier, couleurs, mode script, codes de sortie (renvoi vers `reference/exit-codes.md`), avec en fin « Going further » vers les trois pages avancées et `reference/shell-commands.md`. Intègre l'essentiel utile de usage-guide §6.
- [ ] **Étape 2 :** `shell-connected-mode.md` reçoit de l'ancien `shell/README.md` : « Connecting to Keycloak » et ses sous-sections, « The connected mode end to end » (sorties à l'identique), « Known limits », plus usage-guide §7 et « The first declaration of a type » de l'ancien `files.md`.
- [ ] **Étape 3 :** `shell-realm-layouts.md` réunit « Two layouts », « The realm opened at start » et les sous-dossiers de l'ancien `README`, plus la disposition standard, `realm format` et placeholders de l'ancien `files.md` (placeholders : renvoi vers `advanced/templating.md` si la page y garde le détail).
- [ ] **Étape 4 : vérifier** (liens, grep des hôtes `grep -rnE 'https?://[a-z0-9.-]+' documentation | grep -vE 'example\.(org|com)|localhost|keycloak\.org|github\.com|quay\.io|127\.0\.0\.1|keycloak:8080'` → rien de nouveau). Rapport : liste de ce qui a été retiré.
- [ ] **Étape 5 : commit** `docs(shell): split the shell page into basics, connected mode and realm layouts`.

### Tâche 4 : le parcours « Get started »

**Fichiers :** `getting-started/installation.md`, `first-import.md`, `how-it-works.md`, suppression de `getting-started/overview.md`, `usage-guide.md` (§1, §2 retirés), `reference/import-modes.md` (partie « Operation Modes » retirée).

- [ ] **Étape 1 :** `installation.md` condensée (JAR et somme de contrôle, Docker, build), fin « Next: first import ».
- [ ] **Étape 2 :** `first-import.md` : Keycloak local (`quay.io/keycloak/keycloak:26.5.3`, `admin` / `admin123`), un fichier `realm.yaml`, dry run, import, vérifier, modifier et relancer, ce qui est supprimé (un paragraphe + renvoi vers `how-it-works.md`), passer les propriétés (argument, variable d'environnement, fichier) ; intègre usage-guide §1 et §2. Fin « Next » vers `how-it-works.md` et `shell-basics.md`.
- [ ] **Étape 3 :** `how-it-works.md` : fichiers seule vérité, règle de nettoyage (type déclaré nettoyé, type absent intact, ce qu'une ressource déclarée omet est retiré), trois garanties, plusieurs fichiers pour un realm et ordre, les trois opérations (`IMPORT`, `NORMALIZE`, `SHELL`) ; un ou deux scénarios au lieu de quatre ; fusion de `overview.md` (supprimé).
- [ ] **Étape 4 : vérifier** (liens, hôtes). Rapport des retraits.
- [ ] **Étape 5 : commit** `docs: rewrite the getting started path`.

### Tâche 5 : « Going further »

**Fichiers :** `advanced/templating.md`, `environment-files.md`, `protected-resources.md`, `normalization.md` (+ fusion et suppression de `reference/normalization-details.md`), `ci-and-dry-run.md`, `migration-7.md`, `advanced/shell-rules.md` (prose seulement), suppression de `getting-started/usage-guide.md`, création de `reference/troubleshooting.md`.

- [ ] **Étape 1 :** chaque page ouvre par « quand en avez-vous besoin » en une ou deux phrases, puis l'essentiel, puis les détails.
- [ ] **Étape 2 :** usage-guide §3 → `templating.md` (secrets : `reference/configuration.md`) ; §4 et §8 → `ci-and-dry-run.md` ; §5 → `normalization.md` ; §9 → `reference/troubleshooting.md`. Supprimer `usage-guide.md`.
- [ ] **Étape 3 :** `shell-rules.md` : condenser la prose seulement, blocs YAML intacts.
- [ ] **Étape 4 : vérifier** liens, hôtes, `MAVEN_OPTS=-Xmx768m ./mvnw -B -q test -Dtest=DocumentedRulesTest` → vert. Rapport des retraits.
- [ ] **Étape 5 : commit** `docs: condense the advanced topics`.

### Tâche 6 : « Reference »

**Fichiers :** `reference/resources/*.md` (8), `reference/example-realm.md`, suppression de `reference/examples/`, `reference/import-patterns.md` (+ fusion et suppression de `reference/import-modes.md`), `managed-resources.md`, `exit-codes.md`, `troubleshooting.md`, `configuration.md`, `features.md`, `shell-commands.md`.

- [ ] **Étape 1 :** chaque page `resources/<type>.md` : exemple minimal, exemple courant, ce que l'outil fait du type (nettoyage, protégé/technique, références, spécificités), lien vers la doc Keycloak. Les points de dépannage propres à l'outil vont dans `troubleshooting.md`. Ce qui est utile des trois exemples supprimés passe dans les pages par type ou dans `example-realm.md` (condensé, plusieurs fichiers).
- [ ] **Étape 2 :** `import-patterns.md` reçoit fichiers, formats, multi-realm et ordre de `import-modes.md` (supprimé). `managed-resources.md` reste une liste et renvoie à `how-it-works.md` pour l'explication. `exit-codes.md` reçoit les codes propres au shell s'ils n'y sont pas.
- [ ] **Étape 3 :** `configuration.md`, `features.md`, `shell-commands.md` : pas de réécriture de fond, seulement liens et doublons.
- [ ] **Étape 4 : vérifier** liens, hôtes. Rapport des retraits.
- [ ] **Étape 5 : commit** `docs: condense the reference pages`.

### Tâche 7 : index, README racine, AGENTS, CHANGELOG

**Fichiers :** `documentation/README.md`, `README.md`, `AGENTS.md`, `CHANGELOG.md`.

- [ ] **Étape 1 :** `documentation/README.md` : trois sections (Get started numérotée 1 à 4, Going further groupée import / shell / migration, Reference), une ligne par page ; « What is », exigences et contribution courts.
- [ ] **Étape 2 :** `README.md` : vitrine courte (voir le design) ; tableau des propriétés remplacé par un lien ; démarrage rapide en quelques commandes vers `first-import.md`.
- [ ] **Étape 3 :** `AGENTS.md` : « Repository map » (`documentation/`) et « Documentation to keep in sync » aux nouveaux chemins. `CHANGELOG.md` `Unreleased` : une entrée « Documentation reorganized into Get started, Going further and Reference; old page paths are gone. »
- [ ] **Étape 4 : vérifier** liens, grep des anciens chemins (tâche 2, étape 4) → vide.
- [ ] **Étape 5 : commit** `docs: rewrite the documentation index and the README`.

### Tâche 8 : relecture et vérification finale

- [ ] **Étape 1 :** un relecteur indépendant compare `git show main:documentation/...` avec la nouvelle doc, page par page, et liste les informations propres à l'outil disparues (propriétés, défauts, messages cités, codes de sortie, règles de nettoyage et de protection, limites, comportements du shell), plus les contradictions entre pages et les contenus avancés présents dans le parcours de base.
- [ ] **Étape 2 :** corriger les constats retenus.
- [ ] **Étape 3 : vérifier** : vérificateur de liens → 0 ; grep des anciens chemins → vide ; grep des hôtes → rien de nouveau ; `DocumentedRulesTest` → vert.
- [ ] **Étape 4 : commit** `docs: review fixes for the documentation overhaul` (si corrections).
