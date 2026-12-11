// =============================================================================
// 07 — Deploy with Docker Compose instead of `docker run`
//
// Option A (below): the library GENERATES the compose file for you
//   (open "Build Artifacts > .ci/deploy/<app>/docker-compose.yml" to read it).
//
// Option B: bring your OWN compose file from the repository:
//     deploy: [method: 'compose', composeFile: 'deploy/docker-compose.prod.yml']
//   Requirements for your file (so health check + rollback work):
//     services:
//       app:
//         image: ${IMAGE}              <- the pipeline sets IMAGE
//         container_name: ${APP_NAME}  <- the pipeline sets APP_NAME
//
// This sample also deploys to the Jenkins agent itself (no `host`): handy
// in a classroom with a single VM. The app is published on port 8081.
// =============================================================================
@Library('my-shared-lib@main') _

autoPipeline(
    git: [url: 'https://github.com/keoKAY/reactjs-devop8-template.git', branch: 'main'],
    name: 'react-compose-demo',

    deploy: [
        enabled : true,
        method  : 'compose',
        // no host -> deploy to this agent's Docker
        hostPort: 8081,                 // http://<jenkins-vm>:8081
        traefik : [enabled: false],
        network : null,                 // no shared Traefik network needed
    ],
)
