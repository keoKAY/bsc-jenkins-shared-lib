package org.bsc.devops

import com.cloudbees.groovy.cps.NonCPS
import groovy.json.JsonSlurperClassic

/**
 * ProjectDetector — decides WHAT an application is, from the files it contains.
 *
 * This class is deliberately "pure": it never touches the workspace itself.
 * The vars/detectProject.groovy step collects the facts (which files exist,
 * the text of a few of them) and hands them over here. That split means:
 *
 *   - the rules can be unit-tested without Jenkins (see test/)
 *   - every method can be @NonCPS, so we may freely use closures, regexes
 *     and JSON parsing (none of which are safe in CPS-transformed code)
 *
 * Detection order matters: the first matching rule wins.
 *
 *   pom.xml                      -> spring-maven
 *   build.gradle(.kts)           -> spring-gradle
 *   package.json + "next"        -> nextjs
 *   package.json + "react"       -> react   (static SPA: CRA or Vite)
 *   package.json                 -> node
 *   requirements.txt/pyproject   -> python  (Django / FastAPI / Flask aware)
 *   Dockerfile only              -> docker  (generic, bring your own Dockerfile)
 */
class ProjectDetector implements Serializable {

    /** Files whose mere existence is interesting. Paths are relative to the app folder. */
    static final List<String> CANDIDATE_FILES = [
        'package.json', 'package-lock.json', 'yarn.lock', 'pnpm-lock.yaml',
        'pom.xml', 'mvnw', 'build.gradle', 'build.gradle.kts', 'gradlew',
        'requirements.txt', 'pyproject.toml', 'manage.py', 'main.py', 'app.py', 'wsgi.py', 'app/main.py',
        'Dockerfile', 'nginx.conf',
    ]

    /** Files we also need to READ (a subset of CANDIDATE_FILES). */
    static final List<String> CONTENT_FILES = [
        'package.json', 'pom.xml', 'build.gradle', 'build.gradle.kts',
        'requirements.txt', 'pyproject.toml', 'Dockerfile',
    ]

    static final String DEFAULT_NODE_VERSION = '22'
    static final String DEFAULT_JAVA_VERSION = '17'
    static final String DEFAULT_PYTHON_VERSION = '3.12'

    /**
     * @param facts [files: List<String> that exist, contents: Map<fileName, text>,
     *               djangoWsgiModule: String (optional, e.g. "mysite.wsgi")]
     * @return a Map describing the app. `type` is null when nothing was recognised.
     */
    @NonCPS
    static Map detect(Map facts) {
        Set<String> files = new HashSet<String>((facts.files ?: []) as List)
        Map<String, String> contents = (facts.contents ?: [:]) as Map

        Map result = [type: null, reason: 'no known project files found', hasDockerfile: files.contains('Dockerfile')]

        if (files.contains('pom.xml')) {
            result.type = 'spring-maven'
            result.reason = 'found pom.xml'
            result.javaVersion = javaVersionFromMaven(contents['pom.xml'])
            result.hasWrapper = files.contains('mvnw')
        } else if (files.contains('build.gradle') || files.contains('build.gradle.kts')) {
            result.type = 'spring-gradle'
            result.reason = files.contains('build.gradle') ? 'found build.gradle' : 'found build.gradle.kts'
            result.javaVersion = javaVersionFromGradle(contents['build.gradle'] ?: contents['build.gradle.kts'])
            result.hasWrapper = files.contains('gradlew')
        } else if (files.contains('package.json')) {
            result.putAll(detectJavaScript(contents['package.json'], files))
        } else if (files.contains('requirements.txt') || files.contains('pyproject.toml')) {
            result.putAll(detectPython(contents, files, facts.djangoWsgiModule as String))
        } else if (files.contains('Dockerfile')) {
            result.type = 'docker'
            result.reason = 'found only a Dockerfile'
        }

        // If the app ships its own Dockerfile, trust its EXPOSE line for the port.
        Integer exposed = exposedPort(contents['Dockerfile'])
        if (exposed != null) {
            result.exposedPort = exposed
        }
        return result
    }

    // ------------------------------------------------------------------ JavaScript

    @NonCPS
    static Map detectJavaScript(String packageJsonText, Set<String> files) {
        Map pkg = parseJson(packageJsonText)
        Map deps = [:]
        if (pkg.dependencies instanceof Map) deps.putAll(pkg.dependencies as Map)
        if (pkg.devDependencies instanceof Map) deps.putAll(pkg.devDependencies as Map)
        Map scripts = (pkg.scripts instanceof Map) ? (pkg.scripts as Map) : [:]

        Map r = [
            packageManager  : files.contains('pnpm-lock.yaml') ? 'pnpm' : (files.contains('yarn.lock') ? 'yarn' : 'npm'),
            hasLockfile     : files.contains('package-lock.json') || files.contains('yarn.lock') || files.contains('pnpm-lock.yaml'),
            nodeVersion     : nodeVersionFromEngines(pkg),
            isWorkspaceRoot : pkg.workspaces != null,
        ]

        if (deps.containsKey('next')) {
            r.type = 'nextjs'
            r.reason = 'package.json depends on "next"'
        } else if (deps.containsKey('react') && (deps.containsKey('vite') || deps.containsKey('react-scripts') || scripts.containsKey('build'))) {
            r.type = 'react'
            boolean vite = deps.containsKey('vite')
            r.buildDir = vite ? 'dist' : 'build'
            r.reason = vite ? 'package.json depends on "react" + "vite"' : 'package.json depends on "react"'
        } else {
            r.type = 'node'
            r.reason = 'found package.json (no React/Next.js dependency)'
        }
        return r
    }

    /** "engines": {"node": ">=20.10"}  ->  "20" */
    @NonCPS
    static String nodeVersionFromEngines(Map pkg) {
        def engines = pkg.engines
        if (engines instanceof Map && engines.node) {
            def m = (engines.node.toString() =~ /(\d+)/)
            if (m.find()) return m.group(1)
        }
        return DEFAULT_NODE_VERSION
    }

    // ------------------------------------------------------------------ Java

    /** <java.version>21</java.version>  or  <maven.compiler.release>21</...> */
    @NonCPS
    static String javaVersionFromMaven(String pom) {
        if (!pom) return DEFAULT_JAVA_VERSION
        def m = (pom =~ /<(?:java\.version|maven\.compiler\.release|maven\.compiler\.target)>\s*(?:1\.)?(\d+)\s*</)
        return m.find() ? m.group(1) : DEFAULT_JAVA_VERSION
    }

    /** JavaLanguageVersion.of(21) / sourceCompatibility = '21' / JavaVersion.VERSION_21 */
    @NonCPS
    static String javaVersionFromGradle(String gradle) {
        if (!gradle) return DEFAULT_JAVA_VERSION
        def patterns = [
            /JavaLanguageVersion\.of\(\s*(\d+)\s*\)/,
            /JavaVersion\.VERSION_(?:1_)?(\d+)/,
            /sourceCompatibility\s*=\s*['"]?(?:1\.)?(\d+)/,
        ]
        for (p in patterns) {
            def m = (gradle =~ p)
            if (m.find()) return m.group(1)
        }
        return DEFAULT_JAVA_VERSION
    }

    // ------------------------------------------------------------------ Python

    @NonCPS
    static Map detectPython(Map<String, String> contents, Set<String> files, String djangoWsgiModule) {
        String deps = ((contents['requirements.txt'] ?: '') + '\n' + (contents['pyproject.toml'] ?: '')).toLowerCase()
        Map r = [type: 'python', pythonVersion: DEFAULT_PYTHON_VERSION]

        if (files.contains('manage.py') || deps.contains('django')) {
            String module = djangoWsgiModule ?: 'config.wsgi'
            r.framework = 'django'
            r.startCommand = "gunicorn --bind 0.0.0.0:8000 ${module}".toString()
        } else if (deps.contains('fastapi')) {
            String module = files.contains('app/main.py') ? 'app.main' : 'main'
            r.framework = 'fastapi'
            r.startCommand = "uvicorn ${module}:app --host 0.0.0.0 --port 8000".toString()
        } else if (deps.contains('flask')) {
            String module = files.contains('app.py') ? 'app' : (files.contains('wsgi.py') ? 'wsgi' : 'app')
            r.framework = 'flask'
            r.startCommand = "gunicorn --bind 0.0.0.0:8000 ${module}:app".toString()
        } else {
            r.framework = 'plain'
            r.startCommand = files.contains('app.py') ? 'python app.py' : 'python main.py'
        }
        r.reason = "found Python project (${r.framework})".toString()
        return r
    }

    // ------------------------------------------------------------------ helpers

    @NonCPS
    static Integer exposedPort(String dockerfile) {
        if (!dockerfile) return null
        def m = (dockerfile =~ /(?m)^\s*EXPOSE\s+(\d+)/)
        return m.find() ? (m.group(1) as Integer) : null
    }

    /** JsonSlurperClassic returns plain (Serializable) HashMaps, unlike JsonSlurper's LazyMap. */
    @NonCPS
    static Map parseJson(String text) {
        if (!text?.trim()) return [:]
        try {
            def parsed = new JsonSlurperClassic().parseText(text)
            return (parsed instanceof Map) ? (parsed as Map) : [:]
        } catch (Exception ignored) {
            return [:]
        }
    }
}
