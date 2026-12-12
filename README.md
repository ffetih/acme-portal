# acme-portal

Demo B2B tenant consumer application built against [`identity-provider`](https://github.com/ffetih/identity-provider) using **only** its public contracts (OIDC discovery + Tenant Management API).

A screen-by-screen walkthrough, with what each screen shows about the facade: [Example tenant application: acme-portal](https://ffetih.github.io/identity-provider/reference/example-tenant-app.html). Changes: [CHANGELOG.md](CHANGELOG.md).

## Prerequisites

1. A running `identity-provider`, either of the two:
   - **Docker Compose** (its [Run locally](https://github.com/ffetih/identity-provider#run-locally)): Keycloak on `http://localhost:8180`, the facade on `http://localhost:8080`. This repository's defaults point there.
   - **The k3d cluster** ([deploy/README.md](https://github.com/ffetih/identity-provider/blob/main/deploy/README.md)): tenants reach both through the public door, so point everything at it before running `setup.sh`:
     ```bash
     export ACME_ISSUER_URI=http://id.localtest.me:8080/realms/acme
     export IDENTITY_PROVIDER_URL=http://id.localtest.me:8080
     ```
     `setup.sh` writes both into `.env`, so the apps pick them up too. Their HTTP clients speak HTTP/1.1, which plain-HTTP Traefik needs (#5).
2. Tenant `acme` (`Acme Corp`) onboarded through the Operator API ([Operator Runbook](https://ffetih.github.io/identity-provider/operations/operator-runbook.html)), and its management secret exported:
   ```bash
   export ACME_MANAGEMENT_SECRET='<one-time-secret-from-onboard>'
   ```
   The secret is shown once. Lost, or rotated by someone else? Rotate it again ([Daily Access, tokens](https://ffetih.github.io/identity-provider/operations/daily-access.html#section-3-tokens)) and re-run `setup.sh`: the old one stops working at once, and so does the portal's `/admin/users` page until `.env` has the new one.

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

3. Start the portal on `http://localhost:8083` (Terminal 2; not 8081, which the k3d operator door uses):
   ```bash
   set -a && source .env && set +a
   ./mvnw -pl portal spring-boot:run
   ```

4. Open `http://localhost:8083`:
   - Click **Sign in** → you land on `identity-provider`'s unbranded **Acme Corp** login page.
   - Sign in as `alice` (`TempAlicePass1!`) → complete the forced password change → view `/me` to see your identity claims and `orders:read` role (mapped from the validated access token).
   - Open **Orders** (`/orders`) → `portal` forwards `alice`'s access token to `orders-api` (`:8082`), which validates `iss` + `azp=acme-portal` (ADR-0011) + `ROLE_orders:read` and returns sample Acme orders. Visiting `/admin/users` as `alice` returns `403 Forbidden`, on the portal's own page that points to **Who am I** for her current roles.
   - Click **Sign out** → RP-initiated OIDC logout ends the session and returns cleanly to `http://localhost:8083/` (backed by `postLogoutRedirectUris`, added to `identity-provider` in [#96](https://github.com/ffetih/identity-provider/pull/96) after PR 1 surfaced the missing field).
   - Sign in as `admin` (`TempAdminPass1!`) → open **Manage users** (`/admin/users`) to list users, create new users with temporary passwords, and assign/remove roles through the `identity-provider` Tenant API (`acme-management` `client_credentials`).

> **Deployment note:** In a real tenant deployment, the user-facing web application and the backend service holding `ACME_MANAGEMENT_SECRET` would typically be separate services; they share one app here to keep the local demo simple.

## Formatting & Tests

```bash
./mvnw spotless:apply
./mvnw verify
```
