# Shell: Rules and Hardening

You need this page to know why the shell sets or refuses a value, or to add the rules of your organisation. Rules keep what the [shell](../getting-started/shell-basics.md) writes safe, for developers who do not know Keycloak well. A rule can set default values when an element is created, and checks an element before every write. The messages are written for the developer: what is wrong and why. Only the author of the rules sees the keys of Keycloak.

The shell ships built-in rules, active for everybody. An organisation adds its own and can switch a rule off with a reason that stays visible.

## What a rule does

- At **creation**, a rule sets default values for the keys the element does not have. A question of the shell on the same key proposes that value.
- **Before each write**, and when a realm is opened, the rules check the element as it will be written.
- A rule of severity `required` refuses a change that **introduces** a failure: nothing is written, the exit code is `2`. A failure that was already in the file, written by hand, is only recalled as `[required] … (still to fix)`: the developer is never stuck on a defect the shell cannot fix, and a change never makes things worse. For a new element, every failure is introduced by the change.
- A rule of severity `advice` warns and the element is written.
- When a realm is opened, the elements that do not meet a rule are listed with their file and line.

## The built-in rules

| Identifier | Element | Severity | What it does |
|------------|---------|----------|--------------|
| `client.spa.pkce` | client | required | A front-end application (`spa`) uses PKCE with `S256`; this is also its default |
| `client.redirect-uris.no-wildcard` | client | required | No redirect URI is `*` |
| `client.implicit-flow.off` | client | required | The implicit flow is off |
| `client.password-grant.off` | client | required | The direct access (password) grant is off |
| `client.web-application.pkce` | client | advice | A web application uses PKCE with `S256`; this is also its default |
| `client.redirect-uris.no-wildcard-host` | client | required | No wildcard in the host of a redirect URI; a `/*` at the end of the path stays allowed |
| `client.redirect-uris.https` | client | required | A redirect URI uses `https` (`http` for `localhost` and `127.0.0.1`, a relative path or a private scheme allowed) |
| `client.web-origins.no-wildcard` | client | required | No web origin is `*` (`+` is allowed) |
| `client.post-logout-redirect-uris.no-wildcard` | client | required | No post logout redirect URI is `*` |
| `client.full-scope.off` | client | advice | The full scope is off; this is also the default |
| `client.device-and-ciba-grants.off` | client | advice | The device and CIBA grants are off |
| `client.lightweight-access-token` | client | required | The client uses a lightweight access token; this is also the default |
| `client.scopes.no-offline-or-web-origins` | client | required | No `offline_access` or `web-origins` scope, default or optional |
| `realm.ssl-required` | realm | required | `sslRequired` is not `none` |
| `realm.brute-force` | realm | required | The brute force protection is on |
| `realm.brute-force.failure-factor` | realm | advice | `failureFactor` is at most 10, when the protection is on |
| `realm.password-policy` | realm | advice | The password policy asks for 12 characters or more, upper and lower case letters, digits, special characters, `notUsername`, `notEmail` and a `passwordHistory` of 3 or more |
| `realm.access-token-lifespan` | realm | advice | `accessTokenLifespan` is at most 300 seconds |
| `realm.sso-session-idle` | realm | advice | `ssoSessionIdleTimeout` is at most 1800 seconds |
| `realm.sso-session-max` | realm | advice | `ssoSessionMaxLifespan` is at most 36000 seconds |
| `realm.refresh-token-rotation` | realm | advice | `revokeRefreshToken` is true |
| `realm.offline-session-lifespan` | realm | advice | `offlineSessionMaxLifespanEnabled` is true |
| `realm.security-headers.x-frame-options` | realm | advice | `browserSecurityHeaders.xFrameOptions` is `DENY` or `SAMEORIGIN` |
| `realm.security-headers.content-security-policy` | realm | advice | `browserSecurityHeaders.contentSecurityPolicy` sets `frame-ancestors` |
| `realm.security-headers.strict-transport-security` | realm | advice | `browserSecurityHeaders.strictTransportSecurity` sets a positive `max-age` |
| `realm.events` | realm | advice | `eventsEnabled` and `adminEventsEnabled` are true |
| `realm.registration.off` | realm | advice | `registrationAllowed` is not true |
| `realm.duplicate-emails.off` | realm | advice | `duplicateEmailsAllowed` is not true |
| `realm.default-scopes.no-offline-or-web-origins` | realm | required | `defaultDefaultClientScopes` and `defaultOptionalClientScopes` are written, without `offline_access` or `web-origins` |
| `realm.default-roles.no-offline-access` | role | advice | The default role of the realm (`default-roles-<realm>`, written under `roles.realm`) does not compose `offline_access` or `uma_authorization` |
| `client.unique-identifier` | client | required | The client id is unique in the realm |
| `role.unique-identifier` | role | required | The role name is unique in the realm, or among the roles of its client |
| `group.unique-identifier` | group | required | The group path is unique in the realm |
| `group.defined-roles` | group | required | The roles of a group are defined in the realm files or created by Keycloak |

The rules of clients and of the realm are written in the file `rules/base-rules.yaml` of the tool, in the format below. The others are written in Java. `rules list` shows them all.

### The hardening rules for clients

These rules follow OAuth 2.1 and keep a client from being written with a known weak setting. They set defaults, written when a client is created and listed on the command as `Set by the rules:` lines: `fullScopeAllowed: false`, the lightweight access token (`attributes."client.use.lightweight.access.token.enabled": "true"`) and, for a web application, PKCE with `S256`. Changing the type of a client (`client edit --type`) applies the defaults of every rule that applies to the keys the client does not write, so it also adds `fullScopeAllowed: false` and the lightweight access token to a client written by hand. A required rule refuses a change that introduces a failure; a client that already fails is not blocked for what it already fails: it is listed under `Rule findings:` when the realm is opened (each finding starts with its severity, `[required]` or `[advice]`), and, when the client is written again, a required rule it still fails is recalled as `[required] … (still to fix)` and an advice as `[advice] …`. A redirect URI that holds a placeholder (`{{appUrl}}/*`) is not judged: a [dry run](ci-and-dry-run.md) completes the verification.

- **Redirect URIs.** `https://app.example.org/*`, `/*`, `http://localhost:8080/*` and `com.example.app:/callback` are accepted; `https://*.example.org/*`, `http://app.example.org/*` and `*` are refused. The `https` rule only judges the URIs a client writes, so a service or an API, which has none, is not concerned.
- **Lightweight access token.** It applies to every client, a service included. Access tokens are then treated as opaque: the token carries the minimum, and the resource servers validate it through the token introspection endpoint, service-to-service calls included. The lightweight token drops the role claims (`realm_access`, `resource_access`) and most of the claims of the user; when a claim must stay in the token, set its mapper to "Add to lightweight access token". Do not read the roles from the user info endpoint: use the introspection. A client that needs a full token has the rule switched off, with a reason.
- **No `web-origins` scope.** Keycloak adds the claim `allowed-origins` to the tokens through this scope: without it the claim disappears, and a resource server that used it for CORS stops working. List the origins of the client in `webOrigins` (or `+`) instead; the CORS of the Keycloak endpoints depends on those web origins and does not change. The `offline_access` scope gives offline tokens that outlive the session: give it only to a client that needs it, with the rule switched off for that client.
- **Default scopes of the realm.** `realm create` writes the lists of default client scopes of the realm without `offline_access` and `web-origins`, so the clients the shell creates do not get them. A realm that does not write these lists, or writes them with those scopes, is reported by `realm.default-scopes.no-offline-or-web-origins` when it is opened.
- **Switching a rule off.** Use the `disable` section of `shell.rules`, with a reason and, when it concerns one client, `for: [<clientId>]` (see [The rules of your organisation](#the-rules-of-your-organisation)).

### The hardening rules for the realm

The rules of the realm check the settings of the realm files (the top-level keys of all the files of the folder). They block nothing: they are listed under `Rule findings:` when the realm is opened, in a `realm` entry where each finding starts with its severity, `[required]` or `[advice]`.

| Id | Default written by `realm create` |
|----|-----------------------------------|
| `realm.ssl-required` | none: the default of Keycloak is compliant |
| `realm.brute-force` | `true` |
| `realm.brute-force.failure-factor` | `5` |
| `realm.password-policy` | `length(12) and upperCase(1) and lowerCase(1) and digits(1) and specialChars(1) and notUsername(undefined) and notEmail(undefined) and passwordHistory(3)` |
| `realm.access-token-lifespan` | none: the default of Keycloak is compliant |
| `realm.sso-session-idle` | none: the default of Keycloak is compliant |
| `realm.sso-session-max` | none: the default of Keycloak is compliant |
| `realm.refresh-token-rotation` | `true` |
| `realm.offline-session-lifespan` | `true` |
| `realm.security-headers.x-frame-options` | none: the default of Keycloak is compliant |
| `realm.security-headers.content-security-policy` | none: the default of Keycloak is compliant |
| `realm.security-headers.strict-transport-security` | none: the default of Keycloak is compliant |
| `realm.events` | `true`, `true` |
| `realm.registration.off` | none: the default of Keycloak is compliant |
| `realm.duplicate-emails.off` | none: the default of Keycloak is compliant |
| `realm.default-scopes.no-offline-or-web-origins` | the lists of Keycloak 26.5.3 without those two scopes |
| `realm.default-roles.no-offline-access` | the role `default-roles-<realm>` in `30-roles`, without `offline_access` and `uma_authorization` (see below) |

- **A key that is not written.** When Keycloak's default for a key meets the rule (`sslRequired`, the lifespans, the security headers, `registrationAllowed`, `duplicateEmailsAllowed`), a realm that does not write the key is not reported. When Keycloak's default does not meet it (brute force protection, refresh token rotation, offline sessions, events, password policy, default scopes), the realm must write the key: `realm create` writes it, and an existing realm that does not is reported.
- **Thresholds.** `failureFactor` is judged only when `bruteForceProtected` is true; `realm create` writes `failureFactor: 5`, because Keycloak's own default is 30.
- **Password policy.** The rule checks each part of the policy string, in any order; a longer length or a longer history passes.
- **Placeholders.** A value that holds a placeholder (`{{ssl}}`) is not judged.

### The default role of the realm

`realm.default-roles.no-offline-access` is a Java rule on the element role, severity advice. It looks at the role named `default-roles-<realm>` (the realm name in lower case) written under `roles.realm`, and fails when its `composites.realm` holds `offline_access` or `uma_authorization`: every new user would then get offline tokens by default. A role without `composites.realm` is not checked, since Keycloak's own part then stays as it is. The rule cannot verify a role when the realm name, the role name or a composite is a placeholder, and a client role with the same name is not concerned.

The rule looks at `roles.realm` because the import ignores the top-level `defaultRole` key (see [Default Roles](../reference/resources/roles.md#default-roles)). So `realm create` writes the role in the file `30-roles`, as the import will apply it: the description `${role_default-roles}`, `composites.realm: []` and, for the client `account`, `view-profile` and `manage-account`. It writes nothing when the rule is switched off, or when the name of the realm has a placeholder (the case of the final name is then unknown), and it says that the realm roles are declared in `30-roles` (see [The first declaration of a type](../getting-started/shell-basics.md#the-first-declaration-of-a-type)).

To switch the rule off, for every realm or for the role of one realm only:

```yaml
disable:
  - id: realm.default-roles.no-offline-access
    reason: "The portal relies on offline tokens for every user."
  - id: realm.default-roles.no-offline-access
    for: [default-roles-shop]
    reason: "The shop realm keeps the default composites of Keycloak."
```

`group.defined-roles` checks the groups written by hand in the files, when a realm is opened. The commands `group create` and `group edit` go further: they only accept a role defined in the realm files or created by Keycloak, and refuse any other with `Role 'x' is neither defined in the realm files nor created by Keycloak`, whether the rule is disabled or not. Disabling the rule only silences its findings on the groups already in the files.

The roles and clients "created by Keycloak" are, offline, those of the reference realm of the Keycloak version of the tool; connected with a realm opened, those of that realm on the target that the import never deletes (Keycloak's own clients and their roles, the default roles of the realm, the roles with a translated `${role_…}` description), read once and kept for the session (the reference realm when the target has no such realm yet, or cannot be read, which is said once). Any other role made by hand in the console is not one of them: the rule refuses it until the realm files define it. See [Where the roles and clients of Keycloak come from](../reference/shell-commands.md#where-the-roles-and-clients-of-keycloak-come-from).

### Checking a realm

`rules check` lists every finding of the opened realm and says, for each, whether the shell can deduce its correction. It writes nothing:

```text
> realm open legacy
> rules check
Rule findings:
  realm
    [required] realm.brute-force (fixable): Turn the brute force protection on: without it, passwords can be guessed.
    ...
6 findings: 6 fixable, 0 by hand
```

For a check that fails on a declarative rule that applies, the correction is deduced from the check, each check in order on the keys already corrected by the previous ones:

| The check that fails | The correction |
|---|---|
| the key is absent and the rule has a default value for it that makes the check pass | write the default value |
| `equals: v` | write `v` |
| `absent` | remove the key |
| `not-one-of` on a list | the list without the forbidden values (the other values keep their order) |
| anything else: `matches`, `none-matches`, `one-of`, `at-most`, `at-least`, `present` without a default, `not-one-of` on a single value | none |

One check without a correction makes the whole rule `(by hand)`. `realm.default-roles.no-offline-access` is written in Java: it removes `offline_access` and `uma_authorization` from the composites of the default role.

- A default value never replaces a value written in the files: a password policy written as `length(8)` is `(by hand)`, while a missing one is `(fixable)`.
- A value with a placeholder is never corrected, and not judged: it is listed under `Not checked (placeholders):`. A list that mixes a forbidden value and a placeholder stays unverifiable once corrected, so it is `(by hand)`.
- A rule that is disabled, for everyone or for the element, is not examined: no finding, no correction.
- A correction is kept only if the rule passes once applied; otherwise the finding is `(by hand)`.
- A rule that does not apply yet (`realm.brute-force.failure-factor` while `bruteForceProtected` is not true) has no finding: it appears once the rule it depends on is fixed.

The findings are listed `[required]` before `[advice]`, `realm` first, then each element with its file and line.

### Fixing a realm

`rules fix` writes the corrections that `rules check` marks `(fixable)`. It shows them, asks which ones to write (all checked), writes them into the files, evaluates the rules again and says what is still to fix:

```text
> realm open to-harden
> rules fix --apply
Fixes:
  realm          bruteForceProtected: (absent) -> true  (realm.brute-force)
  legacy-portal  implicitFlowEnabled: true -> false  (client.implicit-flow.off)  type: custom -> spa
  ...
To fix by hand:
  legacy-portal  [required] client.redirect-uris.no-wildcard: A redirect URI '*' lets any site receive the tokens. List the application's URIs.
✔ 9 fixes written to 00-realm.yaml, 20-clients.yaml
  Still to fix: 4 (rules check for the details)
```

`--severity` and `--rule` restrict the fixes, and `--apply` writes without asking; in a script nothing is written without it. The options are in [`rules fix`](../reference/shell-commands.md#rules-fix).

Where the keys go:

- **The realm.** A key is written in every file that holds it at the top level, environment files included, so that no file keeps the old value. A key that no non-environment file holds goes in the realm file, the first file (by name, environment files left aside) that writes `realm:`. A key inside an object goes in the file that holds the object. When a file holding the key writes another value than the one shown, or a placeholder, nothing is written for that finding: it is listed under `To fix by hand:`.
- **A client, role or group written in several files** (the same identifier in `20-clients.yaml` and `20-clients.qua.yaml`) is examined in each copy. A fix identical in all of them is one line that writes each copy (`  in 20-clients.yaml, 20-clients.qua.yaml`); different fixes stay separate lines, each ending with its file (`  in 20-clients.qua.yaml`).
- **A change of type.** A client that matches no type (`custom`) is fixed into a front-end application (`type: custom -> spa`) by turning the implicit flow off. The defaults of the new type are not added in the same pass: a second `rules fix` proposes PKCE. In the same way, `realm.brute-force.failure-factor` appears at the second pass, once the protection is on.
- **What stays by hand.** The findings with no deduced fix (a `*` redirect URI, a password policy written as `length(8)`) are listed under `To fix by hand:` and left alone.

Each file is read, changed in memory and written once; comments and the other keys are kept. A read-only realm, a file that is not in the layout of the shell (`realm format` is proposed) or a file changed since the plan makes the command exit with code `2`, nothing written.

One limit: the realm is judged on the merged view of its files, where the first value read wins. An environment file can therefore hide a non-compliant value of the common file: fix the keys you see, then read the files of each environment.

### A hardened realm, end to end

`realm create` writes the values of the rules above into the files, and `client create --type=spa` does the same for a client. The scenario [`17-shell-hardened-realm.sh`](../../sample/scripts/17-shell-hardened-realm.sh) of the sample runs this against a real Keycloak, with the script [`hardened.kcc`](../../sample/shell/hardened.kcc):

```text
realm create --folder=hardened --realm=hardened --format=yaml
client create --id=portal --type=spa --url=https://app.example.org --declare-type
```

- The realm files write: `bruteForceProtected: true`, `failureFactor: 5`, the password policy, `revokeRefreshToken: true`, `offlineSessionMaxLifespanEnabled: true`, `eventsEnabled: true` and `adminEventsEnabled: true`, the default client scopes of the realm without `offline_access` and `web-origins`, and the default role of the realm without `offline_access` and `uma_authorization`.
- The client `portal` writes: `fullScopeAllowed: false`, the lightweight access token and PKCE with `S256`.
- After `realm import --apply`, Keycloak holds these values, and a `realm dry-run` reports `Dry run: no change pending.`

A realm written by hand does not write them. Opening it lists what its files still lack:

```text
✔ Realm 'legacy' opened (0 clients, 0 roles, 0 groups)
Rule findings:
  realm
    [required] realm.brute-force: Turn the brute force protection on: without it, passwords can be guessed.
    [required] realm.default-scopes.no-offline-or-web-origins: Write the default client scopes of the realm without offline_access and web-origins: otherwise Keycloak gives them to every new client.
    [advice] realm.password-policy: Require passwords of at least 12 characters with upper and lower case letters, digits and special characters, different from the username, the email and the last 3 passwords.
    [advice] realm.refresh-token-rotation: Revoke refresh tokens on use: a stolen refresh token then works at most once.
    [advice] realm.offline-session-lifespan: Bound the lifespan of offline sessions: otherwise an offline token never expires.
    [advice] realm.events: Record login and admin events, to investigate an incident.
```

`rules check` lists the same findings and marks which ones the shell can correct, see [Checking a realm](#checking-a-realm), and `rules fix` writes the corrections, see [Fixing a realm](#fixing-a-realm). The scenario [`23-shell-rules-fix.sh`](../../sample/scripts/23-shell-rules-fix.sh) runs it on a realm written by hand (`sample/shell/to-harden`) against a real Keycloak.

## The format of a rules file

A rules file is YAML. This file shows every field and every operator; the sections below explain them. It uses identifiers of its own, because an identifier of a built-in rule cannot be defined again: copied as it is into `shell.rules`, it is accepted.

```yaml
rules:
  # A default value and a check on the same key, for one application type.
  - id: client.spa.pkce-s256
    element: client
    when:
      application-type: spa
    defaults:
      attributes."pkce.code.challenge.method": S256
    checks:
      - key: attributes."pkce.code.challenge.method"
        equals: S256
    message: "A front-end application must use PKCE with S256: the browser cannot keep a secret."

  # A check on a list: no element of the list may match.
  - id: client.redirect-uris.no-star
    element: client
    checks:
      - key: redirectUris
        none-matches: '^\*$'
    message: "A redirect URI '*' lets any site receive the tokens. List the application's URIs."

  # A rule that only advises: the client is written anyway.
  - id: client.web.short-tokens
    element: client
    when:
      application-type: web-application
    defaults:
      attributes."access.token.lifespan": "300"
    checks:
      - key: attributes."access.token.lifespan"
        matches: '[0-9]{1,3}'
    severity: advice
    message: "Keep the access tokens of a web application below 1000 seconds."

  # present and absent take no value.
  - id: client.has-name
    element: client
    checks:
      - key: name
        present: true
    severity: advice
    message: "Give the client a name: the administrators read it in the console."

  # A rule on a list of values: every redirect URI must match the pattern.
  - id: client.redirect-uris.https-only
    element: client
    when:
      application-type: spa
    checks:
      - key: redirectUris
        matches: '^https://.*'
    message: "A front-end application must be served over HTTPS."

  # A condition on a key of the element: only the roles of a client.
  - id: role.client-role.naming
    element: role
    when:
      checks:
        - key: client
          present: true
    checks:
      - key: name
        matches: '[a-z][a-z0-9-]*'
    message: "A client role is named in lower case, with dashes."

  # A condition with absent: only the roles of the realm.
  - id: role.realm-role.not-admin
    element: role
    when:
      checks:
        - key: client
          absent: true
    checks:
      - key: name
        not-one-of: [admin, root]
    message: "A realm role named admin or root is too easy to confuse with the administration of Keycloak."

  # A check on a group: its name.
  - id: group.top-level.naming
    element: group
    checks:
      - key: name
        none-matches: '.*\s.*'
    message: "A group name has no space."

  # A numeric limit: the value is compared as an integer (seconds here).
  - id: realm.access-token-lifespan
    element: realm
    when:
      checks:
        - key: accessTokenLifespan
          present: true
    checks:
      - key: accessTokenLifespan
        at-most: 300
    message: "Keep the access tokens of the realm below 300 seconds."

  # A rule on the realm itself.
  - id: realm.ssl-required
    element: realm
    checks:
      - key: sslRequired
        one-of: [external, all]
    message: "The realm must require HTTPS for every address that is not local."
```

| Field | Role |
|-------|------|
| `id` | Unique, stable identifier: it is used to disable the rule. Prefix it with the element (`client.`, `role.`, `group.`, `realm.`) |
| `element` | `realm`, `client`, `role` or `group` |
| `when` | Optional. When the rule applies: `application-type` (clients only) and `checks`, a list of conditions written like checks. All must be true |
| `defaults` | Optional. Keys and values set when the element is created, only for the keys it does not have |
| `checks` | Optional. Checks made before each write and when the realm is opened. All must be true |
| `severity` | `required` (default) or `advice` |
| `message` | Required. Shown to the developer |

A rule needs `defaults` or `checks`, and a `message`. A rule gives its `id` once: an identifier already used, by the tool or by another rule, is refused.

### Keys

A rule names the values by the keys of the export format of Keycloak, the ones of the definition files: `publicClient`, `redirectUris`, `attributes."pkce.code.challenge.method"`. A key is a dotted path; a segment that contains a dot is written between double quotes. Nested objects are flattened, and a list of simple values (`redirectUris`) stays a list. Lists of objects (`protocolMappers`, `composites`) cannot be addressed.

A rule can use any key of the file, even one the shell does not edit. What each element exposes:

- **client**: the keys of the client in the files, and the effective value of the five flow keys (`publicClient`, `standardFlowEnabled`, `implicitFlowEnabled`, `directAccessGrantsEnabled`, `serviceAccountsEnabled`), with Keycloak's default when the file does not write one: `standardFlowEnabled` on, the four others off.
- **role**: the keys of the role (`name`, `description`, `composite`...) and a synthetic key `client`, the id of the client owning the role, absent for a realm role.
- **group**: `path`, `name`, `realmRoles` (a list) and `clientRoles."<client>"` (a list per client).
- **realm**: the top-level keys of all the files of the realm folder, without the lists of elements (`clients`, `roles`, `groups`...).

### Application type

`application-type` is the one exception to keys. It is the type of the client as the shell understands it, deduced from the five flow keys: `spa`, `web-application`, `service`, `api` or `custom` (flows that match no type). A client that writes no flow key has Keycloak's default flows, those of a `web-application`. Writing the flows as keys would be tedious and error prone. It is only valid in the `when` of a rule on clients, and a rule with `application-type: spa` never applies to a `custom` client.

### Operators

A check has a `key` and exactly one operator.

| Operator | Single value | List |
|----------|--------------|------|
| `equals: v` | equals `v` | not allowed on a list key such as `redirectUris` |
| `one-of: [a, b]` | is in the set | every item is in the set |
| `not-one-of: [a, b]` | is not in the set | no item is in the set |
| `matches: 'regex'` | matches the pattern | every item matches |
| `none-matches: 'regex'` | does not match | no item matches |
| `at-most: n` | is an integer lower than or equal to `n` | every item passes |
| `at-least: n` | is an integer greater than or equal to `n` | every item passes |
| `present` | the key is present | same |
| `absent` | the key is absent | same |

- Patterns are Java regular expressions applied to the whole value.
- Values are compared as text, except by `at-most` and `at-least`, which compare integers: `true`, `S256` and `3600`, and the YAML `true` and `"true"` are equal.
- `at-most` and `at-least` take one integer, possibly negative, written as a number or as a text (`at-most: 300` or `at-most: "300"`). Any other operand (`abc`, `3.5`, `010`, a list, nothing) refuses the file: a number with a leading zero is refused because YAML 1.1 reads it as octal. The value is compared as an integer: `300` passes `at-most: 300`, `301` does not. A value that is not an integer (`5m`, `3.5`, `011`) is not verifiable.
- `present` and `absent` take no value; `present: true` is accepted.
- An empty text or an empty list is a present key. `null` is an absent key.

### When the key is absent

| Operator | When the key is absent |
|----------|------------------------|
| `equals`, `one-of`, `matches`, `at-most`, `at-least`, `present` | false |
| `not-one-of`, `none-matches`, `absent` | true |

A rule that must judge a key only when the file writes it puts `present` in its `when`. The same applies to the conditions of `when`. For the five flow keys of a client the value is never absent: it is the effective one, Keycloak's default when the file does not write it. For the other keys Keycloak's default is not known, so write the check with this in mind: a check `equals: S256` on a key the file does not write is false, which is why the rule above also sets the default.

### Values that cannot be verified

A value that contains a placeholder (`{{url}}`, `{{appUrl}}/*`) is not judged: the check that reads it is listed as `Not checked (placeholders):`, without a refusal or a warning. The value is only known at import; a [dry run](ci-and-dry-run.md) completes the verification. `present` and `absent` are still judged, since the presence of a key does not depend on its value. A key whose shape does not fit the operator (an object where a value is expected) is also not verifiable.

### Defaults

Defaults apply when an element is created, and when a change of the application type of a client gives it the defaults of the new type for the keys it does not have. When several rules that apply set a different value for the same key, the last one wins: built-in rules, then Java rules, then the organisation's, and the order of writing within a file. A rule whose `when` holds only thanks to the defaults of other rules (a `failureFactor` once the brute force protection is on) applies too: the defaults are computed again with those defaults until they no longer change, with the same precedence at each round, so an organisation rule overrides a built-in one whether its `when` holds at once or only once other defaults are proposed; a default whose condition stops holding is dropped. Two rules of the same file that set different defaults for the same key, on the same element and the same `when`, are refused. A default that contradicts a check is not refused when the file is read; the check that follows the creation reports it.

## The rules of your organisation

Give the file to the shell with `shell.rules`, a path relative to the working directory:

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms \
  --shell.rules=./shell-rules.yaml
```

The file is read once at start. It adds rules in the `rules` section, in the format above, and can switch rules off in the `disable` section:

```yaml
disable:
  # Switch a rule off for chosen elements, with the reason.
  - id: client.spa.pkce
    for: [legacy-portal]
    reason: "Legacy portal without PKCE support, replacement planned in 2027."
  # Without for, the rule is off for every element.
  - id: client.redirect-uris.no-wildcard
    reason: "The redirect URIs are checked by the gateway of the organisation."

rules:
  - id: org.client.description
    element: client
    checks:
      - key: description
        present: true
    severity: advice
    message: "Describe what the client is for."
```

| Field of `disable` | Role |
|--------------------|------|
| `id` | The rule to switch off: a built-in rule, a Java rule or a rule of the organisation. An unknown identifier is refused, so that a typo does not leave the rule active |
| `for` | Optional. The elements it concerns: a client id, a role name or a group path, written as in the file (an identifier with a placeholder is written with its placeholder). Without `for`, the rule is off for all elements |
| `reason` | Required. Why the rule is off |

A rule is switched off visibly: `realm open` and `rules list` show the disabled rules with their scope and their reason.

```text
Disabled rules:
  client.spa.pkce (legacy-portal): Legacy portal without PKCE support, replacement planned in 2027.
  client.redirect-uris.no-wildcard (all): The redirect URIs are checked by the gateway of the organisation.
```

The built-in rules are not replaced: they are switched off explicitly, with a reason, or they stay.

## An invalid rules file

The rules are loaded and checked when the shell starts. An invalid file stops the shell before the first command, with exit code `2` and a message that names the file, the rule and the problem, whatever the command:

```text
shell-rules.yaml: rule 'client.has-name': 'severity' must be required or advice, not 'warn'
```

These are refused: an unknown field, operator or `element`; an invalid regular expression; `application-type` on anything but a client; `equals` on a list key; a rule without `defaults` or `checks`, or without `message`; an identifier already used; a disablement without `reason`, with an empty `for` (`for: []`) or of an unknown rule; and conflicting defaults.

## Listing the rules

`rules list` prints the rules in force (identifier, element, severity, message), then the ones the organisation disabled with their reason. It needs no opened realm.
