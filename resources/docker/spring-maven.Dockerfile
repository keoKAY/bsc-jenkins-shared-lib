# =============================================================================
# spring-maven.Dockerfile — template for Spring Boot apps built with Maven
#
# Build args:
#   JAVA_VERSION  JDK/JRE major version (default 17, read from <java.version> in pom.xml)
#
# Runtime: listens on $PORT (default 8080), runs as the unprivileged "spring" user.
# Extra JVM flags can be passed at runtime with JAVA_OPTS, e.g. -Xmx512m
# =============================================================================
ARG JAVA_VERSION=17

# ---------- Stage 1: build the jar ----------
FROM maven:3.9-eclipse-temurin-${JAVA_VERSION} AS builder
WORKDIR /app

# Download dependencies first so this layer is cached while pom.xml is unchanged.
# (`|| true`: multi-module projects can't resolve with only the root pom; that's fine.)
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline || true

COPY . .
RUN mvn -B -q -DskipTests package

# Pick the Spring Boot "fat" jar: the BIGGEST jar under any target/ folder,
# ignoring sources/javadoc jars and the "original-*" jar the repackager leaves behind.
RUN JAR=$(find . -path '*/target/*.jar' \
            ! -name '*-sources.jar' ! -name '*-javadoc.jar' ! -name 'original-*' ! -name '*-plain.jar' \
            -exec ls -S {} + | head -n 1) \
 && test -n "$JAR" \
 && echo "Using jar: $JAR" \
 && cp "$JAR" /app/app.jar

# ---------- Stage 2: runtime (JRE only, smaller and safer) ----------
FROM eclipse-temurin:${JAVA_VERSION}-jre
WORKDIR /app
RUN groupadd --system spring && useradd --system --gid spring spring
COPY --from=builder /app/app.jar app.jar
USER spring
ENV PORT=8080
EXPOSE 8080
# Shell form via `sh -c` so ${PORT} and ${JAVA_OPTS} are expanded at start time.
# (The exec form ["java", "--server.port=${PORT}"] would pass the text "${PORT}" literally.)
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar --server.port=${PORT}"]
