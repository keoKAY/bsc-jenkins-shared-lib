// Filename: sonarScanV2.groovy
def call(Map config = [:]){
    def key=config.key  
    def command = config.command 
    if(!key || !command ){
        error "Sonarqube need project key and command to work! "
    }
    script{
        def scannerHome = tool 'sonar-scanner' 
        withSonarQubeEnv(
                credentialsId: 'SONARQUBE-TOKEN',
                installationName: 'sonar-scanner') {
                    script{
                        sh """
                        ${command}
                        """   
              }
            }
        
        // Webhook Configuration inside Sonarqube Server 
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