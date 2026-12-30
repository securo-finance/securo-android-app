# Security Policy

## Supported versions

Only the latest released version of the app receives security updates.

## Reporting a vulnerability

**Please do not open a public GitHub issue for security vulnerabilities.**

Report privately, either:

- by email to **info@usesecuro.com**, or
- through a **GitHub private security advisory** on this repository
  (Security → Advisories → *Report a vulnerability*).

Please include:

- a description of the vulnerability and its potential impact,
- clear steps to reproduce it,
- the app version, device model and Android version,
- and a suggested fix, if you have one.

### What to expect

- **Acknowledgement within 48 hours.**
- A **status update within 7 days.**
- We will coordinate a fix and public disclosure with you.

## The app's security model

This is a client for a [Securo](https://github.com/securo-finance/securo) server, the hosted one or
one you run yourself. It is designed so that a lost or stolen phone, a hostile network, or a
compromised server exposes as little as possible.

- **Transport** — HTTPS only. TLS trust mirrors Immich: the platform trust store
  (system + user CAs), an optional client certificate from KeyChain or PKCS12,
  and **no certificate pinning**. TLS verification is never bypassed in release
  builds (any bypass lives only in debug builds).
- **Data at rest** — the local cache is a **SQLCipher** database encrypted with a
  32-byte random key wrapped by an Android Keystore key. The session token lives
  in a Keystore-wrapped vault; preferences and the server config are stored in a
  Tink-encrypted DataStore. Files kept for later are encrypted with Tink
  streaming AEAD.
- **Device protection** — `FLAG_SECURE` screen protection (user-toggleable),
  a tapjacking guard (`filterTouchesWhenObscured`), `allowBackup=false` and
  data-extraction rules that exclude app data from cloud backup and
  device-to-device transfer.
- **Step-up auth** — sensitive actions (changing the server, password or export,
  allowing screenshots) require a biometric / device-credential confirmation.
  Optional fingerprint sign-in seals credentials with a Keystore key that
  requires authentication for every use.
- **Hardening** — server-provided text is sanitized before display, responses
  are size-capped, downloads are bounded, the session token is sent only to the
  configured server's host, and remote images load only over HTTPS.

The app follows the OWASP MASVS/MASTG guidance and the Mobile Top 10.

### Reporting server-side issues

Vulnerabilities in the **Securo server** itself should be reported to the
upstream project: <https://github.com/securo-finance/securo>.
