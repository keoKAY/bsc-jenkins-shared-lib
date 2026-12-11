# 04 · Security checks (DevSecOps)

The pipeline runs **three different kinds of checks**. Each one answers a different question:

| Check | Tool | Question | Looks at | Stage |
|---|---|---|---|---|
| SAST (static analysis) | SonarQube | Is **our code** buggy, insecure or messy? | source code | Code Quality |
| SCA (software composition analysis) | OWASP Dependency-Check | Do the **libraries we use** have known CVEs? | `node_modules`, jars, `requirements.txt` | Dependency Check |
| Image scanning | Trivy | Does the **finished image** (OS packages + libraries) have known CVEs? | the built Docker image | Image Security |

They overlap a little, and that's fine. Dependency-Check catches a vulnerable library *before* we spend time building. Trivy also catches what the base image brings in, such as an old `openssl` in `node:18`.

## Push only after security validation

The order of the stages is the security policy:

```
Code Quality ─► Dependency Check ─► Build ─► Trivy ─► Push ─► Deploy
     ✗ gate red        ✗ too many CVEs           ✗ CRITICAL found
         └─────────────────┴──────────────────────────┴──► build FAILS, nothing is pushed
```

There's no `if (secure) push()` anywhere. A failed check **fails the build**, and Jenkins skips every later stage. An image that never reached the registry can't be deployed by anyone.

## 0. Prepare: give the scanners something to scan

A fresh checkout has no `node_modules`, no `.class` files and no `.jar` files. [vars/prepareSources.groovy](../vars/prepareSources.groovy) creates them inside the stack's official image:

| Type | Command (inside the container) | Produces |
|---|---|---|
| react / nextjs / node | `npm ci` (or yarn / pnpm) | `node_modules/` for Dependency-Check |
| spring-maven | `mvn package dependency:copy-dependencies` | `target/classes` for Sonar, `target/dependency/*.jar` for Dependency-Check |
| spring-gradle | `gradle assemble` | `build/classes` for Sonar, the fat jar for Dependency-Check |
| python | nothing | Dependency-Check reads `requirements.txt` (experimental analyser) |

## 1. SonarQube: [vars/codeQualityScan.groovy](../vars/codeQualityScan.groovy)

- One SonarQube project per app; the key is the image name (`shop-frontend`).
- Java: `sonar.sources=src/main`, `sonar.java.binaries=**/target/classes`.
- JS / Python: `sonar.sources=.` minus `node_modules`, `dist`, `build`, `.next` and `coverage`.
- **Quality Gate**: `waitForQualityGate()` waits for SonarQube's webhook and fails the build when the gate is red.

```groovy
sonar: [enabled: false]            // no SonarQube in this lab
sonar: [qualityGate: false]        // analyse, don't block
sonar: [projectKeyPrefix: 'bsc-']  // keys become bsc-shop-frontend
```

The older `sonarScan(name, key, version)` and `sonarScanV2(key:, command:)` steps still work for hand-written pipelines.

## 2. Dependency-Check: [vars/dependenciesCheck.groovy](../vars/dependenciesCheck.groovy)

- Scans each app folder; reports go to `reports/<app>/dependency-check/`.
- `dependencyCheckPublisher(stopBuild: true)` **fails** the build at the thresholds:

```groovy
dependencyCheck: [failedTotalCritical: 1, failedTotalHigh: 1]   // default: strict
dependencyCheck: [failedTotalHigh: 999]                         // only CRITICAL blocks
dependencyCheck: [enabled: false]
```

> The first run downloads the NVD database (hundreds of MB). With the `nvd-api-key` credential it takes minutes; without it, much longer.

## 3. Trivy: [vars/trivyScan.groovy](../vars/trivyScan.groovy)

Trivy runs as a container (`aquasec/trivy`) with the Docker socket mounted, so it can read local images. A named volume `trivy-cache` keeps its vulnerability database between builds.

It produces:
- `reports/<app>/trivy/trivy-report.txt`: the table, also shown in the log
- `trivy-report.json`: machine-readable
- `trivy-report.html`: published as the **"Trivy - <app>"** tab on the build page

and then runs the **gate**: `trivy --severity <failOn> --exit-code 1`.

| Setting | Default | Meaning |
|---|---|---|
| `severity` | `CRITICAL,HIGH` | what goes into the report |
| `failOn` | `CRITICAL` | what blocks the pipeline. `''` = never block |
| `failBuild` | `true` | `false` = mark the build **UNSTABLE** and continue (still pushes!) |
| `ignoreUnfixed` | `true` | skip CVEs that have no fixed version yet (nothing you can do about them) |

**Fixing a Trivy finding** usually means one of:
1. a newer base image (`node:22-alpine` instead of `node:18`), or simply rebuilding to get the latest patches
2. upgrading the library (`npm update <pkg>`, a newer Spring Boot parent)
3. a smaller runtime image (`-jre` instead of `-jdk`, `-slim`, distroless)

## Secrets hygiene (look at the code!)

| Bad (old pipes) | Good (library) | Why |
|---|---|---|
| `docker login -u $NAME -p $PASS` | `echo "$REG_PASS" \| docker login --password-stdin` | command lines are visible in `ps` |
| `sh "... ${PASS} ..."` (double quotes) | `sh '... $REG_PASS ...'` (single quotes) | Groovy would paste the secret into the script text; the shell should read it from the environment |
| login and forget | `try { ... } finally { docker logout }` | don't leave credentials in `~/.docker/config.json` |
| secrets in `deploy.env` | `envFileCredentialsId` secret file, deleted after deploy | Jenkinsfiles live in Git |

## Exercises

1. Run [pipes/08-auto-ci-only.groovy](../pipes/08-auto-ci-only.groovy) and open the Trivy tab. Which base-image package has the most findings?
2. Change `trivy: [failOn: 'HIGH']`. Does the build still pass? Fix it without changing the setting back.
3. Why does Dependency-Check need `prepareSources`, but Trivy doesn't?
