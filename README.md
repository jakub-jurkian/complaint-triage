# Complaint Triage

Automated triage of e-commerce customer complaints with a large language model, deterministic business rules and the Olist order database. Built with Java 25, Spring Boot and Spring AI.

The project is in development. See [docs/PROJECT.md](docs/PROJECT.md) for the full description and [docs/PLAN.md](docs/PLAN.md) for the stages.

## Run

Prerequisites: Docker and [Ollama](https://ollama.com) running on the host with the model pulled (`ollama pull gemma3:4b`; the application starts without it, but classification needs it); for development also JDK 25 (`JAVA_HOME` must point to it).

| Task | Command |
|---|---|
| Start the database and the application | `docker compose up --build` |
| Start with the failing model stub (fallback demo) | add `SPRING_PROFILES_ACTIVE=chaos` to `.env`, then `docker compose up --build` |
| Unit tests (no Docker) | `./mvnw test` |
| Unit and integration tests (needs Docker) | `./mvnw verify` |
| Tests against the live model (needs Docker and Ollama) | `./mvnw verify -Dtest.excluded.groups= -Dgroups=llm` |
| Swagger UI | http://localhost:8080/swagger-ui.html |

A local `.env` file (see `.env.example`) is optional. `OLLAMA_MODEL` in it selects another Ollama model.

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

On 40 real Olist reviews labelled by hand before the run, `gemma3:4b` chose the right category for 38 (95%; 39 counting a second acceptable category for ambiguous reviews) and found 4 of 6 legal threats with no false alarms, with no fallback and 9.4 s per review on average. Both missed threats name Procon, Brazil's consumer protection agency, instead of describing legal action; they would reach an agent instead of the team lead. Details, errors and limits: [docs/evaluation/RESULTS.md](docs/evaluation/RESULTS.md). Rerun (Docker and Ollama, about 7 minutes): `./mvnw verify -Dtest.excluded.groups= -Dgroups=llm -Dit.test=ClassificationEvaluationLlmIT`.

## Demo orders

One order per example decision of [docs/PROJECT.md](docs/PROJECT.md), each from a different customer; facts on the clock date 2018-04-01. Customer `000e63d3…` has two earlier complaints from the demo seed (`V3__demo_seed.sql`, marked `[DEMO]`). Every submitted ticket counts as an earlier complaint for later ones, so reset the data with `docker compose down -v` before repeating the demo.

| Message | `orderId` | Facts | Expected route |
|---|---|---|---|
| "Where is my parcel?" | `05b45bd050b8c16805abca656246149b` | in transit, due in 2 days | automatic reply with the estimated date |
| "Where is my parcel?" | `0005a1a1728c9d785b8e2b08b904576c` | delivered 3 days ago | agent (possible lost parcel) |
| "A week has passed and nothing!!!" | `05095322e4f3619255e9450335966c33` | 9 days late | agent, priority `HIGH` |
| "It arrived damaged, I want a refund" | `833aeeba583417aa644a7c311e6b5bd8` | 2,384.50 BRL | senior agent |
| "Third time the same, I'm going to the ombudsman" | `000e63d38ae8c00bbcb5a30573b99628` | 2 earlier complaints | team lead, priority `HIGH` |
| any message, `chaos` profile | `000e63d38ae8c00bbcb5a30573b99628` | 2 earlier complaints | fallback: team lead, alert |
| any message, `chaos` profile | `00229e4e43f7a7e0b9dd819ad43268d3` | ordinary order in transit | fallback: agent, alert |

## Data

The service runs on a subset of the Olist dataset in [`src/main/resources/olist/`](src/main/resources/olist/README.md): 13,538 orders purchased from 2018-02-15 to 2018-04-14, loaded by Flyway at start-up. The application clock starts at 2018-04-01 (`triage.clock-date`), when many of these orders are still in transit; orders purchased later are unknown. Orders above 1000 BRL (`triage.high-value-threshold`) count as high value.

Data: *Brazilian E-Commerce Public Dataset by Olist*, Kaggle, [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/).
