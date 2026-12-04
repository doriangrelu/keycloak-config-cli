#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

WORK="$SAMPLE_DIR/shell/work"
cp "$SAMPLE_DIR/shell/kcc-targets.yaml" "$WORK/"
# shell/work may belong to root (written by the CLI container): copy the folders from a container
compose run --rm -T --no-deps --entrypoint sh cli -c 'rm -rf /shell/work/layouts /shell/work/single && mkdir -p /shell/work/layouts/bin /shell/work/layouts/shop && touch /shell/work/layouts/bin/tool.jar && cp -r /shell/single-realm/. /shell/work/layouts/shop/ && mkdir /shell/work/single && cp -r /shell/single-realm/. /shell/work/single/ && cp /shell/kcc-targets.yaml /shell/work/single/' >/dev/null 2>&1

# The helpers of lib.sh give --shell.root=/shell/work: these two give their own root, once
shell_cli_root() {
    local root=$1; shift
    CLI_OUTPUT="$(compose run --rm -T cli --run.operation=SHELL --shell.root="$root" "$@" 2>&1)"
    CLI_EXIT=$?
}

shell_cli_root_connected() {
    local root=$1; shift
    CLI_OUTPUT="$(compose run --rm -T -e KCC_SAMPLE_PASSWORD=admin cli --run.operation=SHELL --shell.root="$root" --shell.target=sample "$@" 2>&1)"
    CLI_EXIT=$?
}

scenario "realm list only shows the folders that hold a realm"
shell_cli_root /shell/work/layouts --shell.command="realm list"
expect_exit 0 "realm list"
expect_output "shop" "the realm folder is listed"
if sed 's/^[[:space:]]*//;s/[[:space:]]*$//' <<<"$CLI_OUTPUT" | grep -qx "bin"; then fail "the folder bin, with no realm file, is listed"; else pass "the folder bin, with no realm file, is not listed"; fi

scenario "The root of the shell is the folder of a single realm: it is opened at start, kcc-targets.yaml is not a realm file"
shell_cli_root_connected /shell/work/single --shell.command="realm dry-run"
expect_exit 10 "realm dry-run with changes pending"
expect_output "Opened the realm folder 'single': the root of the shell is the folder of a single realm" "the realm is opened at start"
expect_output "Client 'single-web'" "the client of 20-clients.yaml is in the plan"
if grep -qiE "kcc-targets[.]yaml" <<<"$CLI_OUTPUT"; then fail "kcc-targets.yaml was read as a realm file"; else pass "kcc-targets.yaml is not read as a realm file"; fi

scenario "realm create is refused when the root is the folder of a realm"
shell_cli_root /shell/work/single --shell.command="realm create --folder=x --realm=x --format=yaml"
expect_exit 2 "realm create refused"
expect_output "start the shell on its parent folder" "the message says to start on the parent folder"

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
