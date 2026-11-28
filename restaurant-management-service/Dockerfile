FROM maven:3.9-eclipse-temurin-17-alpine AS builder
WORKDIR /workspace

COPY pom.xml ./
COPY common-events/pom.xml common-events/
COPY order-management-service/pom.xml order-management-service/
COPY restaurant-management-service/pom.xml restaurant-management-service/
COPY delivery-matching-service/pom.xml delivery-matching-service/
COPY delivery-tracking-service/pom.xml delivery-tracking-service/

COPY common-events/src common-events/src
COPY restaurant-management-service/src restaurant-management-service/src

RUN mvn -pl restaurant-management-service -am clean package -DskipTests

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=builder /workspace/restaurant-management-service/target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
