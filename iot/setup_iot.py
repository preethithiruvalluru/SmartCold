"""Creates the passwords for the MQTT broker, the backend, the simulator and the ESP32.

  python setup_iot.py                    first time, or to repair missing files
  python setup_iot.py --add ESP32-002    one more device
  python setup_iot.py --new-passwords    replace all passwords

The passwords are random and are saved only in the folder "private" and in secrets.h.
Both are listed in .gitignore. Never publish them.
"""
import argparse
import json
import re
import secrets
import shutil
import socket
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
PRIVATE = HERE / "private"
ACCOUNTS = PRIVATE / "accounts.json"
PASSWORD_FILE = PRIVATE / "broker_passwords.txt"
SKETCH = HERE / "esp32_code" / "smartcold_esp32"
BACKEND = "smartcold_backend"
DEVICES = ["SIM-001", "SIM-002", "SIM-003", "SIM-004", "ESP32-001"]


def find_password_tool():
    found = shutil.which("mosquitto_passwd")
    for folder in (r"C:\Program Files\mosquitto", r"C:\Program Files (x86)\mosquitto"):
        candidate = Path(folder) / "mosquitto_passwd.exe"
        found = found or (str(candidate) if candidate.exists() else None)
    if not found:
        sys.exit("Mosquitto was not found. Install it from https://mosquitto.org/download/ and run this again.")
    return found


def own_address():
    """The address of this laptop in the Wi-Fi network. Nothing is sent."""
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
        try:
            s.connect(("10.255.255.255", 1))
            return s.getsockname()[0]
        except OSError:
            return "192.168.1.10"


def write_broker_passwords(accounts, tool):
    # The tool turns the plain passwords into hashes. The plain version is never left on the disk.
    draft = PASSWORD_FILE.with_suffix(".new")
    draft.write_text("".join(f"{name}:{password}\n" for name, password in accounts.items()), encoding="ascii",
                     newline="\n")
    try:
        result = subprocess.run([tool, "-U", str(draft)], capture_output=True, text=True)
        if result.returncode != 0 or any(p in draft.read_text(encoding="ascii") for p in accounts.values()):
            sys.exit("mosquitto_passwd could not protect the passwords: " + (result.stderr or result.stdout))
        draft.replace(PASSWORD_FILE)
    finally:
        draft.unlink(missing_ok=True)


def write_secrets(device, password):
    """Creates secrets.h, or updates only the MQTT login in it. Your Wi-Fi details stay."""
    target = SKETCH / "secrets.h"
    is_new = not target.exists()
    text = (SKETCH / "secrets.example.h").read_text(encoding="utf-8") if is_new else target.read_text(encoding="utf-8")
    values = {"DEVICE_ID": device, "MQTT_PASSWORD": password}
    if is_new:
        values["MQTT_HOST"] = own_address()
    for name, value in values.items():
        text = re.sub(rf'(#define {name}\s+)".*?"', lambda m: f'{m.group(1)}"{value}"', text)
    target.write_text(text, encoding="utf-8", newline="\n")
    return is_new


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--add", metavar="DEVICE_ID", action="append", default=[])
    parser.add_argument("--new-passwords", action="store_true")
    options = parser.parse_args()
    for device in options.add:
        if not re.fullmatch(r"[A-Za-z0-9_-]{3,40}", device):
            sys.exit("A device ID has 3 to 40 letters, digits, - or _")

    tool = find_password_tool()
    (PRIVATE / "broker_data").mkdir(parents=True, exist_ok=True)
    accounts = json.loads(ACCOUNTS.read_text(encoding="utf-8")) if ACCOUNTS.exists() else {}
    for name in [BACKEND, *DEVICES, *options.add]:
        accounts.setdefault(name, secrets.token_urlsafe(18))
    if options.new_passwords:
        accounts = {name: secrets.token_urlsafe(18) for name in accounts}

    write_broker_passwords(accounts, tool)
    ACCOUNTS.write_text(json.dumps(accounts, indent=2), encoding="utf-8")
    (PRIVATE / "backend.properties").write_text(
        f"# Created by setup_iot.py. Do not publish.\nlocal.mqtt.password={accounts[BACKEND]}\n", encoding="utf-8")
    new_secrets = write_secrets("ESP32-001", accounts["ESP32-001"])

    print(f"Ready. Logins for {len(accounts) - 1} devices and the backend are saved in iot\\private.")
    if new_secrets:
        print("For the real ESP32: open esp32_code\\smartcold_esp32\\secrets.h and type your Wi-Fi name and password.")
    if options.add:
        print("Also add the new device on the website, page Devices, with exactly the same ID.")
        print("Its MQTT password is in iot\\private\\accounts.json. Copy it into the secrets.h of that board.")
    print("If the broker or the backend is running, stop it and start it again.")


if __name__ == "__main__":
    main()
