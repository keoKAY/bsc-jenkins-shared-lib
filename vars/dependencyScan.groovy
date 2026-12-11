
// Function used for checking the project dependencies 

def call(Map config = [:]){
    def projectName = config.name
    def scanPath = config.scanPath ?: '.'
    def reportDir = config.reportDir ?: 'dependency-check-report'
    def nvdCredentials = config.nvdCredentialsId ?: 'nvd-api-key'

    def failOnCritical = config.failOnCritical ?: 1 
    def failOnHigh = config.failOnHigh ?: 1 

    def scanExcludes = config.scanExcludes ?: []
    def excludeArguments = scanExcludes.collect {
        "--exclude '${it}'"
    }.join('\n')

     def retireJsArgument = disableRetireJs ?
        '--disableRetireJs' : ''
    script{
            sh """
            mkdir -p '${reportDir}'
            """
            dependencyCheck(
                    nvdCredentialsId: nvdCredentials,
                    additionalArguments: """
                        --project "${projectName}"
                        --scan "${scanPath}"
                        --out "${reportDir}"
                        --format XML
                        --format HTML
                        --prettyPrint
                        --disableYarnAudit
                        ${retireJsArgument}
                        ${excludeArguments}
                    """,
                    odcInstallation: 'OWASP-Dependency-Check'
                )
                // Publish the vulnerability result 

             dependencyCheckPublisher(
                    pattern: '**/dependency-check-report.xml',
                    failedTotalCritical: failOnCritical,
                    failedTotalHigh: failOnHigh, 
                    stopBuild: true 
                )
            // Archive reports
            archiveArtifacts(
                artifacts: '${reportDir}/*',
                allowEmptyArchive: false
            )

        echo 'Dependency-Check completed!'
    }
}