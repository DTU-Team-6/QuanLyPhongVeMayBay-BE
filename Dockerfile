# ---- Giai đoạn 1: build file jar ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Copy trước các file cấu hình Gradle để tận dụng cache khi code đổi mà dependency không đổi
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
RUN chmod +x gradlew && ./gradlew --no-daemon dependencies > /dev/null 2>&1 || true

COPY src ./src
RUN ./gradlew --no-daemon bootJar -x test

# ---- Giai đoạn 2: image chạy ứng dụng (nhẹ, chỉ có JRE) ----
FROM eclipse-temurin:21-jre
WORKDIR /app

# Chạy bằng user thường, không dùng root
RUN useradd --system --create-home appuser
COPY --from=build /app/build/libs/*.jar app.jar
USER appuser

EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]