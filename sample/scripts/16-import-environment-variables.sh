#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

# A test-only value: it is compared, never printed
ENV_SECRET=sample-only-secret-for-the-environment-scenario

scenario "Template variables come from KCC_VAR_<name> environment variables"
cli_env -e "KCC_VAR_appSecret=$ENV_SECRET" -e "KCC_VAR_appUrl=$APP_URL" \
    --import.files.locations=/config/environment/* --import.mustache.enabled=true
expect_exit 0 "import applied, no --import.mustache.variables given"
shop_id="$(kcadm get clients -r fromenv -q clientId=shop --fields id | tr -d '\r' | grep -o '"id" : "[^"]*"' | head -1 | sed 's/.*: "\(.*\)"/\1/')"
if [ -n "$shop_id" ]; then pass "client shop created in the realm fromenv"; else fail "client shop not created"; fi
if kcadm get "clients/$shop_id" -r fromenv --fields redirectUris | grep -qF "$APP_URL/*"; then
    pass "{{appUrl}} rendered from KCC_VAR_appUrl (camelCase name kept)"
else
    fail "redirect URI of shop does not hold $APP_URL"
fi
if kcadm get "clients/$shop_id/client-secret" -r fromenv | tr -d '\r' | grep -qF "\"value\" : \"$ENV_SECRET\""; then
    pass "client secret rendered from KCC_VAR_appSecret"
else
    fail "client secret of shop is not the value of KCC_VAR_appSecret"
fi

scenario "A variable missing from the environment fails the import and names KCC_VAR_<name>"
cli_env -e "KCC_VAR_appUrl=$APP_URL" \
    --import.files.locations=/config/environment/* --import.mustache.enabled=true
expect_exit 2 "invalid configuration"
expect_output "KCC_VAR_appSecret" "the message names the environment variable"

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
