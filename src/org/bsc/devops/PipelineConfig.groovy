package org.bsc.devops

import com.cloudbees.groovy.cps.NonCPS

/**
 * PipelineConfig — the default settings of autoPipeline, and how a user's
 * Jenkinsfile map is merged on top of them.
 *
 * "Automatic configuration" means a Jenkinsfile can be as small as:
 *
 *     @Library('my-shared-lib@main') _
 *     autoPipeline()
 *
 * Everything below is the default; users override only what they need:
 *
 *     autoPipeline(
 *         registry: [namespace: 'myteam'],
 *         deploy  : [enabled: true, host: 'deploy@10.0.0.5', domain: 'shop.example.com'],
 *     )
 *
 * The full reference with explanations is docs/07-configuration-reference.md.
 * Keep the two in sync when you add an option!
 */
class PipelineConfig implements Serializable {

    @NonCPS
    static Map defaults() {
        return [
            // ---------------------------------------------------------- source
            name     : null,      // project name; default = git repo name
            git      : [url: null, branch: 'main', credentialsId: null], // only for non-SCM jobs; else `checkout scm`

            // ---------------------------------------------------------- discovery
            apps     : null,      // explicit list [[name:'web', path:'frontend'], ...]; null = auto-discover
            overrides: [:],       // per-app settings keyed by app name: [web: [port: 3000, domain: '...']]
            discovery: [maxDepth: 3],

            // ---------------------------------------------------------- stages
            prepare  : [enabled: true],
            sonar    : [
                enabled                  : true,
                toolName                 : 'sonar-scanner',      // Manage Jenkins > Tools > SonarQube Scanner
                installationName         : 'sonar-scanner',      // Manage Jenkins > System > SonarQube servers
                credentialsId            : 'SONARQUBE-TOKEN',
                qualityGate              : true,                 // needs the SonarQube -> Jenkins webhook
                qualityGateTimeoutMinutes: 10,
                projectKeyPrefix         : '',
            ],
            dependencyCheck: [
                enabled            : true,
                odcInstallation    : 'OWASP-Dependency-Check',
                nvdCredentialsId   : 'nvd-api-key',
                failedTotalCritical: 1,     // fail the build at >= 1 critical finding
                failedTotalHigh    : 1,     // fail the build at >= 1 high finding
            ],
            trivy    : [
                enabled      : true,
                image        : 'aquasec/trivy:latest',
                severity     : 'CRITICAL,HIGH',   // what goes into the report
                failOn       : 'CRITICAL',        // what blocks the push ('' = never block)
                ignoreUnfixed: true,
                failBuild    : true,              // false = mark UNSTABLE instead of FAILED
            ],
            sbom     : [enabled: true, format: 'cyclonedx'],

            // ---------------------------------------------------------- image
            image    : [
                tag      : null,    // default "<BUILD_NUMBER>-<short git sha>"
                buildArgs: [:],     // extra --build-arg for every app
            ],
            registry : [
                enabled       : true,
                url           : 'docker.io',
                credentialsId : 'DOCKERHUB',         // username/password credential
                namespace     : null,                // default = the credential's username
                latestBranches: ['main', 'master'],  // also push :latest from these branches
            ],

            // ---------------------------------------------------------- deploy
            deploy   : [
                enabled              : false,
                branches             : ['main', 'master'], // only deploy from these branches
                method               : 'run',             // 'run' (docker run) or 'compose'
                host                 : null,              // 'user@ip' of the Docker worker; null = this agent
                sshPort              : 22,
                sshCredentialsId     : 'DEPLOY-SSH',      // "SSH Username with private key" credential
                network              : 'traefik',         // Docker network shared with Traefik
                domain               : null,              // single app: shop.example.com; monorepo: use overrides
                traefik              : [
                    enabled     : true,
                    entrypoint  : 'web',                  // 'websecure' when Traefik terminates TLS
                    certResolver: null,                   // e.g. 'letsencrypt'
                ],
                hostPort             : null,              // publish a port when NOT using Traefik
                env                  : [:],               // plain environment variables
                envFileCredentialsId : null,              // "Secret file" credential with KEY=VALUE lines
                composeFile          : null,              // your own compose file (method 'compose')
                healthCheck          : [path: '/', retries: 12, intervalSeconds: 5],
            ],

            // ---------------------------------------------------------- housekeeping
            cleanup  : [removeLocalImages: true],
        ]
    }

    /** defaults() + user map, merged recursively. */
    @NonCPS
    static Map build(Map userConfig) {
        return deepMerge(defaults(), userConfig ?: [:])
    }

    /**
     * Merge `override` into `base`. Nested maps are merged key by key, so
     * `deploy: [enabled: true]` keeps every other deploy default.
     * Lists and plain values are replaced as a whole.
     */
    @NonCPS
    static Map deepMerge(Map base, Map override) {
        Map result = new LinkedHashMap(base)
        override.each { key, value ->
            if (value instanceof Map && result[key] instanceof Map) {
                result[key] = deepMerge(result[key] as Map, value as Map)
            } else {
                result[key] = value
            }
        }
        return result
    }

    /** Returns a list of human readable problems; empty list = config is fine. */
    @NonCPS
    static List<String> validate(Map cfg) {
        List<String> problems = []
        if (cfg.deploy.enabled) {
            if (!cfg.registry.enabled) {
                problems << 'deploy.enabled=true needs registry.enabled=true: the Docker worker pulls the image from the registry.'
            }
            if (!(cfg.deploy.method in ['run', 'compose'])) {
                problems << "deploy.method must be 'run' or 'compose', got '${cfg.deploy.method}'".toString()
            }
        }
        if (cfg.apps != null) {
            if (!(cfg.apps instanceof List) || cfg.apps.isEmpty()) {
                problems << 'apps must be a non-empty list like [[name: "web", path: "frontend"]]'
            } else {
                cfg.apps.eachWithIndex { a, i ->
                    if (!(a instanceof Map) || !a.path) problems << "apps[${i}] needs a 'path'".toString()
                }
            }
        }
        return problems
    }
}
