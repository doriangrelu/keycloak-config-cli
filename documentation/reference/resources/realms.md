# Realms

This page covers the realm itself: its name and its settings (login, tokens, password policy, SMTP, events, and so on). A realm file is a Keycloak realm export: the settings sit at the top level, and the resources of the realm (`roles`, `groups`, `clients`, `users`...) sit under their own keys.

> The `{{...}}` placeholders in the examples are [Mustache variables](../../advanced/templating.md): run the import with `--import.mustache.enabled=true` and give each value with `--import.mustache.variables.<name>=...`, so that no secret is written in the files.

## A minimal example

```yaml
realm: my-realm
enabled: true
```

## A typical example

```yaml
realm: my-realm
enabled: true
displayName: "My Application"

# Login
loginWithEmailAllowed: true
registrationAllowed: false
resetPasswordAllowed: true
verifyEmail: true

# Tokens and sessions (seconds)
accessTokenLifespan: 300
ssoSessionIdleTimeout: 1800
ssoSessionMaxLifespan: 36000

# Security
passwordPolicy: "length(12) and digits(1) and upperCase(1) and lowerCase(1) and notUsername"
bruteForceProtected: true
failureFactor: 5

# Email: the password comes from a variable, never from the file
smtpServer:
  host: "smtp.example.com"
  port: "587"
  from: "no-reply@example.com"
  starttls: "true"
  auth: "true"
  user: "{{smtpUser}}"
  password: "{{smtpPassword}}"

# Languages
internationalizationEnabled: true
supportedLocales: [en, fr]
defaultLocale: en

# Events
eventsEnabled: true
eventsExpiration: 604800
adminEventsEnabled: true
adminEventsDetailsEnabled: true
```

All the realm settings of the Keycloak export format are accepted under the same names (OTP policy, WebAuthn policy, themes, and so on). To find the names, export a realm from the Keycloak admin console, or use [normalization](../../advanced/normalization.md) to keep only what differs from the defaults.

## What keycloak-config-cli does with realms

### Secrets

Do not write a secret in a file. Give the SMTP password, and any other secret, through a Mustache variable, as in the example above. A realm name can also come from a variable with a default: `realm: "{{realmName:my-realm}}"`.

### The default role

The import never applies the top-level `defaultRole` key. The composites of the default role are set by a `roles.realm` entry named `default-roles-<realm>`:

```yaml
realm: my-realm
roles:
  realm:
    - name: default-roles-my-realm
      composites:
        realm:
          - user
    - name: user
```

See [Roles](roles.md#default-roles).

### One file or several

A realm can be split over several files, for instance one per resource type (`00-realm.yaml`, `01-roles.yaml`, `02-groups.yaml`, `03-clients.yaml`). See [Import patterns](../import-patterns.md).

### Cleanup

The realm settings are updated in place. The cleanup rule applies to the resources under the realm: for each type a file of the realm declares (`roles`, `groups`, `clients`...), what no file declares is deleted. See [Managed resources](../managed-resources.md) and [How it works](../../getting-started/how-it-works.md).

### Fine-grained admin permissions (FGAP v2)

On Keycloak 26.2 and later, enable the permissions with `adminPermissionsEnabled: true`. Do not declare the system-managed `admin-permissions` client in the files. See [Features](../features.md#fine-grained-admin-permissions-fgap).

## See also

- [Keycloak server administration guide](https://www.keycloak.org/docs/latest/server_admin/)
- [Templating](../../advanced/templating.md)
- [Roles](roles.md), [Groups](groups.md), [Clients](clients.md)
