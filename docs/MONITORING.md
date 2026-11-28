# Monitoring and logging strategy

## 1. What exists today in the repository

- Health endpoint: `/actuator/health` (liveness and readiness) on internal port 8081.
- Metrics endpoint: `/actuator/metrics` on port 8081 (JVM, HTTP requests, connection pool).
- Docker health check, `restart: unless-stopped`, and log rotation (10 MB x 5 files).
- One line per security event in the log: `event=login_success`,
  `event=login_failed ip=<address>`, `event=register_success`,
  `event=register_rejected reason=duplicate_email`.
- All logs go to stdout with ISO timestamps, so `docker compose logs` shows them.

Everything below that says "planned" is the strategy to add next.

## 2. Metrics to track

| Group | Metric | Source | Why |
|---|---|---|---|
| Availability | health status, uptime | /actuator/health, external uptime check | is the app up |
| Traffic | requests per minute | http.server.requests | load and unusual spikes |
| Errors | share of 5xx responses | http.server.requests (status tag) | broken code or database |
| Latency | p95 and p99 response time | http.server.requests | slow pages hurt users |
| JVM | heap used, GC pause time | jvm.memory.used, jvm.gc.pause | memory leaks, tuning |
| CPU | process CPU usage | process.cpu.usage | saturation |
| Database | active connections, pool wait time | hikaricp.connections.* | pool exhaustion |
| Storage | free space on the `/data` volume | host disk monitor | H2 file growth, a full disk stops writes |
| Security | failed logins per IP per 5 minutes | log events | brute force |
| Product | registrations, workouts logged, friend requests per day | planned counters or SQL counts | is the product used |

Planned: add `micrometer-registry-prometheus`, scrape `:8081/actuator/prometheus`
with Prometheus, and chart in Grafana.

## 3. Events to log

| Level | Event | Notes |
|---|---|---|
| INFO | app start and stop, migrations applied | proves which version is running |
| INFO | login success, registration success | no emails or passwords |
| WARN | login failed (with client IP), registration rejected | brute force detection |
| WARN | request rejected for bad input (400), unknown resource (404) when frequent | misuse or a client bug |
| ERROR | any unhandled exception with stack trace | the first place to look |
| ERROR | database errors, migration failure | app should fail to start on migration failure |
| Never | passwords, password hashes, session ids, full request bodies | privacy and security |

Rules: one event per line, `key=value` pairs, no personal data beyond what is
needed (IP address only for failed logins). Keep 30 days. Planned: ship logs
to a central place (Loki or a cloud log service) so they survive the server.

## 4. Detecting failures

| Alert | Condition | Severity | Channel |
|---|---|---|---|
| App down | external uptime check fails twice in a row (2 minutes) or health is not UP | Critical | phone call or push |
| High error rate | 5xx above 5% for 5 minutes | High | chat and email |
| Slow responses | p95 above 1 second for 10 minutes | Medium | chat |
| Memory pressure | heap above 85% for 10 minutes | Medium | chat |
| Disk filling | `/data` volume above 80% | High | email |
| Brute force | more than 20 failed logins from one IP in 5 minutes | High | chat |
| Restart loop | container restarted 3 times in 10 minutes | Critical | phone call or push |

Start simple: a free external uptime monitor on the public URL, plus a daily
look at `docker compose logs --since 24h | grep -E "ERROR|login_failed"`.

## 5. Responding to failures

1. **Acknowledge.** One person owns the incident and says so in the team chat.
2. **Check health.** `docker compose ps` and `curl localhost:8081/actuator/health` from the server.
3. **Read the logs.** `docker compose logs --since 30m fitly | grep -E "ERROR|WARN"`.
4. **Fix fast.** Typical cases:
   - Container exited or unhealthy: `docker compose restart fitly`, then find the cause in logs.
   - Out of memory: raise `mem_limit`, restart, open a bug about the leak.
   - Disk full: free space, then restore normal operation, then increase the volume.
   - Bad release: roll back to `fitly:previous` (see the deployment guide).
   - Database damaged: stop the app, restore the latest backup, start the app.
   - Attack (many failed logins): block the IP at the proxy or firewall.
5. **Communicate.** Post a short status to the team (and users if public).
6. **Review.** Within 3 days write a short post mortem: timeline, cause, what
   alert should have fired sooner, and one preventive task added to the backlog.
