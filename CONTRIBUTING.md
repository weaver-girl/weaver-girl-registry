# Contributing

## Before you open a PR

- Backend: `cd backend && ./mvnw -q verify` (unit tests cover the verifier and semver logic).
- Frontend: `cd frontend && npm ci && npx tsc -b && npx eslint . && npm run build`.
- A change that touches a loader rule in `PluginVerifier` should add or update a test in
  `PluginVerifierTest`, naming the loader class the rule mirrors.

## Ground rules

- **The verifier mirrors the loader, not the other way round.** When the agent's loader changes,
  open an issue here; do not loosen a check without a matching loader change.
- **Versions are immutable.** Nothing in this repository may overwrite a published version or its
  artifact; new behaviour means a new version.
- **No secrets in the repository.** CI tokens, `GITHUB_TOKEN` and the JWT secret come from the
  environment.
- Keep the console's visual language: paper ground, near-black ink, one ochre signal colour
  (see `frontend/src/index.css`).

## Commit messages

Conventional-ish, imperative, one line under 72 characters plus an optional body that says why.
