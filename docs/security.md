# Authentication and authorization

The default profile keeps the legacy local demo. The `secure` profile enforces authorization on the REST API and WebSocket connections. Compose starts with `postgres,secure`. Supply a Base64-encoded secret containing at least 32 random bytes through `EVENTFLOW_JWT_SECRET`. Set `EVENTFLOW_ADMIN_EMAIL` and `EVENTFLOW_ADMIN_PASSWORD` together to bootstrap the first administrator. Keep the resulting configuration in the environment or a local ignored `.env` file.

## Roles and ownership

| Role | Access |
| --- | --- |
| `PUBLISHER` | Browse topics. Create topics and publish to or deactivate topics the account owns. |
| `SUBSCRIBER` | Browse topics, register a subscriber using the account email, manage that subscriber's subscriptions, open its socket, and acknowledge its messages. |
| `ADMIN` | Manage any topic or subscriber's subscription and acknowledgement operations. Inspect and retry dead-letter deliveries and read enabled operational endpoints. |

Registration accepts publisher and subscriber roles. Accounts are keyed by normalized email. Passwords are hashed with BCrypt. The PostgreSQL profile stores account identities, topic owners and refresh grants across restarts. Topics created before enabling the secure profile have no owner and require an administrator to manage them.

## HTTP and WebSocket flow

```mermaid
sequenceDiagram
    participant C as Client
    participant A as EventFlow
    participant DB as Account and grant store
    C->>A: Register or log in
    A->>DB: Verify BCrypt and store refresh digest
    A-->>C: Short-lived JWT and opaque refresh token
    C->>A: Bearer JWT and protected action
    A-->>C: Resource if role and ownership permit
    C->>A: Request socket ticket
    A-->>C: One-use 30-second ticket
    C->>A: Upgrade WebSocket with ticket
    A-->>C: Socket bound to ticket identity
    C->>A: Rotate refresh token
    A->>DB: Replace grant in one operation
    A-->>C: New access and refresh tokens
```

1. Send `POST /api/auth/register` with email, password and role, then send `POST /api/auth/login` with the credentials.
2. Send `Authorization: Bearer <accessToken>` on protected REST requests.
3. In the subscriber account, register `POST /api/subscribers` with the account email. Request `POST /api/auth/socket-ticket` and connect to `/ws/messages?ticket=<ticket>`. The handshake derives the subscriber identity from the consumed ticket.
4. Send the current refresh token as `{"refreshToken":"..."}` to `POST /api/auth/refresh` once. Replace it with the response token. Send it to `POST /api/auth/logout` to revoke that grant.

Access tokens expire after 15 minutes by default. Logout revokes the submitted refresh grant, while access tokens remain valid until their expiry. WebSocket tickets authorize the handshake and existing sockets retain their identity until disconnect. Tokens and tickets should travel over HTTPS and WSS outside localhost. Configure exact origins with `EVENTFLOW_AUTH_ALLOWED_ORIGINS` for cross-origin REST and WebSocket access. Per-IP credential and API budgets are configurable through `eventflow.auth.*-requests-per-minute`.
