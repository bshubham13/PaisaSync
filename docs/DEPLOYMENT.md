# PaisaSync Docker Deployment Guide

## 1. Local Docker Compose Verification
1. Copy `.env.example` to `.env` and replace all placeholder secrets (`IMPORT_PREVIEW_TOKEN_SECRET` must be >= 32 UTF-8 bytes).
2. Build and start all services:
   ```bash
   docker compose up -d --build
   ```
3. Verify `mysql` and `backend` are healthy (`docker compose ps`) and check `http://127.0.0.1/api/v1/health`.
4. Note: `mysql` (`3306`) and `backend` (`8080`) are only on the private `internal` Docker network; Caddy is the sole exposed entry point.

---

## 2. Oracle Always Free VM (Ubuntu 24.04 ARM64) + Tailscale HTTPS
1. Install Docker Engine, Docker Compose plugin, and Tailscale on the VM.
2. Restrict firewall (`ufw` and Oracle Cloud Security List) so ports `8080`, `3306`, and public `80`/`443` are closed; allow only SSH and Tailscale.
3. Generate Tailscale TLS certificates on the host:
   ```bash
   sudo mkdir -p /etc/paisasync/certs
   sudo tailscale cert --cert-file "/etc/paisasync/certs/${TAILSCALE_DOMAIN}.crt" \
                       --key-file  "/etc/paisasync/certs/${TAILSCALE_DOMAIN}.key" \
                       "${TAILSCALE_DOMAIN}"
   sudo chmod 750 /etc/paisasync/certs
   sudo chmod 644 "/etc/paisasync/certs/${TAILSCALE_DOMAIN}.crt"
   sudo chmod 600 "/etc/paisasync/certs/${TAILSCALE_DOMAIN}.key"
   ```
4. Mount `./deploy/Caddyfile.tailscale:/etc/caddy/Caddyfile:ro` and `/etc/paisasync/certs:/etc/caddy/certs:ro` into the `caddy` service, bind `CADDY_BIND_IP` to the VM's Tailscale IPv4 (`100.x.y.z`), and expose `${CADDY_BIND_IP}:443:443`.
5. Tailscale HTTPS certificate renewal and connectivity must be verified on the live VM after provisioning.

---

## 3. MySQL Backup & Restore

### Backup
```bash
chmod +x scripts/backup-mysql.sh
./scripts/backup-mysql.sh
```
- Backups are written to `./backups/<db>-<UTC-timestamp>.sql.gz` with `0700` directory permissions and `0600` file permissions.
- `./backups/`, `*.sql`, and `*.sql.gz` are gitignored and must never be staged or committed.

### Restore (into disposable/target container)
```bash
set -a; source .env; set +a
gunzip -c backups/paisasync-YYYYMMDDTHHMMSSZ.sql.gz | \
  docker compose exec -T -e MYSQL_PWD="$MYSQL_PASSWORD" mysql \
  mysql -u "$MYSQL_USER" "$MYSQL_DATABASE"
```
