// =============================================================================
// imagePush — tag a local image for the registry and push it.
//
// Usage:
//   String pushed = imagePush(
//       image     : 'shop:42-a1b2c3d',                  // local image (from dockerBuild)
//       repository: 'shop',                             // name in the registry
//       tag       : '42-a1b2c3d',
//       extraTags : ['latest'],                         // optional
//       registry  : [url: 'docker.io', credentialsId: 'DOCKERHUB', namespace: null],
//   )
//   // -> "docker.io/<namespace>/shop:42-a1b2c3d"
//
// namespace defaults to the username of the credential (your Docker Hub user).
//
// SECURITY NOTES (compare with the old pipes/ examples):
//   - the password goes through --password-stdin, never on the command line
//     (command lines are visible to every user on the machine via `ps`)
//   - the sh script uses single quotes for $REG_USER/$REG_PASS so Groovy does
//     NOT interpolate the secret into the script text
//   - we always `docker logout`, even when the push fails
// =============================================================================
def call(Map config = [:]) {
    String image = config.image
    String repository = config.repository
    String tag = config.tag
    Map registry = config.registry ?: [:]
    String url = registry.url ?: 'docker.io'
    List extraTags = config.extraTags ?: []

    if (!image || !repository || !tag) {
        error 'imagePush needs image, repository and tag'
    }

    String pushed = null
    withCredentials([usernamePassword(credentialsId: registry.credentialsId ?: 'DOCKERHUB',
                                      usernameVariable: 'REG_USER',
                                      passwordVariable: 'REG_PASS')]) {
        String namespace = registry.namespace ?: env.REG_USER
        String target = "${url}/${namespace}/${repository}"

        try {
            sh 'echo "$REG_PASS" | docker login ' + url + ' -u "$REG_USER" --password-stdin'
            sh "docker tag ${image} ${target}:${tag} && docker push ${target}:${tag}"
            for (String extra in extraTags) {
                sh "docker tag ${image} ${target}:${extra} && docker push ${target}:${extra}"
            }
        } finally {
            sh "docker logout ${url} || true"
        }
        pushed = "${target}:${tag}"
    }

    echo "📤 Pushed ${pushed}${extraTags ? " (+ ${extraTags.join(', ')})" : ''}"
    return pushed
}
