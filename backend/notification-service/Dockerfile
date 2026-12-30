# Build stage: compile the notification service with the Gradle wrapper.
FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY events events
COPY notification-service notification-service
COPY ledger-api/build.gradle.kts ledger-api/build.gradle.kts
# The cache mount keeps Gradle and the downloaded libraries between builds (and shares them
# between the two service images), so they are not fetched from the internet every time.
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    ./gradlew :notification-service:bootJar --no-daemon -x test

# Unpack the jar into layers so dependency layers are cached between releases.
FROM eclipse-temurin:25-jdk-noble AS layers
WORKDIR /layers
COPY --from=build /workspace/notification-service/build/libs/notification-service.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

# Runtime stage: a small JRE image running as a non-root user.
FROM eclipse-temurin:25-jre-noble
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --from=layers /layers/extracted/dependencies/ ./
COPY --from=layers /layers/extracted/spring-boot-loader/ ./
COPY --from=layers /layers/extracted/snapshot-dependencies/ ./
COPY --from=layers /layers/extracted/application/ ./
USER app
EXPOSE 8081
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
