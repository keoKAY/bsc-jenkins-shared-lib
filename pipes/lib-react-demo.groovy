@Library("my-shared-lib@version2") _
pipeline {
    agent any

    tools {
        nodejs 'node-v22'
    }
    environment{
        DH_IMAGE="reactjs-special"
        TAG="v1.0.${env.BUILD_NUMBER}"
        FULL_IMAGE="${DH_IMAGE}:${TAG}"

        // trivy scan configuration 
        TRIVY_IMAGE="aquasec/trivy:latest"
        TRIVY_SEVERITY="CRITICAL,HIGH"
    }

 
    stages {
        stage('Git Checkout') {
            steps {
                git 'https://github.com/keoKAY/reactjs-devop8-template.git'
            }
        }
    stage("Install Dependencies "){
        steps{
            sh 'npm ci' // clean install 
        }
    }
    stage('Dependency Check') {
        steps {
            dependencyScan(
                name: 'React Application',
                scanPath: '.',
                reportDir: 'dependency-check-report',
                disableRetireJs: true,
                scanExcludes: [
                    '**/node_modules/**',
                    '**/build/**',
                    '**/dist/**',
                    '**/.next/**',
                    '**/coverage/**',
                    '**/.git/**'
                ],
                // these are the condition that cause the failures
                // to avoid error we can change it to zero instead  
                failOnCritical: 0,
                failOnHigh: 0
            )
        }
    }
    
     stage('Sonarqube Scan'){
             environment {
                scannerHome= tool 'sonar-scanner' 
            }

            steps{
                script{
                    def key = "reactjs-project"
                    // need to update the wait for qualtiy gate logic 
                    sonarScanV2(
                        key: "$key", 
                        command: "${scannerHome}/bin/sonar-scanner \
                    -Dsonar.projectKey=${key} \
                    -Dsonar.exclusions=**/dependency-check-report/**,**/trivy-report.*,**/trivy-templates/**,**/node_modules/**,**/dist/**,**/coverage/**"
                    )
                }
            } 
        }

        stage('Build Image') {
                    steps {
                        script {
                            def imageName = dockerBuild(
                                imageName: "${FULL_IMAGE}", 
                                dockerfile: "demo.Dockerfile", 
                                template: "react.Dockerfile"
                            )
                        }
                    }
                
                }


          stage("Trivy Image Scan"){
             // --exit-code 1 \
            steps{
                sh """
                docker run --rm \
                    -v /var/run/docker.sock:/var/run/docker.sock \
                    -v trivy-cache:/root/.cache/ \
                    ${TRIVY_IMAGE} image \
                    --scanners vuln \
                    --severity ${TRIVY_SEVERITY} \
                    --ignore-unfixed \
                    --format table \
                    ${FULL_IMAGE}
                """
            }
        }
    stage('Trivy Image Scan & Report') {
        steps {
            script {
            // load the custom HTML template from the shared library (resources/trivy/html.tpl)
            writeFile(
                file: 'trivy-templates/html.tpl',
                text: libraryResource('trivy/html.tpl')
            )
            // stylesheet must sit next to trivy-report.html: Jenkins' default CSP blocks
            // inline <style> but allows CSS files served from Jenkins itself
            writeFile(
                file: 'trivy-report.css',
                text: libraryResource('trivy/trivy-report.css')
            )

            sh """
                set +e
                echo "Generating Trivy JSON report..."

                docker run --rm \
                  -v /var/run/docker.sock:/var/run/docker.sock \
                  -v trivy-cache:/root/.cache/ \
                  -v "\$PWD:/workspace" \
                  -w /workspace \
                  ${TRIVY_IMAGE} image \
                  --scanners vuln \
                  --severity ${TRIVY_SEVERITY} \
                  --ignore-unfixed \
                  --exit-code 1 \
                  --format json \
                  --output trivy-report.json \
                  ${FULL_IMAGE}

                SCAN_STATUS=\$?

                echo "Generating Trivy HTML report..."

                docker run --rm \
                  -v /var/run/docker.sock:/var/run/docker.sock \
                  -v trivy-cache:/root/.cache/ \
                  -v "\$PWD:/workspace" \
                  -w /workspace \
                  ${TRIVY_IMAGE} image \
                  --scanners vuln \
                  --severity ${TRIVY_SEVERITY} \
                  --ignore-unfixed \
                  --format template \
                  --template "@/workspace/trivy-templates/html.tpl" \
                  --output trivy-report.html \
                  ${FULL_IMAGE}

                HTML_STATUS=\$?

                if [ \$HTML_STATUS -ne 0 ]; then
                    exit \$HTML_STATUS
                fi

                exit \$SCAN_STATUS
            """
        }
    }
    }

    
        stage("Push"){
            when{
                expression{false }
            }
            steps{
                withCredentials([usernamePassword(credentialsId: 'DOCKERHUB', passwordVariable: 'PASS', usernameVariable: 'NAME')]) {
                sh """
                    docker tag ${FULL_IMAGE} ${NAME}/${FULL_IMAGE}
                    docker login -u ${NAME} -p ${PASS}
                    docker push ${NAME}/${FULL_IMAGE} 
                    
                    
                """
                }
            }
        }
            }
    post {
        always {
            archiveArtifacts(
                artifacts: 'trivy-report.*',
                allowEmptyArchive: true,
                fingerprint: true
            )

            publishHTML(target: [
                reportName: 'Trivy Security Report',
                reportDir: '.',
                reportFiles: 'trivy-report.html',
                reportTitles: 'Container Vulnerability Report',
                keepAll: true,
                alwaysLinkToLastBuild: true,
                allowMissing: true
            ])
        }
    }

}
