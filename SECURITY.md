# Security

## Reporting

Report vulnerabilities privately through GitHub Security Advisories on this repository
("Report a vulnerability"). Do not open a public issue for a suspected vulnerability.

## What this service holds

- Plugin jars (public build artifacts, but treat internal jars as confidential);
- Console user password hashes (BCrypt);
- CI token hashes (SHA-256 of the secret; the plaintext is never stored);
- An audit log of who changed what.

## Deployment requirements

- `REGISTRY_JWT_SECRET` must be set (32+ bytes) and not the value in `deploy/docker-compose.yml`;
- `REGISTRY_ADMIN_PASSWORD` must be set and changed after the first login;
- MySQL and Redis must not be reachable from the internet;
- Terminate TLS at the proxy; the service expects `X-Forwarded-For` to be set by it;
- Decide whether `/api/public/**` is internet-facing; block it at the proxy for internal-only use.

## Token model

- A JWT always carries `SCOPE_write`; it is a console session and expires with `REGISTRY_JWT_TTL`;
- A CI token carries `read` or `read,write`, and can be revoked or given an expiry;
- Writes require the role **and** the write scope, so a read-only token cannot change anything.

## Out of scope

The registry does not execute plugin code to verify it. Verification is static: jar structure,
metadata, class names and version fields. A malicious jar can still pass; run plugins through the
isolation GOAT (`weaver-girl-isolation-goat`) and review the source before trusting a plugin.
