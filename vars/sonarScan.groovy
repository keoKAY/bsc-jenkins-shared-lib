// Usage: sonarqube code scanning and wait for quality gate 
def call(String name, String key , String version){
   
    script{
        def scannerHome = tool 'sonar-scanner' 
        withSonarQubeEnv(
                credentialsId: 'SONARQUBE-TOKEN',
                installationName: 'sonar-scanner') {
                    script{
                        sh """
                        ${scannerHome}/bin/sonar-scanner \
                        -Dsonar.projectKey=${key} \
                        -Dsonar.projectName="${name}" \
                        -Dsonar.projectVersion=${version} \
                        """   
                            
                            }
                }
        
        // Include the wait for the qualitygate 
         // Wait for SonarQube Quality Gate
        timeout(time: 5, unit: 'MINUTES') {
            def qualityGate = waitForQualityGate()
            if (qualityGate.status != 'OK') {
                error "SonarQube Quality Gate failed: ${qualityGate.status} ❌"
            }
            echo "SonarQube Quality Gate passed! ✅"
        }
        }
}