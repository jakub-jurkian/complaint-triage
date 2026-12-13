# Complaint Triage

A REST service that triages e-commerce complaints before a person opens them. A local language model reads the message, the Olist order database supplies the facts, and plain Java rules decide who handles the case and how urgently.

Built with Java 25, Spring Boot, Spring AI and PostgreSQL by Jakub Jurkian and Tomasz Dylik. The code was written by an AI coding agent (Claude Code) under our direction and review; [docs/PROJECT.md](docs/PROJECT.md) describes the project in full, including the way of working.

## How it works

![Processing pipeline: seven steps and the fallback path](docs/diagrams/pipeline.svg)

The rules are checked in order and the first match decides the route:

| # | Condition | Route |
|---|---|---|
| 1 | Legal threat, or at least 2 earlier complaints from the customer | Team lead |
| 2 | Order value above 1000 BRL | Senior agent |
| 3 | Delivery question, order in transit and not late, message not urgent, no earlier complaints | Automatic reply |
| 4 | Anything else | Agent |

If the model is down or returns invalid output, the ticket is not lost: the same rules run on the order facts alone, the ticket gets the status `FALLBACK` and the team is alerted.

## Run

You need Docker and [Ollama](https://ollama.com) on the host.

1. Download the model: `ollama pull gemma3:4b`
2. Start the database and the application: `docker compose up --build`
3. Open Swagger UI at http://localhost:8080/swagger-ui.html, expand `POST /tickets`, choose **Try it out** and pick an example from the drop-down.

The first request after Ollama starts also loads the model into memory, which took up to 31 s on a CPU without a dedicated GPU, close to the 30 s read timeout. Before a demo, send one ticket for an order outside the [demo table](#demo-orders), such as `000f25f4d72195062c040b12dce9a18a`, and wait for its answer; Ollama then keeps the model loaded for 30 minutes.

A local `.env` file (copy `.env.example`) is optional. It can set `DISCORD_WEBHOOK_URL` for alerts and `OLLAMA_MODEL` for another Ollama model.

### See the fallback

The `chaos` profile replaces the model with a stub that always returns invalid output, so it runs without Ollama.

1. Add `SPRING_PROFILES_ACTIVE=chaos` to `.env`.
2. Run `docker compose up -d` again; Compose recreates the application with the new setting.
3. Submit one of the two fallback examples from [Demo orders](#demo-orders).

Remove the line and run `docker compose up -d` to return to the real model.

### Reset the demo data

`docker compose down -v` deletes the database, including every submitted ticket. The next start loads the Olist data and the demo tickets again.

## Tests

The tests need JDK 25, with `JAVA_HOME` pointing to it. On Windows PowerShell use `.\mvnw.cmd` instead of `./mvnw`.

| Tests | Command | Needs |
|---|---|---|
| Unit | `./mvnw test` | |
| Unit and integration | `./mvnw verify` | Docker |
| Live model | `./mvnw verify "-Dtest.excluded.groups=" "-Dgroups=llm"` | Docker, Ollama |

## Model

Classification uses `gemma3:4b` through Ollama, with the JSON schema of the result passed as Ollama's output format and temperature 0. The model is kept loaded for 30 minutes after each request (`keep-alive`), so only the first request pays the load time.

Four small models were compared on nine complaints, three each in Polish, English and Portuguese (category, legal threat and language checked), on a CPU without a dedicated GPU:

| Model | Correct cases | Cold start | Average | Slowest |
|---|---|---|---|---|
| `gemma3:4b` | 9/9 | 14.5 s | 10.5 s | 14.5 s |
| `qwen3:4b` (thinking off) | 8/9 | 18.7 s | 13.2 s | 19.8 s |
| `llama3.2:3b` | 8/9 | 13.5 s | 6.3 s | 10.2 s |
| `llama3.1:8b` | 8/9 | 41.4 s | 12.8 s | 18.5 s |

The model read timeout (`spring.http.clients.read-timeout`) is 30 s, about twice the slowest classification of `gemma3:4b`.

## API

`POST /tickets` triages one complaint. Swagger UI (http://localhost:8080/swagger-ui.html) offers every demo order below as an example in the request drop-down; the two fallback examples need the `chaos` profile.

```bash
curl -s -X POST http://localhost:8080/tickets -H 'Content-Type: application/json' \
  -d '{"orderId": "05b45bd050b8c16805abca656246149b", "message": "Where is my parcel?"}'
```

The answer is `201` with `id`, `status` (`TRIAGED`, or `FALLBACK` when the model gave no valid classification), `route`, `priority`, `category`, `summary`, `reply` (the template text for automatic replies, a model draft for an employee otherwise; empty after a fallback or a failed draft) and `justification`. An unknown or not yet purchased order gives `404`, an empty `orderId` or `message` `400`; neither is stored. Team-lead, senior-agent and fallback tickets are also posted to Discord when `DISCORD_WEBHOOK_URL` is set, otherwise logged.

## Evaluation

On 40 real Olist reviews labelled by hand before the run, `gemma3:4b` chose the right category for 38 (95%; 39 counting a second acceptable category for ambiguous reviews) and found 4 of 6 legal threats with no false alarms, with no fallback and 9.4 s per review on average. Both missed threats name Procon, Brazil's consumer protection agency, instead of describing legal action; they would reach an agent instead of the team lead. Details, errors and limits: [docs/evaluation/RESULTS.md](docs/evaluation/RESULTS.md). Rerun (Docker and Ollama, about 7 minutes): `./mvnw verify "-Dtest.excluded.groups=" "-Dgroups=llm" "-Dit.test=ClassificationEvaluationLlmIT"`.

## Demo orders

One order per example decision of [docs/PROJECT.md](docs/PROJECT.md), each from a different customer; facts on the clock date 2018-04-01. Customer `000e63d3…` has two earlier complaints from the demo seed (`V3__demo_seed.sql`, marked `[DEMO]`). Every submitted ticket counts as an earlier complaint for later ones, so reset the data with `docker compose down -v` before repeating the demo.

| Message | `orderId` | Facts | Expected route |
|---|---|---|---|
| "Where is my parcel?" | `05b45bd050b8c16805abca656246149b` | in transit, due in 2 days | automatic reply with the estimated date |
| "Where is my parcel?" | `0005a1a1728c9d785b8e2b08b904576c` | delivered 3 days ago | agent (possible lost parcel) |
| "A week has passed and nothing!!!" | `05095322e4f3619255e9450335966c33` | 9 days late | agent, priority `HIGH` |
| "It arrived damaged, I want a refund" | `833aeeba583417aa644a7c311e6b5bd8` | 2,384.50 BRL | senior agent |
| "Third time the same thing, I'm going to the ombudsman." | `000e63d38ae8c00bbcb5a30573b99628` | 2 earlier complaints | team lead, priority `HIGH` |
| any message, `chaos` profile | `000e63d38ae8c00bbcb5a30573b99628` | 2 earlier complaints | fallback: team lead, alert |
| any message, `chaos` profile | `00229e4e43f7a7e0b9dd819ad43268d3` | ordinary order in transit | fallback: agent, alert |

## Design decisions

| Decision | Why |
|---|---|
| The model never chooses the route; `DecisionRules` does | Routing is repeatable and fully unit-tested, and a message cannot talk its way past the value or history thresholds |
| Automatic replies come from templates; model drafts go only to employees | No model-written text reaches a customer unreviewed |
| The fallback runs the same rules on the order facts | Repeated complaints and expensive orders are still escalated when the model is down |
| Local model through Ollama | No API key, and complaint texts never leave the machine (Discord alerts carry only the ticket and order ids and the decision) |
| Invalid output is retried at most twice; an unreachable model gets 2 attempts of at most 30 s each | An unreachable model delays a ticket by about a minute at most, then the fallback takes over |
| Model calls run outside transactions, and alerts are sent after the commit | A slow model or Discord never holds a database connection or undoes a decision |
| The application clock starts at 2018-04-01 | The orders are historical; on that day many of them are still in transit |
| The prompt was not changed after the evaluation | Tuning it on the same 40 reviews would inflate the measured accuracy |

The complete list, with dates, is in the Decisions section of [docs/PLAN.md](docs/PLAN.md#decisions).

## Out of scope and possible extensions

Left out on purpose to keep the service small:

- a frontend and authentication
- sending the replies to customers by e-mail or chat
- a message queue; today the request waits for the model
- idempotent requests; submitting the same complaint twice creates two tickets
- splitting the service into microservices

The first improvement suggested by the evaluation is to name consumer protection bodies such as Procon or UOKiK in the classification prompt, then measure it on reviews outside the current set, including Polish and English ones.

## Materials

Slides (in Polish): [PDF](docs/slides/complaint-triage.pdf), [PowerPoint](docs/slides/complaint-triage.pptx).

Demo video (in Polish, 4:48): [YouTube](https://www.youtube.com/watch?v=-6aEH5yxXH8).

## Data

The service runs on a subset of the Olist dataset in [`src/main/resources/olist/`](src/main/resources/olist/README.md): 13,538 orders purchased from 2018-02-15 to 2018-04-14, loaded by Flyway at start-up. The application clock starts at 2018-04-01 (`triage.clock-date`), when many of these orders are still in transit; orders purchased later are unknown. Orders above 1000 BRL (`triage.high-value-threshold`) count as high value.

Data: *Brazilian E-Commerce Public Dataset by Olist*, Kaggle, [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/).
