#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

scenario "Connect the shell to Keycloak, show the changes of a realm, then import it"
WORK="$SAMPLE_DIR/shell/work"
rm -rf "$WORK/connected"
cp "$SAMPLE_DIR/shell/kcc-targets.yaml" "$WORK/"

shell_cli --shell.script=/shell/connected-import.kcc
expect_exit 0 "the realm 'connected' was written by the shell"

SAVED_REALM=$REALM
REALM=connected

shell_cli_connected --shell.realm=connected --shell.command="realm dry-run"
expect_exit 10 "realm dry-run on the target"
expect_output "Dry run of 'connected' on sample" "the dry run names the target"
expect_output "Dry run: " "the dry run counts the changes"
expect_output "change(s) pending." "changes are pending"
# The password of the test account is also the name of its user: look for it written as a password
if grep -qiE '(password|secret)[=: "]+admin' <<<"$CLI_OUTPUT"; then
    fail "the output of the dry run contains the password"
else
    pass "the output of the dry run does not contain the password"
fi
if realm_exists; then fail "the dry run wrote the realm"; else pass "the dry run wrote nothing"; fi

shell_cli_connected --shell.realm=connected --shell.command="realm import --apply"
expect_exit 0 "realm import --apply on the target"
expect_output "imported on sample" "the import is reported on the target"
expect_in "$(client_ids)" console "client console created"
expect_in "$(realm_role_names)" operator "realm role operator created"
if kcadm get groups -r "$REALM" -q search=ops --fields name | tr -d '\r' | grep -qF '"name" : "ops"'; then
    pass "group ops created"
else
    fail "group ops not found"
fi
if grep -qiE '(password|secret)[=: "]+admin' <<<"$CLI_OUTPUT"; then
    fail "the output of the import shows the password"
else
    pass "the output of the import does not show the password"
fi

shell_cli_connected --shell.realm=connected --shell.command="realm dry-run"
expect_exit 0 "realm dry-run after the import"
expect_output "Dry run: no change pending." "no change pending after the import"
REALM=$SAVED_REALM

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
