#!/bin/bash
# Starts the programs in the Render container.
#   SMARTCOLD_MQTT_URL is empty:  own MQTT broker (only inside this container) and simulated devices
#   SMARTCOLD_MQTT_URL is set:    the broker in the cloud is used, for real ESP32 boards
cd "$(dirname "$0")" || exit 1

keep_running() {
  while true; do
    "$@"
    echo "$1 has stopped. It starts again in 5 seconds."
    sleep 5
  done
}

simulate() {
  # The simulator waits for typed commands. "tail" keeps this input open.
  tail -f /dev/null | python3 -u iot/simulator/simulator.py
}

if [ -z "$SMARTCOLD_MQTT_URL" ]; then
  # An empty setting would hide the default values of the backend
  unset SMARTCOLD_MQTT_URL SMARTCOLD_MQTT_USERNAME SMARTCOLD_MQTT_PASSWORD
  # New random passwords at every start. Only programs in this container need them.
  (umask 077 && python3 iot/setup_iot.py > /dev/null) || exit 1
  (cd iot/broker && keep_running mosquitto -c container.conf) &
  keep_running simulate &
fi

cd backend || exit 1
# shellcheck disable=SC2086
exec java -XX:SharedArchiveFile=app/classes.jsa $JAVA_OPTIONS -jar app/smartcold-backend.jar
