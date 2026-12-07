# acme-portal

Demo B2B tenant consumer application built against [`identity-provider`](https://github.com/ffetih/identity-provider) using **only** its public contracts (OIDC discovery + Tenant Management API).

## Prerequisites

1. Start the local `identity-provider` stack (PostgreSQL + Keycloak on `http://localhost:8180`, facade on `http://localhost:8080`).
   If you already ran Compose before the custom login theme was added, recreate the Keycloak container so the theme volume mounts:
   ```bash
   docker compose up -d --force-recreate keycloak
   ```
2. Onboard tenant `acme` (`Acme Corp`) through the Operator API (see `identity-provider/docs/operator-runbook.md`) and export its one-time management secret:
   ```bash
   export ACME_MANAGEMENT_SECRET="<one-time-secret-from-onboard>"
   ```

## Quickstart

1. Provision Acme's `acme-portal` client, roles (`orders:read`, `portal:admin`), and demo users (`alice`, `admin`) via the Tenant API:
   ```bash
   chmod +x setup.sh
   ./setup.sh
   ```
   `setup.sh` is safe to re-run (rotates the client secret on `409` and skips existing users/roles) and writes credentials to a gitignored `.env` file without printing secrets.

2. Start the Orders Resource Server on `http://localhost:8082` (Terminal 1):
   ```bash
   set -a && source .env && set +a
   ./mvnw -pl orders-api spring-boot:run
   ```

3. Start the portal on `http://localhost:8081` (Terminal 2):
   ```bash
   set -a && source .env && set +a
   ./mvnw -pl portal spring-boot:run
   ```

4. Open `http://localhost:8081`:
   - Click **Sign in** → you land on `identity-provider`'s unbranded **Acme Corp** login page.
   - Sign in as `alice` (`TempAlicePass1!`) → complete the forced password change → view `/me` to see your identity claims and `orders:read` role (mapped from the validated access token).
   - Open **Orders** (`/orders`) → `portal` forwards `alice`'s access token to `orders-api` (`:8082`), which validates `iss` + `azp=acme-portal` (ADR-0011) + `ROLE_orders:read` and returns sample Acme orders. Visiting `/admin/users` as `alice` returns `403 Forbidden`.
   - Click **Sign out** → RP-initiated OIDC logout ends the session and returns cleanly to `http://localhost:8081/` (backed by `postLogoutRedirectUris`, added to `identity-provider` in [#96](https://github.com/ffetih/identity-provider/pull/96) after PR 1 surfaced the missing field).
   - Sign in as `admin` (`TempAdminPass1!`) → open **Manage users** (`/admin/users`) to list users, create new users with temporary passwords, and assign/remove roles through the `identity-provider` Tenant API (`acme-management` `client_credentials`).

> **Deployment note:** In a real tenant deployment, the user-facing web application and the backend service holding `ACME_MANAGEMENT_SECRET` would typically be separate services; they share one app here to keep the local demo simple.

## Formatting & Tests

```bash
./mvnw spotless:apply
./mvnw verify
```
