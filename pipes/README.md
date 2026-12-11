# Sample pipelines

Ready-to-use Jenkinsfiles, in teaching order. Each file explains itself in its header comment.

| # | File | What it shows |
|---|------|---------------|
| 00 | [00-without-library.groovy](00-without-library.groovy) | The "before" picture: everything hand-written, no library |
| 01 | [01-hello-library.groovy](01-hello-library.groovy) | Loading the library with `@Library` and calling one step |
| 02 | [02-step-by-step.groovy](02-step-by-step.groovy) | Every library step called by hand: detect, scan, build, Trivy, push |
| 03 | [03-auto-minimal.groovy](03-auto-minimal.groovy) | `autoPipeline()` with zero configuration |
| 04 | [04-auto-react-deploy.groovy](04-auto-react-deploy.groovy) | Single app: full CI/CD, deployed to a remote worker behind Traefik |
| 05 | [05-auto-spring-boot.groovy](05-auto-spring-boot.groovy) | Spring Boot with per-app overrides, secrets and a softer security policy |
| 06 | [06-auto-monorepo.groovy](06-auto-monorepo.groovy) | Several apps in one repository, each with its own domain |
| 07 | [07-auto-compose-deploy.groovy](07-auto-compose-deploy.groovy) | Deploy with Docker Compose to the Jenkins machine itself |
| 08 | [08-auto-ci-only.groovy](08-auto-ci-only.groovy) | Checks only: no push, no deploy (pull requests, first labs) |

## How to use one

**A. As a "Pipeline script" job** (quickest for a lab)
1. *New Item → Pipeline*.
2. Paste the file into *Pipeline → Script*.
3. Samples 04 to 08 contain a `git: [url: ...]` line that says which repository to build.

**B. As a Jenkinsfile in the application's repository** (the real-world way)
1. Copy the file to the root of the app's repository as `Jenkinsfile`.
2. **Delete the `git:` line**: the job already knows the repository.
3. Create a *Pipeline (from SCM)* or *Multibranch Pipeline* job.

## Before the first run

- The library is registered in Jenkins as `my-shared-lib`. See [docs/02-jenkins-setup.md](../docs/02-jenkins-setup.md).
- `@Library('my-shared-lib@main')` loads the `main` branch. To try changes from another branch, use `@Library('my-shared-lib@devsecops')`.
- The `https://github.com/your-org/...` URLs and the `203.0.113.10` / `example.com` addresses are placeholders. Replace them with your own.
