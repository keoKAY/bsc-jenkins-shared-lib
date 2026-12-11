# BSC DevOps Jenkins Shared Library: course docs

A Jenkins shared library that **detects** what a repository contains, **checks** it (SonarQube, Dependency-Check, Trivy), **builds and pushes** images only when the checks pass, and **deploys** them to a remote Docker worker behind Traefik, with health checks and rollback.

```groovy
@Library('my-shared-lib@main') _
autoPipeline()
```

## Lessons

| # | Lesson | Covers |
|---|---|---|
| – | [features.md](features.md) | The design decisions and the implementation plan |
| 01 | [Architecture](01-architecture.md) | `vars/` vs `src/` vs `resources/`, CPS and `@NonCPS`, the flow of `autoPipeline` |
| 02 | [Jenkins setup](02-jenkins-setup.md) | Plugins, tools, credentials, registering the library, troubleshooting |
| 03 | [Project detection](03-project-detection.md) | Detection rules, monorepo discovery, Dockerfile templates, adding a new stack |
| 04 | [Security](04-security.md) | SonarQube, OWASP Dependency-Check, Trivy, "push after validation", secrets hygiene |
| 05 | [Image lifecycle](05-image-lifecycle.md) | Build, tags, OCI labels, SBOM, push, cleanup |
| 06 | [Deployment](06-deployment.md) | Remote Docker over SSH, Traefik, `run` vs `compose`, health checks, rollback |
| 07 | [Configuration reference](07-configuration-reference.md) | Every `autoPipeline(...)` option |

Sample Jenkinsfiles, from "no library" to monorepo deploys: [pipes/](../pipes/README.md)

## Supported projects

React (CRA / Vite) · Next.js · Node.js · Spring Boot (Maven / Gradle) · Python (Django / FastAPI / Flask) · any project with a Dockerfile · monorepos mixing all of these.

## Testing the library without Jenkins

```bash
./test/run-tests.sh      # compiles src/ + vars/, runs unit tests, checks shell scripts (needs Docker only)
```
