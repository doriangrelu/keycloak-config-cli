#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

scenario "A realm and a client created by the shell are hardened by the built-in rules once imported"
WORK="$SAMPLE_DIR/shell/work"
rm -rf "$WORK/hardened" "$WORK/legacy"
cp -r "$SAMPLE_DIR/shell/legacy" "$WORK/legacy"
cp "$SAMPLE_DIR/shell/kcc-targets.yaml" "$WORK/"

shell_cli --shell.script=/shell/hardened.kcc
expect_exit 0 "the realm 'hardened' and the client 'portal' were written by the shell"

# A realm written by hand does not write the hardened values: the shell reports them (the realm is never imported)
shell_cli --shell.command="realm open legacy"
expect_exit 0 "realm open legacy"
expect_output "Rule findings:" "the realm written by hand has rule findings"
expect_output "[required] realm.brute-force" "the brute force protection is reported"
expect_output "[required] realm.default-scopes.no-offline-or-web-origins" "the default client scopes are reported"
expect_output "[advice] realm.events" "the events are reported"
sed -n "/^Realm 'legacy' opened/,\$p" <<<"$CLI_OUTPUT" | sed 's/^/        | /'

# rules check lists the same findings, each marked fixable or by hand, and writes nothing
LEGACY_BEFORE="$(cksum "$WORK/legacy/00-realm.yaml")"
shell_cli --shell.script=/shell/rules-check.kcc
expect_exit 0 "rules check on the realm 'legacy'"
expect_output "[required] realm.brute-force (fixable)" "the brute force protection is fixable"
expect_output "[required] realm.default-scopes.no-offline-or-web-origins (fixable)" "the default client scopes are fixable"
expect_output "6 findings: 6 fixable, 0 by hand" "the summary counts the findings"
if [ "$(cksum "$WORK/legacy/00-realm.yaml")" = "$LEGACY_BEFORE" ]; then pass "rules check wrote nothing"; else fail "rules check changed legacy/00-realm.yaml"; fi

SAVED_REALM=$REALM
REALM=hardened

shell_cli_connected --shell.realm=hardened --shell.command="realm import --apply"
expect_exit 0 "realm import --apply on the target"
expect_output "imported on sample" "the import is reported on the target"
if grep -qiE '(password|secret)[=: "]+admin' <<<"$CLI_OUTPUT"; then
    fail "the output of the import shows the password"
else
    pass "the output of the import does not show the password"
fi

# The realm, as Keycloak holds it
REALM_JSON="$(kcadm get "realms/$REALM" | tr -d '\r ')"
for expected in '"bruteForceProtected":true' '"failureFactor":5' '"revokeRefreshToken":true' \
    '"offlineSessionMaxLifespanEnabled":true' '"eventsEnabled":true' '"adminEventsEnabled":true'; do
    if grep -qF -- "$expected" <<<"$REALM_JSON"; then pass "realm: $expected"; else fail "realm: $expected not found"; fi
done
for expected in 'length(12)' 'passwordHistory(3)'; do
    if grep -qF -- "$expected" <<<"$REALM_JSON"; then pass "realm password policy has $expected"; else fail "realm password policy lacks $expected"; fi
done

# The default client scopes of the realm are not in the realm representation: read them on their own
DEFAULT_SCOPES="$(kcadm get "realms/$REALM/default-default-client-scopes" -r "$REALM" | tr -d '\r')"
OPTIONAL_SCOPES="$(kcadm get "realms/$REALM/default-optional-client-scopes" -r "$REALM" | tr -d '\r')"
for list in DEFAULT_SCOPES OPTIONAL_SCOPES; do
    if grep -qF '"name"' <<<"${!list}"; then pass "$list read from Keycloak"; else fail "$list is empty"; fi
    for scope in offline_access web-origins; do
        if grep -qF "\"name\" : \"$scope\"" <<<"${!list}"; then fail "$list contains $scope"; else pass "$list does not contain $scope"; fi
    done
done

# The default role of the realm
DEFAULT_ROLE="$(kcadm get "roles/default-roles-$REALM/composites" -r "$REALM" | tr -d '\r')"
if grep -qF '"name"' <<<"$DEFAULT_ROLE"; then pass "composites of the default role read from Keycloak"; else fail "composites of the default role are empty"; fi
for role in offline_access uma_authorization; do
    if grep -qF "\"name\" : \"$role\"" <<<"$DEFAULT_ROLE"; then fail "the default role composes $role"; else pass "the default role does not compose $role"; fi
done

# The client written by the shell
PORTAL_ID="$(client_id_of portal)"
if [ -n "$PORTAL_ID" ]; then
    pass "client portal created"
    PORTAL_JSON="$(kcadm get "clients/$PORTAL_ID" -r "$REALM" | tr -d '\r ')"
    for expected in '"fullScopeAllowed":false' '"client.use.lightweight.access.token.enabled":"true"' \
        '"pkce.code.challenge.method":"S256"'; do
        if grep -qF -- "$expected" <<<"$PORTAL_JSON"; then pass "client portal: $expected"; else fail "client portal: $expected not found"; fi
    done
    PORTAL_SCOPES="$(kcadm get "clients/$PORTAL_ID/default-client-scopes" -r "$REALM" | tr -d '\r')"
    if grep -qF '"name"' <<<"$PORTAL_SCOPES"; then pass "default client scopes of portal read from Keycloak"; else fail "default client scopes of portal are empty"; fi
    if grep -qF '"name" : "web-origins"' <<<"$PORTAL_SCOPES"; then fail "portal has the web-origins scope"; else pass "portal does not have the web-origins scope"; fi
else
    fail "client portal not found"
fi

shell_cli_connected --shell.realm=hardened --shell.command="realm dry-run"
expect_exit 0 "realm dry-run after the import"
expect_output "Dry run: no change pending." "no change pending after the import"

if kcadm get realms/legacy --fields realm >/dev/null 2>&1; then fail "the realm 'legacy' was imported"; else pass "the realm 'legacy' is not in Keycloak"; fi
REALM=$SAVED_REALM

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
