FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY shared /app/shared
COPY game-engine-service /app/game-engine-service
WORKDIR /app/game-engine-service
RUN mvn -B package -DskipTests

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app/game-engine-service/target/game-engine-service-1.0.0.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
