# ---- Stage 1: build the jar -------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
# Copy the pom first so dependency downloads are cached between builds.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---- Stage 2: small runtime image -------------------------------------
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 --create-home fitly \
    && mkdir /data && chown fitly /data
WORKDIR /app
COPY --from=build /build/target/fitly-backend-1.0.0.jar app.jar
USER fitly
ENV SPRING_PROFILES_ACTIVE=prod
VOLUME /data
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD curl -fs http://localhost:8081/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
