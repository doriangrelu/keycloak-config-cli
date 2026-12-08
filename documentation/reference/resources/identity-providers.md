# Identity Providers

This page covers the external identity providers of a realm (OpenID Connect, SAML, social login), declared under the `identityProviders` key, and their mappers, declared under `identityProviderMappers`.

> The `{{...}}` placeholders in the examples are [Mustache variables](../../advanced/templating.md): run the import with `--import.mustache.enabled=true` and give each value with `--import.mustache.variables.<name>=...`, so that no secret is written in the files.

## A minimal example

```yaml
identityProviders:
  - alias: github
    displayName: "Sign in with GitHub"
    providerId: github
    enabled: true
    config:
      clientId: "{{githubClientId}}"
      clientSecret: "{{githubClientSecret}}"
```

## A typical example

An OpenID Connect provider and a SAML provider, with mappers and a custom first broker login flow:

```yaml
realm: my-realm

identityProviders:
  - alias: my-oidc
    displayName: "Corporate SSO"
    providerId: oidc
    enabled: true
    trustEmail: true
    firstBrokerLoginFlowAlias: "custom-first-broker-login"
    config:
      clientId: "{{oidcClientId}}"
      clientSecret: "{{oidcClientSecret}}"
      authorizationUrl: "https://sso.example.com/authorize"
      tokenUrl: "https://sso.example.com/token"
      userInfoUrl: "https://sso.example.com/userinfo"
      defaultScope: "openid email profile"
      syncMode: "IMPORT"
      guiOrder: "0"

  - alias: my-saml
    displayName: "Partner SAML"
    providerId: saml
    enabled: true
    config:
      entityId: "{{keycloakUrl}}/realms/my-realm"
      singleSignOnServiceUrl: "https://idp.example.com/saml/sso"
      nameIDPolicyFormat: "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress"
      validateSignature: "true"
      signingCertificate: "{{samlSigningCertificate}}"

identityProviderMappers:
  - name: "department-mapper"
    identityProviderAlias: my-saml
    identityProviderMapper: saml-user-attribute-idp-mapper
    config:
      user.attribute: "department"
      attribute.name: "department"

  - name: "default-role-mapper"
    identityProviderAlias: my-oidc
    identityProviderMapper: hardcoded-role-idp-mapper
    config:
      role: "external-user"

authenticationFlows:
  - alias: "custom-first-broker-login"
    providerId: "basic-flow"
    topLevel: true
    builtIn: false
    authenticationExecutions:
      - authenticator: "idp-create-user-if-unique"
        requirement: "ALTERNATIVE"
        priority: 10
```

The `config` keys depend on the `providerId` (`oidc`, `saml`, `github`, `google`, ...). Config values are strings: write booleans and numbers between quotes, as in `"true"` and `"0"`.

## What keycloak-config-cli does with identity providers

### Cleanup

When at least one import file of the realm has an `identityProviders` (or `identityProviderMappers`) key, the identity providers (or mappers) that no file declares are deleted. Without the key, they are not touched. See [Managed Resources](../../getting-started/how-it-works.md).

### Secrets

Never write a client secret or a signing key in a file. Use a Mustache placeholder, as above, and give the value on the command line or in the environment.

### References

- A mapper points to its provider with `identityProviderAlias`: the provider must be declared (or already exist) in the realm.
- `firstBrokerLoginFlowAlias` and `postBrokerLoginFlowAlias` name an authentication flow, either built in (`first broker login`, `post broker login`) or declared under `authenticationFlows`. See [Authentication flows](authentication-flows.md).
- The mappers are a type of their own: with an `identityProviderMappers` key in the files of the realm, the mappers that no file declares are deleted; without it, they are not touched.

## See also

- Keycloak documentation: <https://www.keycloak.org/docs/latest/server_admin/> (identity brokering, the list of providers and mapper types, and their config keys)
- [Authentication flows](authentication-flows.md)
- [Templating](../../advanced/templating.md)
- [Features](../features.md)
- [Troubleshooting](../troubleshooting.md)
