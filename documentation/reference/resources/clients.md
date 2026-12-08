# Clients

This page covers the applications that ask Keycloak to authenticate users. They are declared under the `clients` key of a realm file.

## A minimal example

```yaml
realm: my-realm
clients:
  - clientId: my-spa
    enabled: true
    publicClient: true
    standardFlowEnabled: true
    redirectUris:
      - "https://my-app.example.com/*"
    webOrigins:
      - "https://my-app.example.com"
```

## A typical example

A confidential client with a secret, scopes, a mapper and a client role:

```yaml
realm: my-realm
clients:
  - clientId: my-backend
    name: "Backend service"
    enabled: true
    publicClient: false
    serviceAccountsEnabled: true
    standardFlowEnabled: false
    secret: "{{backendSecret}}"
    defaultClientScopes: [profile, email, roles]
    optionalClientScopes: [address, phone, offline_access]
    protocolMappers:
      - name: department
        protocolMapper: oidc-usermodel-attribute-mapper
        config:
          user.attribute: department
          claim.name: department
          access.token.claim: "true"

roles:
  client:
    my-backend:
      - name: read
      - name: write
```

A bearer-only API is declared with `bearerOnly: true`. A SAML client is declared with `protocol: saml` and its settings under `attributes`.

## What keycloak-config-cli does with clients

### Cleanup and protected clients

When at least one import file of the realm has a `clients` key, the clients that no file declares are deleted. Without the key, they are not touched. Run a [dry run](../../advanced/ci-and-dry-run.md) first: deleting a client ends its sessions. See [How it works](../../getting-started/how-it-works.md).

The clients Keycloak creates are never deleted: `account`, `account-console`, `admin-cli`, `broker`, `realm-management`, `security-admin-console`, `admin-permissions`, and `<realm>-realm` in the `master` realm (see the [full list](../../advanced/protected-resources.md#technical-resources)). The `protectedResources` setting adds more, see [Protected resources](../../advanced/protected-resources.md).

### Secrets

Never write a client secret in a file: use a Mustache variable (`secret: "{{backendSecret}}"`, see [Templating](../../advanced/templating.md)).

### Defaults

A client written without `protocol` is `openid-connect`. A client created without `directAccessGrantsEnabled` has the password grant disabled: turn it on in the file if you need it.

### Protocol mappers

A mapper written without `protocol` takes the protocol of its client (`openid-connect` when the client does not write one). An existing mapper keeps its protocol.

### Client scopes

`defaultClientScopes` and `optionalClientScopes` reference [client scopes](client-scopes.md) by name.

### Service accounts

Set `serviceAccountsEnabled: true` on the client, then give roles to its service account in a [user](users.md) entry named `service-account-<clientId>`, with `serviceAccountClientId`:

```yaml
users:
  - username: service-account-my-backend
    enabled: true
    serviceAccountClientId: my-backend
    realmRoles: [batch-admin]
    clientRoles:
      realm-management: [view-users]
```

### Client roles

Client roles are declared under `roles.client.<clientId>`, not inside the client. See [Roles](roles.md).

### Authentication flow overrides

`authenticationFlowBindingOverrides` takes flow **aliases**, not Keycloak UUIDs. The tool resolves them:

```yaml
clients:
  - clientId: my-app
    authenticationFlowBindingOverrides:
      browser: "my browser flow"
```

See [Features](../features.md#client---authenticationflowbindingoverrides).

### Fine-grained authorization

A resource server declares `authorizationServicesEnabled: true` and its `authorizationSettings` (resources, scopes, policies, permissions). The tool creates, updates and deletes them with the client; with `allowRemoteResourceManagement` (the Keycloak default), the resources the files do not declare are kept, except the `Default Resource`, see [How It Works](../../getting-started/how-it-works.md#the-cleanup-rule). For the fine-grained admin permissions on `realm-management`, see [Features](../features.md#fine-grained-admin-permissions-fgap).

## See also

- [Keycloak server administration guide](https://www.keycloak.org/docs/latest/server_admin/)
- [Client scopes](client-scopes.md), [Roles](roles.md), [Users](users.md)
- [Protected resources](../../advanced/protected-resources.md), [Troubleshooting](../troubleshooting.md)
