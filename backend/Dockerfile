# Build and run the FinRisk backend (Render: Docker runtime, PORT is set by Render).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY docs/openapi/finrisk.yaml docs/openapi/finrisk.yaml
COPY backend backend
RUN mvn -q -f backend/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/backend/app/target/finrisk.jar app.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=55 -XX:MaxMetaspaceSize=160m -XX:ActiveProcessorCount=1 -Djava.net.preferIPv4Stack=true"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
