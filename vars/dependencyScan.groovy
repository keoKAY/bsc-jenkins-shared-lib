
def call(Map config = [:]) {

    def projectName = config.name ?: 'Application'
    def scanPath = config.scanPath ?: '.'
    def reportDir = config.reportDir ?: 'dependency-check-report'
    def nvdCredentials = config.nvdCredentialsId ?: 'nvd-api-key'

    // Preserve zero as a valid threshold
    def failOnCritical = config.containsKey('failOnCritical') ?
        config.failOnCritical : 1

    def failOnHigh = config.containsKey('failOnHigh') ?
        config.failOnHigh : 1

    // RetireJS configuration
    def disableRetireJs = config.disableRetireJs ?: false

    // Exclusions
    def scanExcludes = config.scanExcludes ?: []

    def excludeArguments = scanExcludes.collect {
        "--exclude '${it}'"
    }.join('\n')

    def retireJsArgument = disableRetireJs ?
        '--disableRetireJs' : ''

    script {

        sh "mkdir -p '${reportDir}'"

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

        // Verify generated reports
        sh """
            test -s '${reportDir}/dependency-check-report.xml'
            test -s '${reportDir}/dependency-check-report.html'
        """

        // Archive reports before enforcing thresholds
        archiveArtifacts(
            artifacts: "${reportDir}/*",
            allowEmptyArchive: false
        )

        // Publish vulnerability results
        dependencyCheckPublisher(
            pattern: "${reportDir}/dependency-check-report.xml",
            failedTotalCritical: failOnCritical,
            failedTotalHigh: failOnHigh,
            stopBuild: false 
        )
        // stopBuild: true mean stop , false mean don't stop

        echo "Dependency-Check completed for ${projectName}"
    }
}
