# Shared browser sessions

The gateway and WebUI can enable this overlay with `NOXT_SESSION_ENABLED=true`.
Both use the existing PostgreSQL connection settings and separate cookie names.
The session tables live in the pgconfig schema. Startup creates them under a
transaction-scoped advisory lock. The database user must have DDL rights in
that schema. Each instance has a maximum of two session connections and no
minimum idle connections. Cookies are Secure, HttpOnly and SameSite=Lax.
For HTTP-only local development set `NOXT_SESSION_SECURE=false` explicitly.

The overlay is loaded only into the gateway and WebUI images. Existing
in-memory sessions are not migrated, so users must sign in again after rollout.
Verify an OIDC login and navigation across multiple instances, including logout
and expiry, against the deployed service.
