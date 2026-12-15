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

# Runs it with the JRE only, as an unprivileged user.
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 ramonage
USER ramonage
WORKDIR /application
COPY --from=build --chown=ramonage /application .
# Cloud Run sends the requests to port 8080, the back end's default.
EXPOSE 8080
# The heap takes three quarters of the memory Cloud Run gives the container.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
