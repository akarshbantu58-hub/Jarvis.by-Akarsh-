# JARVIS Universal OAuth 2.0 Setup Guide

JARVIS AI implements a real, native **OAuth 2.0 Authorization Code + PKCE (S256)** and **OpenID Connect** authentication system under `com.example.oauth`. No fake login buttons, simulated accounts, or client secrets are bundled in the APK.

## 1. Redirect URI (Register in Every Provider Console)

```text
jarvisai://oauth/callback
```

Handled by `OAuthRedirectActivity`, which strictly validates the scheme, host, path, and single-use CSRF `state` before exchanging the authorization code.

## 2. Public Client IDs (Optional Build Environment Variables)

Configure only **public** OAuth Client IDs via environment variables when building the APK (never put `client_secret` values in the Android project):

- `OAUTH_GOOGLE_CLIENT_ID` — Google Drive, Gmail, Calendar, Docs, Sheets, Tasks, Contacts
- `OAUTH_MICROSOFT_CLIENT_ID` — Outlook, OneDrive, Calendar, To Do, Teams, Microsoft Graph
- `OAUTH_ASANA_CLIENT_ID` — Asana (PKCE)
- `OAUTH_DISCORD_CLIENT_ID` — Discord (PKCE)
- `OAUTH_GITLAB_CLIENT_ID` — GitLab (OIDC + PKCE)
- `OAUTH_DROPBOX_CLIENT_ID` — Dropbox (PKCE)
- `OAUTH_SPOTIFY_CLIENT_ID` — Spotify (PKCE; Development Mode allows up to 25 allowlisted users until Quota Extension)
- `OAUTH_REDDIT_CLIENT_ID` — Reddit (Installed app code flow; commercial/high-volume use requires API approval/paid plan)
- `OAUTH_X_CLIENT_ID` — X/Twitter (PKCE; read/search requires paid API tiers)

## 3. Confidential Providers (Require a Secure HTTPS Backend Proxy)

The following providers require a `client_secret` during token exchange, so JARVIS refuses to embed secrets in the APK and instead routes exchange/refresh/revoke through your own HTTPS backend:

- **Notion**, **Slack**, **GitHub** (classic OAuth Apps), **Figma**, **Canva**, **LinkedIn**, **Trello (Atlassian 3LO)**

Configure:
- `OAUTH_BACKEND_EXCHANGE_URL` (e.g., `https://your-backend.example.com/oauth/exchange`)
- `OAUTH_BACKEND_REFRESH_URL` (e.g., `https://your-backend.example.com/oauth/refresh`)
- `OAUTH_BACKEND_REVOKE_URL` (e.g., `https://your-backend.example.com/oauth/revoke`)

Your backend should accept JSON `{providerId, code, redirectUri, codeVerifier}` for exchange, attach the server-side `client_secret`, and return the provider's JSON token response.

## 4. Token Security

- Persistent OAuth tokens are encrypted using **Android Keystore AES-256-GCM** (`AndroidKeyStoreTokenCipher`) inside private `SharedPreferences`.
- `jarvis_secure_oauth_tokens.xml` is excluded from Android Auto Backup and device-to-device transfer (`backup_rules.xml`, `data_extraction_rules.xml`).
- Room (`account_connections` table, DB v4) stores **only non-secret metadata** (status, account label/email, granted scopes, timestamps, recovery info).
- Errors and `toString()` methods redact tokens, authorization codes, and secrets.
- Disconnecting always wipes local encrypted credentials immediately and performs best-effort remote revocation where supported.
