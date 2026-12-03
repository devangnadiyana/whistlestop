# Build stage: download the dependencies, then compile and package the API.
# The tests run in CI, so they are skipped here to keep image builds quick.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
# .mvn/maven.config makes Maven retry when Maven Central rate-limits the build (HTTP 429).
COPY .mvn ./.mvn
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# Run stage: only a Java runtime and the packaged jar.
FROM eclipse-temurin:21-jre
WORKDIR /app
# The coffee hut is in the UK, so opening hours and pickup times use UK time.
ENV TZ=Europe/London
COPY --from=build /app/target/whistlestop.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
