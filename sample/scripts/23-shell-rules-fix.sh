#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

WORK="$SAMPLE_DIR/shell/work"
# shell/work may belong to root (written by the CLI container): copy the realm from a container
compose run --rm -T --no-deps --entrypoint sh cli -c 'rm -rf /shell/work/to-harden && cp -r /shell/to-harden /shell/work/to-harden' >/dev/null 2>&1
cp "$SAMPLE_DIR/shell/kcc-targets.yaml" "$WORK/"
FILES="$WORK/to-harden/00-realm.yaml $WORK/to-harden/20-clients.yaml"

scenario "rules fix shows the plan, asks nothing in a script and writes nothing without --apply"
BEFORE="$(cksum $FILES)"
shell_cli --shell.realm=to-harden --shell.command="rules fix"
expect_exit 0 "rules fix without --apply"
expect_output "Fixes:" "the plan is introduced"
expect_output "bruteForceProtected: (absent) -> true" "the brute force protection is in the plan"
expect_output "type: custom -> spa" "the change of type of the client is announced"
expect_output "To fix by hand:" "the redirect URI '*' is left to the user"
expect_output "Nothing written: run again with --apply" "a script without --apply writes nothing"
if [ "$(cksum $FILES)" = "$BEFORE" ]; then pass "no file was written"; else fail "a file was written without --apply"; fi

scenario "rules fix --apply writes the fixes of the realm and of the client, and says what is left"
shell_cli --shell.realm=to-harden --shell.command="rules fix --apply"
expect_exit 0 "rules fix --apply"
expect_output "fixes written to" "the fixes are written"
expect_output "Still to fix:" "what the first pass made possible is announced"
expect_equal "$(grep -c 'bruteForceProtected: true' "$WORK/to-harden/00-realm.yaml")" 1 "the brute force protection is written in the realm file"
expect_equal "$(grep -c 'implicitFlowEnabled: false' "$WORK/to-harden/20-clients.yaml")" 1 "the implicit flow is turned off"
if grep -q "pkce.code.challenge.method" "$WORK/to-harden/20-clients.yaml"; then fail "PKCE is written in the first pass"; else pass "PKCE waits for the second pass"; fi

scenario "a second rules fix --apply proposes what the first one made possible"
shell_cli --shell.realm=to-harden --shell.command="rules fix --apply"
expect_exit 0 "second rules fix --apply"
expect_output "client.spa.pkce" "PKCE is fixed for the front-end application"
expect_output "realm.brute-force.failure-factor" "the failure factor is fixed once the protection is on"
expect_output "fixes written to" "the second pass writes"
expect_equal "$(grep -c 'S256' "$WORK/to-harden/20-clients.yaml")" 1 "PKCE S256 is written"

scenario "only the findings of the redirect URI '*' are left, by hand"
shell_cli --shell.realm=to-harden --shell.command="rules check"
expect_exit 0 "rules check after the fixes"
expect_output "client.redirect-uris.no-wildcard (by hand)" "the wildcard redirect URI is left"
expect_output "2 findings: 0 fixable, 2 by hand" "the two findings of the redirect URI are left"
shell_cli --shell.realm=to-harden --shell.command="rules fix --apply"
expect_exit 0 "rules fix with nothing to fix"
expect_output "Nothing to fix" "a third pass has nothing to fix"

scenario "the fixed realm is imported and Keycloak holds the fixed values"
SAVED_REALM=$REALM
REALM=to-harden
shell_cli_connected --shell.realm=to-harden --shell.command="realm import --apply"
expect_exit 0 "realm import --apply on the target"
expect_output "imported on sample" "the import is reported on the target"
kcadm_login
REALM_JSON="$(kcadm get "realms/$REALM" | tr -d '\r ')"
if grep -qF '"bruteForceProtected":true' <<<"$REALM_JSON"; then pass "realm: bruteForceProtected is true"; else fail "realm: bruteForceProtected is not true"; fi
PORTAL_ID="$(client_id_of legacy-portal)"
if [ -n "$PORTAL_ID" ]; then
    PORTAL_JSON="$(kcadm get "clients/$PORTAL_ID" -r "$REALM" | tr -d '\r ')"
    if grep -qF '"implicitFlowEnabled":false' <<<"$PORTAL_JSON"; then pass "client: implicitFlowEnabled is false"; else fail "client: implicitFlowEnabled is not false"; fi
else
    fail "client legacy-portal not found"
fi
REALM=$SAVED_REALM

scenario "the same fixes written by a script, in one session"
FIXED="$(cksum $FILES)"
compose run --rm -T --no-deps --entrypoint sh cli -c 'rm -rf /shell/work/to-harden && cp -r /shell/to-harden /shell/work/to-harden' >/dev/null 2>&1
shell_cli --shell.script=/shell/rules-fix.kcc
expect_exit 0 "the script rules-fix.kcc"
expect_output "Still to fix: 2" "the second pass of the session leaves the two by-hand findings"
if [ "$(cksum $FILES)" = "$FIXED" ]; then pass "the script writes the same files as the two commands"; else fail "the script wrote different files"; fi

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
