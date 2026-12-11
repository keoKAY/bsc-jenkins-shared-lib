// =============================================================================
// codeQualityScan — SonarQube analysis + (optional) Quality Gate for ONE app.
//
// Usage:
//   codeQualityScan(app: app, version: '42-a1b2c3d', sonar: config.sonar)
//
// What it does:
//   1. builds the sonar-scanner arguments for the app's language
//      (Java needs compiled classes -> run prepareSources first)
//   2. runs the scanner inside withSonarQubeEnv (injects server URL + token)
//   3. waits for SonarQube's verdict (the Quality Gate) and fails the build
//      when the gate is red. Needs a webhook in SonarQube pointing to
//      <jenkins-url>/sonarqube-webhook/   (see docs/02-jenkins-setup.md)
//
// This is the "automatic" version of the older sonarScan / sonarScanV2 steps,
// which are still available for hand-written pipelines.
// =============================================================================
import org.bsc.devops.Naming

def call(Map args) {
    Map app = args.app
    Map sonar = args.sonar ?: [:]
    String version = args.version ?: env.BUILD_NUMBER

    String key = Naming.sanitize("${sonar.projectKeyPrefix ?: ''}${app.imageName}")
    List<String> props = [
        "-Dsonar.projectKey=${key}",
        "-Dsonar.projectName=${key}",
        "-Dsonar.projectVersion=${version}",
        '-Dsonar.sourceEncoding=UTF-8',
    ]

    String commonExclusions = '**/node_modules/**,**/.next/**,**/dist/**,**/build/**,**/coverage/**,**/.venv/**,**/venv/**,**/Dockerfile.generated'
    switch (app.language) {
        case 'java':
            props << '-Dsonar.sources=src/main'
            if (fileExists(Naming.join(app.path, 'src/test'))) {
                props << '-Dsonar.tests=src/test'
            }
            // where the compiled .class files are (wildcards cover multi-module builds)
            props << (app.type == 'spring-maven'
                ? '-Dsonar.java.binaries=**/target/classes'
                : '-Dsonar.java.binaries=**/build/classes')
            break
        default:
            props << '-Dsonar.sources=.'
            props << "-Dsonar.exclusions=${commonExclusions}"
    }

    String scannerHome = tool(sonar.toolName ?: 'sonar-scanner')

    // Run from inside the app folder: .scannerwork/ (which the Quality Gate
    // step reads) ends up next to the app, one per app in a monorepo.
    dir(app.path) {
        withSonarQubeEnv(installationName: sonar.installationName ?: 'sonar-scanner',
                         credentialsId: sonar.credentialsId ?: 'SONARQUBE-TOKEN') {
            sh "${scannerHome}/bin/sonar-scanner ${props.join(' ')}"
        }
    }

    if (sonar.qualityGate != false) {
        timeout(time: (sonar.qualityGateTimeoutMinutes ?: 10) as int, unit: 'MINUTES') {
            def qg = waitForQualityGate()
            if (qg.status != 'OK') {
                error "❌ SonarQube Quality Gate for '${app.name}' is ${qg.status}. Open SonarQube project '${key}' to see why."
            }
            echo "✅ Quality Gate for '${app.name}' passed"
        }
    }
    return key
}
