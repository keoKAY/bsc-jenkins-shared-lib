// =============================================================================
// 05 — Spring Boot (Maven or Gradle): detected automatically
//
// The library finds pom.xml / build.gradle, reads the Java version from it,
// compiles the code for SonarQube, and builds a JRE-only image running as a
// non-root user (resources/docker/spring-maven.Dockerfile).
//
// Shows: per-app overrides (health path, env vars, secrets) and a softer
// security policy for a training project.
// =============================================================================
@Library('my-shared-lib@main') _

autoPipeline(
    git: [url: 'https://github.com/your-org/spring-boot-demo.git', branch: 'main'],

    overrides: [
        // the key is the app name = repo name for a single-app repository
        'spring-boot-demo': [
            healthPath: '/actuator/health',   // checked after deploy (needs spring-boot-starter-actuator)
            env       : [SPRING_PROFILES_ACTIVE: 'prod', JAVA_OPTS: '-Xmx512m'],
        ],
    ],

    // Fail on CRITICAL only (default fails on >= 1 HIGH too)
    dependencyCheck: [failedTotalHigh: 999],

    // Report HIGH+CRITICAL, but only mark the build UNSTABLE instead of failing
    trivy: [failOn: 'CRITICAL', failBuild: false],

    deploy: [
        enabled             : true,
        host                : 'deploy@203.0.113.10',
        domain              : 'api.example.com',
        envFileCredentialsId: 'SPRING-DEMO-ENV',   // "Secret file" with DB_PASSWORD=... lines
    ],
)
