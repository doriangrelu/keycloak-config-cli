# Client scopes

This page covers client scopes and their protocol mappers, declared under the `clientScopes` key, and how they are assigned to clients and to the realm.

## A minimal example

```yaml
clientScopes:
  - name: my-custom-scope
    description: "Custom scope for my application"
    protocol: openid-connect
```

## A typical example

```yaml
clientScopes:
  - name: api.read
    description: "Read access to the API"
    protocol: openid-connect
    attributes:
      display.on.consent.screen: "true"
      consent.screen.text: "Read your data"
    protocolMappers:
      - name: api-audience
        protocol: openid-connect
        protocolMapper: oidc-audience-mapper
        config:
          included.client.audience: "my-api"
          access.token.claim: "true"

# Scopes given to the clients created later
defaultDefaultClientScopes:
  - profile
  - email
defaultOptionalClientScopes:
  - address
  - api.read

clients:
  - clientId: my-web-app
    defaultClientScopes:
      - profile
      - email
    optionalClientScopes:
      - api.read
      - offline_access
```

A SAML scope uses `protocol: saml` and SAML mappers such as `saml-user-property-mapper`.

## What keycloak-config-cli does with client scopes

### Cleanup

When at least one import file of the realm has a `clientScopes` key, the client scopes that no file declares are deleted. Without the key, they are not touched. See [how it works](../../getting-started/how-it-works.md).

### Protected scopes

The client scopes Keycloak creates (`profile`, `email`, `roles`, `web-origins`, `offline_access`, `basic`, ...), and the default and optional client scopes of the realm, are never deleted. See the [full list](../../advanced/protected-resources.md#technical-resources).

### Protocol

`protocol` is optional. A client scope created without it is `openid-connect`, as Keycloak creates it. A protocol mapper written without it takes the protocol of its client scope. An existing client scope or mapper keeps its protocol when the files do not write it.

### Assigning scopes

- `defaultDefaultClientScopes` and `defaultOptionalClientScopes` at the realm level are the scopes given to clients created later.
- `defaultClientScopes` and `optionalClientScopes` on a client are the scopes of that client. See [Clients](clients.md).
- A scope used by a client or by these lists must exist, from the files or already in Keycloak. The import creates scopes before the clients that use them.

## See also

- [Keycloak server administration guide](https://www.keycloak.org/docs/latest/server_admin/)
- [Clients](clients.md)
- [How it works](../../getting-started/how-it-works.md)
- [Features](../features.md)
