FROM eclipse-temurin:25-jre

WORKDIR /app
# Приложение вызывает Dotenv.load() и без файла падает; в стенде конфигурация приходит из environment.
RUN touch /app/.env
COPY backend/target/spending-tracker-backend-0.0.1-SNAPSHOT.jar /app/app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
