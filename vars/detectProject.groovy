// =============================================================================
// detectProject — "what kind of application lives in this folder?"
//
// Usage:
//   def info = detectProject(path: 'frontend')
//   echo "type=${info.type}"           // react / nextjs / node / spring-maven /
//                                      // spring-gradle / python / docker / null
//
// How it works (two halves, on purpose):
//   1. THIS step collects facts from the workspace: which well-known files exist
//      (fileExists) and the text of a few of them (readFile). Only Jenkins steps here.
//   2. org.bsc.devops.ProjectDetector applies the rules to those facts. Pure Groovy,
//      no Jenkins steps, so it can be unit-tested (see test/).
//
// Returns a Map, for example:
//   [type: 'react', reason: 'package.json depends on "react" + "vite"',
//    path: 'frontend', buildDir: 'dist', nodeVersion: '22', packageManager: 'npm', ...]
// =============================================================================
import org.bsc.devops.Naming
import org.bsc.devops.ProjectDetector

def call(Map args = [:]) {
    String path = args.path ?: '.'

    Map facts = [files: [], contents: [:]]
    for (String file in ProjectDetector.CANDIDATE_FILES) {
        String fullPath = Naming.join(path, file)
        if (fileExists(fullPath)) {
            facts.files << file
            if (ProjectDetector.CONTENT_FILES.contains(file)) {
                facts.contents[file] = readFile(fullPath)
            }
        }
    }

    // Django: the WSGI module name depends on the project folder (mysite/wsgi.py -> mysite.wsgi)
    if (facts.files.contains('manage.py')) {
        String wsgi = sh(
            returnStdout: true,
            script: "cd '${path}' && find . -name wsgi.py -not -path '*/.venv/*' -not -path '*/venv/*' | head -n 1"
        ).trim()
        if (wsgi) {
            facts.djangoWsgiModule = wsgi.replaceFirst('^\\./', '').replaceFirst('\\.py$', '').replace('/', '.')
        }
    }

    Map result = ProjectDetector.detect(facts)
    result.path = path
    return result
}
