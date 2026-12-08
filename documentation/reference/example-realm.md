# Example: a Complete Realm

This page shows a realm managed as code: one directory, one file per resource type, as the [shell](../advanced/shell-realm-layouts.md) writes it. Every file starts with `realm: example`.

The numeric prefixes set the order: the files of a realm are applied one after the other, in the order of their names, and inside a file the changes follow the order of their dependencies (roles before the groups that give them, client scopes before the clients that use them). A file that cites a role, a group or a client scope must therefore come after the file that defines it, or define it itself; only the cleanup looks at all the files of the realm together.

```
config/
└── example/
    ├── 00-realm.yaml      # realm settings and the custom login flow
    ├── 10-roles.yaml      # realm roles
    ├── 20-scopes.yaml     # client scopes
    ├── 30-clients.yaml    # a public SPA client and a confidential client
    ├── 40-idp.yaml        # an identity provider
    ├── 50-groups.yaml     # groups with roles
    └── 60-users.yaml      # one initial user
```

## `00-realm.yaml`

```yaml
realm: example
enabled: true
displayName: "Example Platform"
loginWithEmailAllowed: true
registrationAllowed: false
resetPasswordAllowed: true
verifyEmail: true
accessTokenLifespan: 300
ssoSessionIdleTimeout: 1800
passwordPolicy: "length(10) and digits(1) and notUsername"
bruteForceProtected: true
failureFactor: 5
internationalizationEnabled: true
supportedLocales: [en, fr]
defaultLocale: en
smtpServer:
  host: "{{smtpHost}}"
  port: "587"
  from: "no-reply@example.org"
  starttls: "true"
  auth: "true"
  user: "{{smtpUser}}"
  password: "{{smtpPassword}}"
```

A custom browser flow can be declared in the same file and bound to the realm. This one is a short example (cookie, then username and password):

```yaml
authenticationFlows:
  - alias: example-browser
    providerId: basic-flow
    topLevel: true
    builtIn: false
    authenticationExecutions:
      - authenticator: auth-cookie
        requirement: ALTERNATIVE
        priority: 10
      - authenticator: auth-username-password-form
        requirement: ALTERNATIVE
        priority: 20
browserFlow: example-browser
```

## `10-roles.yaml`

```yaml
realm: example
roles:
  realm:
    - name: user
      description: "Standard user"
    - name: admin
      description: "Administrator"
      composite: true
      composites:
        realm:
          - user
```

## `20-scopes.yaml`

```yaml
realm: example
clientScopes:
  - name: tenant-info
    protocol: openid-connect
    protocolMappers:
      - name: tenant-id
        protocol: openid-connect
        protocolMapper: oidc-usermodel-attribute-mapper
        config:
          user.attribute: "tenantId"
          claim.name: "tenant_id"
          access.token.claim: "true"
          id.token.claim: "true"
```

## `30-clients.yaml`

```yaml
realm: example
clients:
  - clientId: example-web
    name: "Example Web App"
    enabled: true
    publicClient: true
    standardFlowEnabled: true
    rootUrl: "https://app.example.org"
    redirectUris:
      - "https://app.example.org/*"
      - "http://localhost:3000/*"
    webOrigins:
      - "https://app.example.org"
      - "http://localhost:3000"
    attributes:
      pkce.code.challenge.method: "S256"
    defaultClientScopes: [profile, email, roles, tenant-info]

  - clientId: example-worker
    name: "Background Worker"
    enabled: true
    publicClient: false
    secret: "{{workerSecret}}"
    serviceAccountsEnabled: true
    standardFlowEnabled: false
```

## `40-idp.yaml`

```yaml
realm: example
identityProviders:
  - alias: corporate-oidc
    displayName: "Corporate sign-in"
    providerId: oidc
    enabled: true
    trustEmail: true
    config:
      clientId: "example-keycloak"
      clientSecret: "{{idpClientSecret}}"
      authorizationUrl: "https://login.example.com/oauth2/authorize"
      tokenUrl: "https://login.example.com/oauth2/token"
      defaultScope: "openid email profile"
```

## `50-groups.yaml`

```yaml
realm: example
groups:
  - name: tenants
    subGroups:
      - name: acme
        attributes:
          tenantId: ["tenant-001"]
        subGroups:
          - name: admins
            realmRoles: [admin]
          - name: members
            realmRoles: [user]
```

## `60-users.yaml`

```yaml
realm: example
users:
  - username: admin@example.org
    enabled: true
    email: admin@example.org
    emailVerified: true
    groups:
      - /tenants/acme/admins
    credentials:
      - type: password
        value: "{{adminPassword}}"
        temporary: true
```

## Import

Secrets are never written in the files. Each `{{name}}` placeholder is read from the environment variable `KCC_VAR_<name>`; the name after `KCC_VAR_` is the placeholder name, case included.

```bash
export KCC_VAR_smtpHost=smtp.example.org
export KCC_VAR_smtpUser=keycloak
export KCC_VAR_smtpPassword=...
export KCC_VAR_workerSecret=...
export KCC_VAR_idpClientSecret=...
export KCC_VAR_adminPassword=...

java -jar keycloak-config-cli.jar \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password="$KEYCLOAK_ADMIN_PASSWORD" \
  --import.files.locations='config/example/*' \
  --import.mustache.enabled=true
```

## See also

- [First import](../getting-started/first-import.md)
- [Templating and secrets](../advanced/templating.md)
- Resource pages: [realms](resources/realms.md), [roles](resources/roles.md), [client scopes](resources/client-scopes.md), [clients](resources/clients.md), [identity providers](resources/identity-providers.md), [authentication flows](resources/authentication-flows.md), [groups](resources/groups.md), [users](resources/users.md)
