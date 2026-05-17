FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY order-service/pom.xml order-service/
COPY catalog-service/pom.xml catalog-service/
RUN mvn dependency:go-offline -pl catalog-service -am -q
COPY catalog-service/src catalog-service/src
RUN mvn package -pl catalog-service -am -DskipTests -q

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl
COPY --from=build /workspace/catalog-service/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
