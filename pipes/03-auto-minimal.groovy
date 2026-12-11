// =============================================================================
// 03 — The automatic pipeline, zero configuration
//
// Put this file in the ROOT of any supported project as "Jenkinsfile" and
// create a Pipeline / Multibranch job "from SCM". That's it.
//
// What happens:
//   Checkout -> Discover (detects React/Next.js/Spring/Node/Python/Docker)
//   -> Prepare -> SonarQube -> Dependency-Check -> Build -> Trivy + SBOM -> Push
//
// Deploy is OFF by default (see 04). The image goes to Docker Hub as
//   docker.io/<DOCKERHUB username>/<repo name>:<build>-<git sha>
// =============================================================================
@Library('my-shared-lib@main') _

autoPipeline()
