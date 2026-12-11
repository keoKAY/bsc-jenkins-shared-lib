// =============================================================================
// prepareSources — install dependencies / compile, so the scanners have
// something to scan.
//
// Why is this needed before the Docker build?
//   - OWASP Dependency-Check finds vulnerable libraries by looking at
//     node_modules/ and .jar files. A fresh checkout has neither.
//   - SonarQube's Java analyser needs compiled .class files.
//
// Each stack runs inside its official Docker image (Docker Pipeline plugin's
// `docker.image(...).inside`), so the Jenkins agent needs NO Node, Maven,
// Gradle or Python installed — only Docker.
//
// Usage:
//   prepareSources(app)
// =============================================================================
def call(Map app) {
    // HOME=/tmp: the container runs with the Jenkins user's uid, which has no
    // home directory inside the image; tools need somewhere writable for caches.
    String commonArgs = '-e HOME=/tmp'

    switch (app.type) {
        case ['react', 'nextjs', 'node']:
            String install
            if (app.packageManager == 'pnpm') {
                install = 'corepack pnpm install --frozen-lockfile'
            } else if (app.packageManager == 'yarn') {
                install = 'corepack yarn install --frozen-lockfile'
            } else {
                install = app.hasLockfile ? 'npm ci' : 'npm install'
            }
            docker.image("node:${app.nodeVersion ?: '22'}-alpine").inside("${commonArgs} -e COREPACK_HOME=/tmp/corepack -e COREPACK_ENABLE_DOWNLOAD_PROMPT=0") {
                dir(app.path) {
                    sh install
                }
            }
            break

        case 'spring-maven':
            // package          -> compiled classes (SonarQube) + the jar
            // copy-dependencies -> every runtime .jar in target/dependency (Dependency-Check)
            docker.image("maven:3.9-eclipse-temurin-${app.javaVersion ?: '17'}").inside("${commonArgs} -e MAVEN_OPTS=-Duser.home=/tmp") {
                dir(app.path) {
                    sh 'mvn -B -DskipTests package dependency:copy-dependencies -DincludeScope=runtime'
                }
            }
            break

        case 'spring-gradle':
            // assemble -> classes + Spring Boot fat jar (Dependency-Check reads the jars inside it)
            docker.image("gradle:jdk${app.javaVersion ?: '17'}").inside("${commonArgs} -e GRADLE_USER_HOME=/tmp/.gradle") {
                dir(app.path) {
                    sh 'if [ -f gradlew ]; then chmod +x gradlew && ./gradlew --no-daemon assemble; else gradle --no-daemon assemble; fi'
                }
            }
            break

        default:
            // python: Dependency-Check reads requirements.txt directly
            // docker: nothing we can prepare generically
            echo "ℹ️  ${app.name}: nothing to prepare for type '${app.type}'"
    }
}
