#!/usr/bin/env bash
set -euo pipefail

# Provisions Acme Corp's clients, roles, and demo users through the identity-provider
# Tenant API only. Safe to re-run; writes client secrets to .env and never prints them.

: "${ACME_MANAGEMENT_SECRET:?Set ACME_MANAGEMENT_SECRET from operator onboarding of tenant 'acme'}"

IDENTITY_PROVIDER_URL="${IDENTITY_PROVIDER_URL:-http://localhost:8080}"
ACME_ISSUER_URI="${ACME_ISSUER_URI:-http://localhost:8180/realms/acme}"
TENANT_ID="${TENANT_ID:-acme}"
PORTAL_BASE_URL="${PORTAL_BASE_URL:-http://localhost:8083}"
ENV_FILE="${ENV_FILE:-.env}"

command -v curl >/dev/null 2>&1 || { echo "curl is required" >&2; exit 1; }
command -v jq >/dev/null 2>&1 || { echo "jq is required" >&2; exit 1; }

TENANT_API="${IDENTITY_PROVIDER_URL%/}/v1/tenants/${TENANT_ID}"

echo "1/4 Obtaining tenant-management token from ${ACME_ISSUER_URI}..."
MGMT_TOKEN=$(curl -fsS -X POST "${ACME_ISSUER_URI%/}/protocol/openid-connect/token" \
  -d 'grant_type=client_credentials' \
  -d 'client_id=tenant-management' \
  --data-urlencode "client_secret=${ACME_MANAGEMENT_SECRET}" | jq -r '.access_token')

if [[ -z "${MGMT_TOKEN}" || "${MGMT_TOKEN}" == "null" ]]; then
  echo "Failed to obtain tenant-management access token" >&2
  exit 1
fi

echo "2/4 Ensuring WEB_CONFIDENTIAL client 'acme-portal'..."
CLIENT_RESP=$(mktemp)
trap 'rm -f "${CLIENT_RESP}"' EXIT

REDIRECT_URI="${PORTAL_BASE_URL%/}/login/oauth2/code/acme"
POST_LOGOUT_URI="${PORTAL_BASE_URL%/}/"

CLIENT_STATUS=$(curl -sS -o "${CLIENT_RESP}" -w '%{http_code}' \
  -X POST "${TENANT_API}/clients" \
  -H "Authorization: Bearer ${MGMT_TOKEN}" \
  -H 'Content-Type: application/json' \
  -d "$(jq -n --arg uri "${REDIRECT_URI}" --arg logoutUri "${POST_LOGOUT_URI}" '{
    clientId: "acme-portal",
    displayName: "Acme Portal",
    type: "WEB_CONFIDENTIAL",
    redirectUris: [$uri],
    postLogoutRedirectUris: [$logoutUri]
  }')")

ROTATED="false"
if [[ "${CLIENT_STATUS}" == "201" ]]; then
  PORTAL_SECRET=$(jq -r '.clientSecret' "${CLIENT_RESP}")
elif [[ "${CLIENT_STATUS}" == "409" ]]; then
  echo "    Client 'acme-portal' already exists; updating URIs and rotating secret..."
  curl -fsS -o /dev/null -X PUT "${TENANT_API}/clients/acme-portal" \
    -H "Authorization: Bearer ${MGMT_TOKEN}" \
    -H 'Content-Type: application/json' \
    -d "$(jq -n --arg uri "${REDIRECT_URI}" --arg logoutUri "${POST_LOGOUT_URI}" '{
      displayName: "Acme Portal",
      enabled: true,
      redirectUris: [$uri],
      postLogoutRedirectUris: [$logoutUri]
    }')"
  PORTAL_SECRET=$(curl -fsS -X POST "${TENANT_API}/clients/acme-portal/credentials/rotate" \
    -H "Authorization: Bearer ${MGMT_TOKEN}" | jq -r '.clientSecret')
  ROTATED="true"
else
  echo "Unexpected HTTP ${CLIENT_STATUS} creating client 'acme-portal':" >&2
  cat "${CLIENT_RESP}" >&2
  exit 1
fi

if [[ -z "${PORTAL_SECRET}" || "${PORTAL_SECRET}" == "null" ]]; then
  echo "Failed to obtain clientSecret for 'acme-portal'" >&2
  exit 1
fi

umask 077
cat > "${ENV_FILE}" <<EOF
IDENTITY_PROVIDER_URL=${IDENTITY_PROVIDER_URL}
ACME_ISSUER_URI=${ACME_ISSUER_URI}
ACME_PORTAL_CLIENT_ID=acme-portal
ACME_PORTAL_CLIENT_SECRET=${PORTAL_SECRET}
ACME_MANAGEMENT_SECRET=${ACME_MANAGEMENT_SECRET}
EOF

ensure_role() {
  local name="$1"
  local description="$2"
  local status
  status=$(curl -sS -o "${CLIENT_RESP}" -w '%{http_code}' \
    -X POST "${TENANT_API}/roles" \
    -H "Authorization: Bearer ${MGMT_TOKEN}" \
    -H 'Content-Type: application/json' \
    -d "$(jq -n --arg name "${name}" --arg desc "${description}" '{name: $name, description: $desc}')")
  if [[ "${status}" != "201" && "${status}" != "409" ]]; then
    echo "Unexpected HTTP ${status} creating role '${name}':" >&2
    cat "${CLIENT_RESP}" >&2
    exit 1
  fi
}

echo "3/4 Ensuring roles 'orders:read' and 'portal:admin'..."
ensure_role "orders:read" "Read Acme orders"
ensure_role "portal:admin" "Manage Acme portal users and roles"

ensure_user() {
  local username="$1"
  local email="$2"
  local first_name="$3"
  local last_name="$4"
  local temp_password="$5"
  local status
  status=$(curl -sS -o "${CLIENT_RESP}" -w '%{http_code}' \
    -X POST "${TENANT_API}/users" \
    -H "Authorization: Bearer ${MGMT_TOKEN}" \
    -H 'Content-Type: application/json' \
    -d "$(jq -n \
      --arg u "${username}" \
      --arg e "${email}" \
      --arg f "${first_name}" \
      --arg l "${last_name}" \
      --arg p "${temp_password}" \
      '{username: $u, email: $e, firstName: $f, lastName: $l, temporaryPassword: $p}')")
  if [[ "${status}" == "201" ]]; then
    jq -r '.id' "${CLIENT_RESP}"
  elif [[ "${status}" == "409" ]]; then
    local id
    id=$(curl -fsS "${TENANT_API}/users?search=${username}" \
      -H "Authorization: Bearer ${MGMT_TOKEN}" \
      | jq -r --arg u "${username}" '.users[] | select(.username == $u) | .id' | head -n 1)
    [[ -n "${id}" ]] || { echo "User '${username}' exists (409) but could not be found by username (email taken?)" >&2; exit 1; }
    echo "${id}"
  else
    echo "Unexpected HTTP ${status} creating user '${username}':" >&2
    cat "${CLIENT_RESP}" >&2
    exit 1
  fi
}

assign_role() {
  local user_id="$1"
  local role_name="$2"
  curl -fsS -o /dev/null -X PUT "${TENANT_API}/users/${user_id}/roles/${role_name}" \
    -H "Authorization: Bearer ${MGMT_TOKEN}"
}

echo "4/4 Ensuring demo users 'alice' and 'admin' and assigning roles..."
ALICE_ID=$(ensure_user "alice" "alice@acme.example" "Alice" "Smith" "TempAlicePass1!")
ADMIN_ID=$(ensure_user "admin" "admin@acme.example" "Alex" "Admin" "TempAdminPass1!")

assign_role "${ALICE_ID}" "orders:read"
assign_role "${ADMIN_ID}" "orders:read"
assign_role "${ADMIN_ID}" "portal:admin"

echo "Done. Wrote portal configuration to ${ENV_FILE} (secrets not printed)."
if [[ "${ROTATED}" == "true" ]]; then
  echo "NOTE: client secret was rotated — restart the portal to pick up the new ${ENV_FILE}."
fi
echo "Demo users (forced password change on first login): alice / admin"
