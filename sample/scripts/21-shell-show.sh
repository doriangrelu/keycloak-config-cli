#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

WORK="$SAMPLE_DIR/shell/work"
# shell/work may belong to root (written by the CLI container): copy the realm from a container
compose run --rm -T --no-deps --entrypoint sh cli -c 'rm -rf /shell/work/catalog && cp -r /shell/catalog /shell/work/catalog' >/dev/null 2>&1

scenario "client show gives the position, the other keys and what cites the client, without a secret in clear"
shell_cli --shell.realm=catalog --shell.command="client show shop-web --full"
expect_exit 0 "client show"
expect_output "shop-web  20-clients.yaml:3" "the position of the client is shown"
expect_output "Other keys:" "the other keys are shown"
expect_output "Used by:" "what cites the client is shown"
expect_output "group /team" "the group that cites the client is listed"
expect_output "{{shopWebSecret}}" "the placeholder of the secret is shown as written"
expect_output "client.secret: (hidden)" "the secret written in the file is hidden"
if grep -q "hard-coded-secret-value" <<<"$CLI_OUTPUT"; then fail "a secret is shown in clear"; else pass "no secret is shown in clear"; fi

scenario "client show summarises a list of objects until --full"
shell_cli --shell.realm=catalog --shell.command="client show shop-web"
expect_exit 0 "client show"
expect_output "2 items (--full to show them)" "the protocol mappers are summarised"

scenario "role show and group show give the owner, the roles and what cites them"
shell_cli --shell.realm=catalog --shell.command="role show manager --client shop-web"
expect_exit 0 "role show"
expect_output "client shop-web" "the owner of the role is shown"
expect_output "user alice" "the user that cites the role is listed"
shell_cli --shell.realm=catalog --shell.command="group show /team"
expect_exit 0 "group show"
expect_output "/team/leads" "the sub-group is listed"

scenario "a script shows the detail of an element after opening the realm"
shell_cli --shell.script=/shell/show.kcc
expect_exit 0 "the show script ran"
expect_output "shop-web  20-clients.yaml:3" "the client is shown"
expect_output "/team  40-groups.yaml:3" "the group is shown"
expect_output "Settings:" "the settings of the realm are shown"

scenario "realm show lists the settings of the realm, without a secret in clear"
shell_cli --shell.realm=catalog --shell.command="realm show"
expect_exit 0 "realm show"
expect_output "Settings:" "the settings section is shown"
expect_output "displayName" "a setting written in the file is shown"
expect_output "smtpServer.host" "an object is flattened to its keys"
expect_output "{{smtpPassword}}" "the placeholder of the password is shown as written"

scenario "an unknown client is refused"
shell_cli --shell.realm=catalog --shell.command="client show nope"
expect_exit 2 "client show of an unknown client"
expect_output "'nope'" "the message names the client"

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
