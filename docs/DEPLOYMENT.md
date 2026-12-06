# Deployment guide

This guide deploys Fitly to a production-like Linux server using Docker.

## 1. What you need

| Item | Requirement |
|---|---|
| Server | one Linux VM (Ubuntu 22.04 or newer), 1 vCPU, 1 GB RAM minimum, 5 GB disk |
| Software | Docker Engine 24+ with the Compose plugin, git |
| Network | ports 80 and 443 open to the internet. Port 22 for admins only. Ports 8080 and 8081 must NOT be open to the internet |
| Domain | a DNS name pointing at the server (needed for HTTPS) |
| Reverse proxy | Caddy or nginx in front of the app, to provide HTTPS |

Fitly runs as a single instance. Sessions, notifications and the H2 database
file are local to one process, so do not run two copies behind a load balancer.

## 2. Environment variables

| Variable | Production value | Notes |
|---|---|---|
| SPRING_PROFILES_ACTIVE | prod | set in the Dockerfile already |
| FITLY_DB_URL | jdbc:h2:file:/data/fitly | path inside the container, backed by a volume |
| FITLY_DB_USER | sa | |
| FITLY_DB_PASSWORD | a long random value | set before the first start (an H2 file database keeps the password it was created with) |
| FITLY_COOKIE_SECURE | true | session cookie only sent over HTTPS |
| FITLY_FORWARD_HEADERS | framework | needed behind the reverse proxy |
| FITLY_LOG_LEVEL | INFO | DEBUG only while troubleshooting |
| PORT, MANAGEMENT_PORT | 8080, 8081 | defaults are fine |

Put the values in a file named `.env` next to `docker-compose.yml`
(Compose reads it automatically). Never commit it. Example:

```
FITLY_DB_PASSWORD=change-me-to-a-long-random-string
FITLY_COOKIE_SECURE=true
```

Also add `FITLY_FORWARD_HEADERS=framework` to `.env` when using a proxy.

## 3. Database setup

There is nothing to install. The database is an H2 file stored in the Docker
volume `fitly-data` (mounted at `/data`). On first start Flyway creates the
schema (V1, V2) and inserts the 22 workout types (V3). The development seed
data (fake users) is not loaded in production. No manual SQL is needed.

Backups (run daily with cron). Stopping the app briefly guarantees a clean copy:

```
docker compose stop fitly
docker run --rm -v fitly-data:/data -v "$PWD/backups":/backup alpine \
    tar czf /backup/fitly-$(date +%F).tar.gz -C /data .
docker compose start fitly
```

Restore: stop the app, then extract the archive into the volume with the same
`docker run ... tar xzf` pattern, and start the app. Test a restore once
before you need it.

## 4. First deployment

```
git clone https://github.com/paulopsss/social-fitness-app.git
cd social-fitness-app
# create .env as shown above
docker compose up --build -d
docker compose ps            # STATUS should become "healthy"
docker compose logs fitly    # look for "Started FitlyApplication"
```

Because a reverse proxy will serve the public traffic, publish the app only to
the local machine. Change the port line in `docker-compose.yml` to:

```
    ports:
      - "127.0.0.1:8080:8080"
```

## 5. HTTPS with Caddy

Install Caddy, then use this `/etc/caddy/Caddyfile` (replace the domain):

```
fitly.example.com {
    reverse_proxy 127.0.0.1:8080
}
```

Run `sudo systemctl reload caddy`. Caddy gets and renews the certificate
automatically.

## 6. Smoke test after every deploy

1. `curl -I https://fitly.example.com/` returns 200.
2. Register a test account, log a workout, see it in the list, log out.
3. `docker compose exec fitly curl -s localhost:8081/actuator/health` returns `"status":"UP"`.
4. `https://fitly.example.com/h2-console` returns 404.
5. `docker compose logs --tail 50 fitly` shows no ERROR lines.

## 7. Updating and rolling back

Update:

```
git pull
docker tag fitly:latest fitly:previous     # keep the running image for rollback
docker compose build
docker compose up -d
```

Rollback: set `image: fitly:previous` in `docker-compose.yml` and run
`docker compose up -d --no-build`. Flyway migrations only move forward, so a
rollback across a migration needs the pre-deploy backup restored. Take a
backup before every deploy.

## 8. Running without Docker (alternative)

```
mvn -DskipTests package
SPRING_PROFILES_ACTIVE=prod FITLY_DB_URL=jdbc:h2:file:/var/lib/fitly/fitly \
    java -jar target/fitly-backend-1.0.0.jar
```

Run it as a systemd service with `Restart=on-failure` and a dedicated user.

## 9. Known production limits

Single instance only. No built in HTTPS (use the proxy). Login lockout counters are in
memory and reset on restart (notifications are stored in the database). H2 is fine for a small MVP; plan a move to
PostgreSQL before real growth (see `docs/MAINTENANCE.md`).
