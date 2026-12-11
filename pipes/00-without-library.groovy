// =============================================================================
// 00 — A pipeline WITHOUT the shared library (the starting point of the course)
//
// Everything is written by hand: Sonar, Quality Gate, docker build, push.
// Copy this into 10 projects and you have 10 copies to fix when something
// changes. That is the problem the shared library solves; compare with 03.
//
// ⚠️  Kept for teaching. Two things here are NOT good practice; see 02 for the fix:
//    - `docker login -p $PASS` puts the password on the command line
//    - the image is pushed without any vulnerability scan
// =============================================================================
pipeline {
    agent any

    environment{
        DH_IMAGE="reactjs-special"
        TAG="v1.0.${env.BUILD_NUMBER}"
        FULL_IMAGE="${DH_IMAGE}:${TAG}"
    }

 
    stages {
        stage('Git Checkout') {
            steps {
                git 'https://github.com/keoKAY/reactjs-devop8-template.git'
            }
        }

        stage('Sonarqube Scan '){
            environment {
                scannerHome= tool 'sonar-scanner' 
            }

            steps{
                withSonarQubeEnv(
                    credentialsId: 'SONARQUBE-TOKEN',
                 installationName: 'sonar-scanner') {
                script{
                    def projectKey = 'reactjs-ite-template' 
                    def projectName = 'ReactjsITEtemplate'
                    def projectVersion = '1.0.0' 
                    
                    sh """
                    ${scannerHome}/bin/sonar-scanner \
                    -Dsonar.projectKey=${projectKey} \
                    -Dsonar.projectName="${projectName}" \
                    -Dsonar.projectVersion=${projectVersion} \
                     """   
                        
                        }
            }

            } 
        }
        
        stage("Wait for Quality Gate"){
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
                        sh """
                        docker build -t ${DH_IMAGE}:${TAG} -f prod.Dockerfile . 
                        """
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
