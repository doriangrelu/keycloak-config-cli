#!/usr/bin/env bash
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

scenario "Extract a realm made by hand, check it with a dry run, then import it"
WORK="$SAMPLE_DIR/shell/work"
rm -rf "$WORK/handmade"
cp "$SAMPLE_DIR/shell/kcc-targets.yaml" "$WORK/"

SAVED_REALM=$REALM
REALM=handmade

# A realm made in the console: a confidential client with a secret, a public client, roles, a group, a changed setting
kcadm create realms -s realm=handmade -s enabled=true -s loginWithEmailAllowed=false >/dev/null 2>&1
kcadm create clients -r handmade -s clientId=shop -s publicClient=false -s 'redirectUris=["https://shop.example.org/*"]' >/dev/null 2>&1
kcadm create clients -r handmade -s clientId=web -s publicClient=true -s 'redirectUris=["https://web.example.org/*"]' >/dev/null 2>&1
kcadm create roles -r handmade -s name=clerk >/dev/null 2>&1
kcadm create "clients/$(client_id_of shop)/roles" -r handmade -s name=seller >/dev/null 2>&1
kcadm create groups -r handmade -s name=staff >/dev/null 2>&1
kcadm add-roles -r handmade --gname staff --rolename clerk >/dev/null 2>&1
kcadm add-roles -r handmade --gname staff --cclientid shop --rolename seller >/dev/null 2>&1
if realm_exists && [ -n "$(client_id_of shop)" ]; then pass "realm 'handmade' made with the admin API"; else fail "realm 'handmade' not created"; fi

SECRET="$(kcadm get "clients/$(client_id_of shop)/client-secret" -r handmade | tr -d '\r' | grep -o '"value" : "[^"]*"' | sed 's/.*: "\(.*\)"/\1/')"
if [ -n "$SECRET" ]; then pass "the client 'shop' has a secret"; else fail "the secret of 'shop' could not be read"; fi

shell_cli_connected --shell.script=/shell/extract-handmade.kcc
expect_exit 0 "extract, dry run and import in one session"
expect_output "Realm 'handmade' extracted to handmade/" "the realm is extracted"
expect_output "Dry run: no change pending." "the dry run right after the extraction reports no change"
expect_output "Nothing to import" "the import of the extracted files changes nothing"

for file in 00-realm 20-clients 30-roles 40-groups; do
    if ls "$WORK/handmade/$file".y*ml >/dev/null 2>&1; then pass "$file written"; else fail "$file not written"; fi
done
if grep -q 'loginWithEmailAllowed: false' "$WORK/handmade/00-realm.yaml"; then
    pass "the changed setting is in 00-realm"
else
    fail "loginWithEmailAllowed not in 00-realm"
fi
if [ -n "$SECRET" ] && grep -rqF -- "$SECRET" "$WORK/handmade"; then
    fail "the secret of 'shop' is in the extracted files"
else
    pass "the secret of 'shop' is in no extracted file"
fi
if grep -rq '{{' "$WORK/handmade"; then pass "the secret is a placeholder in the files"; else fail "no placeholder in the extracted files"; fi

AFTER="$(kcadm get "clients/$(client_id_of shop)/client-secret" -r handmade | tr -d '\r' | grep -o '"value" : "[^"]*"' | sed 's/.*: "\(.*\)"/\1/')"
if [ -n "$SECRET" ] && [ "$AFTER" = "$SECRET" ]; then
    pass "Keycloak kept the same secret for 'shop'"
else
    fail "the secret of 'shop' changed"
fi
if [ -n "$SECRET" ] && grep -qF -- "$SECRET" <<<"$CLI_OUTPUT"; then
    fail "the output shows the secret of 'shop'"
else
    pass "the output does not show the secret of 'shop'"
fi
REALM=$SAVED_REALM

[ "${BASH_SOURCE[0]}" = "$0" ] && summary
