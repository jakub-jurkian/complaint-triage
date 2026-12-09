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

## Data

The service runs on a subset of the Olist dataset in [`src/main/resources/olist/`](src/main/resources/olist/README.md): 13,538 orders purchased from 2018-02-15 to 2018-04-14, loaded by Flyway at start-up. The application clock starts at 2018-04-01 (`triage.clock-date`), when many of these orders are still in transit; orders purchased later are unknown. Orders above 1000 BRL (`triage.high-value-threshold`) count as high value.

Data: *Brazilian E-Commerce Public Dataset by Olist*, Kaggle, [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/).
