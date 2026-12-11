
// Function used for checking the project dependencies 
def call(Map config = [:]){
    def projectName = config.name ?: 'Application'
    def scanPath = config.scanPath ?: '.' // current directory 
    def reportDir= config.reportDir ?: 'dependency-check-report'
    
    // failOnCritical 
    // failOnHigh 
 
    // Exclude vs Include 
    // Exclude : files or directory that will be skipped when scan
    def scanExcludes = config.scanExcludes ?: []
    def excludeArguments = scanExcludes.collect {
        "--exclude '${it}'"
    }.join('\n')

    script{
            sh """
            mkdir -p '${reportDir}'
            """
            dependencyCheck(
                    nvdCredentialsId: "nvd-api-key",
                    additionalArguments: """
                        --project "${projectName}"
                        --scan "${scanPath}"
                        --out "${reportDir}"
                        --format XML
                        --format HTML
                        --prettyPrint
                        --disableYarnAudit
                        ${excludeArguments}
                    """,
                    odcInstallation: 'OWASP-Dependency-Check'
                )

            // Publish vulnerability results reports  
             dependencyCheckPublisher(
                    pattern: '**/dependency-check-report.xml',
                    // failedTotalCritical: 0,
                    // failedTotalHigh: 0 , 
                    stopBuild: false  
                )
        echo 'Dependency-Check completed!'
    }
}