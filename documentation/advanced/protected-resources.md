# Protected Resources

You need this page when a type the files declare also holds resources managed elsewhere: by hand, by another tool, by another team. keycloak-config-cli deletes the resources of a declared type that no import file declares (see [How It Works](../getting-started/how-it-works.md)). Some resources are never deleted:

- **Users**, whatever the files say
- **Technical resources** Keycloak creates, listed [below](#technical-resources)
- **Resources matched by a `protectedResources` rule** of the import files

Protection only prevents deletion. A protected resource that a file declares is still created and updated. To leave a whole type alone, simply leave its key out of all the files of the realm: the type is then not touched at all.

## The `protectedResources` rules

```yaml
realm: my-realm
protectedResources:
  - rule: EQUALS
    matcher: legacy-app
  - rule: PATTERN
    matcher: "team-.*"
clients:
  - clientId: my-app
```

In JSON, `"protectedResources": [ { "rule": "EQUALS", "matcher": "legacy-app" } ]`. With these rules and the `clients` key declared:

| Client in Keycloak | Result |
|--------------------|--------|
| `my-app` | Created or updated |
| `legacy-app` | Kept (`EQUALS` rule) |
| `team-billing` | Kept (`PATTERN` rule) |
| `my-team-billing` | Deleted: the pattern must match the whole name |
| `old-app` | Deleted |
| `account`, `admin-cli`, ... | Kept (technical resources) |

Each rule has up to three fields:

| Field | Values | Description |
|-------|--------|-------------|
| `rule` | `EQUALS` (default) | `matcher` is compared with the resource name exactly |
| | `PATTERN` | `matcher` is a Java regular expression matched against the whole name |
| `matcher` | string, required | The name, or the regular expression |
| `type` | optional, see [below](#restricting-a-rule-to-one-type) | The only resource type the rule protects |

The name is the identifier of the resource in the import files: the client id of a client, the alias of an authentication flow, authenticator config, required action or identity provider, the client or client scope of a scope mapping, the locale of a message bundle, the name otherwise. Without `type`, a rule applies to every resource type: `legacy-app` protects a client, a role or a group named `legacy-app` alike. When several files target the same realm, the rules of all the files apply.

Prefer `EQUALS` for a single resource: an exact rule cannot match more than intended. Keep `PATTERN` for families of resources that share a prefix or suffix (`ext-.*` for the resources of another tool).

### Regular expressions

`PATTERN` uses the Java regular expression syntax and must match the whole name, as if it started with `^` and ended with `$`:

| Matcher | Matches | Does not match |
|---------|---------|----------------|
| `team-.*` | `team-a`, `team-backend` | `my-team-a` |
| `.*-legacy` | `app-legacy` | `app-legacy-2` |
| `(app1\|app2)` | `app1`, `app2` | `app10` |

In YAML, quote matchers that contain special characters. An invalid regular expression is a configuration error: the import fails when the files are read, before anything is changed in Keycloak, with the exit code of an invalid configuration (`2`).

### Restricting a rule to one type

With `type`, a rule only protects the resources of that type:

```yaml
protectedResources:
  - rule: PATTERN
    matcher: "ext-.*"
    type: CLIENT        # protects the clients ext-*, not the roles or groups ext-*
```

| `type` | Resources |
|--------|-----------|
| `CLIENT` | Clients |
| `REALM_ROLE` | Realm roles |
| `CLIENT_ROLE` | Client roles |
| `GROUP` | Groups and subgroups |
| `CLIENT_SCOPE` | Client scopes |
| `SCOPE_MAPPING` | Scope mappings (matched on the client or client scope) |
| `CLIENT_SCOPE_MAPPING` | Client scope mappings |
| `IDENTITY_PROVIDER` | Identity providers |
| `IDENTITY_PROVIDER_MAPPER` | Identity provider mappers |
| `AUTHENTICATION_FLOW` | Authentication flows |
| `AUTHENTICATOR_CONFIG` | Authenticator configs |
| `REQUIRED_ACTION` | Required actions |
| `COMPONENT` | Components |
| `SUB_COMPONENT` | Sub-components |
| `CLIENT_PROFILE` | Client profiles |
| `CLIENT_POLICY` | Client policies |
| `MESSAGE_BUNDLE` | Message bundles (matched on the locale) |
| `CLIENT_AUTHORIZATION` | Authorization settings of a client |

An unknown `type` fails the import when the file is read.

## Technical resources

The resources Keycloak creates for its own use are never deleted, even when their type is declared and no file declares them. There is no option to change this: to delete one on purpose, use the admin console, the admin REST API or `kcadm.sh`.

| Type | Kept |
|------|------|
| Clients | `account`, `account-console`, `admin-cli`, `broker`, `realm-management`, `security-admin-console`, `admin-permissions`, and `<realm>-realm` (administration of each realm, in the `master` realm only). Recognised by their client id, whatever their display name |
| Roles | `offline_access`, `uma_authorization`, `default-roles-<realm>`, and the client roles of the clients above (for example `manage-account` of `account`, `view-users` of `realm-management`) |
| Client scopes | `profile`, `email`, `roles`, `web-origins`, `offline_access`, `basic`, `acr`, `address`, `phone`, `microprofile-jwt`, `organization`, `role_list`, `saml_organization`, `service_account`, and the default and optional client scopes of the realm |
| Authentication flows | The built-in flows (`browser`, `direct grant`, `registration`, `reset credentials`, `clients`, `docker auth`, `first broker login`, ...) and the authenticator configs they use |
| Required actions | The built-in required actions. To stop using one, declare it with `enabled: false` |
| Scope mappings | The `offline_access` scope mapping and the `account-console` client scope mapping |
| Components | The components that hold the realm keys (`KeyProvider`), the client registration policies and the user profile |

A built-in client can be disabled instead (`clientId: account-console` with `enabled: false`). A built-in flow is replaced by binding a flow of your own (`browserFlow: "custom-browser"`): the built-in one remains, unused.
