// =============================================================================
// dependenciesCheck — OWASP Dependency-Check: are we using libraries with
// known vulnerabilities (CVEs)?
//
// Usage (original form, still works):
//   dependenciesCheck(name: "${env.JOB_NAME}")
//
// Usage (everything optional except name):
//   dependenciesCheck(
//       name               : 'shop-frontend',
//       scanPath           : 'frontend',                  // default '.'
//       outDir             : 'reports/frontend/dependency-check',
//       failedTotalCritical: 1,                            // fail at >= 1 critical
//       failedTotalHigh    : 1,                            // fail at >= 1 high
//       extraArgs          : '--enableExperimental',       // e.g. Python analysers
//       odcInstallation    : 'OWASP-Dependency-Check',     // Manage Jenkins > Tools
//       nvdCredentialsId   : 'nvd-api-key',                // Secret text: NVD API key
//   )
//
// Needs the "OWASP Dependency-Check" Jenkins plugin. Dependencies must be
// installed first (node_modules, jars): autoPipeline runs prepareSources for that.
// =============================================================================
def call(Map config = [:]) {
    String projectName = config.name ?: env.JOB_NAME
    String scanPath = config.scanPath ?: '.'
    String outDir = config.outDir ?: 'dependency-check-report'
    String extraArgs = config.extraArgs ?: ''

    sh "mkdir -p '${outDir}'"

    dependencyCheck(
        odcInstallation: config.odcInstallation ?: 'OWASP-Dependency-Check',
        nvdCredentialsId: config.nvdCredentialsId ?: 'nvd-api-key',
        additionalArguments: """
            --project "${projectName}"
            --scan "${scanPath}"
            --out "${outDir}"
            --format XML
            --format HTML
            --prettyPrint
            --disableYarnAudit
            ${extraArgs}
        """
    )

    // Publishes the results on the build page and FAILS the build when the
    // thresholds are reached (stopBuild: true).
    dependencyCheckPublisher(
        pattern: "${outDir}/dependency-check-report.xml",
        failedTotalCritical: config.containsKey('failedTotalCritical') ? config.failedTotalCritical : 1,
        failedTotalHigh: config.containsKey('failedTotalHigh') ? config.failedTotalHigh : 1,
        stopBuild: true
    )

    archiveArtifacts(artifacts: "${outDir}/*", allowEmptyArchive: false)
    echo "Dependency-Check completed for ${projectName}!"
}
