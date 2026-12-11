// =============================================================================
// 02 — Building blocks: calling the library steps ONE BY ONE
//
// This is what autoPipeline (03+) does for you, written out by hand so you
// can see every step. Use this style when a project needs a custom order or
// an extra stage the automatic pipeline doesn't have.
//
// Steps used (all in vars/):
//   detectProject, resolveDockerfile, prepareSources, codeQualityScan,
//   dependenciesCheck, dockerBuild, trivyScan, generateSbom, imagePush
//
// Jenkins needs: see docs/02-jenkins-setup.md (plugins, tools, credentials)
// =============================================================================
@Library("my-shared-lib@main") _

// Shared between stages; filled in the Detect stage
Map app = [:]
String image

pipeline {
    agent any

    stages {
        stage('Git Checkout') {
            steps {
                git 'https://github.com/keoKAY/reactjs-devop8-template.git'
            }
        }

        stage('Detect') {
            steps {
                script {
                    // What is this project? -> [type: 'react', buildDir: 'build', ...]
                    app = detectProject(path: '.')
                    app.name = 'reactjs-special'
                    app.imageName = 'reactjs-special'
                    app.label = 'React'
                    app.language = 'javascript'
                    echo "Detected: ${app.type} (${app.reason})"

                    // Use the repo's Dockerfile, or write one from resources/docker/
                    resolveDockerfile(app)
                }
            }
        }

        stage('Install dependencies') {
            steps {
                script {
                    // npm ci inside node:22-alpine, so Dependency-Check sees node_modules
                    prepareSources(app)
                }
            }
        }

        stage('SonarQube + Quality Gate') {
            steps {
                script {
                    codeQualityScan(app: app, version: "1.0.${env.BUILD_NUMBER}",
                                    sonar: [qualityGate: true])
                }
            }
        }

        stage('OWASP Dependency Check') {
            steps {
                script {
                    dependenciesCheck(name: env.JOB_NAME, outDir: 'reports/dependency-check')
                }
            }
        }

        stage('Build Image') {
            steps {
                script {
                    image = dockerBuild(
                        imageName : app.imageName,
                        dockerfile: app.dockerfile,
                        buildArgs : app.buildArgs,   // e.g. NODE_VERSION, BUILD_DIR
                    )
                }
            }
        }

        stage('Trivy + SBOM') {
            steps {
                script {
                    // failOn CRITICAL: the build stops here and nothing is pushed
                    trivyScan(image: image, reportDir: 'reports/trivy', failOn: 'CRITICAL')
                    generateSbom(image: image, output: 'reports/sbom.cdx.json')
                }
            }
        }

        stage('Push') {
            steps {
                script {
                    imagePush(
                        image     : image,
                        repository: app.imageName,
                        tag       : "1.0.${env.BUILD_NUMBER}",
                        registry  : [url: 'docker.io', credentialsId: 'DOCKERHUB'],
                    )
                }
            }
        }
    }
}
