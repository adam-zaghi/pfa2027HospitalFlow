FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY auth-service/pom.xml auth-service/pom.xml
COPY reference-service/pom.xml reference-service/pom.xml
COPY quality-service/pom.xml quality-service/pom.xml
COPY activity-service/pom.xml activity-service/pom.xml
COPY alert-service/pom.xml alert-service/pom.xml
COPY . .
ARG SERVICE
RUN case "$SERVICE" in api-gateway|reference-service|quality-service|activity-service) ;; *) exit 1 ;; esac && \
    mvn -B -pl "$SERVICE" -am package -DskipTests && \
    cp "$SERVICE"/target/*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
USER 10001
WORKDIR /app
COPY --from=build /app.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
