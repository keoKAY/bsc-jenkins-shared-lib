# 07 · `autoPipeline` configuration reference

Every key is optional. Nested maps are **merged** with the defaults, so `deploy: [enabled: true]` keeps all other deploy defaults. Lists replace the default list.

The source of truth is [src/org/bsc/devops/PipelineConfig.groovy](../src/org/bsc/devops/PipelineConfig.groovy). Keep this page in sync when you add an option.

## Source

| Key | Default | Description |
|---|---|---|
| `name` | git repo name | Project name: image name (single app) or image-name prefix (monorepo) |
| `git.url` | `null` | Only for jobs **not** from SCM (pasted "Pipeline script"). Otherwise `checkout scm` is used |
| `git.branch` | `'main'` | Branch to clone with `git.url` |
| `git.credentialsId` | `null` | For private repositories |

## Discovery

| Key | Default | Description |
|---|---|---|
| `apps` | `null` (auto) | Explicit list: `[[name: 'web', path: 'frontend', type: 'react'], ...]`. `type` is optional |
| `overrides` | `[:]` | Per-app values, keyed by app name. See below |
| `discovery.maxDepth` | `3` | How deep `find` looks for apps in a monorepo |

### Per-app `overrides` keys

| Key | Example | Effect |
|---|---|---|
| `port` | `3000` | Port the container listens on |
| `imageName` | `'shop-ui'` | Image / Sonar project name |
| `dockerfileName` | `'prod.Dockerfile'` | Use this file in the app folder instead of `Dockerfile` |
| `buildArgs` | `[API_URL: 'https://...']` | Extra `--build-arg` for this app |
| `nodeVersion` / `javaVersion` / `pythonVersion` | `'20'` | Override the detected version |
| `buildDir` | `'out'` | React build output folder |
| `startCommand` | `'gunicorn -b 0.0.0.0:8000 wsgi:app'` | Python start command |
| `domain` | `'shop.example.com'` | Traefik host name for this app |
| `hostPort` | `8081` | Publish a port instead of / besides Traefik |
| `healthPath` | `'/actuator/health'` | Health check path |
| `env` | `[LOG_LEVEL: 'debug']` | Extra environment variables |
| `containerName` | `'shop'` | Container name on the worker (default: image name) |
| `deployMethod` | `'compose'` | `run` or `compose`, for this app only |
| `deploy` | `false` | Build/scan/push, but don't deploy |

## Stages

| Key | Default | Description |
|---|---|---|
| `prepare.enabled` | `true` | Install dependencies / compile before scanning |
| `sonar.enabled` | `true` | SonarQube analysis |
| `sonar.qualityGate` | `true` | Wait for and enforce the Quality Gate |
| `sonar.qualityGateTimeoutMinutes` | `10` | |
| `sonar.toolName` | `'sonar-scanner'` | Name in *Tools* |
| `sonar.installationName` | `'sonar-scanner'` | Server name in *System* |
| `sonar.credentialsId` | `'SONARQUBE-TOKEN'` | |
| `sonar.projectKeyPrefix` | `''` | Prefix for every Sonar project key |
| `dependencyCheck.enabled` | `true` | |
| `dependencyCheck.failedTotalCritical` | `1` | Fail at this many CRITICAL findings |
| `dependencyCheck.failedTotalHigh` | `1` | Fail at this many HIGH findings |
| `dependencyCheck.odcInstallation` | `'OWASP-Dependency-Check'` | Name in *Tools* |
| `dependencyCheck.nvdCredentialsId` | `'nvd-api-key'` | |
| `trivy.enabled` | `true` | |
| `trivy.severity` | `'CRITICAL,HIGH'` | Severities in the report |
| `trivy.failOn` | `'CRITICAL'` | Severities that block. `''` = report only |
| `trivy.failBuild` | `true` | `false` = UNSTABLE instead of FAILED |
| `trivy.ignoreUnfixed` | `true` | |
| `trivy.image` | `'aquasec/trivy:latest'` | Pin a version for reproducible builds |
| `sbom.enabled` | `true` | |
| `sbom.format` | `'cyclonedx'` | or `'spdx-json'` |

## Image and registry

| Key | Default | Description |
|---|---|---|
| `image.tag` | `<BUILD_NUMBER>-<short sha>` | |
| `image.buildArgs` | `[:]` | `--build-arg` for every app |
| `registry.enabled` | `true` | `false` = don't push (and no deploy) |
| `registry.url` | `'docker.io'` | |
| `registry.credentialsId` | `'DOCKERHUB'` | Username + password/token |
| `registry.namespace` | credential username | `docker.io/<namespace>/<image>` |
| `registry.latestBranches` | `['main', 'master']` | Also push `:latest` from these branches. `[]` = never |

## Deploy

| Key | Default | Description |
|---|---|---|
| `deploy.enabled` | `false` | |
| `deploy.branches` | `['main', 'master']` | Deploy only from these branches. `null` = any branch |
| `deploy.method` | `'run'` | `'run'` or `'compose'` |
| `deploy.host` | `null` | `'user@ip'` of the worker. `null` = the agent's own Docker |
| `deploy.sshPort` | `22` | |
| `deploy.sshCredentialsId` | `'DEPLOY-SSH'` | SSH Username with private key |
| `deploy.network` | `'traefik'` | Docker network shared with Traefik. `null` = none |
| `deploy.domain` | `null` | Host name (single app). Use `overrides` in a monorepo |
| `deploy.traefik.enabled` | `true` | Add Traefik labels when a domain is set |
| `deploy.traefik.entrypoint` | `'web'` | `'websecure'` for HTTPS |
| `deploy.traefik.certResolver` | `null` | e.g. `'letsencrypt'`; turns on TLS |
| `deploy.hostPort` | `null` | Publish `hostPort:appPort` |
| `deploy.env` | `[:]` | Plain environment variables (no secrets!) |
| `deploy.envFileCredentialsId` | `null` | Secret file credential (`KEY=VALUE` lines) |
| `deploy.composeFile` | `null` | Your own compose file (must use `${IMAGE}` and `container_name: ${APP_NAME}`) |
| `deploy.healthCheck.path` | `'/'` | |
| `deploy.healthCheck.retries` | `12` | |
| `deploy.healthCheck.intervalSeconds` | `5` | |

## Housekeeping

| Key | Default | Description |
|---|---|---|
| `cleanup.removeLocalImages` | `true` | Delete built images from the agent after the build |

## Not configurable (on purpose)

- `agent any` and a 60-minute timeout are fixed in `autoPipeline`. Change them in the library if your Jenkins needs a specific agent label.
- Builds of the same job never run concurrently (`disableConcurrentBuilds`). Two deploys of one app at once would fight over the container name.
