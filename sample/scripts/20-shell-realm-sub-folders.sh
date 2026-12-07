#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

WORK="$SAMPLE_DIR/shell/work"
cp "$SAMPLE_DIR/shell/kcc-targets.yaml" "$WORK/"
# shell/work may belong to root (written by the CLI container): copy the folders from a container.
# 'other' is a copy to which a file of another realm is added.
compose run --rm -T --no-deps --entrypoint sh cli -c 'rm -rf /shell/work/sub-folders /shell/work/other-realm && cp -r /shell/sub-folders /shell/work/sub-folders && cp -r /shell/sub-folders /shell/work/other-realm && mkdir /shell/work/other-realm/other && printf "realm: other\n" > /shell/work/other-realm/other/00-realm.yaml' >/dev/null 2>&1

scenario "realm dry-run reads the files of the sub-folders"
shell_cli_connected --shell.realm=sub-folders --shell.command="realm dry-run"
expect_exit 10 "realm dry-run with changes pending"
expect_output "Client 'sub-web'" "the client of clients/20-web.yaml is in the plan"
expect_output "sub-user" "the role of roles/30-roles.yaml is in the plan"

scenario "realm dry-run in prod leaves out the file of the qua environment, shown by its path"
shell_cli_connected --import.environment.variable=env --shell.realm=sub-folders --shell.command="realm dry-run --var env=prod"
expect_exit 10 "realm dry-run in prod with changes pending"
expect_output "Skipped for environment 'prod': clients/09-test.qua.yaml" "the file of the sub-folder is shown as skipped"
if grep -qF "Client 'sub-test'" <<<"$CLI_OUTPUT"; then fail "the client of the qua file is in the plan"; else pass "the client of the qua file is not in the plan"; fi

scenario "A realm folder whose files declare different realms is refused"
shell_cli_connected --shell.realm=other-realm --shell.command="realm dry-run"
expect_exit 2 "realm dry-run refused"
expect_output "declare different realms" "the message says the realms differ"

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
