# Authentication API

## Overview

EscapeHub uses **stateless Spring Security** with **database-backed Bearer tokens** (`auth_sessions` table) and **BCrypt** password hashing.

- Passwords are never stored or returned in plaintext (`BCryptPasswordEncoder`).
- On registration or login, the backend generates a cryptographically random 256-bit token, returns the raw token once to the client, and stores only its **SHA-256 hash** in `auth_sessions`.
- Clients authenticate protected requests by sending:

```http
Authorization: Bearer <accessToken>
```

- User identity is derived exclusively from the authenticated Spring Security context; client-provided user IDs cannot impersonate another user.
- Default session lifetime is 168 hours (7 days), configurable via `app.auth.session-ttl-hours`.

## Public vs. Protected Endpoints

**Public (no authentication required):**
- `GET /api/v1/health`
- `GET /api/v1/missions`
- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`
- `OPTIONS /**` (CORS preflight)

**Protected:**
- All other `/api/v1/**` endpoints require a valid Bearer token (or `X-Dev-User-Id` exclusively in the `dev` profile).
- Unauthenticated requests receive `401 Unauthorized` with body `{"message":"Authentication is required."}`.

## Endpoints

### 1. Register

`POST /api/v1/auth/register`

Creates a new `PLAYER` account and opens an authenticated session.

**Request body:**
```json
{
  "username": "detective_1",
  "email": "detective@example.com",
  "password": "StrongPassword123!",
  "displayName": "Sherlock Holmes"
}
```

**Validation rules:**
- `username`: required, 3–50 characters, letters/digits/`_`/`.`/`-` only, unique (case-insensitive).
- `email`: required, valid email format, max 255 characters, normalized to lowercase, unique (case-insensitive).
- `password`: required, 8–100 characters.
- `displayName`: required, 2–100 characters.

**Response `201 Created`:**
```json
{
  "accessToken": "<raw-bearer-token>",
  "tokenType": "Bearer",
  "expiresAt": "2026-12-12T01:00:00Z",
  "user": {
    "id": "<UUID>",
    "username": "detective_1",
    "email": "detective@example.com",
    "displayName": "Sherlock Holmes",
    "role": "PLAYER",
    "createdAt": "2026-12-05T01:00:00Z"
  }
}
```

**Errors (`{"message": "..."}`):**
| Status | When |
|---|---|
| `400` | Validation failed or malformed JSON body |
| `409` | Username or email is already registered |

---

### 2. Login

`POST /api/v1/auth/login`

Authenticates an existing user using either `username` or `email` in the `identifier` field and issues a new Bearer token.

**Request body:**
```json
{
  "identifier": "detective@example.com",
  "password": "StrongPassword123!"
}
```

**Response `200 OK`:** Same `AuthResponse` payload as `/register`.

**Errors (`{"message": "..."}`):**
| Status | When |
|---|---|
| `400` | Missing/invalid fields or malformed JSON body |
| `401` | Invalid username/email or password |

---

### 3. Get Current User

`GET /api/v1/auth/me`

Requires `Authorization: Bearer <accessToken>`. Returns the profile of the currently authenticated user.

**Response `200 OK`:**
```json
{
  "id": "<UUID>",
  "username": "detective_1",
  "email": "detective@example.com",
  "displayName": "Sherlock Holmes",
  "role": "PLAYER",
  "createdAt": "2026-12-05T01:00:00Z"
}
```

**Errors:**
| Status | When |
|---|---|
| `401` | Missing, invalid, expired, or revoked token |

---

### 4. Logout

`POST /api/v1/auth/logout`

Requires `Authorization: Bearer <accessToken>`. Revokes the current `auth_sessions` record immediately so subsequent requests using the same token are rejected with `401 Unauthorized`.

**Response:** `204 No Content`

**Errors:**
| Status | When |
|---|---|
| `401` | Missing, invalid, expired, or already revoked token |

---

## Development Profile Compatibility (`X-Dev-User-Id`)

- `DevelopmentCurrentUserFilter` is registered **only** under `@Profile("dev")`.
- Outside `dev`, `X-Dev-User-Id` is completely ignored and cannot authenticate requests.
- Inside `dev`, `X-Dev-User-Id` is accepted only when no `Authorization` header or authenticated principal is present; a valid `Bearer` token always takes precedence.
- An invalid UUID in `X-Dev-User-Id` returns `400 Bad Request`.