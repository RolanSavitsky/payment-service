FROM maven:3.9.6-eclipse-temurin-21 AS builder

WORKDIR /app

COPY .mvn .mvn
COPY mvnw pom.xml ./

RUN chmod +x mvnw

COPY src ./src

RUN ./mvnw clean package -DskipTests

RUN cp target/*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --destination extracted

FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

COPY --from=builder /app/extracted/ ./

EXPOSE 8083

ENTRYPOINT ["java", "-jar", "app.jar"]