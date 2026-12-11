# =============================================================================
# spring-gradle.Dockerfile — template for Spring Boot apps built with Gradle
#
# Build args:
#   JAVA_VERSION  JDK/JRE major version (default 17, read from build.gradle toolchain)
#
# Uses the project's Gradle wrapper (./gradlew) when present, so the Gradle
# version the project expects is used. Falls back to the image's gradle.
#
# Runtime: listens on $PORT (default 8080), runs as the unprivileged "spring" user.
# =============================================================================
ARG JAVA_VERSION=17

# ---------- Stage 1: build the jar ----------
FROM gradle:jdk${JAVA_VERSION} AS builder
WORKDIR /app
COPY . .
# `assemble` builds every jar (including bootJar) without running tests;
# tests and quality checks belong to the pipeline, not to the image build.
RUN if [ -f gradlew ]; then chmod +x gradlew && ./gradlew --no-daemon assemble; \
    else gradle --no-daemon assemble; fi

# Pick the Spring Boot "fat" jar: the BIGGEST jar under any build/libs folder,
# ignoring the "-plain" jar Gradle also produces.
RUN JAR=$(find . -path '*/build/libs/*.jar' ! -name '*-plain.jar' -exec ls -S {} + | head -n 1) \
 && test -n "$JAR" \
 && echo "Using jar: $JAR" \
 && cp "$JAR" /app/app.jar

# ---------- Stage 2: runtime ----------
FROM eclipse-temurin:${JAVA_VERSION}-jre
WORKDIR /app
RUN groupadd --system spring && useradd --system --gid spring spring
COPY --from=builder /app/app.jar app.jar
USER spring
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar --server.port=${PORT}"]
