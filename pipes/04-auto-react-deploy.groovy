// =============================================================================
// 04 — Single app, full CI/CD: build, scan, push and DEPLOY behind Traefik
//
// This one is written to be pasted into a "Pipeline script" job (no SCM),
// so it uses `git:` to say where the code is. In a Jenkinsfile inside the
// repository, delete the `git:` line.
//
// Before the first run (docs/06-deployment.md):
//   1. a Docker worker VM with Traefik running   (docs/examples/traefik/)
//   2. credential DEPLOY-SSH: SSH key of a user in the worker's docker group
//   3. DNS (or /etc/hosts) for the domain pointing to the worker
// =============================================================================
@Library('my-shared-lib@main') _

autoPipeline(
    git: [url: 'https://github.com/keoKAY/reactjs-devop8-template.git', branch: 'main'],

    name: 'reactjs-demo',                       // image + container name (default: repo name)

    registry: [
        credentialsId: 'DOCKERHUB',             // username/password credential
        // namespace: 'myorg',                  // default: the credential's username
    ],

    deploy: [
        enabled         : true,
        host            : 'deploy@203.0.113.10', // the Docker worker; omit to deploy on the Jenkins agent
        sshCredentialsId: 'DEPLOY-SSH',
        domain          : 'react.example.com',   // Traefik routes this host name to the container
        // traefik: [entrypoint: 'websecure', certResolver: 'letsencrypt'],   // HTTPS
    ],
)
