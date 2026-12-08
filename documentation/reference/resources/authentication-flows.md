# Authentication Flows

This page covers the custom authentication flows of a realm. They are declared under the `authenticationFlows` key, and their authenticator configurations under `authenticatorConfig`.

## A minimal example

A top-level flow with one sub-flow, in the Keycloak export format:

```yaml
authenticationFlows:
  - alias: "my-browser"
    description: "Browser flow with a cookie check and a forms sub-flow"
    providerId: "basic-flow"
    topLevel: true
    builtIn: false
    authenticationExecutions:
      - authenticator: "auth-cookie"
        authenticatorFlow: false
        requirement: "ALTERNATIVE"
        priority: 10
      - authenticatorFlow: true
        requirement: "ALTERNATIVE"
        priority: 20
        flowAlias: "my-browser forms"

  - alias: "my-browser forms"
    providerId: "basic-flow"
    topLevel: false
    builtIn: false
    authenticationExecutions:
      - authenticator: "auth-username-password-form"
        authenticatorFlow: false
        requirement: "REQUIRED"
        priority: 10
```

`requirement` is one of `REQUIRED`, `ALTERNATIVE`, `CONDITIONAL` or `DISABLED`. A sub-flow is referenced by its `flowAlias`, which must match the `alias` of a declared flow exactly.

## A typical example

A browser flow with a conditional second factor, an authenticator configuration, and the bindings to the realm and to a client:

```yaml
realm: my-realm
browserFlow: "2fa-browser"

authenticationFlows:
  - alias: "2fa-browser"
    providerId: "basic-flow"
    topLevel: true
    builtIn: false
    authenticationExecutions:
      - authenticator: "auth-cookie"
        authenticatorFlow: false
        requirement: "ALTERNATIVE"
        priority: 10
      - authenticator: "identity-provider-redirector"
        authenticatorFlow: false
        requirement: "ALTERNATIVE"
        priority: 20
        authenticatorConfig: "default-idp-redirector"
      - authenticatorFlow: true
        requirement: "ALTERNATIVE"
        priority: 30
        flowAlias: "2fa-browser forms"

  - alias: "2fa-browser forms"
    providerId: "basic-flow"
    topLevel: false
    builtIn: false
    authenticationExecutions:
      - authenticator: "auth-username-password-form"
        authenticatorFlow: false
        requirement: "REQUIRED"
        priority: 10
      - authenticatorFlow: true
        requirement: "CONDITIONAL"
        priority: 20
        flowAlias: "2fa-browser otp"

  - alias: "2fa-browser otp"
    providerId: "basic-flow"
    topLevel: false
    builtIn: false
    authenticationExecutions:
      - authenticator: "conditional-user-configured"
        authenticatorFlow: false
        requirement: "REQUIRED"
        priority: 10
      - authenticator: "auth-otp-form"
        authenticatorFlow: false
        requirement: "REQUIRED"
        priority: 20

authenticatorConfig:
  - alias: "default-idp-redirector"
    config:
      defaultProvider: "my-idp"

clients:
  - clientId: high-security-app
    authenticationFlowBindingOverrides:
      browser: "2fa-browser"
```

## What keycloak-config-cli does with authentication flows

### Cleanup

When at least one import file of the realm has an `authenticationFlows` key, the flows that no file declares are deleted, and so are the authenticator configs that no flow uses. Without the key, flows are not touched. See [How It Works](../../getting-started/how-it-works.md).

### Protected flows

The built-in flows (`browser`, `direct grant`, `registration`, `reset credentials`, `clients`, `docker auth`, `first broker login`, ...) and the authenticator configs they use are never deleted. See the [full list](../../advanced/protected-resources.md#technical-resources).

### References

- A flow must be declared (or built in) before something can point to it. The realm bindings (`browserFlow`, `registrationFlow`, `directGrantFlow`, `resetCredentialsFlow`, `clientAuthenticationFlow`), the client `authenticationFlowBindingOverrides` and the identity provider `firstBrokerLoginFlowAlias` and `postBrokerLoginFlowAlias` all use the flow alias.
- An execution refers to its configuration with `authenticatorConfig: "<alias>"`; the configuration itself is declared in the top-level `authenticatorConfig` list.
- Only a flow with `topLevel: true` can be bound to a realm or a client.
- Changing a flow can lock users out: review the plan with a [dry run](../../advanced/ci-and-dry-run.md) first.

## See also

- Keycloak documentation: <https://www.keycloak.org/docs/latest/server_admin/> (authentication flows, the list of authenticators and their configuration keys)
- [Identity providers](identity-providers.md), which reference the broker login flows
- [Features](../features.md)
- [Troubleshooting](../troubleshooting.md)
