# 01 · Architecture of the shared library

## Why a shared library?

Without a library, every project has its own long Jenkinsfile (see [pipes/00-without-library.groovy](../pipes/00-without-library.groovy)). When the Sonar command or the registry changes, you fix it in every project.

A **shared library** moves pipeline code into one Git repository that Jenkins loads on demand. Projects call short, named steps. When you fix the library, every project gets the fix on its next build.

This library goes one step further: `autoPipeline()` **looks at the code and decides what to do**. A React app, a Spring Boot API and a monorepo can all use the same one-line Jenkinsfile.

## The three folders Jenkins knows

```
bsc-devops-jenkins-lib/
├── vars/        Steps you call from a Jenkinsfile        detectProject(), autoPipeline(), ...
├── src/         Groovy classes (logic, no Jenkins steps)  org.bsc.devops.ProjectDetector, ...
├── resources/   Plain files loaded with libraryResource() docker/*.Dockerfile, deploy/*.sh
│
├── pipes/       Sample Jenkinsfiles (not loaded by Jenkins; for people)
├── docs/        These lessons
└── test/        Tests that run without Jenkins (./test/run-tests.sh)
```

| Folder | What goes in | How it is used |
|---|---|---|
| `vars/x.groovy` | a `def call(...)` method | becomes a step called `x(...)` in any Jenkinsfile |
| `src/org/.../Y.groovy` | a normal Groovy class | `import org.bsc.devops.Y` in a vars file |
| `resources/a/b.txt` | any text file | `libraryResource('a/b.txt')` returns its content |

### Our rule: decisions in `src/`, actions in `vars/`

Look at how project detection is split:

- [vars/detectProject.groovy](../vars/detectProject.groovy) **collects facts** using Jenkins steps (`fileExists`, `readFile`).
- [src/org/bsc/devops/ProjectDetector.groovy](../src/org/bsc/devops/ProjectDetector.groovy) **makes the decision** from those facts, using pure Groovy.

Why bother?

1. **Testable.** `src/` classes run in plain Groovy, so [test/LibraryLogicTest.groovy](../test/LibraryLogicTest.groovy) checks every rule in seconds. No Jenkins server is needed.
2. **CPS-safe.** Jenkins runs pipeline code through a "CPS" transformation so a build can survive a restart. Some normal Groovy doesn't work well under CPS: closures in `.sort {}`, regex `Matcher` objects and `JsonSlurper` maps. Methods marked `@NonCPS` are excluded from the transformation, so they can use all of that. **A `@NonCPS` method must never call a Jenkins step** (`sh`, `echo`, ...). Keeping steps in `vars/` and logic in `src/` makes that rule easy to follow.

## The flow of `autoPipeline()`

```mermaid
flowchart LR
    A[Checkout] --> B[Discover]
    B --> C[Prepare]
    C --> D[Code Quality<br/>SonarQube + Gate]
    D --> E[Dependency Check<br/>OWASP]
    E --> F[Build Images]
    F --> G[Image Security<br/>Trivy + SBOM]
    G --> H[Push]
    H --> I[Deploy<br/>+ health check<br/>+ rollback]
```

| Stage | Library step(s) | Lesson |
|---|---|---|
| Checkout | `checkout scm` / `git` | [02](02-jenkins-setup.md) |
| Discover | `discoverApps`, `detectProject`, `resolveDockerfile` | [03](03-project-detection.md) |
| Prepare | `prepareSources` | [04](04-security.md) |
| Code Quality | `codeQualityScan` | [04](04-security.md) |
| Dependency Check | `dependenciesCheck` | [04](04-security.md) |
| Build Images | `dockerBuild` | [05](05-image-lifecycle.md) |
| Image Security | `trivyScan`, `generateSbom` | [04](04-security.md), [05](05-image-lifecycle.md) |
| Push | `imagePush` | [05](05-image-lifecycle.md) |
| Deploy | `deployApp`, `withRemoteDocker` | [06](06-deployment.md) |

Every stage loops over **all apps** found in the repository. In a monorepo with three apps, the Build stage shows three sub-stages: `Build: frontend`, `Build: backend` and `Build: worker`.

## The `app` map: one object travels through the pipeline

`discoverApps` returns a list of maps, one per application. Each stage reads from the map and adds to it:

```groovy
[
  name: 'frontend', path: 'frontend',            // Discover
  type: 'react', label: 'React (static, nginx)', //   detectProject
  reason: 'package.json depends on "react" + "vite"',
  buildDir: 'dist', nodeVersion: '22', port: 80,
  imageName: 'shop-frontend',
  dockerfile: 'frontend/Dockerfile.generated',   //   resolveDockerfile
  buildArgs: [NODE_VERSION: '22', BUILD_DIR: 'dist'],
  sonarKey: 'shop-frontend',                     // Code Quality
  image: 'shop-frontend:42-a1b2c3d',             // Build Images
  trivy: 'PASSED',                               // Image Security
  pushedImage: 'docker.io/me/shop-frontend:42-a1b2c3d', // Push
  container: 'shop-frontend',                    // Deploy
]
```

Per-app `overrides` from the Jenkinsfile are merged into this map, so a user can change any value. See [07](07-configuration-reference.md).

## Where every file fits

| File | Role |
|---|---|
| [vars/autoPipeline.groovy](../vars/autoPipeline.groovy) | The orchestrator: defines the `pipeline {}` and calls everything else |
| [vars/discoverApps.groovy](../vars/discoverApps.groovy) | Single app, explicit app list, or monorepo scan |
| [vars/detectProject.groovy](../vars/detectProject.groovy) | Collects facts about one folder |
| [vars/resolveDockerfile.groovy](../vars/resolveDockerfile.groovy) | The project's own Dockerfile, or a template |
| [vars/prepareSources.groovy](../vars/prepareSources.groovy) | Installs dependencies / compiles, inside Docker |
| [vars/codeQualityScan.groovy](../vars/codeQualityScan.groovy) | SonarQube + Quality Gate |
| [vars/dependenciesCheck.groovy](../vars/dependenciesCheck.groovy) | OWASP Dependency-Check |
| [vars/dockerBuild.groovy](../vars/dockerBuild.groovy) | `docker build` |
| [vars/trivyScan.groovy](../vars/trivyScan.groovy) | Trivy image scan + gate |
| [vars/generateSbom.groovy](../vars/generateSbom.groovy) | CycloneDX / SPDX SBOM |
| [vars/imagePush.groovy](../vars/imagePush.groovy) | Tag + push, with a safe login |
| [vars/withRemoteDocker.groovy](../vars/withRemoteDocker.groovy) | `DOCKER_HOST=ssh://...` wrapper |
| [vars/deployApp.groovy](../vars/deployApp.groovy) | Writes the deploy files, runs the deploy script |
| [vars/sonarScan.groovy](../vars/sonarScan.groovy), [vars/sonarScanV2.groovy](../vars/sonarScanV2.groovy), [vars/helloWorld.groovy](../vars/helloWorld.groovy) | Earlier course steps, still working |
| [src/org/bsc/devops/PipelineConfig.groovy](../src/org/bsc/devops/PipelineConfig.groovy) | All defaults + deep merge + validation |
| [src/org/bsc/devops/ProjectTypes.groovy](../src/org/bsc/devops/ProjectTypes.groovy) | Catalogue of supported stacks |
| [src/org/bsc/devops/ProjectDetector.groovy](../src/org/bsc/devops/ProjectDetector.groovy) | Detection rules |
| [src/org/bsc/devops/MonorepoScanner.groovy](../src/org/bsc/devops/MonorepoScanner.groovy) | Picks app folders in a monorepo |
| [src/org/bsc/devops/DeployFiles.groovy](../src/org/bsc/devops/DeployFiles.groovy) | Traefik labels, env file, compose file |
| [src/org/bsc/devops/Naming.groovy](../src/org/bsc/devops/Naming.groovy) | Clean names for images, branches, repos |
| [resources/docker/](../resources/docker/) | Dockerfile templates + default `.dockerignore` |
| [resources/deploy/](../resources/deploy/) | `deploy-run.sh`, `deploy-compose.sh`, `lib.sh` |

## Exercises

1. Run `./test/run-tests.sh`. Then break a rule in `ProjectDetector` (for example, swap the Maven and Gradle checks) and watch a test fail.
2. Open [vars/autoPipeline.groovy](../vars/autoPipeline.groovy) and find the line that stops a build from pushing when Trivy fails. *(Trick question: there is no such line. Why does the push still not happen?)*
3. Why are `apps` and `ctx` declared **outside** `pipeline { }` in `autoPipeline`?
