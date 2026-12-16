
# Giai đoạn 1: Build ứng dụng

FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /app

COPY pom.xml .

RUN mvn dependency:go-offline -B

COPY src ./src

RUN mvn clean package -DskipTests


# Giai đoạn 2: Chạy ứng dụng

FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080

# Leave room for JVM native memory on Render's 512 MB instance.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=45.0", "-jar", "app.jar"]
