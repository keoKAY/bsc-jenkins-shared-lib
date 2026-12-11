// =============================================================================
// discoverApps — find every application in the repository.
//
// Usage (autoPipeline calls it for you):
//   List apps = discoverApps(config, [projectName: 'shop'])
//
// Three ways an app list is produced, in this order:
//   1. config.apps is set       -> use exactly those folders (manual monorepo)
//   2. the repo ROOT is an app  -> single-app repository
//   3. otherwise                -> scan sub-folders for package.json, pom.xml, ...
//                                  (automatic monorepo discovery)
//
// Each app is a Map that later steps keep adding to:
//   [name, path, type, label, port, imageName, healthPath, ...]
// Per-app `overrides` from the config are applied last, so users always win.
// =============================================================================
import org.bsc.devops.MonorepoScanner
import org.bsc.devops.Naming
import org.bsc.devops.ProjectTypes

def call(Map cfg, Map ctx) {
    List apps = []
    boolean monorepo

    if (cfg.apps) {
        // ---- 1. explicit list from the Jenkinsfile
        echo "📋 Using the app list from the Jenkinsfile (${cfg.apps.size()} apps)"
        for (Map declared in cfg.apps) {
            Map app = detectProject(path: declared.path)
            app.name = Naming.sanitize(declared.name ?: Naming.baseName(declared.path) ?: ctx.projectName)
            if (declared.type) {
                app.type = declared.type
                app.reason = 'type set in Jenkinsfile'
            }
            if (!app.type) {
                error "App '${app.name}' at '${declared.path}' was not recognised. Add a Dockerfile or set type: in the Jenkinsfile."
            }
            apps << app
        }
        monorepo = apps.size() > 1 || cfg.apps[0].path != '.'
    } else {
        Map root = detectProject(path: '.')
        if (root.type && !root.isWorkspaceRoot) {
            // ---- 2. single-app repository
            echo "📦 Single-app repository detected (${root.reason})"
            root.name = ctx.projectName
            apps << root
            monorepo = false
        } else {
            // ---- 3. monorepo: look for app roots in sub-folders
            String findCmd = MonorepoScanner.findCommand(cfg.discovery.maxDepth as int)
            echo "🔎 No app at the repository root, scanning sub-folders:\n   ${findCmd}"
            String found = sh(returnStdout: true, script: findCmd).trim()
            List<String> roots = MonorepoScanner.selectAppRoots(found ? found.readLines() : [])
            for (String dir in roots) {
                Map app = detectProject(path: dir)
                if (app.type) {
                    app.name = Naming.sanitize(Naming.baseName(dir))
                    apps << app
                } else {
                    echo "   skipping '${dir}': ${app.reason}"
                }
            }
            monorepo = true
        }
    }

    if (apps.isEmpty()) {
        error '''No application found.
The library looks for package.json, pom.xml, build.gradle, requirements.txt,
pyproject.toml or a Dockerfile at the repo root or in sub-folders.
Tip: list your apps explicitly with autoPipeline(apps: [[name: 'web', path: 'frontend']])'''
    }

    // ---- defaults from the type catalogue, then user overrides
    Set seen = new HashSet()
    for (Map app in apps) {
        if (!seen.add(app.name)) {
            error "Two apps are both called '${app.name}'. Give them distinct names with the `apps:` option."
        }
        Map type = ProjectTypes.get(app.type)
        app.label = type.label
        app.language = type.language
        app.port = app.exposedPort ?: type.port
        app.imageName = monorepo ? Naming.sanitize("${ctx.projectName}-${app.name}") : Naming.sanitize(ctx.projectName)
        app.healthPath = cfg.deploy.healthCheck.path
        app.deploy = true

        Map override = cfg.overrides[app.name]
        if (override) {
            echo "⚙️  Applying overrides to '${app.name}': ${override.keySet()}"
            app.putAll(override)
        }
    }
    return apps
}
