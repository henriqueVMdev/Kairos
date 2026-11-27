# Backend Spring Boot. Build em duas etapas: o JDK compila, a imagem final só leva o JRE e o .jar.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
# Dependências primeiro: só baixam de novo quando o pom.xml muda (cache do Docker).
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -q dependency:go-offline
COPY src src
RUN ./mvnw -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
# Roda sem root: se alguém invadir a aplicação, não manda no container.
USER ubuntu
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
