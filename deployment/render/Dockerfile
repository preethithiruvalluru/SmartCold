# The backend for Render (free plan). render.yaml in the main folder uses this file.
# Build it from the main folder: docker build -f deployment/render/Dockerfile .
#
# The free plan has no background programs and no private network. So this container also has
# an MQTT broker and the simulated devices. start.sh decides if they run.

# Step 1: build the program
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY backend/pom.xml .
# The download server sometimes refuses shared computers for a short time (429 Too Many Requests), so we try again
RUN for i in 1 2 3 4 5; do mvn -B -ntp -q dependency:go-offline && exit 0; echo "Try $i failed"; sleep $((i * 30)); done; exit 1
COPY backend/src src
RUN mvn -B -ntp -q -DskipTests package

# Step 2: the MQTT library of the simulator
FROM python:3.13-slim AS libraries
COPY iot/simulator/requirements.txt .
RUN pip install --no-cache-dir --target /libraries -r requirements.txt

# Step 3: Java, the broker, Python and our programs
FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends mosquitto python3 && rm -rf /var/lib/apt/lists/* \
 && useradd --system smartcold
WORKDIR /app
COPY --from=libraries /libraries /app/libraries
COPY iot iot
COPY deployment/render/start.sh .
COPY --from=build /build/target/smartcold-backend.jar backend/

# Unpacks the program and notes which Java classes it needs. It then starts with much less work.
# The settings let it start here once without a database.
RUN cd backend && java -Djarmode=tools -jar smartcold-backend.jar extract --destination app && rm smartcold-backend.jar \
 && java -XX:ArchiveClassesAtExit=app/classes.jsa -Dspring.context.exit=onRefresh -XX:+UseSerialGC \
      -Dspring.jpa.hibernate.ddl-auto=none -Dspring.jpa.database-platform=org.hibernate.dialect.MySQLDialect \
      -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -jar app/smartcold-backend.jar > /tmp/training.log 2>&1 || (cat /tmp/training.log; exit 1)
RUN chown -R smartcold /app/iot
USER smartcold

ENV PYTHONPATH=/app/libraries \
    SMARTCOLD_ADDRESS=0.0.0.0 \
    JAVA_OPTIONS="-Xmx190m -Xss512k -XX:MaxMetaspaceSize=170m -XX:ReservedCodeCacheSize=48m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
CMD ["bash", "start.sh"]
