# 06 · Deployment: remote Docker worker, Traefik, health checks, rollback

```
 Jenkins agent                                   Docker worker VM
┌──────────────────────┐   ssh (port 22 only)  ┌──────────────────────────────────────┐
│ docker CLI           │ ────────────────────► │ dockerd                              │
│ DOCKER_HOST=ssh://.. │                       │                                      │
└──────────────────────┘                       │  ┌─────────┐  network   ┌──────────┐ │
                                               │  │ traefik │──"traefik"─│ shop-web │ │
       browser ── shop.example.com:80 ───────► │  └─────────┘            └──────────┘ │
                                               └──────────────────────────────────────┘
```

## 1. Prepare the worker (once)

On a fresh Ubuntu VM:

```bash
# Docker
curl -fsSL https://get.docker.com | sh

# a deploy user that may use Docker
sudo adduser --disabled-password --gecos "" deploy
sudo usermod -aG docker deploy
sudo mkdir -p /home/deploy/.ssh
echo "<PUBLIC key of the DEPLOY-SSH credential>" | sudo tee /home/deploy/.ssh/authorized_keys
sudo chown -R deploy:deploy /home/deploy/.ssh && sudo chmod 600 /home/deploy/.ssh/authorized_keys

# Traefik (file: docs/examples/traefik/docker-compose.yml)
docker network create traefik
docker compose -f docker-compose.yml up -d
```

In Jenkins, create the `DEPLOY-SSH` credential (*SSH Username with private key*, username `deploy`).

> Being in the `docker` group is **equivalent to root** on that machine. Use a dedicated worker VM, not a shared server.

## 2. How Jenkins talks to the worker: [vars/withRemoteDocker.groovy](../vars/withRemoteDocker.groovy)

```groovy
withRemoteDocker(host: 'deploy@203.0.113.10', credentialsId: 'DEPLOY-SSH') {
    sh 'docker ps'      // runs against the worker
}
```

- `sshagent` loads the private key for the duration of the block.
- `ssh-keyscan` adds the worker's host key to `known_hosts` on first use.
- `DOCKER_HOST=ssh://deploy@203.0.113.10:22`: every `docker` command now goes to the worker.

No files are copied to the worker. Even `--label-file` and `--env-file` are read by the *client* on the agent and sent through the API.

**No `host`?** Then the block runs against the agent's own Docker. That's the simplest classroom setup ([pipes/07](../pipes/07-auto-compose-deploy.groovy)).

## 3. Traefik routing

Traefik watches Docker and routes traffic to containers that have **labels**. [DeployFiles.traefikLabels](../src/org/bsc/devops/DeployFiles.groovy) generates them from `domain` and the app's `port`:

```properties
traefik.enable=true
traefik.docker.network=traefik
traefik.http.routers.shop-web.rule=Host(`shop.example.com`)
traefik.http.routers.shop-web.entrypoints=web
traefik.http.services.shop-web.loadbalancer.server.port=80
```

- No ports are published on the app container. Only Traefik listens on 80/443.
- For HTTPS, enable the Let's Encrypt lines in the Traefik example, then:
  `deploy: [traefik: [entrypoint: 'websecure', certResolver: 'letsencrypt']]`
- Without Traefik: `deploy: [traefik: [enabled: false], hostPort: 8081]` publishes `8081 → app port`.

## 4. Two deploy methods

| | `method: 'run'` (default) | `method: 'compose'` |
|---|---|---|
| Script | [resources/deploy/deploy-run.sh](../resources/deploy/deploy-run.sh) | [resources/deploy/deploy-compose.sh](../resources/deploy/deploy-compose.sh) |
| Definition | `docker run` + `labels.txt` + `app.env` | generated `docker-compose.yml`, or your own `composeFile` |
| Good for | one container per app | when you want to see / version the deployment as YAML |

Both scripts share [lib.sh](../resources/deploy/lib.sh), and you can **run them by hand** to practise without Jenkins:

```bash
mkdir -p /tmp/demo
APP_NAME=demo IMAGE=nginx:alpine PORT=80 WORK_DIR=/tmp/demo HOST_PORT=8099 \
  bash resources/deploy/deploy-run.sh
curl localhost:8099
```

## 5. Health check

After starting the new container, `health_check` (in `lib.sh`) retries up to `healthCheck.retries` times (default 12, every 5s):

1. Is the container still **running**? If it exited, or crash-loops 3 times, it fails immediately.
2. If the image has a Docker `HEALTHCHECK`, it waits for `healthy`.
3. Otherwise it sends `GET http://127.0.0.1:<port><healthPath>` from a throw-away `curlimages/curl` container **inside the app container's network namespace** (`--network container:<name>`). That works without DNS, published ports or Traefik.

**Healthy = HTTP status below 500.** A 404 still proves the server is up and answering. Point `healthPath` at a real endpoint for a stricter check:

```groovy
overrides: [api: [healthPath: '/actuator/health']]
```

## 6. Rollback

`deploy-run.sh`:

```
running: shop-web (v41)
   │ rename → shop-web-previous, stop
   ▼
start shop-web (v42) ──► health check ──┬── OK   → remove shop-web-previous        ✅
                                        └── FAIL → print logs, remove shop-web (v42),
                                                   rename shop-web-previous → shop-web,
                                                   start it again                  ↩️  build FAILS
```

`deploy-compose.sh` remembers the image of the running container, then runs `IMAGE=<new> docker compose up -d`. If the health check fails, it runs the **same compose file** with `IMAGE=<previous>`.

Either way, the build is marked **FAILED** so someone looks at it, and users keep the old version in the meantime. The downtime is the few seconds between stopping the old container and the new one answering. Zero-downtime deployments (blue/green behind Traefik) make a good advanced exercise.

**Manual rollback** to any earlier build: re-run that old Jenkins build's deploy, or on the worker:

```bash
APP_NAME=shop-web IMAGE=docker.io/me/shop-web:41-9f8e7d6 WORK_DIR=. bash deploy-run.sh
```

## 7. Configuration and secrets

```groovy
deploy: [
    enabled : true,
    branches: ['main'],                       // feature branches build + scan + push, but don't deploy
    env     : [TZ: 'Asia/Phnom_Penh'],        // plain values only. This file is in Git!
    envFileCredentialsId: 'SHOP-ENV',         // Secret file credential with DB_PASSWORD=...
],
overrides: [
    web: [domain: 'shop.example.com'],
    api: [domain: 'api.shop.example.com', env: [LOG_LEVEL: 'info'], healthPath: '/health'],
    worker: [deploy: false],
]
```

Every deployed container also gets `bsc.devops.app`, `.build`, `.job` and `.image` labels, so on the worker you can see what's running:

```bash
docker ps --format 'table {{.Names}}\t{{.Image}}\t{{.Label "bsc.devops.build"}}'
```

## Exercises

1. Deploy [pipes/04](../pipes/04-auto-react-deploy.groovy), then break the app (for example, make the Dockerfile's `CMD` exit with `exit 1`) and push. Watch the rollback in the log, and check that the old version still answers.
2. Switch the same app to `method: 'compose'` and compare `docker inspect` of both versions.
3. Add a Docker `HEALTHCHECK` to the React template. How does the deploy log change?
