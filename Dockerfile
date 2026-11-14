# ---- build ----
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app

# cache dependencies separately from source
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -q dependency:go-offline

COPY src src
RUN ./mvnw -q package -DskipTests

# ---- run ----
FROM eclipse-temurin:17-jre
WORKDIR /app

COPY --from=build /app/target/beatbound-*.jar app.jar
COPY songs songs

EXPOSE 5001
ENTRYPOINT ["java", "-jar", "app.jar"]
