# One image with everything: Spring Boot serves the API and the React build.
FROM node:26-alpine AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:25-jdk-alpine AS api
WORKDIR /src
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml backend/checkstyle.xml ./
RUN sh mvnw -B -q dependency:go-offline
COPY backend/src src
COPY --from=web /web/dist src/main/resources/static
RUN sh mvnw -B -q package -DskipTests
# The libraries go apart from the code: they are most of the size and change much less.
RUN java -Djarmode=tools -jar target/ecosys-vitales-*.jar extract --destination /app && mv /app/ecosys-vitales-*.jar /app/app.jar

FROM eclipse-temurin:25-jre-alpine
RUN adduser -D app
WORKDIR /home/app
COPY --from=api /app/lib lib
COPY --from=api /app/app.jar app.jar
USER app
EXPOSE 8080
HEALTHCHECK --interval=5s --timeout=6s --start-period=90s --retries=5 \
  CMD wget -qO /dev/null http://127.0.0.1:${PORT:-8080}/actuator/health
# The quick compiler and the simple garbage collector: with one CPU it starts in half the time and uses less memory.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "-jar", "app.jar"]
