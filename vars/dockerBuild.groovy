// =============================================================================
// dockerBuild — build a Docker image and return its "name:tag".
//
// Usage (original form, still works):
//   def image = dockerBuild(imageName: 'reactjs-special',
//                           dockerfile: 'demo.Dockerfile',     // default 'Dockerfile'
//                           template: 'react.Dockerfile')      // used only if dockerfile is missing
//   // -> "reactjs-special:1.0.<BUILD_NUMBER>"
//
// Extra options (used by autoPipeline):
//   context  : build context folder               (default '.')
//   tag      : image tag                          (default '1.0.<BUILD_NUMBER>')
//   buildArgs: [NODE_VERSION: '20']               -> --build-arg NODE_VERSION=20
//   labels   : ['org.opencontainers.image.revision': 'a1b2c3d']  -> --label ...
//
// Templates live in resources/docker/:
//   react, nextjs, node, spring-maven, spring-gradle, python  (+ ".Dockerfile")
// =============================================================================
def call(Map config = [:]) {
    String imageName = config.imageName
    String dockerfile = config.dockerfile ?: 'Dockerfile'
    String template = config.template
    String context = config.context ?: '.'
    String tag = config.tag ?: "1.0.${env.BUILD_NUMBER}"

    if (!imageName) {
        error 'Docker Image Name is Required!!! ❌'
    }

    // Old name kept working: spring.Dockerfile was renamed to spring-gradle.Dockerfile
    Map legacyTemplates = ['spring.Dockerfile': 'spring-gradle.Dockerfile']

    // if the dockerfile doesn't exist, we create one from a template
    if (!fileExists(dockerfile) && template) {
        String resource = legacyTemplates[template] ?: template
        writeFile(file: dockerfile, text: libraryResource("docker/${resource}"))
    }

    // Build "--build-arg K='v'" and "--label k='v'" flags. A plain for loop is
    // used on purpose: it is always safe in Jenkins' CPS-transformed code.
    List<String> flags = []
    for (def entry in (config.buildArgs ?: [:]).entrySet()) {
        flags << "--build-arg ${entry.key}='${entry.value}'"
    }
    for (def entry in (config.labels ?: [:]).entrySet()) {
        flags << "--label ${entry.key}='${entry.value}'"
    }

    String fullImage = "${imageName}:${tag}"
    sh """
    docker build -t ${fullImage} -f ${dockerfile} ${flags.join(' ')} ${context}
    """
    return fullImage
}
