package org.bsc.devops

import com.cloudbees.groovy.cps.NonCPS

/**
 * MonorepoScanner — turns a list of "marker files" into a list of app folders.
 *
 * The discoverApps step runs a `find` command that prints every file which
 * usually marks the root of an application (package.json, pom.xml, ...).
 * Example input:
 *
 *   ./frontend/package.json
 *   ./backend/pom.xml
 *   ./backend/module-a/pom.xml      <- nested inside backend, NOT a separate app
 *   ./tools/Dockerfile
 *
 * selectAppRoots() returns: ['backend', 'frontend', 'tools']
 *
 * Rule: a folder is an app root unless one of its parent folders already is.
 * That keeps multi-module Maven/Gradle builds together as one app.
 */
class MonorepoScanner implements Serializable {

    /** Marker file names used by the `find` command in vars/discoverApps.groovy */
    static final List<String> MARKER_FILES = [
        'package.json', 'pom.xml', 'build.gradle', 'build.gradle.kts',
        'requirements.txt', 'pyproject.toml', 'Dockerfile',
    ]

    /** Folders that never contain an app root we care about. */
    static final List<String> IGNORED_DIRS = [
        'node_modules', '.git', 'target', 'build', 'dist', '.next',
        'venv', '.venv', '__pycache__', '.ci', 'reports',
    ]

    @NonCPS
    static List<String> selectAppRoots(List<String> markerPaths) {
        List<String> dirs = markerPaths
            .collect { it.trim() }
            .findAll { it }
            .collect { parentDir(it) }
            .findAll { it != '.' }          // the repo root is handled separately
            .unique()
            .sort { a, b -> depth(a) <=> depth(b) ?: a <=> b }

        List<String> roots = []
        for (String dir : dirs) {
            boolean insideExistingRoot = roots.any { root -> dir.startsWith(root + '/') }
            if (!insideExistingRoot) {
                roots << dir
            }
        }
        return roots.sort()
    }

    /** "./apps/web/package.json" -> "apps/web";  "./package.json" -> "." */
    @NonCPS
    static String parentDir(String path) {
        String p = path.startsWith('./') ? path.substring(2) : path
        int slash = p.lastIndexOf('/')
        return slash < 0 ? '.' : p.substring(0, slash)
    }

    @NonCPS
    static int depth(String dir) {
        return dir.count('/')
    }

    /** Builds the shell `find` command; printed in the log so students can run it themselves. */
    @NonCPS
    static String findCommand(int maxDepth) {
        String prune = IGNORED_DIRS.collect { "-name '${it}'" }.join(' -o ')
        String names = MARKER_FILES.collect { "-name '${it}'" }.join(' -o ')
        return "find . -mindepth 2 -maxdepth ${maxDepth} \\( ${prune} \\) -prune -o -type f \\( ${names} \\) -print"
    }
}
