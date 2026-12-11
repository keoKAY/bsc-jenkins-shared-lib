// =============================================================================
// resolveDockerfile — decide which Dockerfile builds an app.
//
// Usage:
//   resolveDockerfile(app)      // app = one Map from discoverApps
//   echo app.dockerfile         // e.g. "frontend/Dockerfile" or "frontend/Dockerfile.generated"
//
// Rule: the project's own Dockerfile ALWAYS wins. Only when there is none do we
// write a template from resources/docker/ next to the code, as
// "Dockerfile.generated" (a different name, so it is obvious it isn't the
// developer's file; it is archived with the build so students can read it).
//
// Also sets app.buildArgs: the --build-arg values the template expects
// (NODE_VERSION, JAVA_VERSION, BUILD_DIR, START_COMMAND, ...).
// =============================================================================
import org.bsc.devops.Naming
import org.bsc.devops.ProjectTypes

def call(Map app, Map globalBuildArgs = [:]) {
    Map buildArgs = [:]
    String own = Naming.join(app.path, app.dockerfileName ?: 'Dockerfile')

    if (fileExists(own)) {
        app.dockerfile = own
        app.dockerfileSource = 'repository'
    } else {
        Map type = ProjectTypes.get(app.type)
        if (!type.template) {
            error "App '${app.name}' (${app.label}) has no Dockerfile and there is no template for this type."
        }
        String generated = Naming.join(app.path, 'Dockerfile.generated')
        writeFile(file: generated, text: libraryResource("docker/${type.template}"))
        app.dockerfile = generated
        app.dockerfileSource = "template ${type.template}"

        // A default .dockerignore keeps node_modules, target/, .git ... out of the image
        String ignore = Naming.join(app.path, '.dockerignore')
        if (!fileExists(ignore)) {
            writeFile(file: ignore, text: libraryResource('docker/dockerignore'))
        }
        // React is served by nginx: give it our nginx.conf unless the app has one
        if (app.type == 'react' && !fileExists(Naming.join(app.path, 'nginx.conf'))) {
            writeFile(file: Naming.join(app.path, 'nginx.conf'), text: libraryResource('nginx/nginx.conf'))
        }

        // Values the templates read with ARG ...
        if (app.nodeVersion)   buildArgs.NODE_VERSION = app.nodeVersion
        if (app.javaVersion)   buildArgs.JAVA_VERSION = app.javaVersion
        if (app.pythonVersion) buildArgs.PYTHON_VERSION = app.pythonVersion
        if (app.buildDir)      buildArgs.BUILD_DIR = app.buildDir
        if (app.startCommand)  buildArgs.START_COMMAND = app.startCommand
    }

    // Global build args, then per-app build args (from overrides) win
    buildArgs.putAll(globalBuildArgs ?: [:])
    buildArgs.putAll(app.buildArgs ?: [:])
    app.buildArgs = buildArgs

    echo "🐳 ${app.name}: using ${app.dockerfile} (${app.dockerfileSource})"
    return app.dockerfile
}
