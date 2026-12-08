# Complaint Triage

Automated triage of e-commerce customer complaints with a large language model, deterministic business rules and the Olist order database. Built with Java 25, Spring Boot and Spring AI.

The project is in development. See [docs/PROJECT.md](docs/PROJECT.md) for the full description and [docs/PLAN.md](docs/PLAN.md) for the stages.

## Run

Prerequisites: Docker and [Ollama](https://ollama.com) running on the host with the model pulled (see `spring.ai.ollama.chat.options.model`; the application starts without it, but classification needs it); for development also JDK 25 (`JAVA_HOME` must point to it).

| Task | Command |
|---|---|
| Start the database and the application | `docker compose up --build` |
| Unit tests (no Docker) | `./mvnw test` |
| Unit and integration tests (needs Docker) | `./mvnw verify` |
| Swagger UI | http://localhost:8080/swagger-ui.html |

A local `.env` file (see `.env.example`) is optional.

Data: *Brazilian E-Commerce Public Dataset by Olist*, Kaggle, [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/).
