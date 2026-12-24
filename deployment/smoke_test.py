"""Checks a running SmartCold system from the outside, like a visitor.

  python3 smoke_test.py                                   http://localhost
  python3 smoke_test.py https://smartcold.duckdns.org
  python3 smoke_test.py http://localhost --demo           also waits for values of the simulated devices
  python3 smoke_test.py https://smartcold.vercel.app --api https://smartcold-backend.onrender.com --demo
                                                          website and backend at two addresses

It uses the DEMO_PASSWORD from .env, or asks for the password of admin@smartcold.example.
"""
import getpass
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

args = sys.argv[1:]
API = None
if "--api" in args:
    place = args.index("--api")
    if place + 1 >= len(args):
        sys.exit("Write the address of the backend after --api")
    API = args[place + 1].rstrip("/")
    del args[place:place + 2]
args = [a for a in args if not a.startswith("--")]
SITE = (args[0] if args else "http://localhost").rstrip("/")
ENV = Path(__file__).resolve().parent / ".env"
failed = 0
allowed = set()  # which websites may read the answers, according to the backend


def call(method, path, body=None, token=None):
    # A browser sends Origin with every change. The backend must accept its own website.
    headers = {"Content-Type": "application/json", "Origin": SITE}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    base = API if API and path.startswith("/api/") else SITE
    request = urllib.request.Request(base + path, method=method, headers=headers,
                                     data=None if body is None else json.dumps(body).encode())
    try:
        with urllib.request.urlopen(request, timeout=100) as answer:
            status, text = answer.status, answer.read().decode()
            allowed.add(answer.headers.get("Access-Control-Allow-Origin"))
    except urllib.error.HTTPError as error:
        status, text = error.code, error.read().decode()
    except OSError as error:  # no connection
        return 0, str(error)
    try:
        return status, json.loads(text)
    except ValueError:
        return status, text


def check(name, good, details=""):
    global failed
    failed += not good
    print(("OK    " if good else "FAIL  ") + name + ("" if good else f"   {str(details)[:300]}"), flush=True)


def wait_for(question, seconds=60):
    """Repeats the question until the answer is true."""
    end = time.time() + seconds
    while True:
        answer = question()
        if answer or time.time() > end:
            return answer
        time.sleep(2)


# A website that was started a moment ago may need some seconds
wait_for(lambda: call("GET", "/")[0] == 200, 30)
status, page = call("GET", "/")
check("the website opens", status == 200 and "<div id=\"root\">" in page, status)
status, page = call("GET", "/alerts")
check("a page address opens directly", status == 200 and "<div id=\"root\">" in page, status)
if API:
    code = "".join(str(call("GET", path)[1]) for path in re.findall(r'src="(/assets/[^"]+\.js)"', call("GET", "/")[1]))
    check("the website knows the address of the backend (VITE_API_URL)", API in code, "Set it in Vercel and redeploy")
    check("no address of a private computer in the website", not re.search(r"localhost:(5173|8081)|run_backend", code))
    print("Waiting for the backend. A sleeping free server needs some minutes ...", flush=True)
    wait_for(lambda: call("GET", "/api/health")[0] == 200, 900)
    allowed.clear()
wait_for(lambda: call("GET", "/api/health")[0] == 200 and call("GET", "/api/health")[1]["mqtt"] == "CONNECTED")
status, health = call("GET", "/api/health")
if status not in (200, 503) or not isinstance(health, dict):
    sys.exit(f"FAIL  the backend does not answer: {status} {str(health)[:200]}")
if API:
    check("the backend accepts this website (SMARTCOLD_ALLOWED_ORIGINS)", allowed == {SITE}, allowed)
check("database works", health["database"] == "UP", health)
check("MQTT broker works", health["mqtt"] == "CONNECTED", health)
check("no data without login", call("GET", "/api/dashboard")[0] == 401)

password = os.environ.get("DEMO_PASSWORD")
if not password and not API and ENV.exists():
    password = next((line.split("=", 1)[1].strip() for line in ENV.read_text(encoding="utf-8").splitlines()
                     if line.startswith("DEMO_PASSWORD=")), None)
password = password or getpass.getpass("Password of admin@smartcold.example: ")
login = {"email": "admin@smartcold.example", "password": password}
status, answer = call("POST", "/api/auth/login", login)
check("login works", status == 200, answer)
if status != 200:
    sys.exit(1)
token = answer["token"]
status, units = call("GET", "/api/storage-units", token=token)
check("storage units are visible", status == 200 and len(units) >= 1, units)

status, shipments = call("GET", "/api/shipments", token=token)
active = [s for s in shipments if s["status"] in ("IN_TRANSIT", "IN_STORAGE")]
if active:
    status, prediction = call("POST", f"/api/shipments/{active[0]['id']}/predictions", token=token)
    check("the prediction model answers", status == 201 and prediction["riskLevel"] in ("LOW", "MEDIUM", "HIGH"), prediction)
status, reply = call("POST", "/api/chat", {"mode": "MONITORING", "message": "How are my storage units?"}, token)
check("the chatbot answers", status == 200 and reply["reply"], reply)
print("      AI answers: " + ("yes" if status == 200 and reply["fromAi"] else f"no ({reply.get('notice')})"))
if status == 200:
    call("DELETE", f"/api/chat/{reply['conversationId']}", token=token)

if "--demo" in sys.argv:
    def online():
        status, units = call("GET", "/api/storage-units", token=token)
        return [u for u in units if u["connectivity"] == "ONLINE" and u["readingSource"] == "SIMULATED"] \
            if status == 200 else []
    check("4 simulated devices send values", wait_for(lambda: len(online()) == 4, 120), online())
    answers = [call("GET", "/api/storage-units", token=token)[0] for _ in range(30)]
    check("30 questions in a row are answered while new values arrive", set(answers) == {200}, answers)

print("\nEverything works." if not failed else f"\n{failed} checks failed.")
sys.exit(1 if failed else 0)
