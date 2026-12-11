**Shared Library architecture**
| Feature                | Decision                             | Where                                                           |
| ---------------------- | ------------------------------------ | --------------------------------------------------------------- |
| Pipeline configuration | Automatic                            | `vars/autoPipeline.groovy`, `src/.../PipelineConfig.groovy`     |
| Docker deployment      | Docker Run + Compose                 | `resources/deploy/deploy-run.sh`, `deploy-compose.sh`           |
| Repository support     | Single app + Monorepo                | `vars/discoverApps.groovy`, `src/.../MonorepoScanner.groovy`    |
| Project detection      | Automatic                            | `vars/detectProject.groovy`, `src/.../ProjectDetector.groovy`   |
| Security               | SonarQube + Dependency-Check + Trivy | `codeQualityScan`, `dependenciesCheck`, `trivyScan`             |
| Registry               | Push after security validation       | stage order in `autoPipeline`, `vars/imagePush.groovy`          |
| Deployment target      | Remote Docker worker                 | `vars/withRemoteDocker.groovy` (`DOCKER_HOST=ssh://`)           |
| Ingress                | Traefik                              | `src/.../DeployFiles.groovy`, `docs/examples/traefik/`          |

## **Implementation plan**

We work in this order. Status: ✅ done.

1. ✅ **Repository audit**: existing `vars/`, `src/`, `resources/` and `pipes/` reviewed. Old steps kept compatible; `spring.Dockerfile` renamed to `spring-gradle.Dockerfile` (old name still accepted by `dockerBuild`). → [01-architecture.md](01-architecture.md)
2. ✅ **Project detection**: React, Next.js, Spring Boot (Maven/Gradle), Node.js, Python, generic Docker. → [03-project-detection.md](03-project-detection.md)
3. ✅ **Monorepo discovery**: identifies each application and its build context independently. → [03-project-detection.md](03-project-detection.md)
4. ✅ **Dockerfile resolver**: uses existing Dockerfiles, or the matching template. → [03-project-detection.md](03-project-detection.md)
5. ✅ **Pipeline orchestrator**: `autoPipeline()` runs the appropriate stages automatically. → [01-architecture.md](01-architecture.md)
6. ✅ **Security integration**: existing scanning functions reused and improved (per-app, configurable, safe secrets). → [04-security.md](04-security.md)
7. ✅ **Image lifecycle**: build, scan, tag, SBOM and push. → [05-image-lifecycle.md](05-image-lifecycle.md)
8. ✅ **Deployment**: Docker Run, Compose, Traefik, health checks and rollback. → [06-deployment.md](06-deployment.md)

## Ideas for later (student projects)

- Parallel per-app stages in monorepos (`parallel` instead of a `for` loop)
- Only build apps whose folder changed (`git diff --name-only`)
- Zero-downtime blue/green deploys behind Traefik
- Telegram / email notifications in `post {}` (see `src/utils/message/Constant.groovy`)
- Image signing with cosign
- A Go or .NET project type (see "Adding a new project type" in lesson 03)
