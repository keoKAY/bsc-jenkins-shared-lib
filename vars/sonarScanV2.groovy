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
         def qualityGate = waitForQualityGate()

        echo "SonarQube Quality Gate Status: ${qualityGate.status}"

        if (qualityGate.status != 'OK') {
            error "SonarQube Quality Gate failed: ${qualityGate.status}"
        }
        }
}