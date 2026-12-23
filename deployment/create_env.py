"""Creates the file .env with random passwords for the online version.

  python3 create_env.py                            website without a domain name (only for a test)
  python3 create_env.py smartcold.duckdns.org      website with this domain name and HTTPS
"""
import os
import re
import secrets
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
TARGET = HERE / ".env"

if TARGET.exists():
    sys.exit(".env exists already. Edit it by hand. The database remembers its first passwords.")
address = sys.argv[1] if len(sys.argv) > 1 else ":80"
if address != ":80" and not re.fullmatch(r"[a-z0-9-]+(\.[a-z0-9-]+)+", address):
    sys.exit("Type only the domain name, for example smartcold.duckdns.org")

text = (HERE / ".env.example").read_text(encoding="utf-8")
values = {"SITE_ADDRESS": address, "DB_ROOT_PASSWORD": secrets.token_urlsafe(24),
          "DB_PASSWORD": secrets.token_urlsafe(24), "JWT_SECRET": secrets.token_urlsafe(48),
          "DEMO_PASSWORD": secrets.token_urlsafe(12)}
for name, value in values.items():
    text = re.sub(rf"^{name}=.*$", lambda m: f"{name}={value}", text, flags=re.MULTILINE)
# 0o600: only you can read the file
with os.fdopen(os.open(TARGET, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "w", encoding="utf-8", newline="\n") as file:
    file.write(text)
print("Created .env. The first password of the sample users is in it, in the line DEMO_PASSWORD.")
