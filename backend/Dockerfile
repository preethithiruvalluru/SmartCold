# Step 1: build the program
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
# The download server sometimes refuses shared computers for a short time (429 Too Many Requests), so we try again
RUN for i in 1 2 3 4 5; do mvn -B -ntp -q dependency:go-offline && exit 0; echo "Try $i failed"; sleep $((i * 30)); done; exit 1
COPY src src
RUN mvn -B -ntp -q -DskipTests package

# Step 2: a small image with only Java and the program
FROM eclipse-temurin:21-jre
RUN useradd --system smartcold
# The program looks for the broker password in ../iot/private
WORKDIR /app/backend
COPY --from=build /build/target/smartcold-backend.jar .
USER smartcold
EXPOSE 8081
CMD ["java", "-Xmx512m", "-jar", "smartcold-backend.jar"]
