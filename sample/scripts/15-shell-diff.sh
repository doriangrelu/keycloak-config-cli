#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

scenario "Show a change made in Keycloak with client diff, then bring Keycloak back to the files"
WORK="$SAMPLE_DIR/shell/work"
rm -rf "$WORK/diffed"
cp "$SAMPLE_DIR/shell/kcc-targets.yaml" "$WORK/"

SAVED_REALM=$REALM
REALM=diffed

shell_cli --shell.script=/shell/diffed.kcc
expect_exit 0 "the realm 'diffed' was written by the shell"
shell_cli_connected --shell.realm=diffed --shell.command="realm import --apply"
expect_exit 0 "the realm 'diffed' is imported"

shell_cli_connected --shell.realm=diffed --shell.command="client diff console"
expect_exit 0 "client diff right after the import"
expect_output "No difference" "no difference right after the import"

# A change made in the admin console
ID="$(client_id_of console)"
kcadm update "clients/$ID" -r diffed -s frontchannelLogout=true -s 'redirectUris=["https://app.example.org/*","http://localhost:3000/*"]' >/dev/null

shell_cli_connected --shell.realm=diffed --shell.command="client diff console"
expect_exit 0 "client diff after the change in Keycloak"
expect_output "In Keycloak, not in the files:" "a key only Keycloak has is listed"
expect_output "frontchannelLogout" "the front-channel logout is listed"
expect_output "Different:" "a key with another value is listed"
expect_output "redirectUris" "the redirect URIs are listed"

shell_cli_connected --shell.realm=diffed --shell.command="realm import --apply"
expect_exit 0 "realm import --apply brings Keycloak back to the files"

shell_cli_connected --shell.realm=diffed --shell.command="client diff console"
expect_exit 0 "client diff after the import"
# The files declare the redirect URIs: the import brings them back. They do not declare frontchannelLogout:
# the import keeps what the files do not write, so it stays listed.
if grep -qF "Different:" <<<"$CLI_OUTPUT"; then fail "a difference is left after the import"; else pass "no key of the files differs after the import"; fi
expect_output "frontchannelLogout" "a key the files do not declare is kept by the import"
REALM=$SAVED_REALM

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
