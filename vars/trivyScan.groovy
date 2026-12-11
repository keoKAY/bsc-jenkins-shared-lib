// =============================================================================
// trivyScan — scan a built Docker image for vulnerable OS packages and
// libraries with Trivy, publish the report, and (optionally) block the pipeline.
//
// Usage:
//   trivyScan(image: 'shop:42-a1b2c3d')
//
//   trivyScan(
//       image        : 'shop:42-a1b2c3d',
//       reportDir    : 'reports/shop/trivy',     // default 'reports/trivy'
//       severity     : 'CRITICAL,HIGH',          // what goes into the report
//       failOn       : 'CRITICAL',               // what blocks the pipeline ('' = never)
//       failBuild    : true,                     // false = UNSTABLE instead of FAILED
//       ignoreUnfixed: true,                     // skip CVEs that have no fix yet
//       trivyImage   : 'aquasec/trivy:latest',
//       reportName   : 'Trivy - shop',           // tab name on the build page
//   )
//
// Trivy itself runs as a container, so it does not need to be installed.
// Reports are written by redirecting Trivy's stdout (`> file`) instead of
// mounting the workspace: the files then belong to the Jenkins user, not root.
//
// Returns 'PASSED', 'FAILED' (failBuild=false) or 'SKIPPED' (no failOn).
// =============================================================================
def call(Map config = [:]) {
    String image = config.image
    if (!image) {
        error 'trivyScan needs image: "name:tag"'
    }
    String reportDir = config.reportDir ?: 'reports/trivy'
    String severity = config.severity ?: 'CRITICAL,HIGH'
    String failOn = config.containsKey('failOn') ? (config.failOn ?: '') : 'CRITICAL'
    boolean failBuild = config.failBuild != false
    String unfixed = config.ignoreUnfixed == false ? '' : '--ignore-unfixed'
    String trivyImage = config.trivyImage ?: 'aquasec/trivy:latest'

    // The docker socket lets Trivy read the local image; the named volume
    // caches the vulnerability database between builds (much faster).
    String trivy = "docker run --rm -v /var/run/docker.sock:/var/run/docker.sock -v trivy-cache:/root/.cache/ " +
                   "${trivyImage} image --quiet --scanners vuln ${unfixed}"

    sh """
        mkdir -p '${reportDir}'
        echo '🔍 Trivy: scanning ${image} for ${severity} vulnerabilities'
        ${trivy} --severity ${severity} --format table ${image} | tee '${reportDir}/trivy-report.txt'
        ${trivy} --severity ${severity} --format json ${image} > '${reportDir}/trivy-report.json'
        ${trivy} --severity ${severity} --format template --template '@/contrib/html.tpl' ${image} > '${reportDir}/trivy-report.html'
    """

    archiveArtifacts(artifacts: "${reportDir}/trivy-report.*", allowEmptyArchive: false)
    publishHTML(target: [
        reportName           : config.reportName ?: 'Trivy Security Report',
        reportDir            : reportDir,
        reportFiles          : 'trivy-report.html',
        reportTitles         : 'Trivy Vulnerability Report',
        keepAll              : true,
        alwaysLinkToLastBuild: true,
        allowMissing         : false,
    ])

    if (!failOn) {
        echo 'ℹ️  Trivy gate disabled (failOn is empty): report only'
        return 'SKIPPED'
    }

    // The gate: --exit-code 1 makes Trivy exit with 1 when it finds anything at `failOn` level.
    int status = sh(returnStatus: true,
                    script: "${trivy} --severity ${failOn} --exit-code 1 --format table ${image} > /dev/null")
    if (status == 0) {
        echo "✅ Trivy: no ${failOn} vulnerabilities in ${image}"
        return 'PASSED'
    }
    if (status != 1) {
        error "Trivy could not scan ${image} (exit code ${status})"
    }

    String message = "❌ Trivy found ${failOn} vulnerabilities in ${image}. See ${reportDir}/trivy-report.html"
    if (failBuild) {
        error message
    }
    unstable(message)
    return 'FAILED'
}
