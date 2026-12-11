# 03 · Project detection, monorepos and Dockerfiles

This lesson covers features 2, 3 and 4 of the plan: *what* is in the repository, *where* each app is, and *how* to build it.

## Project detection

[vars/detectProject.groovy](../vars/detectProject.groovy) looks at a folder and returns its type. The rules are in [src/org/bsc/devops/ProjectDetector.groovy](../src/org/bsc/devops/ProjectDetector.groovy). **The first match wins:**

| # | If the folder has… | Type | Also detected |
|---|---|---|---|
| 1 | `pom.xml` | `spring-maven` | Java version from `<java.version>` / `maven.compiler.release` |
| 2 | `build.gradle` or `build.gradle.kts` | `spring-gradle` | Java version from toolchain / `sourceCompatibility`; Gradle wrapper |
| 3 | `package.json` depending on `next` | `nextjs` | Node version from `engines.node`; npm / yarn / pnpm from the lockfile |
| 4 | `package.json` depending on `react` (+ `vite`, `react-scripts` or a `build` script) | `react` | build folder: `dist` (Vite) or `build` (CRA) |
| 5 | any other `package.json` | `node` | |
| 6 | `requirements.txt` or `pyproject.toml` | `python` | framework (Django / FastAPI / Flask) and the start command |
| 7 | only a `Dockerfile` | `docker` | |

Whatever the type, if the folder has its own `Dockerfile`, its `EXPOSE` line sets the port.

**Why does the order matter?** A Next.js app also depends on `react`. If the React rule came first, every Next.js app would be detected as a static React site and served by nginx, which breaks server rendering.

The build log tells you what was detected and why:

```
Detected 1 app(s):
APP           PATH  TYPE   PORT  IMAGE         DOCKERFILE
reactjs-demo  .     react  80    reactjs-demo  Dockerfile.generated
   reactjs-demo: React (static, nginx) because package.json depends on "react"
```

## Monorepo discovery

[vars/discoverApps.groovy](../vars/discoverApps.groovy) picks one of three paths:

```mermaid
flowchart TD
    A{config.apps set?} -- yes --> B[Use that list]
    A -- no --> C{Root folder is an app?}
    C -- yes --> D[Single-app repo]
    C -- "no (or npm workspaces root)" --> E[Scan sub-folders with find]
    E --> F[MonorepoScanner.selectAppRoots]
```

The scan runs a `find` command, printed in the log so you can run it yourself:

```bash
find . -mindepth 2 -maxdepth 3 \( -name 'node_modules' -o -name '.git' -o ... \) -prune \
       -o -type f \( -name 'package.json' -o -name 'pom.xml' -o ... \) -print
```

Then [MonorepoScanner](../src/org/bsc/devops/MonorepoScanner.groovy) keeps only the **top-most** folders:

```
./frontend/package.json           -> frontend      ✔
./backend/pom.xml                 -> backend       ✔
./backend/module-a/pom.xml        -> inside backend ✘ (a Maven module, not an app)
./services/api/requirements.txt   -> services/api  ✔
```

App names come from the folder name (`services/api` → `api`). Image names are `<repo>-<app>`, for example `shop-api`. In a single-app repo the image name is just `<repo>`.

**Override discovery** when it guesses wrong:

```groovy
autoPipeline(apps: [
    [name: 'web', path: 'apps/web'],
    [name: 'api', path: 'services/api', type: 'docker'],   // force a type
])
```

## Dockerfile resolution

[vars/resolveDockerfile.groovy](../vars/resolveDockerfile.groovy) follows one rule: **the project's own Dockerfile always wins.**

| Situation | Result |
|---|---|
| `<app>/Dockerfile` exists | used as is |
| `overrides: [web: [dockerfileName: 'prod.Dockerfile']]` and that file exists | used as is |
| no Dockerfile | `resources/docker/<type>.Dockerfile` is written to `<app>/Dockerfile.generated` |

When a template is used, the library also:
- writes a default `.dockerignore` if the app has none, so `node_modules/`, `target/`, `.git` and `.env` stay out of the image
- writes `nginx.conf` for React apps that don't have one (SPA routing: unknown paths serve `index.html`)
- passes what it detected as `--build-arg`: `NODE_VERSION`, `JAVA_VERSION`, `PYTHON_VERSION`, `BUILD_DIR`, `START_COMMAND`

`Dockerfile.generated` is archived with the build. Open it from *Build Artifacts* to learn from it, or copy it into the project as its own `Dockerfile`.

### The templates

| Template | Build stage | Runtime stage | Port | Runs as |
|---|---|---|---|---|
| [react.Dockerfile](../resources/docker/react.Dockerfile) | `node:<v>-alpine`, `npm run build` | `nginx:alpine` | 80 | nginx |
| [nextjs.Dockerfile](../resources/docker/nextjs.Dockerfile) | `node:<v>-alpine`, `next build` | `node:<v>-alpine`, `npm start` | 3000 | `node` |
| [node.Dockerfile](../resources/docker/node.Dockerfile) | install + optional build | `node:<v>-alpine`, `npm start` | 3000 | `node` |
| [spring-maven.Dockerfile](../resources/docker/spring-maven.Dockerfile) | `maven:3.9-eclipse-temurin-<v>` | `eclipse-temurin:<v>-jre` | 8080 | `spring` |
| [spring-gradle.Dockerfile](../resources/docker/spring-gradle.Dockerfile) | `gradle:jdk<v>` (or `./gradlew`) | `eclipse-temurin:<v>-jre` | 8080 | `spring` |
| [python.Dockerfile](../resources/docker/python.Dockerfile) | – | `python:<v>-slim` | 8000 | `appuser` |

Good practices the templates show (point them out in class):
- **Multi-stage builds**: compilers and dev dependencies never reach the final image.
- **Dependency layer caching**: `COPY package.json` → install → `COPY . .`, so a code change doesn't reinstall every dependency.
- **Non-root users** in the runtime stage.
- **`sh -c "exec java ... ${PORT}"`**: the exec form `["java", "${PORT}"]` does *not* expand variables. The old `spring.Dockerfile` had this bug.
- **Picking the right jar**: the biggest jar under `target/` or `build/libs/` is the Spring Boot fat jar. The `-plain`, `-sources` and `original-` jars are skipped.

## Adding a new project type (exercise)

Example: Go.

1. **Catalogue**: add to `ProjectTypes.ALL`:
   ```groovy
   'go': [label: 'Go', template: 'go.Dockerfile', port: 8080, language: 'go'],
   ```
2. **Rule**: in `ProjectDetector.detect`, before the Dockerfile-only rule:
   ```groovy
   } else if (files.contains('go.mod')) {
       result.type = 'go'
       result.reason = 'found go.mod'
   ```
   Add `'go.mod'` to `CANDIDATE_FILES`, and to `MonorepoScanner.MARKER_FILES` for monorepos.
3. **Template**: `resources/docker/go.Dockerfile`, a multi-stage build from `golang:1.23` to `gcr.io/distroless/static`.
4. **Test**: add a case to `test/LibraryLogicTest.groovy` and run `./test/run-tests.sh`.
5. *(Optional)* teach `prepareSources` and `codeQualityScan` about `language: 'go'`.
