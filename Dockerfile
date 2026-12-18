# Stage 1: build the Spring Boot jar with JDK 21
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

COPY mvnw .
COPY .mvn .mvn
COPY pom.xml .
RUN chmod +x mvnw

COPY src src
RUN ./mvnw -B package -DskipTests

# Stage 2: run on a smaller JRE 21 image as a non-root user
FROM eclipse-temurin:21-jre
RUN groupadd --system buglens && useradd --system --gid buglens --home-dir /app buglens
WORKDIR /app

COPY --from=build --chown=buglens:buglens /app/target/*.jar app.jar
USER buglens

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
