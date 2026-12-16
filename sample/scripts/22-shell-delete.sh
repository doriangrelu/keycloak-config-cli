#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

WORK="$SAMPLE_DIR/shell/work"
# shell/work may belong to root (written by the CLI container): copy the realm from a container
compose run --rm -T --no-deps --entrypoint sh cli -c 'rm -rf /shell/work/catalog && cp -r /shell/catalog /shell/work/catalog' >/dev/null 2>&1
cp "$SAMPLE_DIR/shell/kcc-targets.yaml" "$WORK/"

scenario "client delete shows the plan, asks nothing in a script and writes nothing without --apply"
shell_cli --shell.realm=catalog --shell.command="client delete shop-web"
expect_exit 0 "client delete without --apply"
expect_output "Will be deleted:" "the plan is shown"
expect_output "Nothing written: run again with --apply" "a script without --apply writes nothing"
expect_output "clients: []" "the last client is announced to keep an empty list"
if grep -q "shop-web" "$WORK/catalog/20-clients.yaml"; then pass "the file still declares shop-web"; else fail "a file was written without --apply"; fi

scenario "a client is deleted from the files, then the next dry run on the target announces its deletion"
SAVED_REALM=$REALM
REALM=catalog
shell_cli_connected --shell.script=/shell/delete.kcc
expect_exit 0 "the delete script ran"
expect_output "imported on sample" "the realm was imported before the deletion"
expect_output "Client 'shop-web' deleted: 4 files written" "the client is deleted from 4 files"
if grep -q "shop-web" "$WORK"/catalog/*.yaml; then fail "shop-web is still written in a file"; else pass "no file cites shop-web any more"; fi
expect_equal "$(grep -c 'clients: \[\]' "$WORK/catalog/20-clients.yaml")" 1 "the list of clients stays declared, empty"

shell_cli_connected --shell.realm=catalog --shell.command="realm dry-run --var smtpPassword=change-me"
expect_exit 10 "realm dry-run after the deletion"
expect_output "shop-web" "the deletion of shop-web is announced"
kcadm_login
expect_in "$(client_ids)" shop-web "the client still exists on the target until the next import"
REALM=$SAVED_REALM

scenario "an unknown client is refused"
shell_cli --shell.realm=catalog --shell.command="client delete nope --apply"
expect_exit 2 "client delete of an unknown client"
expect_output "'nope'" "the message names the client"

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
