// =============================================================================
// withRemoteDocker — run `docker` commands against ANOTHER machine over SSH.
//
// Usage:
//   withRemoteDocker(host: 'deploy@10.0.0.5', credentialsId: 'DEPLOY-SSH') {
//       sh 'docker ps'          // <- lists containers on 10.0.0.5, not on Jenkins
//   }
//
// How: the Docker CLI understands DOCKER_HOST=ssh://user@host. It opens an SSH
// connection and talks to the remote Docker daemon through it. Nothing needs to
// be installed on the worker besides Docker and an SSH server, and no port
// other than 22 needs to be open.
//
// Requirements:
//   - "SSH Agent" Jenkins plugin
//   - credential of kind "SSH Username with private key" (default id DEPLOY-SSH)
//   - the SSH user is in the `docker` group on the worker
//
// host: null  -> no SSH at all, the body runs against the agent's own Docker.
//               Handy in a classroom where Jenkins and the apps share one VM.
// =============================================================================
def call(Map args, Closure body) {
    String host = args.host
    if (!host) {
        echo '🖥️  deploy.host not set: deploying to the Docker engine of this Jenkins agent'
        body()
        return
    }

    String port = (args.port ?: 22).toString()
    String hostname = host.contains('@') ? host.split('@', 2)[1] : host

    sshagent(credentials: [args.credentialsId ?: 'DEPLOY-SSH']) {
        // Trust the worker's SSH host key on first use (TOFU).
        // Stricter alternative for production: store the worker's key in a
        // known_hosts credential instead of scanning it here.
        sh """
            mkdir -p ~/.ssh && chmod 700 ~/.ssh
            touch ~/.ssh/known_hosts
            ssh-keygen -F '[${hostname}]:${port}' >/dev/null || ssh-keygen -F '${hostname}' >/dev/null || \
                ssh-keyscan -p ${port} -H '${hostname}' >> ~/.ssh/known_hosts 2>/dev/null
        """
        withEnv(["DOCKER_HOST=ssh://${host}:${port}"]) {
            sh 'docker version --format "🐳 connected to remote Docker {{.Server.Version}}"'
            body()
        }
    }
}
