"""Prepares a MySQL-compatible database in the cloud, for example TiDB Cloud Starter.

  python setup_cloud_database.py          asks for everything it needs
  python setup_cloud_database.py --check  tests the saved account of the backend and copies its password, to paste it in Render

It creates the tables, an account with few rights for the backend, and one of these:
  1  the sample data (4 users, 5 products, 5 storage units ...)
  2  a copy of the data from the MySQL server on this computer

It never deletes or changes data that is already in the cloud.
The connection settings for the backend are saved in the file .env.render. Never publish that file.
"""
import argparse
import getpass
import os
import re
import secrets
import shutil
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
SQL = HERE.parent / "database"
TARGET = HERE / ".env.render"
APP_USER = "smartcold_app"
TABLES = 15


def find(program):
    found = shutil.which(program)
    for folder in Path(r"C:\Program Files\MySQL").glob("MySQL Server */bin") if os.name == "nt" else []:
        if not found and (folder / f"{program}.exe").exists():
            found = str(folder / f"{program}.exe")
    if not found:
        sys.exit(f"The program '{program}' was not found. It is part of MySQL. See documentation/setup.md")
    return found


def certificates():
    """The list of trusted certificate authorities that comes with pip."""
    try:
        from pip._vendor import certifi
    except ImportError:
        import certifi
    return certifi.where()


class Database:
    def __init__(self, options, password):
        self.base = [find("mysql"), "--no-defaults", f"--host={options.host}", f"--port={options.port}",
                     f"--user={options.user}", "--default-character-set=utf8mb4", "--connect-timeout=20"]
        # VERIFY_IDENTITY: encrypted, and we are sure that it is the right server
        self.base += ["--ssl-mode=DISABLED", "--get-server-public-key"] if options.no_tls else \
            ["--ssl-mode=VERIFY_IDENTITY", f"--ssl-ca={options.ca or certificates()}"]
        # The password is passed in the environment, so other programs cannot see it in the command line
        self.environment = {**os.environ, "MYSQL_PWD": password}

    def run(self, sql, database=None, must_work=True):
        command = self.base + ["--batch", "--skip-column-names"] + ([database] if database else [])
        done = subprocess.run(command, input=sql.encode("utf-8"), env=self.environment, capture_output=True)
        if done.returncode == 0:
            return done.stdout.decode("utf-8", "replace").strip()
        if must_work:
            sys.exit("\nThe database answered: " + done.stderr.decode("utf-8", "replace").strip())
        return None


def sample_data():
    """sample_data.sql without the stored procedure at the top, because TiDB has none. We check for old data ourselves."""
    text = (SQL / "sample_data.sql").read_text(encoding="utf-8")
    text, found = re.subn(r"DROP PROCEDURE IF EXISTS sc_assert_empty;.*?DROP PROCEDURE sc_assert_empty;\n", "", text,
                          flags=re.DOTALL)
    if found != 1 or "PROCEDURE" in text:
        sys.exit("sample_data.sql has changed. Please update sample_data() in this script.")
    return text


def data_of_this_computer(user, port, password):
    command = [find("mysqldump"), "--no-defaults", "--host=127.0.0.1", f"--port={port}", f"--user={user}",
               "--default-character-set=utf8mb4", "--no-create-info", "--complete-insert", "--single-transaction",
               "--no-tablespaces", "--set-gtid-purged=OFF", "--skip-triggers", "--skip-add-locks",
               "--skip-disable-keys", "--hex-blob", "smartcold"]
    done = subprocess.run(command, env={**os.environ, "MYSQL_PWD": password}, capture_output=True)
    if done.returncode != 0:
        sys.exit("\nCould not read the data of this computer: " + done.stderr.decode("utf-8", "replace").strip())
    return "SET FOREIGN_KEY_CHECKS = 0;\nSTART TRANSACTION;\n" + done.stdout.decode("utf-8") + "\nCOMMIT;\n"


def check_saved_account():
    """Logs in like the backend does. Then the password is on the clipboard, but never on the screen."""
    if not TARGET.exists():
        sys.exit(f"The file {TARGET} does not exist yet. Run this program without --check first.")
    saved = dict(line.split("=", 1) for line in TARGET.read_text(encoding="utf-8").splitlines() if "=" in line)
    address = re.match(r"jdbc:mysql://([^:/]+):(\d+)/", saved["SMARTCOLD_DB_URL"])
    account = argparse.Namespace(host=address[1], port=int(address[2]), user=saved["SMARTCOLD_DB_USER"], ca=None,
                                 no_tls="sslMode=DISABLED" in saved["SMARTCOLD_DB_URL"])
    password = saved["SMARTCOLD_DB_PASSWORD"]
    users = Database(account, password).run("SELECT COUNT(*) FROM smartcold.users;")
    print(f"The saved password works. The backend account can read the database ({users} users).")
    if os.name == "nt":
        subprocess.run("clip", input=password.encode("ascii"), check=True)
        print("The password is copied now. In Render, click the value of SMARTCOLD_DB_PASSWORD, press Ctrl+A, then Ctrl+V.")


def ask(question, default=None):
    answer = input(f"{question}{f' [{default}]' if default else ''}: ").strip()
    return answer or default or ask(question, default)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--host")
    parser.add_argument("--port", type=int)
    parser.add_argument("--user")
    parser.add_argument("--data", choices=["sample", "copy"])
    parser.add_argument("--local-port", type=int, default=3306, help="MySQL on this computer, for --data copy")
    parser.add_argument("--local-user", default=APP_USER)
    parser.add_argument("--ca", help="certificate file, if your provider gives you one")
    parser.add_argument("--no-tls", action="store_true", help="only for a test database on this computer")
    parser.add_argument("--check", action="store_true", help="only test the account saved in .env.render")
    options = parser.parse_args()

    if options.check:
        return check_saved_account()
    if options.no_tls and options.host not in ("127.0.0.1", "localhost"):
        sys.exit("--no-tls is only allowed for a database on this computer. The internet needs encryption.")
    print("SmartCold: prepare the cloud database\nYou find these values on the page of your provider, button Connect.\n")
    options.host = options.host or ask("Host")
    options.port = options.port or int(ask("Port", "4000"))
    options.user = options.user or ask("User name (for example abc123.root)")
    password = os.environ.get("CLOUD_DB_ADMIN_PASSWORD") or getpass.getpass("Password (nothing appears while you type): ")
    database = Database(options, password)
    print("Connected:", database.run("SELECT VERSION();"))

    has_data = database.run("SELECT COUNT(*) FROM smartcold.users;", must_work=False)
    if has_data and int(has_data) > 0:
        print("The cloud database already has data. It stays as it is.")
        options.data = None
    elif not options.data:
        print("\n  1  sample data\n  2  a copy of the data from this computer (your users, shipments and readings)")
        options.data = {"1": "sample", "2": "copy"}.get(ask("Which data", "1")) or sys.exit("Type 1 or 2.")

    # TiDB ignores CHECK rules unless this is on. MySQL does not know the setting and always checks them.
    checks = database.run("SET GLOBAL tidb_enable_check_constraint = ON;", must_work=False)
    if checks is None and "tidb" in database.run("SELECT VERSION();").lower():
        print("Note: this database does not enforce CHECK rules. The backend checks its input itself.")

    print("Creating the tables ...")
    database.run((SQL / "schema.sql").read_text(encoding="utf-8"))
    found = database.run("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'smartcold';")
    if found != str(TABLES):
        sys.exit(f"Expected {TABLES} tables but found {found}.")
    if options.data == "sample":
        print("Adding the sample data ...")
        database.run(sample_data())
    elif options.data == "copy":
        local = os.environ.get("LOCAL_DB_PASSWORD") or getpass.getpass(
            f"Password of {options.local_user} on THIS computer: ")
        print("Copying the data of this computer ...")
        database.run(data_of_this_computer(options.local_user, options.local_port, local), "smartcold")

    # Some providers put a prefix in front of every user name, for example abc123.root
    prefix = options.user.rsplit(".", 1)[0] + "." if "." in options.user else ""
    app_user, app_password = prefix + APP_USER, secrets.token_urlsafe(24)
    print("Creating the account for the backend ...")
    # This account can read and change data, but it cannot create or delete tables
    database.run(f"CREATE USER IF NOT EXISTS '{app_user}'@'%' IDENTIFIED BY '{app_password}';\n"
                 f"ALTER USER '{app_user}'@'%' IDENTIFIED BY '{app_password}';\n"
                 f"GRANT SELECT, INSERT, UPDATE, DELETE ON smartcold.* TO '{app_user}'@'%';")

    tls = "DISABLED&allowPublicKeyRetrieval=true" if options.no_tls else "VERIFY_IDENTITY"
    # readOnlyPropagatesToServer: TiDB refuses "SET SESSION TRANSACTION READ ONLY", so the driver must not send it
    settings = (f"SMARTCOLD_DB_URL=jdbc:mysql://{options.host}:{options.port}/smartcold?sslMode={tls}"
                "&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&readOnlyPropagatesToServer=false\n"
                f"SMARTCOLD_DB_USER={app_user}\nSMARTCOLD_DB_PASSWORD={app_password}\n")
    TARGET.unlink(missing_ok=True)
    with os.fdopen(os.open(TARGET, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "w", encoding="utf-8",
                   newline="\n") as file:
        file.write(settings)
    options.user = app_user
    print("\nReady. Users in the cloud database:",
          Database(options, app_password).run("SELECT COUNT(*) FROM smartcold.users;"))
    print(f"The three values for Render are in this file:\n  {TARGET}\nNever publish it. "
          "Each run of this program creates a new password for the backend.")


if __name__ == "__main__":
    main()
