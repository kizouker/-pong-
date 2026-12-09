FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY shared /app/shared
COPY scoreboard-service /app/scoreboard-service
WORKDIR /app/scoreboard-service
RUN mvn -B package -DskipTests

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app/scoreboard-service/target/quarkus-app/lib/ /app/lib/
COPY --from=build /app/scoreboard-service/target/quarkus-app/*.jar /app/
COPY --from=build /app/scoreboard-service/target/quarkus-app/app/ /app/app/
COPY --from=build /app/scoreboard-service/target/quarkus-app/quarkus/ /app/quarkus/
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/quarkus-run.jar"]
