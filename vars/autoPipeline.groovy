// =============================================================================
// autoPipeline — the complete, automatic CI/CD pipeline in ONE step.
//
// Smallest possible Jenkinsfile:
//
//   @Library('my-shared-lib@main') _
//   autoPipeline()
//
// Stages (each loops over every app found in the repo):
//
//   Checkout ─► Discover ─► Prepare ─► Code Quality ─► Dependency Check
//            ─► Build Images ─► Image Security ─► Push ─► Deploy
//
//   Checkout          checkout scm (or git url from config)
//   Discover          detect project type(s), resolve Dockerfiles   [discoverApps, resolveDockerfile]
//   Prepare           install deps / compile for the scanners       [prepareSources]
//   Code Quality      SonarQube + Quality Gate                      [codeQualityScan]
//   Dependency Check  OWASP Dependency-Check                        [dependenciesCheck]
//   Build Images      docker build                                  [dockerBuild]
//   Image Security    Trivy scan + SBOM                             [trivyScan, generateSbom]
//   Push              ONLY reached when every check above passed    [imagePush]
//   Deploy            remote Docker worker + Traefik + rollback     [deployApp]
//
// Every option and its default: src/org/bsc/devops/PipelineConfig.groovy
// and docs/07-configuration-reference.md
// =============================================================================
import org.bsc.devops.Naming
import org.bsc.devops.PipelineConfig

def call(Map userConfig = [:]) {
    Map cfg = PipelineConfig.build(userConfig)
    List<String> problems = PipelineConfig.validate(cfg)
    if (problems) {
        error "autoPipeline configuration problems:\n - ${problems.join('\n - ')}"
    }

    // Shared between stages. Declared OUTSIDE `pipeline {}` so every stage's
    // script block sees (and updates) the same objects.
    List apps = []
    Map ctx = [:]   // build-wide facts: projectName, commit, tag, branch, deployAllowed

    pipeline {
        agent any

        options {
            skipDefaultCheckout()          // we check out ourselves in the Checkout stage
            disableConcurrentBuilds()      // two deploys of the same app at once = trouble
            buildDiscarder(logRotator(numToKeepStr: '20'))
            timeout(time: 60, unit: 'MINUTES')
        }

        stages {
            stage('Checkout') {
                steps {
                    script {
                        String scmBranch = null
                        if (cfg.git?.url) {
                            Map gitArgs = [url: cfg.git.url, branch: cfg.git.branch ?: 'main']
                            if (cfg.git.credentialsId) {
                                gitArgs.credentialsId = cfg.git.credentialsId
                            }
                            git(gitArgs)
                            scmBranch = cfg.git.branch ?: 'main'
                        } else {
                            def scmVars
                            try {
                                scmVars = checkout(scm)
                            } catch (MissingPropertyException e) {
                                error 'This job is not connected to a Git repository (no `scm`). Use "Pipeline script from SCM" / Multibranch, or pass autoPipeline(git: [url: "https://..."])'
                            }
                            scmBranch = scmVars?.GIT_BRANCH
                        }

                        // Reports from the previous build must not be archived again
                        sh 'rm -rf reports .ci'

                        String remote = sh(returnStdout: true, script: 'git config --get remote.origin.url || true').trim()
                        ctx.commit = sh(returnStdout: true, script: 'git rev-parse --short HEAD').trim()
                        ctx.commitFull = sh(returnStdout: true, script: 'git rev-parse HEAD').trim()
                        ctx.projectName = Naming.sanitize(cfg.name ?: Naming.repoName(remote, env.JOB_NAME))
                        ctx.branch = Naming.branch(env.BRANCH_NAME, scmBranch)
                        ctx.tag = cfg.image.tag ?: "${env.BUILD_NUMBER}-${ctx.commit}"
                        ctx.source = remote
                        ctx.deployAllowed = cfg.deploy.enabled &&
                            (!ctx.branch || !cfg.deploy.branches || cfg.deploy.branches.contains(ctx.branch))

                        echo """\
                        |📌 project : ${ctx.projectName}
                        |   branch  : ${ctx.branch ?: 'unknown'}
                        |   commit  : ${ctx.commit}
                        |   tag     : ${ctx.tag}
                        |   deploy  : ${cfg.deploy.enabled ? (ctx.deployAllowed ? 'yes' : "no (branch '${ctx.branch}' not in ${cfg.deploy.branches})") : 'disabled'}""".stripMargin()
                    }
                }
            }

            stage('Discover') {
                steps {
                    script {
                        apps = discoverApps(cfg, ctx)
                        for (Map app in apps) {
                            resolveDockerfile(app, cfg.image.buildArgs)
                        }
                        echo "Detected ${apps.size()} app(s):\n" + Naming.summaryTable(apps)
                        for (Map app in apps) {
                            echo "   ${app.name}: ${app.label} because ${app.reason}"
                        }
                    }
                }
            }

            stage('Prepare') {
                when { expression { cfg.prepare.enabled && (cfg.sonar.enabled || cfg.dependencyCheck.enabled) } }
                steps {
                    script {
                        for (Map app in apps) {
                            stage("Prepare: ${app.name}") {
                                prepareSources(app)
                            }
                        }
                    }
                }
            }

            stage('Code Quality') {
                when { expression { cfg.sonar.enabled } }
                steps {
                    script {
                        for (Map app in apps) {
                            stage("SonarQube: ${app.name}") {
                                app.sonarKey = codeQualityScan(app: app, version: ctx.tag, sonar: cfg.sonar)
                            }
                        }
                    }
                }
            }

            stage('Dependency Check') {
                when { expression { cfg.dependencyCheck.enabled } }
                steps {
                    script {
                        for (Map app in apps) {
                            stage("Dependency-Check: ${app.name}") {
                                dependenciesCheck(cfg.dependencyCheck + [
                                    name     : app.imageName,
                                    scanPath : app.path,
                                    outDir   : "reports/${app.name}/dependency-check",
                                    extraArgs: app.language == 'python' ? '--enableExperimental' : '',
                                ])
                            }
                        }
                    }
                }
            }

            stage('Build Images') {
                steps {
                    script {
                        for (Map app in apps) {
                            stage("Build: ${app.name}") {
                                app.image = dockerBuild(
                                    imageName : app.imageName,
                                    tag       : ctx.tag,
                                    dockerfile: app.dockerfile,
                                    context   : app.path,
                                    buildArgs : app.buildArgs,
                                    labels    : [
                                        'org.opencontainers.image.title'   : app.imageName,
                                        'org.opencontainers.image.revision': ctx.commitFull,
                                        'org.opencontainers.image.source'  : ctx.source ?: 'unknown',
                                        'org.opencontainers.image.version' : ctx.tag,
                                    ]
                                )
                            }
                        }
                    }
                }
            }

            stage('Image Security') {
                when { expression { cfg.trivy.enabled || cfg.sbom.enabled } }
                steps {
                    script {
                        for (Map app in apps) {
                            stage("Trivy: ${app.name}") {
                                if (cfg.trivy.enabled) {
                                    app.trivy = trivyScan(
                                        image        : app.image,
                                        reportDir    : "reports/${app.name}/trivy",
                                        reportName   : "Trivy - ${app.name}",
                                        severity     : cfg.trivy.severity,
                                        failOn       : cfg.trivy.failOn,
                                        failBuild    : cfg.trivy.failBuild,
                                        ignoreUnfixed: cfg.trivy.ignoreUnfixed,
                                        trivyImage   : cfg.trivy.image,
                                    )
                                }
                                if (cfg.sbom.enabled) {
                                    generateSbom(
                                        image     : app.image,
                                        format    : cfg.sbom.format,
                                        output    : "reports/${app.name}/sbom.${cfg.sbom.format == 'cyclonedx' ? 'cdx' : 'spdx'}.json",
                                        trivyImage: cfg.trivy.image,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // "Push after security validation": a failed Sonar gate, Dependency-Check
            // or Trivy gate has already stopped the build, so reaching this stage
            // means every check passed.
            stage('Push') {
                when { expression { cfg.registry.enabled } }
                steps {
                    script {
                        boolean latest = ctx.branch && cfg.registry.latestBranches?.contains(ctx.branch)
                        for (Map app in apps) {
                            stage("Push: ${app.name}") {
                                app.pushedImage = imagePush(
                                    image     : app.image,
                                    repository: app.imageName,
                                    tag       : ctx.tag,
                                    extraTags : latest ? ['latest'] : [],
                                    registry  : cfg.registry,
                                )
                            }
                        }
                    }
                }
            }

            stage('Deploy') {
                when { expression { ctx.deployAllowed } }
                steps {
                    script {
                        for (Map app in apps) {
                            if (app.deploy == false) {
                                echo "⏭️  ${app.name}: deploy disabled by overrides"
                                continue
                            }
                            stage("Deploy: ${app.name}") {
                                app.container = deployApp(app: app, image: app.pushedImage,
                                                          deploy: cfg.deploy, registry: cfg.registry)
                            }
                        }
                    }
                }
            }
        }

        post {
            always {
                script {
                    archiveArtifacts(artifacts: 'reports/**, **/Dockerfile.generated, .ci/deploy/**',
                                     allowEmptyArchive: true)
                    if (cfg.cleanup.removeLocalImages) {
                        for (Map app in apps) {
                            if (app.image) {
                                // Removing by image ID removes every tag (local, registry, latest)
                                sh "docker rmi -f \$(docker image inspect -f '{{.Id}}' ${app.image}) >/dev/null 2>&1 || true"
                            }
                        }
                    }
                }
            }
            success {
                script {
                    List<String> lines = []
                    for (Map app in apps) {
                        lines << "${app.name}: ${app.pushedImage ?: app.image ?: '-'}"
                    }
                    currentBuild.description = lines.join('<br>')
                    echo "🎉 Pipeline finished\n${lines.join('\n')}"
                }
            }
            failure {
                echo '💥 Pipeline failed. Open the failing stage log; security reports are under "Build Artifacts > reports/".'
            }
        }
    }
}
