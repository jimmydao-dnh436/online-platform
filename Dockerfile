# Backend image: multi-stage build, so the final image holds only a JRE and the jar.
# Build:  docker build -t learnanywhere-backend .
# Run:    needs DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET (see .env.example); never bake secrets into the image.

# ---- Stage 1: build the jar with the Maven wrapper (Java 25, as required by pom.xml) ----
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Copy only the build descriptors first so the dependency layer is cached until pom.xml changes.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

# Tests need a real PostgreSQL, so they run in CI, not in the image build.
COPY src src
RUN ./mvnw -B -q -DskipTests package \
    && cp target/online-platform-*.jar /workspace/app.jar

# ---- Stage 2: minimal runtime image ----
FROM eclipse-temurin:25-jre
WORKDIR /app

# Run as a non-root user so a compromised process cannot modify the container filesystem.
RUN useradd --system --uid 10001 --no-create-home appuser
COPY --from=build /workspace/app.jar app.jar
USER appuser

EXPOSE 8080
# Flyway applies db/migration on startup; container-aware heap sizing avoids OOM kills under memory limits.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
