# Changelog

## v0.1.0 (2026-12-12)

The first release: a tenant application for [identity-provider](https://github.com/ffetih/identity-provider)
that uses only its public contracts (OpenID Connect discovery and the Tenant API). A screen-by-screen
walkthrough is on the identity-provider site:
[Example tenant application: acme-portal](https://ffetih.github.io/identity-provider/reference/example-tenant-app.html).

Java 25, Spring Boot 4.2. Runs against identity-provider on Docker Compose or on its k3d cluster.

### portal (`:8083`)

- Sign-in with OpenID Connect (authorization code) in the tenant's realm, and RP-initiated logout
  back to the portal (#1, #2).
- **Who am I** (`/me`): the claims, and the roles read from the access token at sign-in. The
  tenant's own roles are listed apart from the engine's built-in ones (`default-roles-acme`,
  `offline_access`, `uma_authorization`), which identity-provider reserves (#10).
- **Orders** (`/orders`, role `orders:read`): calls `orders-api` with the signed-in user's access
  token (#4).
- **Manage users** (`/admin/users`, role `portal:admin`): lists users and their roles, creates users
  with a temporary password and assigns or removes roles, through the Tenant API with the
  `tenant-management` client's credentials (#3).
- Its own 403 page instead of the Whitelabel page: it names the refused path and links to Who am I
  (#9).
- HTTP/1.1 clients for the token endpoint and the Tenant API, which plain-HTTP Traefik needs (#5).

### orders-api (`:8082`)

- A resource server that accepts a token only with the realm's issuer, `azp=acme-portal`
  (identity-provider's ADR-0011) and the role `orders:read` (#4).

### setup.sh

- Provisions the `acme-portal` client, the roles `orders:read` and `portal:admin`, and the users
  `alice` and `admin` through the Tenant API; safe to re-run, writes `.env` without printing secrets
  (#1–#3).
- Defaults to the portal on `8083` (`8081` is the k3d cluster's operator door) and URL-encodes the
  client secret (#7).

### Repository

- README for Docker Compose or the k3d cluster (#7).
- LF line endings everywhere, CRLF for `.cmd` (#6).
- CI: `./mvnw verify` on Java 25 with a read-only token, a timeout and cancelled stale runs (#8).

### Known limits

- The facade's audit trail names the `tenant-management` client for every change made on Manage
  users, not the person signed in. The portal doesn't write its own audit line yet.
- The page that holds the management secret and the user-facing pages share one application, to
  keep the demo small.
