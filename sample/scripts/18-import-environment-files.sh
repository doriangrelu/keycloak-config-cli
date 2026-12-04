#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

# The same folder, imported in two environments: 20-clients.qua.yaml only in qua, 20-clients.qa.yaml (a typing error) nowhere
ENV_FILES=(--import.files.locations=/config/environment-files/* --import.mustache.enabled=true --import.environment.variable=env)
SAVED_REALM=$REALM

scenario "The same folder imported in qua: the qua file is imported, the misspelled one is shown as skipped"
cli "${ENV_FILES[@]}" --import.mustache.variables.env=qua
expect_exit 0 "import in qua"
expect_output "Skipped for environment 'qua': 20-clients.qa.yaml (environment 'qa')" "the misspelled file is shown with both environments"
REALM=qua-store
expect_in "$(client_ids)" store-web "client store-web of the common file created in qua-store"
expect_in "$(client_ids)" store-test "client store-test of 20-clients.qua.yaml created in qua-store"
expect_not_in "$(client_ids)" store-typo "client store-typo of 20-clients.qa.yaml not created"

scenario "The same folder imported in prod: both environment files are skipped and shown"
cli "${ENV_FILES[@]}" --import.mustache.variables.env=prod
expect_exit 0 "import in prod"
expect_output "Skipped for environment 'prod': 20-clients.qua.yaml (environment 'qua')" "20-clients.qua.yaml shown as skipped"
expect_output "Skipped for environment 'prod': 20-clients.qa.yaml (environment 'qa')" "20-clients.qa.yaml shown as skipped"
REALM=prod-store
expect_in "$(client_ids)" store-web "client store-web created in prod-store"
expect_not_in "$(client_ids)" store-test "client store-test not created in prod-store"
expect_not_in "$(client_ids)" store-typo "client store-typo not created in prod-store"
REALM=$SAVED_REALM

scenario "Without a value for the environment, the import fails and changes nothing"
cli "${ENV_FILES[@]}"
expect_exit 2 "invalid configuration"
expect_output "import.environment.variable" "the message names the property"
expect_output "KCC_VAR_env" "the message names the environment variable"

scenario "The shell keeps the files of the environment in realm dry-run"
WORK="$SAMPLE_DIR/shell/work"
cp "$SAMPLE_DIR/shell/kcc-targets.yaml" "$WORK/"
# shell/work may belong to root (written by the CLI container): copy the folder from a container
compose run --rm -T --no-deps --entrypoint sh cli -c 'rm -rf /shell/work/store && cp -r /config/environment-files /shell/work/store' >/dev/null 2>&1
shell_cli_connected --import.environment.variable=env --shell.realm=store --shell.command="realm dry-run --var env=prod"
expect_exit 0 "realm dry-run in prod after the import"
expect_output "Skipped for environment 'prod': 20-clients.qua.yaml (environment 'qua')" "the shell shows the skipped file"
expect_output "Dry run: no change pending." "the files kept in prod match Keycloak"

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
