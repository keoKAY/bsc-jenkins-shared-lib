// =============================================================================
// 08 — CI only: quality + security checks, no push, no deploy
//
// Good for:
//   - pull requests / feature branches (nothing leaves the Jenkins machine)
//   - a first lab when Docker Hub and the worker are not set up yet
//   - a lab without SonarQube: switch it off with sonar: [enabled: false]
//
// All checks still run, and the reports are on the build page:
//   "Trivy - <app>" tabs, Dependency-Check results, Build Artifacts > reports/
// =============================================================================
@Library('my-shared-lib@main') _

autoPipeline(
    git: [url: 'https://github.com/keoKAY/reactjs-devop8-template.git', branch: 'main'],

    registry: [enabled: false],          // don't push
    deploy  : [enabled: false],          // (already the default)

    sonar   : [enabled: true, qualityGate: false],   // analyse, but don't wait for the gate
    trivy   : [failOn: ''],                          // report only, never block
)
