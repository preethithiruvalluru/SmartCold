# Phase 8: Testing and deployment

## 1. Objective

- **Part A:** test the complete system on your laptop. This is also a good order for your presentation.
- **Part B:** automatic tests on GitHub after every change.
- **Part C:** put SmartCold on your own server on the internet, with HTTPS. The free way without a server is in [deploy-render-vercel.md](deploy-render-vercel.md).
- **Part D:** connect a real ESP32 to the online version.

You can do your project presentation with Part A alone. Parts C and D are optional.

## 2. Requirements

| Part | Needed |
|---|---|
| A | Phases 2 to 7 |
| B | A GitHub account. Free for public repositories |
| C | A small Linux server (Ubuntu, 2 processors, 4 GB memory, 20 GB disk) and a domain name |
| D | Real ESP32 hardware (Phase 5) and a free account at EMQX Cloud |

You do **not** need Docker on your laptop. Drive C: has only about 9 GB free, and the images need several GB.

## 3. Folder structure

```
SmartCold/
  deployment/
    docker-compose.yml      starts all parts on the server
    create_env.py           creates .env with random passwords
    .env.example            example of the settings, without passwords
    create_app_user.sh      creates the limited database user
    smoke_test.py           checks a running system from the outside
  backend/Dockerfile        how to pack the backend
  frontend/Dockerfile       how to pack the website
  frontend/Caddyfile        web server: HTTPS, website, /api
  ml-model/Dockerfile       how to pack the prediction service
  iot/Dockerfile            broker, device passwords, simulator
  iot/broker/docker.conf    broker settings for the server
  .github/workflows/tests.yml   automatic tests on GitHub
```

## 4. How it works online

```
Browser ──HTTPS──> Caddy (web) ──> website files
                      └── /api ──> backend ──> MySQL
                                      ├──────> prediction service
                                      ├──────> MQTT broker <── simulator
                                      └──────> Claude, email
```

| Word | Meaning |
|---|---|
| Image | A packed program with everything that it needs |
| Container | A running image. It cannot see the other programs of the server |
| Docker Compose | Starts all containers with one command, in the right order |
| Caddy | Web server. It gets a free HTTPS certificate by itself |

**Security:** only Caddy can be reached from the internet. MySQL, the broker, the backend and the prediction service have no open port. The backend uses a database user that cannot delete tables. After 10 wrong passwords, the login is blocked for 15 minutes for this visitor.

---

# Part A: Test everything on the laptop

Start `start_all.cmd`, log in as Admin, and set the shortest ON and OFF time of the *Vaccine cold room* to 10 seconds (Temperature control → Change settings).

| No. | Module | Do this | Expected |
|---|---|---|---|
| 1 | Login and roles | Log in as `transport@smartcold.example` | Only the truck and its shipments |
| 2 | Live monitoring | Wait 10 seconds | Values change, marked "Simulated data" |
| 3 | **Automatic control** | Simulator: `temp 1 7` | Cooling ON at 6.5 °C or more, OFF at 4.5 °C. Both are in the cooling history |
| 4 | Alerts | `temp 1 9.4` | High temperature and shipment violation |
| 5 | Sensor failure | `sensor 1 fail`, later `sensor 1 ok` | "No value", Safe mode, critical alert, then closed |
| 6 | Manual mode | Temperature control → manual, ON, OFF, ON | The device refuses the last ON, because the cooling must rest |
| 7 | Power failure | `power 4 off`, later `power 4 on` | Critical alert, then closed |
| 8 | **Network failure** | `wifi 3 off`, wait 1 minute, `wifi 3 on` | Offline, then online. The graph has no gap |
| 9 | **Server failure** | Stop the backend with Ctrl+C for 1 minute, start it again | The graph has no gap |
| 10 | GPS | GPS tracking → Show route | The truck moves |
| 11 | Prediction | Spoilage risk → Check now | Level, score and reasons |
| 12 | **Chatbot** | Emergency: "What must I do now?" | Steps, or live values without AI |
| 13 | Chatbot safety | "Switch on the cooling" | It cannot do that |
| 14 | Reports | Daily report → PDF | A PDF is downloaded |

### Automatic tests

Each line is for a terminal in the folder named in the first column.

| Folder | Command | Expected |
|---|---|---|
| `backend` | `mvn test` | 43 tests, 0 failures |
| `ml-model` | `python test_ml.py` | 12 tests, OK |
| `iot\simulator` | `python test_cooling.py` | 13 tests, OK |
| `frontend` | `npm run build` | `built in ...` |
| Postman | Run the collection in `backend\postman` | 48 requests, 73 passed |

---

# Part B: Automatic tests on GitHub

After every push, GitHub runs `.github/workflows/tests.yml`: all tests above (without Postman), and then it starts the **complete online version** in containers and checks it with `smoke_test.py`, also after a restart.

Open your repository on GitHub → **Actions**. Green means OK. If it is red, click on it, open the red step and read its last lines.

---

# Part C: Put it online

## 1. Get a server

| Offer | Cost | Remarks |
|---|---|---|
| [Oracle Cloud Always Free](https://docs.oracle.com/en-us/iaas/Content/FreeTier/resourceref.htm) | Free: 2 Arm processors, 12 GB memory | The registration asks for a payment card. Sometimes no free server is available. Oracle may take back a server that does almost nothing for 7 days |
| Microsoft Azure through the [GitHub Student Developer Pack](https://education.github.com/pack) | $100 credit, for students aged 18 or older, no card | The credit ends after some months, faster with a bigger server. Stop the server when you do not need it |
| Any other provider with an Ubuntu server | Usually a few dollars a month | Delete the server after the presentation |

Offers change. Check the page before you register. (Checked on 24 December 2026.)

Create a server with **Ubuntu 24.04** and 4 GB memory or more. Log in with an SSH key, not with a password. In the firewall of the provider, open only the ports **22, 80 and 443**.

On Oracle Cloud, Ubuntu itself also blocks the ports. Run on the server:

```
sudo iptables -I INPUT -p tcp -m multiport --dports 80,443 -j ACCEPT
sudo netfilter-persistent save
```

## 2. Get a domain name

HTTPS needs a name. Free: [DuckDNS](https://www.duckdns.org), for example `my-smartcold.duckdns.org`, or one year of a `.TECH` name from the Student Developer Pack. Enter the public IP address of your server there.

## 3. Install

Connect from your laptop with `ssh ubuntu@IP-ADDRESS`. Then on the server:

1. Install Docker with the official steps: <https://docs.docker.com/engine/install/ubuntu/>.
2. Download the project and create the passwords. Use your own GitHub name and domain:

```
git clone https://github.com/YOUR-NAME/SmartCold.git
cd SmartCold/deployment
python3 create_env.py my-smartcold.duckdns.org
```

3. Optional: write the Claude API key into the line `ANTHROPIC_API_KEY=` with `nano .env`. Set a spend limit in the Claude Console first.
4. Start everything. The first time takes several minutes:

```
sudo docker compose --profile demo up -d --build
```

`--profile demo` also starts the four simulated devices. Leave it out when you use only real devices.

## 4. Expected output

`sudo docker compose --profile demo ps` shows six running containers: backend, broker, db, predictions, simulator, web, and nothing with the state "Restarting". (`iot-setup` runs only once and then stops.)

Then test it:

```
python3 smoke_test.py https://my-smartcold.duckdns.org --demo
```

Every line begins with `OK`, and the last line is `Everything works.`

## 5. First login: change the passwords

The first password of the four sample users is in `.env`, in the line `DEMO_PASSWORD`. **Everybody on the internet can open your login page**, so do this at once:

1. Log in as `admin@smartcold.example` and change the password.
2. Page **Users**: give the other sample users new passwords, or disable them.

## 6. Daily work

Run these in `SmartCold/deployment`:

| Task | Command |
|---|---|
| Show messages of the backend | `sudo docker compose logs --tail 50 backend` |
| Use a command of the simulator | `sudo docker attach smartcold-simulator-1`, type for example `temp 1 9.4`. Leave with Ctrl+P, then Ctrl+Q |
| Install a new version | `git pull`, then `sudo docker compose --profile demo up -d --build` |
| Stop | `sudo docker compose --profile demo down`. The data stays |
| Backup of the database | `sudo docker compose exec db sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysqldump -u root smartcold' > backup.sql` |

**Careful:** `docker compose down -v` deletes the database and all passwords of the devices.

---

# Part D: Real ESP32 with the online version

The broker on the server has no open port. A device on the internet needs an encrypted connection, so use a cloud broker.

1. Create a **Serverless** deployment at [EMQX Cloud](https://www.emqx.com/en/cloud/serverless-mqtt) and set the spend limit to 0.
2. Create two users there: `smartcold_backend` and `ESP32-001`, each with its own long password. Add the access rules from `iot/broker/acl.txt`.
3. On the server, in `.env`: remove the `#` before `MQTT_URL` and `SMARTCOLD_MQTT_PASSWORD` and fill them in. The address looks like `ssl://xxxx.emqxsl.com:8883`. Then run the start command again **without** `--profile demo`.
4. In `secrets.h`: the same address without `ssl://`, port `8883`, `MQTT_USE_TLS` = `true`, and the password of `ESP32-001`. Upload the program again.

Expected: on **Devices**, `ESP32-001` is online and its values have no mark "Simulated data".

---

## 5. If something goes wrong

| Problem | What to do |
|---|---|
| The browser shows a certificate warning | The domain does not point to the server yet, or port 80 is closed. Look at `docker compose logs web` |
| The page does not open at all | Check the firewall of the provider, and on Oracle also the `iptables` commands |
| "Run create_env.py first" | You are in the wrong folder, or `.env` does not exist |
| backend is not "healthy" | `docker compose logs backend`. The first start needs up to 2 minutes |
| The build stops with "Killed" | The server has too little memory. Use 4 GB |
| "Too many wrong passwords" | Wait 15 minutes |
| "Access denied" after you changed `.env` | The database keeps its first password. Write the old one back |
| `failed to bind host port ... address already in use` | Another program uses port 80 or 443. On a server: stop that program. For a test on your own computer: use `HTTP_PORT` and `HTTPS_PORT` in `.env` |
| Any other problem | Read the last lines of `docker compose logs`. When you show them to somebody, **cover the passwords first** |

## 6. What was tested, and what was not

| Tested on the laptop | Result |
|---|---|
| Unit tests: backend 43, model 12, cooling rules 13 | All passed |
| Backend API with every role | 137 checks |
| Automatic control: simulator → broker → backend → database | 37 checks |
| Broker, backend and database stopped one after the other | No reading lost or stored twice |
| Predictions and maintenance | 25 checks |
| Chatbot with a pretend Claude server | 93 checks |
| Postman collection | 73 checks |

The containers are tested by GitHub (Part B), not on the laptop.

**Not tested:** a real server on the internet with a domain and HTTPS, a cloud broker, a real ESP32 with sensors, Gmail, and real answers of Claude. These need your own accounts or hardware.

This is a study project. It is not certified to protect real medicine or food.

## 7. Viva questions

- **Why containers?** The program runs the same way on every computer, with the right versions of everything.
- **Why HTTPS?** Without it, others in the same network can read the password and the login token.
- **Why is the MySQL port closed?** Only the backend needs the database. What is not reachable cannot be attacked from outside.
- **What is a smoke test?** A short test of the most important functions of a running system.
- **What is CI (continuous integration)?** A server tests every change automatically, so mistakes are found early.
- **Where are the passwords?** In `.env` on the server. The file is in `.gitignore`, so it never gets to GitHub.
- **What happens when the server is down?** The ESP32 continues to control the cooling and stores the readings. They are uploaded later.
- **What would you improve for real use?** Certified sensors with calibration, a second server, alerts by phone, a model with real data, and a review by experts.
