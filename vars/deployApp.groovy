// =============================================================================
// deployApp — deploy one app's image to the Docker worker, behind Traefik,
// with a health check and automatic rollback.
//
// Usage (autoPipeline calls it for you):
//   deployApp(app: app, image: 'docker.io/me/shop:42-a1b2c3d',
//             deploy: config.deploy, registry: config.registry)
//
// Steps:
//   1. write the deployment files into .ci/deploy/<app>/
//        labels.txt          Traefik routing labels      (DeployFiles.traefikLabels)
//        app.env             environment variables       (+ secret env file credential)
//        docker-compose.yml  only for method 'compose'
//        lib.sh, deploy-*.sh copied from resources/deploy/
//   2. connect to the worker (withRemoteDocker)
//   3. log in to the registry so the worker can pull a private image
//   4. run deploy-run.sh or deploy-compose.sh; they do the health check and rollback
//
// Per-app settings come from the app Map (set with `overrides`):
//   domain, hostPort, healthPath, env, containerName, deployMethod
// =============================================================================
import org.bsc.devops.DeployFiles
import org.bsc.devops.Naming

def call(Map args) {
    Map app = args.app
    String image = args.image
    Map deploy = args.deploy
    Map registry = args.registry ?: [:]

    String method = app.deployMethod ?: deploy.method ?: 'run'
    String containerName = Naming.sanitize(app.containerName ?: app.imageName)
    String domain = app.domain ?: deploy.domain
    Integer hostPort = (app.hostPort ?: deploy.hostPort) as Integer
    String workDir = ".ci/deploy/${app.name}"

    // ---- 1. deployment files
    List<String> labels = DeployFiles.traefikLabels(containerName, domain, app.port as int, deploy)
    labels.addAll(DeployFiles.metadataLabels([
        app: app.name, build: env.BUILD_NUMBER, job: env.JOB_NAME, image: image,
    ]))
    Map envVars = [:]
    envVars.putAll(deploy.env ?: [:])
    envVars.putAll(app.env ?: [:])

    sh "rm -rf '${workDir}' && mkdir -p '${workDir}'"
    writeFile(file: "${workDir}/labels.txt", text: labels.join('\n') + '\n')
    writeFile(file: "${workDir}/app.env", text: DeployFiles.envFile(envVars))
    for (String script in ['lib.sh', 'deploy-run.sh', 'deploy-compose.sh']) {
        writeFile(file: "${workDir}/${script}", text: libraryResource("deploy/${script}"))
    }

    String composeFile = "${workDir}/docker-compose.yml"
    if (method == 'compose') {
        if (deploy.composeFile) {
            sh "cp '${deploy.composeFile}' '${composeFile}'"
        } else {
            writeFile(file: composeFile,
                      text: DeployFiles.composeFile(containerName, labels, hostPort, app.port as int, deploy.network))
        }
    }

    if (domain && deploy.traefik?.enabled) {
        echo "🌐 ${app.name} will be served at http${deploy.traefik.certResolver ? 's' : ''}://${domain}"
    } else if (hostPort) {
        echo "🌐 ${app.name} will be published on port ${hostPort} of the worker"
    } else {
        echo "ℹ️  ${app.name}: no domain and no hostPort, the container is only reachable inside the '${deploy.network}' network"
    }

    // ---- 2-4. connect, login, deploy
    List<String> deployEnv = [
        "APP_NAME=${containerName}",
        "IMAGE=${image}",
        "PORT=${app.port}",
        "WORK_DIR=${workDir}",
        "COMPOSE_FILE=${composeFile}",
        "NETWORK=${deploy.network ?: ''}",
        "HOST_PORT=${hostPort ?: ''}",
        "HEALTH_PATH=${app.healthPath ?: deploy.healthCheck.path ?: '/'}",
        "HEALTH_RETRIES=${deploy.healthCheck.retries ?: 12}",
        "HEALTH_INTERVAL=${deploy.healthCheck.intervalSeconds ?: 5}",
    ]

    try {
        if (deploy.envFileCredentialsId) {
            // Secret file credential (KEY=VALUE lines) appended to app.env.
            // Single quotes: the path is expanded by the shell, not by Groovy.
            withCredentials([file(credentialsId: deploy.envFileCredentialsId, variable: 'SECRET_ENV_FILE')]) {
                sh 'cat "$SECRET_ENV_FILE" >> ' + "'${workDir}/app.env'"
            }
        }

        withRemoteDocker(host: deploy.host, port: deploy.sshPort, credentialsId: deploy.sshCredentialsId) {
            withCredentials([usernamePassword(credentialsId: registry.credentialsId ?: 'DOCKERHUB',
                                              usernameVariable: 'REG_USER', passwordVariable: 'REG_PASS')]) {
                String url = registry.url ?: 'docker.io'
                try {
                    sh 'echo "$REG_PASS" | docker login ' + url + ' -u "$REG_USER" --password-stdin'
                    withEnv(deployEnv) {
                        sh "bash '${workDir}/deploy-${method}.sh'"
                    }
                } finally {
                    sh "docker logout ${url} || true"
                }
            }
        }
    } finally {
        // app.env may contain secrets: never leave it in the workspace
        sh "rm -f '${workDir}/app.env'"
    }
    return containerName
}
