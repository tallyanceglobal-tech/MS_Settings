# Stage 1: build the jar with Maven
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

COPY pom.xml .
RUN mvn -q -B dependency:go-offline

COPY src ./src
RUN mvn -q -B -DskipTests package

# Stage 2: run the jar on a small Java runtime
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar

ENV TZ=Asia/Kolkata
EXPOSE 7070

# All settings (DB, Redis, port) come from environment variables, see deploy/server.env.example
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
