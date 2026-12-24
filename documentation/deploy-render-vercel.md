# Put SmartCold online: Render, TiDB Cloud and Vercel

After this guide, everybody can use the website. Your laptop can be switched off.

## 1. Why the old version stopped working

Vercel shows only the **website** (the React pages). Login, sensor values and alerts come from the **backend**. The backend ran on your laptop, so the website lost it when the laptop programs were closed.

Now every part has its own place on the internet:

| Part | Place | Price |
|---|---|---|
| Website (`frontend`) | Vercel | Free |
| Backend, MQTT broker, simulated devices | Render, service `smartcold-backend` | Free |
| AI spoilage prediction (`ml-model`) | Render, service `smartcold-predictions` | Free |
| Database | TiDB Cloud Starter. It understands the same SQL as MySQL | Free |

Render has no MySQL database. That is why the database is at another company.

You need about one hour. Do the steps in this order. The names of buttons on these websites can change a little.

> **Passwords:** type them only on the websites of Render, TiDB and Vercel, or in the black window of the setup program. Never write them in the code, in GitHub or in a chat.

## 2. Push the project to GitHub

Render reads the project from GitHub. In the folder `SmartCold`:

```
git add .
git commit -m "Prepare the project for Render"
git push
```

Expected: on GitHub, the main folder shows the file `render.yaml`. The tab **Actions** shows a green tick after some minutes. The test `online-version` starts the same containers with the same small memory as Render.

## 3. Create the database

1. Open <https://tidbcloud.com> and create an account.
2. Create a cluster of the type **Starter** (free). Choose **Singapore** as region if you can, because Render also runs there. Leave the spending limit at 0.
3. Open the cluster and press **Connect**. Choose the **public** connection. You see `Host`, `Port` (4000) and `Username`, for example `abc123.root`.
4. Press **Generate Password** and copy the password. It is shown only once.

## 4. Create the tables

1. Open the folder `SmartCold\deployment` and double-click `setup_cloud_database.cmd`.
2. Type the host, port, user name and password from step 3. The password stays invisible while you type or paste it.
3. Choose the data:
   - **1 = sample data.** A clean start with 4 sample users.
   - **2 = a copy of the data on your laptop.** Your users, passwords, shipments and readings are kept. MySQL must run on your laptop. The program asks for the password of `smartcold_app`, the one that `create_app_user.cmd` showed you.

Expected at the end:

```
Ready. Users in the cloud database: 4
The three values for Render are in this file: ...\deployment\.env.render
```

Open `deployment\.env.render` with Notepad. You need its three values in the next step. Git ignores this file, so it is never uploaded.

To copy the password without a mistake, run this. It tests the password first and then puts it on the clipboard:

```
python deployment\setup_cloud_database.py --check
```

The program never deletes data. If the cloud database already has data, it only creates a new password for the backend. Then you must also change `SMARTCOLD_DB_PASSWORD` in Render.

## 5. Create the backend on Render

1. Open <https://render.com> and create an account. "Sign in with GitHub" is the easiest way.
2. Press **New**, then **Blueprint**, and choose the repository `SmartCold`. Render finds `render.yaml` and shows two services.
3. Render asks for four values:

| Name | Value |
|---|---|
| `SMARTCOLD_DB_URL` | from `.env.render`, everything after the first `=` |
| `SMARTCOLD_DB_USER` | from `.env.render` |
| `SMARTCOLD_DB_PASSWORD` | from `.env.render`. Not the password you generated on the TiDB page |
| `SMARTCOLD_ALLOWED_ORIGINS` | `https://smartcold.vercel.app` |

4. Press **Apply** or **Deploy Blueprint**. The first build takes about 10 to 20 minutes.
5. Open the service `smartcold-backend`. Its address is at the top, for example `https://smartcold-backend.onrender.com`. If this name was taken, Render adds some letters.
6. Open the address with `/api/health` at the end.

Expected:

```
{"status":"UP","database":"UP","mqtt":"CONNECTED","predictions":"UP", ...}
```

`predictions` can be `UNKNOWN` or `DOWN` in the first minutes. If it stays `DOWN`: open `smartcold-backend` > **Environment**. `SMARTCOLD_ML_URL` must be the full address of the other service, for example `https://smartcold-predictions.onrender.com`. Correct it and save.

## 6. Connect the website on Vercel

1. Open <https://vercel.com>, then the project **smartcold** > **Settings** > **Environment Variables**.
2. Add the name `VITE_API_URL`. The value is the address of your backend from step 5, **without** `/api` at the end. Choose **Production**.
3. **Settings** > **Git**: connect the repository `SmartCold`. **Settings** > **Build and Deployment**: set **Root Directory** to `frontend`.
4. **Deploy again.** This is necessary: the address is built into the website. Open **Deployments** and press **Redeploy**, or push a change to GitHub.

From now on, every push to GitHub updates Vercel and Render by itself.

`VITE_API_URL` is not a secret. Every visitor can see it. Never put a password in a name that starts with `VITE_`.

## 7. Log in the first time

- **You chose sample data:** the email is `admin@smartcold.example`. Render invented the password. You find it in `smartcold-backend` > **Environment** > `SMARTCOLD_DEMO_PASSWORD`. All four sample users have this password.
- **You chose a copy:** use the same email and password as on your laptop. Are your sample users' passwords short or easy? Change them now, because everybody on the internet can try them: menu at the top right, or **Users** > **Reset password**.

New people press **Register**. An Admin then opens **Users**, gives them a role and sets the status to **Active**.

## 8. Test the public website

Use your phone with mobile data, or a private window:

| Test | Expected |
|---|---|
| Open the website | Login page. After a quiet time: "The server is starting", then the message disappears |
| Wrong password | "Wrong email or password" |
| Correct password | Dashboard, 4 devices online |
| Live monitoring | The temperature changes every few seconds, marked as simulated |
| Temperature control | The device switches the cooling by itself |
| Register a new user | "An Admin must approve your account" |
| Chatbot: "How are my storage units?" | An answer with live values |
| Log out | Back to the login page |

Or let the computer test everything. It asks for the Admin password:

```
python deployment\smoke_test.py https://smartcold.vercel.app --api https://YOUR-BACKEND.onrender.com --demo
```

Expected: `Everything works.`

## 9. Optional: answers of the Claude AI

Without a key, the chatbot shows a list of live values. For real AI answers, create an API key at <https://platform.claude.com>. This costs money for each question. Then open `smartcold-backend` > **Environment**, add `ANTHROPIC_API_KEY` and save. Never put this key in Vercel.

## 10. Optional: a real ESP32

The broker inside the Render container cannot be reached from outside. A real board needs a broker in the cloud. Create it as in [phase8-deployment.md](phase8-deployment.md), part D. Then add in `smartcold-backend` > **Environment**:

| Name | Value |
|---|---|
| `SMARTCOLD_MQTT_URL` | `ssl://xxxx.emqxsl.com:8883` |
| `SMARTCOLD_MQTT_USERNAME` | `smartcold_backend`, or the name that you created at the broker |
| `SMARTCOLD_MQTT_PASSWORD` | the password of this user |

The simulated devices on Render then stop. The ESP32 keeps cooling by itself, also when Render sleeps or the internet is down.

## 11. Limits of the free plans

- **Render sleeps after 15 minutes without visitors.** The next visitor waits some minutes. **Open the website 10 minutes before your presentation.**
- While it sleeps, there are no new values and no alerts. Do not use the free plan to protect real food or medicine.
- Both Render services share 750 free hours each month. That is enough, because they sleep.
- Free Render services cannot send email with Gmail. Alerts are shown on the website.
- The sensor values are **simulated** until you connect a real ESP32.

## 12. Problems

| Problem | Solution |
|---|---|
| "The SmartCold server does not answer" for more than 10 minutes | Open `https://YOUR-BACKEND.onrender.com/api/health`. No answer: read **Logs** in Render |
| `/api/health` works, but the website does not | `VITE_API_URL` is missing or wrong, or you did not redeploy Vercel. Or `SMARTCOLD_ALLOWED_ORIGINS` is not exactly the address of the website |
| Browser console: "blocked by CORS policy" | Correct `SMARTCOLD_ALLOWED_ORIGINS`: with `https://`. Several addresses: separate them with a comma |
| `"database":"DOWN"`, or `Access denied` in the logs | Compare the three `SMARTCOLD_DB_...` values with `.env.render`. The user name includes the part before the dot. For the password run `python deployment\setup_cloud_database.py --check` and paste it again in Render |
| Render forgot the four values after a cancelled or failed first sync | Open `smartcold-backend` > **Environment** > **Edit** and add them there |
| Setup program: `certificate verify failed` | Copy the host again. It must be the name, not a number |
| Render: "Out of memory" | Send the last lines of **Logs** to the person who helps you. Remove passwords first |
| Login: "Your account is waiting for an Admin" | An Admin must set the user to Active |

## 13. All settings

The code contains no online address and no password. Everything comes from environment variables. On your laptop, the default values are used, so `start_all.cmd` works as before.

| Name | Where | Meaning | On your laptop |
|---|---|---|---|
| `VITE_API_URL` | Vercel | Address of the backend | empty |
| `PORT` | set by Render | Port of the service | 8081 |
| `SMARTCOLD_DB_URL`, `_USER`, `_PASSWORD` | Render | Database | `run_backend.cmd` asks for the password |
| `SMARTCOLD_ALLOWED_ORIGINS` | Render | Websites that may use the backend | `http://localhost:5173` |
| `SMARTCOLD_JWT_SECRET` | Render, invented | Signs the login tokens | random at every start |
| `SMARTCOLD_DEMO_PASSWORD` | Render, invented | First password of the sample users | `run_backend.cmd` asks |
| `SMARTCOLD_ML_URL` | Render | Address of the prediction service | `http://127.0.0.1:8090` |
| `SMARTCOLD_ML_KEY` | Render, invented | Only our backend may use the prediction service | empty |
| `SMARTCOLD_CLIENT_ADDRESS_HEADER` | Render | Where the real address of a visitor is, for the protection against password guessing | empty |
| `SMARTCOLD_WEBSITE_URL` | optional | Link in the alert emails | `http://localhost:5173` |
| `ANTHROPIC_API_KEY` | Render, optional | Claude AI answers | optional |
