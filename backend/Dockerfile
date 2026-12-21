# The back end's container image, run by Cloud Run. Built from the root of the repository, which holds the Gradle
# wrapper and the API description: docker build -f backend/Dockerfile .

# Builds the application with the JDK. The tests run in CI before any deployment, so they are skipped here.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY api api
COPY backend backend
# The version shown by /api/status: X.Y.Z for a version tag, given by the deployment.
ARG VERSION=dev
RUN ./gradlew --no-daemon :backend:bootJar -PappVersion="$VERSION" \
    && java -Djarmode=tools -jar "backend/build/libs/backend-$VERSION.jar" extract --destination /application \
    && mv "/application/backend-$VERSION.jar" /application/app.jar

# The JVM of the image, the same for the training run and for the application: the AOT cache only works with the JVM
# that wrote it.
FROM eclipse-temurin:25-jre AS jre

# Writes the AOT cache: a training run of the application, on a temporary PostgreSQL of the same version as the
# instances', with made-up values. Nothing else of this stage reaches the final image.
FROM postgres:18 AS training
COPY --from=jre /opt/java/openjdk /opt/java/openjdk
ENV PATH="/opt/java/openjdk/bin:$PATH"
# The same path as in the final image: the cache checks it.
WORKDIR /application
RUN chown postgres .
COPY --from=build --chown=postgres /application .
COPY backend/train-aot-cache.sh /usr/local/bin/
USER postgres
RUN train-aot-cache.sh app.aot

# Runs it with the JRE only, as an unprivileged user.
FROM jre
RUN useradd --system --uid 10001 ramonage
USER ramonage
WORKDIR /application
# The jars and their cache together, from the training run: the cache also checks the jars' timestamps, which may
# differ between two copies of the build stage, as Docker reuses its layers whatever the timestamps.
COPY --from=training --chown=ramonage /application .
# Fails the build if this JVM cannot use the cache: at run time, it would only start more slowly.
RUN ["java", "-XX:AOTCache=app.aot", "-XX:AOTMode=on", "-XX:+UseSerialGC", "-cp", "app.jar", "-version"]
# Cloud Run sends the requests to port 8080, the back end's default.
EXPOSE 8080
# The heap takes three quarters of the memory Cloud Run gives the container. For a faster start (docs/CONVENTIONS.md):
# the AOT cache, ignored with a warning if it cannot be used, and only the quick compiler of the JVM (C1).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+UseSerialGC", "-XX:AOTCache=app.aot", "-XX:TieredStopAtLevel=1", "-jar", "app.jar"]
