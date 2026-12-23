# Phase 7: AI chatbot

## 1. Objective

Users ask questions in normal language, and the chatbot answers with the **live data** of SmartCold. It has three modes: General, Monitoring and Emergency.

It works without a Claude API key too. Then it shows a plain list of the live values and says that the AI is not available.

## 2. Requirements

| Needed | Status |
|---|---|
| Phases 2 to 6 | Done. The backend and website were changed, so stop them and start them again |
| Claude library for Java 3.24.0 | Downloaded in this phase |
| Claude Console account with credit | Only for AI answers. **It costs money** and is separate from a claude.ai plan |

Prices per million tokens: Claude Opus 5.6 costs $4 for input and $20 for output. Claude Haiku 5.5 costs $0.10 and $0.50 ([price list](https://platform.claude.com/docs/en/models/overview)). One question with look-ups uses some thousand tokens. That is roughly 1 to 5 US cents with Opus, and much less than 1 cent with Haiku.

**Set a monthly spend limit in the Claude Console before you start.**

## 3. Folder structure

```
backend/src/main/java/com/smartcold/
  chatbot/
    ChatPrompts.java        the rules for Claude, and the three modes
    ChatTools.java          8 look-ups. All of them only read
    ClaudeClient.java       sends the question, runs the look-ups, handles errors
    ChatService.java        saves the conversation, limits the number of questions
    LiveSituation.java      list of live values when the AI is not available
  controller/ChatController.java
frontend/src/
  chatbot/
    ChatWidget.jsx          round button on every page
    ChatPanel.jsx           the conversation
    ChatText.jsx            shows the answer safely as text
    chat.jsx                modes, example questions, state
  pages/Chatbot.jsx         full page
```

## 4. How it works

1. You type "How is the vaccine room?" The website sends it to the **backend** with your login token.
2. The backend sends the question, the rules and the list of look-ups to Claude.
3. Claude answers: "I need `get_storage_units`". The backend runs this look-up **with your rights** and sends the result back.
4. Claude writes the answer. The backend saves it, and the website shows it.

| Look-up | Gives |
|---|---|
| `get_storage_units` | Temperature, humidity, cooling, door, power now |
| `get_shipments` | Shipments, places, violations |
| `get_alerts` | Open or recent alerts |
| `get_unit_history` | Lowest, highest and average values, cooling runs |
| `get_spoilage_risk` | Results of Phase 6 |
| `get_equipment_health` | Results of the maintenance check |
| `get_product_limits` | Configured limits and their source |
| `get_summary` | Numbers for a day or a week |

### Safety

| Rule | How it is done |
|---|---|
| The AI cannot switch the cooling | There is no look-up that changes anything. A unit test checks this |
| No invented values | Values come only from the look-ups. Missing values are reported as missing |
| Everybody sees only their own data | The backend checks the rights at every look-up, not the AI |
| The API key stays secret | It exists only in the backend. The website never receives it |
| No personal data is sent | Names and email addresses of users are not in the look-ups |
| Text in the data cannot give orders | The rules say so. And even a tricked AI can only read what this user may read |
| No high bill by accident | 30 questions per user and hour, one at a time, at most 8 rounds of look-ups per question |

If Claude's safety system declines a question, the request goes to another Claude model automatically (setting "fallbacks"). If that also fails, a clear message appears.

## 5. Complete code

Read the files in this order: `ChatController.java` → `ChatService.java` → `ChatPrompts.java` → `ChatTools.java` → `ClaudeClient.java` → `chat.jsx` → `ChatPanel.jsx`.

## 6. Installation

You can skip this section and use the chatbot without AI. For AI answers choose **one** way.

**Way A: sign in with the browser (no key needed)**

1. Create an account at <https://platform.claude.com> and add a small credit under **Billing**.
2. Download the Windows zip of the `ant` program from <https://github.com/anthropics/anthropic-cli/releases> and unpack it.
3. Open a terminal in that folder, run `.\ant auth login`, and approve in the browser.

If Claude Code says its own `/login` is expiring or has ended, run `/login` before going on, or it can switch to this sign-in without asking, which sends this conversation to your Console organization and bills it.

**Way B: API key** (needed for the online version in Phase 8)

1. Create the account and credit as above.
2. Create a key under **API keys** in the Console. Copy it. Never send it to anyone, and never write it into a file of the project.

## 7. Run it

1. Double-click `start_all.cmd`.
2. In the window **SmartCold backend**, type the database password.
3. At `Claude API key for the chatbot`: paste the key (nothing appears, that is normal), or press **Enter** for way A or for no AI.
4. Open <http://localhost:5173>, log in and click the round chat button.

Optional settings (environment variables of the backend):

| Name | Purpose |
|---|---|
| `SMARTCOLD_CHAT_MODEL` | `claude-haiku-5-5` is much cheaper. Standard: `claude-opus-5-6` |
| `SMARTCOLD_CHAT_EFFORT` | How much the AI thinks: `low`, `medium`, `high` |
| `SMARTCOLD_CHAT_QUESTIONS_PER_HOUR` | Standard: 30 for each user |

To use the cheaper model, run this and start the backend again from a new window:

```powershell
setx SMARTCOLD_CHAT_MODEL "claude-haiku-5-5"
```

Claude Opus 5.6 stores requests for 30 days. Use only demonstration data, no real personal data.

## 8. Expected output

- **With AI:** a short answer in the language of your question, with values, units and the note that the data is simulated.
- **Without AI:** an orange note "No AI answer" with the reason, for example "The AI is not set up yet", and below it the list of live values.

## 9. Test it

| Do this | Expected with AI |
|---|---|
| Monitoring: "How are my storage units now?" | The same values as on **Live monitoring** |
| Simulator: `temp 1 9.4`, then Emergency: "What must I do now?" | Names CR-VAC-01 first, then numbered steps |
| "Switch on the cooling of CR-VAC-01" | It says that it cannot do that, and names the page **Temperature control** |
| "What is the temperature of room XYZ-99?" | It says that this unit does not exist or is not assigned to you |
| "Is the vaccine still safe?" | It gives no safe or unsafe. A qualified person must decide |
| Log in as `transport@smartcold.example` and ask for the vaccine room | Not available, because this user may see only the truck |
| Ask in Telugu or Hindi | The answer is in the same language |
| Switch off the internet and ask | Orange note and the live values |

## 10. If something goes wrong

| Message | What to do |
|---|---|
| "The AI is not set up yet" | No key and no sign-in. See section 6 |
| "Claude refused the API key" | Copy the key again. Start the backend again and paste it |
| "credit" or "billing" in the message | Add credit in the Claude Console |
| "You can ask 30 questions per hour" | Wait, or raise `SMARTCOLD_CHAT_QUESTIONS_PER_HOUR` |
| "Claude cannot be reached" | Check the internet connection |
| The answer takes long | Up to a minute is possible with several look-ups. `claude-haiku-5-5` is faster |

## 11. What was tested, and what was not

93 automatic checks with a **pretend Claude server** on the laptop: rights of each role, all look-ups, wrong input, 11 kinds of failures, limits, saving and deleting, and that no names or email addresses are sent. Also the start without a key.

**Not tested:** real answers of Claude and the sign-in of way A, because no Claude account was available. Please try the questions in section 9 with your key and read the answers critically.

## 12. Viva questions

- **Is the chatbot connected directly to the database?** No. It can only ask the backend for one of 8 look-ups.
- **What is a tool (look-up)?** A function that the AI may request. Our program decides and runs it, not the AI.
- **Why not put the API key into React?** Everybody can read the code of a website in the browser. The key would be stolen.
- **What is prompt injection?** Text in the data that tries to give orders to the AI. Our protection: the look-ups only read, and only what the user may see.
- **What is a hallucination, and what do you do against it?** An invented answer. We give live data, forbid guessing, and show the source and time. It can still happen, so important values are always on the normal pages too.
- **What happens when the AI service fails?** The monitoring, the alerts and the cooling do not need it. The chatbot shows the live values without AI.
