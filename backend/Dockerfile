FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN MAVEN_OPTS="-Xmx240m -XX:ActiveProcessorCount=2" mvn -B -ntp -Dmaven.test.skip=true package
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /build/target/codexray-0.1.0.jar app.jar
USER 10001
ENTRYPOINT ["java","-XX:ActiveProcessorCount=2","-Xmx240m","-jar","app.jar"]