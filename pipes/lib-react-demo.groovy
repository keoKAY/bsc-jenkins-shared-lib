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
                failOnCritical: 1,
                failOnHigh: 1
            )
        }
    }
    
     stage('Sonarqube Scan V2'){
             environment {
                scannerHome= tool 'sonar-scanner' 
            }

            steps{
                script{
                    def key = "reactjs-project"
                    sonarScanV2(
                        key: "$key", 
                        command: "${scannerHome}/bin/sonar-scanner \
                    -Dsonar.projectKey=${key} "
                    )
                }
            } 
        }
        stage('Sonarqube Scan '){
            when { 
                expression { false }
            }
            steps{
                script{
                    sonarScan("ReactProject","react-project","1.0.0")
                }
            } 
        } 
        stage("Wait for Quality Gate"){
            when {
                expression { true  }
            }
            steps{
                script{
                    def qg = waitForQualityGate()
                    if ( qg.status != 'OK'){
                        sh """
                        echo " No need to build since you QG is failed "
                        """

                        currentBuild.result='FAILURE'
                        error("Quality Gate is Failed !! ")
                        return 
                    }else {
                        // quality gate is passed ! 
                        echo "Quality of code is okay!! "
                        currentBuild.result='SUCCESS'
                    }
                }
            }
        }
        stage('Build Image') {
                    steps {
                        script {
                            def imageName = dockerBuild(
                                imageName: "${DH_IMAGE}", 
                                dockerfile: "demo.Dockerfile", 
                                template: "react.Dockerfile"
                            )
                        }
                    }
                
                }
        stage("Push"){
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

}
