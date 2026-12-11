# 02 · Setting up Jenkins for the library

Do this once per Jenkins server. Names in `code` are the defaults the library expects. You can use other names, but then you must pass them in the Jenkinsfile (see [07](07-configuration-reference.md)).

## 1. Agent requirements

The Jenkins agent (or controller, in a single-VM lab) needs:

| Tool | Why |
|---|---|
| Docker CLI + access to a Docker daemon | builds, Trivy, prepare containers. The `jenkins` user must be in the `docker` group |
| `docker compose` plugin | only for `deploy.method: 'compose'` |
| `git`, `ssh`, `ssh-keyscan` | checkout, remote deploy |

You **don't** need Node, Maven, Gradle, Python or Trivy on the agent. They run in containers.

> **Jenkins running in Docker?** `prepareSources` uses `docker.image().inside`, which handles this case. If you mount `/var/run/docker.sock` into the Jenkins container, also install the Docker CLI inside it.

## 2. Plugins

*Manage Jenkins → Plugins → Available*:

| Plugin | Used by |
|---|---|
| Pipeline, Git | everything |
| Docker Pipeline | `prepareSources` (`docker.image().inside`) |
| SonarQube Scanner | `codeQualityScan`, `sonarScan*` |
| OWASP Dependency-Check | `dependenciesCheck` |
| HTML Publisher | `trivyScan` (report tab on the build page) |
| SSH Agent | `withRemoteDocker` (remote deploy) |
| Credentials Binding | registry / secret env file |

## 3. Tools

*Manage Jenkins → Tools*:

| Tool | Name (default) | Setting |
|---|---|---|
| SonarQube Scanner | `sonar-scanner` | Install automatically |
| Dependency-Check | `OWASP-Dependency-Check` | Install automatically (from GitHub) |

## 4. SonarQube server + webhook

1. *Manage Jenkins → System → SonarQube servers*: add a server named **`sonar-scanner`** with its URL and the token credential (`SONARQUBE-TOKEN`).
2. **In SonarQube**: *Administration → Configuration → Webhooks → Create*:
   - URL: `http://<your-jenkins>/sonarqube-webhook/` (the trailing `/` matters)

   Without the webhook, `waitForQualityGate` waits until it times out. In a lab you can skip the gate with `sonar: [qualityGate: false]`.

## 5. Credentials

*Manage Jenkins → Credentials → (global) → Add*:

| ID | Kind | Content | Needed for |
|---|---|---|---|
| `SONARQUBE-TOKEN` | Secret text | SonarQube user token | Code Quality |
| `nvd-api-key` | Secret text | free key from https://nvd.nist.gov/developers/request-an-api-key | Dependency-Check (much faster updates) |
| `DOCKERHUB` | Username with password | Docker Hub user + **access token** (not your password) | Push, Deploy |
| `DEPLOY-SSH` | SSH Username with private key | user on the Docker worker + private key | Deploy to a remote worker |
| *(optional)* `<APP>-ENV` | Secret file | `KEY=VALUE` lines | `deploy.envFileCredentialsId` |

## 6. Register the library

*Manage Jenkins → System → Global Pipeline Libraries → Add*:

| Field | Value |
|---|---|
| Name | `my-shared-lib` |
| Default version | `main` |
| Load implicitly | ☐ (leave off; Jenkinsfiles use `@Library`) |
| Allow default version to be overridden | ☑ (so `@Library('my-shared-lib@devsecops')` works) |
| Retrieval method | Modern SCM → Git → this repository's URL |

A **global** library is *trusted*: it runs outside the Groovy sandbox, which this library needs (for example, `JsonSlurperClassic`). Folder-level libraries are sandboxed and would need many script approvals.

## 7. Smoke test

1. Create a Pipeline job and paste [pipes/01-hello-library.groovy](../pipes/01-hello-library.groovy). It should print the welcome message.
2. Paste [pipes/08-auto-ci-only.groovy](../pipes/08-auto-ci-only.groovy). It runs every check without pushing anything.
3. Once that's green, set up the worker ([06](06-deployment.md)) and run [pipes/04-auto-react-deploy.groovy](../pipes/04-auto-react-deploy.groovy).

## Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `No such DSL method 'autoPipeline'` | Library not loaded: check the `@Library` name, or the branch doesn't contain the step yet |
| `No such DSL method 'sshagent'` / `publishHTML` / `dependencyCheck` | Plugin missing (section 2) |
| `permission denied ... /var/run/docker.sock` | `sudo usermod -aG docker jenkins`, then restart Jenkins |
| `This job is not connected to a Git repository` | "Pipeline script" job: add `git: [url: '...']` to `autoPipeline(...)` |
| Quality Gate times out | Webhook missing or wrong URL (section 4) |
| Dependency-Check takes 20+ minutes | First run downloads the whole NVD database; add `nvd-api-key` |
