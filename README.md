# BSC DevOps Jenkins Shared Library

The Jenkins shared library for the BSC DevOps class.

**Goal of using a library:** make Jenkins pipelines reusable. One fix in the library fixes every project.

```groovy
@Library('my-shared-lib@main') _
autoPipeline()
```

That one call detects the project type, runs SonarQube, OWASP Dependency-Check and Trivy, builds the image, writes an SBOM, pushes the image only if every check passed, and (when enabled) deploys it to a Docker worker behind Traefik with a health check and automatic rollback.

## Start here

| | |
|---|---|
| 📚 Course docs | [docs/README.md](docs/README.md) |
| 🧭 Design + plan | [docs/features.md](docs/features.md) |
| ⚙️ Jenkins setup | [docs/02-jenkins-setup.md](docs/02-jenkins-setup.md) |
| 🧪 Sample Jenkinsfiles | [pipes/README.md](pipes/README.md) |
| 🔧 All options | [docs/07-configuration-reference.md](docs/07-configuration-reference.md) |

## Layout

```
vars/        steps callable from a Jenkinsfile (autoPipeline, detectProject, trivyScan, ...)
src/         Groovy classes with the logic (org.bsc.devops.*), unit-tested
resources/   Dockerfile templates, nginx.conf, deploy scripts
pipes/       sample pipelines, in teaching order
docs/        lessons
test/        ./test/run-tests.sh: checks the library without Jenkins (needs Docker)
```

## Steps

| Step | Purpose |
|---|---|
| `autoPipeline(config)` | The whole automatic pipeline |
| `discoverApps(cfg, ctx)` / `detectProject(path:)` | What's in the repo, and where |
| `resolveDockerfile(app)` | Project Dockerfile or template |
| `prepareSources(app)` | Install deps / compile in Docker, for the scanners |
| `codeQualityScan(app:, sonar:)` | SonarQube + Quality Gate |
| `dependenciesCheck(name:, ...)` | OWASP Dependency-Check |
| `dockerBuild(imageName:, ...)` | `docker build` |
| `trivyScan(image:, ...)` | Trivy report + gate |
| `generateSbom(image:)` | CycloneDX / SPDX SBOM |
| `imagePush(image:, repository:, tag:, registry:)` | Safe login + push |
| `withRemoteDocker(host:) { }` | Run docker commands on the worker over SSH |
| `deployApp(app:, image:, deploy:)` | Deploy with health check + rollback |
| `sonarScan`, `sonarScanV2`, `helloWorld` | Earlier course steps (still work) |

---

## Notes: Git / GitHub CLI

gh = github
glab = gitlab

```bash
gh auth login
# Access Token Classic : repo,workflow,read:org
```

```bash
git init
git add .
git commit -m "first commit "
git push -u origin branch-name
```

Or use `./autopush.sh "commit message"` to add, commit and push the current branch.
