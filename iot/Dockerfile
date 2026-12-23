# One image for three jobs: create the device passwords, run the MQTT broker, run the simulator
FROM python:3.13-slim
RUN apt-get update && apt-get install -y --no-install-recommends mosquitto && rm -rf /var/lib/apt/lists/*
WORKDIR /iot
COPY . .
RUN pip install --no-cache-dir -r simulator/requirements.txt \
 && mkdir -p private/broker_data && chown -R mosquitto /iot
USER mosquitto
