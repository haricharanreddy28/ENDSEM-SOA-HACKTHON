# Contributing

## Module ownership

Each team member owns one or more services and reviews changes to them.
Fill in the names before the evaluation.

| Area | Packages / folders | Owner |
|---|---|---|
| Service discovery, Config Server, API Gateway | `eureka`, `config`, `gateway`, `config-repo/` | _team member_ |
| Auth Service and security | `auth`, `common/security` | _team member_ |
| Election Service | `election` | _team member_ |
| Voting Service | `voting` | _team member_ |
| Result Service | `result` | _team member_ |
| Tests, scripts, Postman, docs | `src/test`, `scripts`, `postman`, `README.md` | _team member_ |

## Branches

* `main` always builds and passes `mvn test`.
* Work on a branch per feature or fix: `feature/<service>-<short-name>` or `fix/<short-name>`,
  for example `feature/election-candidates`.
* Open a pull request into `main`; at least one other member reviews it.
* Resolve conflicts on your branch (`git pull --rebase origin main`), re-run `mvn test`, then merge.

## Commits

* One logical change per commit, written in the imperative: `Add candidate CRUD endpoints`.
* Prefix with the area when useful: `election: validate status transitions`.
* Never commit secrets: `local-dev.properties` is git-ignored; use `local-dev.properties.example` as the template.

## Before pushing

```bash
mvn test
```
With the services running, `scripts/demo.sh` should report `Failed: 0`.
