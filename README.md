# CivicVote – Tamper-Resistant Digital Election System (PS019)

CivicVote is a Spring Boot / Spring Cloud microservice system for running elections:
administrators create elections and candidates and register voters, voters cast one
vote per election, and results are tallied from the recorded votes.

## Architecture

```
          Web frontend :3000 / Postman
                           │  (CORS, JWT)
                           ▼
                 ┌───────────────────┐        ┌────────────────────┐
                 │ API Gateway :8000 │───────▶│ Eureka Server :8761│◀── every service registers
                 └───────────────────┘        └────────────────────┘
        /auth/**   /elections/**   /votes/**   /results/**
           │             │              │             │
           ▼             ▼              ▼             ▼
     ┌──────────┐  ┌────────────┐  ┌──────────┐  ┌──────────┐      ┌─────────────────────┐
     │ Auth     │  │ Election   │◀─│ Voting   │  │ Result   │      │ Config Server :8888 │
     │ :8080    │  │ :8081      │◀─┼──────────┼──│ :8083    │      │ (config-repo/)      │
     └────┬─────┘  └─────┬──────┘  └──┬───┬───┘  └────┬─────┘      └─────────────────────┘
          │              │            │   │           │                all services load
     civicvote_auth  civicvote_   civicvote_ Redis  civicvote_         their settings here
                     election     voting   (cache)   result
```

| Service | Port | Profile | Responsibility | Database |
|---|---|---|---|---|
| Eureka Server | 8761 | `eureka` | Service registry | – |
| Config Server | 8888 | `config` | Centralized configuration (`src/main/resources/config-repo/`) | – |
| API Gateway | 8000 | `gateway` | Single entry point, routing, load balancing, JWT check, CORS | – |
| Auth Service | 8080 | `auth` | Login, JWT issuing, voter account management | `civicvote_auth` |
| Election Service | 8081 | `election` | Elections and their candidates | `civicvote_election` |
| Voting Service | 8082 | `voting` | Casting and counting votes (Redis cache) | `civicvote_voting` |
| Result Service | 8083 | `result` | Tallying and publishing results | `civicvote_result` |

Each business service owns its database and talks to the others only over REST,
through Eureka (`@LoadBalanced RestTemplate`), forwarding the caller's JWT:

* **Voting → Election**: a vote is accepted only if the election exists, is `OPEN`, and the candidate is standing.
* **Result → Election + Voting**: results are tallied only for a `CLOSED` election; candidate names come from Election, counts from Voting.

## Evaluation rubric coverage

| # | Rubric | Where it is implemented |
|---|---|---|
| 1 | Microservices Design and Service Discovery | 7 services; Eureka server + clients; Spring Cloud Config Server; health checks; fixed instance IP; JSON 503 when a dependency is down |
| 2 | REST API Development and HTTP Methods | GET/POST/PUT/DELETE on elections, candidates, voters and results; Bean Validation (`@Valid`); 200/201 (+`Location`)/204/400/401/403/404/405/409/415/503; one standard error format |
| 3 | Security Implementation | Spring Security on every service (stateless JWT filter, URL rules + `@PreAuthorize`), WebFlux security on the gateway, ADMIN/VOTER roles, PBKDF2 password encoder, CORS |
| 4 | Database Integration and CRUD | Spring Data JPA entities and repositories in all four services; `Election 1─* Candidate` and `Account 1─* eligible elections` relationships; derived + `@Query` methods (fetch joins); `@Transactional` service layer |
| 5 | Team Coordination and Code Management | Git repository; see [CONTRIBUTING.md](CONTRIBUTING.md) for the branch and commit workflow |

## REST API

All requests go through the gateway: `http://localhost:8000`. Every endpoint except
login and health needs `Authorization: Bearer <token>`.

### Auth Service
| Method | Path | Role | Result |
|---|---|---|---|
| POST | `/auth/login` | public | 200 token · 400 · 401 |
| GET | `/auth/validate` | any | 200 claims of your token |
| POST | `/auth/admins` | ADMIN | 201 another administrator · 400 · 409 |
| POST | `/auth/voters` | ADMIN | 201 + Location · 400 · 409 |
| GET | `/auth/voters?electionId=` | ADMIN | 200 list (optional filter) |
| GET | `/auth/voters/{voterId}` | ADMIN | 200 · 404 |
| PUT | `/auth/voters/{voterId}` | ADMIN | 200 (eligibility, enabled, password) |
| DELETE | `/auth/voters/{voterId}` | ADMIN | 204 · 404 |

### Election Service
| Method | Path | Role | Result |
|---|---|---|---|
| GET | `/elections?status=` | any | 200 list with candidates |
| GET | `/elections/{id}` | any | 200 · 404 |
| POST | `/elections` | ADMIN | 201 (starts `PENDING`, optional candidates) · 400 · 409 |
| PUT | `/elections/{id}` | ADMIN | 200 · 409 (lifecycle `PENDING → OPEN → CLOSED`) |
| DELETE | `/elections/{id}` | ADMIN | 204 (only `PENDING`) · 409 |
| GET | `/elections/{id}/candidates` | any | 200 |
| POST | `/elections/{id}/candidates` | ADMIN | 201 · 409 (only while `PENDING`) |
| PUT | `/elections/{id}/candidates/{candidateId}` | ADMIN | 200 |
| DELETE | `/elections/{id}/candidates/{candidateId}` | ADMIN | 204 |

### Voting Service
| Method | Path | Role | Result |
|---|---|---|---|
| POST | `/votes` | VOTER | 201 (SHA-256 vote hash) · 400 · 403 · 404 · 409 · 503 |
| GET | `/votes/{voteId}` | owner or ADMIN | 200 · 403 · 404 |
| GET | `/votes/voter/{voterId}` | owner or ADMIN | 200 · 403 |
| GET | `/votes/election/{id}` | ADMIN | 200 (Redis cached) |
| GET | `/votes/election/{id}/tally` | ADMIN | 200 `{"CAND-A": 2, ...}` |

Votes are append-only by design: there is no PUT or DELETE, so a recorded ballot cannot be altered.

### Result Service
| Method | Path | Role | Result |
|---|---|---|---|
| GET | `/results`, `/results/{id}`, `/results/election/{id}` | any | 200 · 404 |
| POST | `/results/election/{id}/tally` | ADMIN | 201 (election must be `CLOSED`, one row per candidate) · 409 · 503 |
| POST | `/results` | ADMIN | 201 manual entry |
| PUT | `/results/{id}` | ADMIN | 200 correction (certificate kept) |
| DELETE | `/results/{id}` | ADMIN | 204 |
| DELETE | `/results/election/{id}` | ADMIN | 204 withdraw an election's results |

### Error format
```json
{ "timestamp": "2026-11-28T13:00:01Z", "status": 400, "error": "validation failed",
  "path": "/elections", "fields": { "electionDate": "electionDate must use the yyyy-MM-dd format" } }
```

## Security

* **Authentication:** `POST /auth/login` checks the PBKDF2-HMAC-SHA256 password hash and returns an HS256 JWT
  (issuer `civicvote-auth`, audience `civicvote-api`, 1 hour, role, and for voters the eligible election IDs).
* **Gateway:** `JwtAuthenticationFilter` verifies the token before routing; Spring Security (WebFlux) handles CORS.
* **Services:** Spring Security `SecurityFilterChain` (`common/security/ServletSecurityConfig`) with a stateless
  `JwtTokenFilter`, role rules per URL and `@PreAuthorize` on controller methods; 401/403 are returned as JSON.
* **Roles:** ADMIN manages elections, candidates, voters and results; VOTER votes and reads.
* **CORS:** allowed origins set by `app.cors.allowed-origins` (default `localhost:3000`, `4200`, `5173`).

## Running locally

Prerequisites: Java 17+, Maven 3.8+, PostgreSQL 14 on `localhost:5432`, Redis on `localhost:6379`.
(Skip all of this and use [Docker Compose](#running-with-docker-compose) instead if you don't
want to install Java/Postgres/Redis locally.)

1. Create the databases:
   ```bash
   psql -U postgres -f sql/init-databases.sql
   ```
2. Create `local-dev.properties` from the example and fill in a random `JWT_SECRET` (32+ bytes),
   the database password and a bootstrap admin password (20+ characters):
   ```bash
   cp local-dev.properties.example local-dev.properties
   ```
   Every service reads this git-ignored file, so no environment variables are needed.
3. Start everything (Eureka → Config → services → Gateway):
   ```bash
   scripts/start-all.sh
   ```
   Or in Spring Tools / Eclipse: import the project, then **Run → "0 - Start All CivicVote Services"**.
4. Open the web frontend at **http://localhost:3000** (started by `start-all.sh`).
5. Stop: `scripts/stop-all.sh`

## Running with Docker Compose

No local Java, Maven, PostgreSQL or Redis installation needed — only Docker.

```bash
docker compose up --build -d
```

This builds one shared image for the six Spring Boot services (parameterized per
container by `MAIN_CLASS` / `SPRING_PROFILES_ACTIVE` in `docker-compose.yml`) plus
a Postgres container (seeded from `sql/init-databases.sql`), a Redis container, and
an nginx container serving `frontend/`. Services start in dependency order
(`postgres`/`redis` → `eureka` → `config` → `auth`/`election`/`voting`/`result` →
`gateway` → `frontend`), each gated by its `/actuator/health` check.

* Web frontend: **http://localhost:3000**
* API Gateway: **http://localhost:8000**
* Eureka dashboard: **http://localhost:8761**
* Postgres is exposed on host port **5433** (container-internal port stays 5432,
  so services talk to each other over the Compose network) to avoid clashing with
  a Postgres already installed on the host.

Override secrets with a `.env` file (`JWT_SECRET`, `DB_PASSWORD`,
`AUTH_BOOTSTRAP_ADMIN_ID`, `AUTH_BOOTSTRAP_ADMIN_PASSWORD`) — otherwise the same
development defaults from `local-dev.properties.example` are used.

Stop everything: `docker compose down` (add `-v` to also delete the Postgres volume).

## Deploying to the cloud (Render + Vercel)

`render.yaml` is a [Render Blueprint](https://render.com/docs/blueprint-spec) that deploys the
whole backend for free: the six services (from the same shared Dockerfile), a free Postgres
instance (all four services share its one database — only one free Postgres database is allowed
per Render workspace), and a free Redis (Key Value) instance.

1. Push this repo to GitHub, then on [Render](https://dashboard.render.com), **New → Blueprint**,
   point it at the repo. Render reads `render.yaml` and creates every service automatically.
2. Open the already-hosted frontend at https://hackthon-mu-tan.vercel.app and add
   `?api=https://civicvote-gateway.onrender.com` to the URL once (see "Hosted frontend (Vercel)"
   above) — no separate Vercel deployment needed, `render.yaml`'s CORS config already allows
   that origin.

**Why the config looks different from `docker-compose.yml`:** Render's *free* web services can't
receive traffic from each other over its private network (only paid plans support that), which
breaks normal Eureka-resolved (`lb://`) routing between services. `render.yaml` works around this
by routing the gateway and the Voting/Result services' peer calls over each service's public
`https://*.onrender.com` URL instead (see `config-repo/api-gateway-render.properties` and
`config-repo/application-render.properties`, active only via the extra `render` Spring profile).
Eureka registration itself is unaffected (it's just an outbound call to Eureka's public URL), so
the Eureka dashboard at `https://civicvote-eureka.onrender.com` still shows all services registered.

Free-tier caveat: Render's free web services spin down after 15 minutes of inactivity and take
30-50s to restart on the next request — open each `/actuator/health` URL a minute before a demo
to warm everything up.

## Web frontend

`frontend/` is a plain HTML/CSS/JavaScript single-page app (no build step) that talks only to the
API Gateway, so every request goes through CORS, the gateway's JWT check and Spring Security.

* **Admin:** dashboard with live stats, election cards (create with candidates, add/remove candidates,
  open, close, delete, tally), voter management with search, and results with winner/tie detection and charts.
* **Voter:** ballot with selectable candidate cards and a confirmation step, "you voted" status, SHA-256
  vote receipts, and published results.
* **API log** (bottom-left button): every call's method, path and HTTP status, useful during a demo.
* Responsive layout for laptops and phones.

### Demo accounts

`scripts/seed-demo.sh` (run once the services are up, run again to reset) creates public test users
and a ready-made demo: one finished election with published results and one open election to vote in.
The sign-in page has one-click buttons for them:

| Account | Password | Role |
|---|---|---|
| `demo.admin` | `DemoAdmin-2026` | ADMIN |
| `demo.voter1`, `demo.voter2`, `demo.voter3` | `DemoVoter-2026` | VOTER |

These passwords are intentionally public and separate from the real administrator in
`local-dev.properties`. Remove them for any real use (`DELETE /auth/voters/{id}`).

To serve it on its own: `python3 -m http.server 3000 --directory frontend` and open http://localhost:3000
(or `docker compose up frontend` — see above).

### Hosted frontend (Vercel)

The frontend is also deployed as static files at https://hackthon-mu-tan.vercel.app (`vercel.json`
redirects `/` to `/frontend/index.html`). By default it points at `http://localhost:8000`, so the
backend services still need to be running on **the computer opening the page** (the browser may ask
to allow access to the local network the first time; choose **Allow**) — unless you've deployed the
backend to Render (see above), in which case add `?api=https://civicvote-gateway.onrender.com` to
the hosted URL once; it's remembered in the browser from then on, and the Vercel origin is already
allowed by `render.yaml`'s CORS configuration. Either way the frontend is the same code.

## Testing and demonstration

```bash
mvn test
```

* **Unit tests** (`*ServiceTest`, `JwtSupportTest`, `JwtTokenFilterTest`, `GatewayJwtFilterTest`): business rules with mocked dependencies.
* **Integration tests** (`*ApiIntegrationTest`): each service started with Spring Security and an in-memory H2 database, called over HTTP with MockMvc.
* **Repository tests** (`*RepositoryTest`): JPA mappings, relationships, cascades and query methods on H2.
* **Client tests** (`ElectionClientTest`, `ResultClientsTest`): service-to-service HTTP contracts.

With the services running:

* `scripts/demo.sh` – 61-step end-to-end run through the gateway (every method, rule and error case).
* `scripts/jwt-demo.sh` – step-by-step JWT, role and CORS demonstration.
* `scripts/rubric-report.sh` – evidence for every rubric row (registry, config, API run, schema, tests, git history).
* `postman/CivicVote.postman_collection.json` – 52 requests with automatic checks; set `adminId` and `adminPassword` in the collection variables, then **Run collection**.
