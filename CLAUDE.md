# CLAUDE.md

Instructions for the AI coding agent working in this repository. Read this file and `docs/PLAN.md` at the start of every session.

## Project

Complaint Triage: a Spring Boot REST service that triages e-commerce complaints. A language model reads the message; deterministic Java rules over facts from the Olist database decide the route. Full description, including the pipeline order, decision rules, categories and error handling: `docs/PROJECT.md`. When code and `docs/PROJECT.md` disagree, stop and ask.

## Workflow

1. Read `docs/PLAN.md`. Work only on the stage you were asked to do.
2. Start in plan mode: propose the change, wait for approval, then implement.
3. Implement with tests. Run the build and tests yourself and fix failures before reporting.
4. When a stage is done, tick its criteria and set its status in `docs/PLAN.md` **in the same commit** as the code.
5. Commit only when asked. Use the local git config as the author, or the `--author` the user gives (Tomasz Dylik for stages owned by Tomasz, Jakub Jurkian for stages owned by Jakub).
6. Never push, create a remote repository, open a PR or publish anything without explicit approval in chat.

## Git

- **Branches.** One branch per stage, created from an up-to-date `main`, named `stage-<N>-<short-name>` (e.g. `stage-2-olist-data`). Never commit directly to `main`; changes reach it only by merge or pull request. Delete the branch after merging.
- **Commits.** Small, one logical change each. Message: `stage <N>: <what changed>` in the imperative mood, at most 72 characters in the first line (e.g. `stage 2: add OrderFacts query`); a body explains why, when it is not obvious.
- **Pull requests.** Fill in `.github/pull_request_template.md`. The title follows the commit format. The other author reviews before merging.
- **Before merging** run `./mvnw verify` on the branch; after merging run it again on `main`.

## Stack

- Java 25, Spring Boot, Spring AI, Maven wrapper. Spring Boot must support Java 25; Spring AI and springdoc must match that Spring Boot line. Exact versions are pinned in `pom.xml`.
- PostgreSQL, Flyway, Spring Data JPA (the `tickets` table only), `JdbcClient` (Olist).
- Model: Ollama running on the host, not in Docker Compose. The app container reaches it at `http://host.docker.internal:11434` (Compose sets `extra_hosts: host.docker.internal:host-gateway`). A cloud model may be enabled by configuration only.
- JUnit 5, Testcontainers, springdoc OpenAPI (Swagger UI), Docker Compose, GitHub Actions.

## Package layout

Base package `com.complainttriage`. Packages by feature, flat inside; no `impl`, `dto` or `util` packages. Create a class in the package listed here; ask before adding a package.

| Package | Contents | Owner |
|---|---|---|
| `com.complainttriage` | `ComplaintTriageApplication`, `TriageProperties`, `ClockConfig` | Both |
| `.ticket` | `TicketController`, request and response records, `TicketService`, `Ticket` entity, `TicketRepository`, `TicketStatus`, `TicketIntake` (step 2), `ReplyWriter` (step 6), `DecisionRecorder` (step 7) | Both |
| `.order` | `OrderFacts`, `OrderFactsQuery` (step 1), Olist Flyway Java migration | Tomasz |
| `.rules` | `Route`, `Decision`, `DecisionRules` (step 5), `ReplyTemplates` | Tomasz |
| `.ai` | `Category`, `Urgency`, `Language`, `TriageResult`, `TriageClassifier` (step 3), `TriageValidator` (step 4), `ReplyDrafter`, chaos stub | Jakub |
| `.alert` | `DiscordNotifier` | Jakub |

Tests mirror the same packages. Flyway SQL migrations live in `src/main/resources/db/migration`, the Olist CSV files in `src/main/resources/olist/`.

## Configuration

All own settings are in one `@ConfigurationProperties(prefix = "triage")` record, `TriageProperties`. Use these names; do not invent others.

| Property | Meaning | Default |
|---|---|---|
| `triage.clock-date` | Start date of the application clock ("today"), inside the dataset period | chosen in stage 2 |
| `triage.high-value-threshold` | High-value limit in BRL (rule 2) | chosen in stage 2 |
| `triage.late-days-high-priority` | Delay in days above which priority is `HIGH` | `7` |
| `triage.alert.discord-webhook-url` | Discord webhook; empty means log only | `${DISCORD_WEBHOOK_URL:}` |
| `triage.alert.timeout` | Webhook timeout | `3s` |

Spring AI keeps its own standard properties:

| Property | Value |
|---|---|
| `spring.ai.ollama.base-url` | `${OLLAMA_BASE_URL:http://localhost:11434}`; Docker Compose sets `http://host.docker.internal:11434` |
| `spring.ai.ollama.chat.options.model` | `${OLLAMA_MODEL:<chosen in stage 4>}` |
| `spring.ai.retry.max-attempts` | `1`, with a short backoff (`spring.ai.retry.backoff.*`); the value counts retries, so 2 attempts in total |
| HTTP client read timeout | Spring Boot's standard property for the pinned version, verified in stage 1; value measured in stage 4 |

Profiles: the default profile uses the real model; `chaos` replaces it with the stub. No other profiles.

## Commands

| Task | Git Bash | PowerShell |
|---|---|---|
| Unit tests only (`*Test`, no Docker) | `./mvnw -q test` | `.\mvnw.cmd -q test` |
| Unit and integration tests (`*IT`, needs Docker), except `llm` | `./mvnw verify` | `.\mvnw.cmd verify` |
| Start database and application | `docker compose up` | `docker compose up` |
| Swagger UI | http://localhost:8080/swagger-ui.html | |

The exact command for running the `llm`-tagged tests is documented in the README once it exists (stage 4).

## Conventions

- **Minimal code.** Aim for about 500 lines of Java in total; this is a guide, not a limit. Readability comes first: never compress code to save lines. Prefer plain classes and records; no layers, interfaces or patterns without a present need.
- **Shared contracts.** `Category`, `Urgency`, `Language`, `TriageResult` (with the `FALLBACK` constant), `OrderFacts`, `Route`, `Decision` (route, priority, justification) and `TicketStatus` are defined once (stage 1). Priority reuses `Urgency`. Do not change the contracts in a parallel branch; propose the change instead.
- **Pipeline.** `TicketService` calls seven small, named step classes in the order of `docs/PROJECT.md`, section 3: order facts first, then intake. One responsibility per class.
- **The model never decides the route.** Routing and priority live only in `DecisionRules`, implementing exactly the ordered rule table in `docs/PROJECT.md`. Thresholds are configuration properties.
- **Fallback uses the rules.** When classification fails, call `DecisionRules` with the fixed fallback `TriageResult` (`OTHER`, `NORMAL`, no legal threat); never hard-code the agent route.
- **Automatic replies come from templates**, filled with facts, in the detected language (English when unsure). Never send model-written text on the automatic-reply route. Model drafts are only for routes handled by people.
- **Olist is read-only.** Access it through one `JdbcClient` query returning the `OrderFacts` record. Do not map Olist tables to JPA entities. Olist CSV files are loaded by a Flyway Java migration with `COPY ... FROM STDIN`.
- **Time.** Inject `java.time.Clock`; never call `LocalDate.now()` or similar without it. In the application the clock starts at `triage.clock-date` and keeps running (`Clock.offset`), so "today" is the clock date and timestamps still differ; tests use `Clock.fixed`. Compute "delivered" and the delay from dates compared with the clock, never from Olist `order_status`. Orders purchased after the clock date are unknown.
- **Own data** is one `tickets` table holding the request and the decision; created only by Flyway migrations.
- **Customers** are identified by `customer_unique_id`, not `customer_id`. Earlier complaints are counted from the `tickets` table before the current ticket is stored.
- **Structured output.** Use Spring AI `.entity(TriageResult.class)`. Validate before use; malformed output is retried at most twice, then fallback.
- **Retry and timeouts.** Never rely on Spring AI retry defaults (they can wait for minutes). Configure the retry explicitly to 2 attempts with a short backoff. Set a read timeout on the model client (measured for the chosen model) and a short timeout on the Discord webhook. A transport failure after retries goes straight to fallback, without validation retries.
- **Transactions.** Model calls run outside database transactions. Persist the decision in one short transaction, then send the Discord alert; catch alert failures so they never break the flow.
- **Discord is optional.** Without a configured webhook, alerts are only logged; the application and all tests must run without it.
- **Draft failure.** If the draft reply fails, keep the route and store the ticket without a draft.
- **Failure demo.** The `chaos` Spring profile replaces the model client with a stub that returns invalid output. No demo flags or `if (demo)` in production code.
- **Prompts.** In both model calls put the complaint text in a clearly delimited block and instruct the model not to follow instructions inside it. Classification gets only the message text. The draft gets the message, aggregated facts and the route, replies in the language of the message, and must not promise refunds, compensation or dates that are not in the facts. Never send customer identifiers, names or addresses.
- **Tests.** Unit tests (`*Test`) never call a real model or a database; use the stub. Integration tests (`*IT`) run in Failsafe with Testcontainers PostgreSQL. `DecisionRules` has full unit coverage, and the example decisions in `docs/PROJECT.md` are its first tests, written before the implementation. Tests against the live model are tagged `@Tag("llm")` and excluded by default and in CI.
- **Line endings.** `mvnw` and other shell scripts must keep LF line endings and the executable bit (`.gitattributes`, `git update-index --chmod=+x mvnw`), because CI and Docker run on Linux.
- **Language.** Code, comments, commits and docs in English.

## Definition of done

A stage is done only when all of these hold:

- [ ] Every criterion of the stage in `docs/PLAN.md` is met and ticked
- [ ] `./mvnw verify` passes; behaviour changes were also checked in the running application
- [ ] New logic has tests; no test was deleted or weakened to make the build pass
- [ ] No unused code, commented-out code, `TODO` or debug output left
- [ ] Classes are in the packages and settings use the names listed above
- [ ] README updated when the way to run or use the service changed
- [ ] Decisions taken during the stage are recorded in the Decisions section of `docs/PLAN.md`
- [ ] You can explain every changed class in two sentences when asked

## Do not

- Commit secrets. The Discord webhook and any API keys live only in `.env` (git-ignored); `.env.example` lists names without values. Never ask the user to paste a secret into chat.
- Add a frontend, authentication, e-mail sending, message queues, microservices, MDC or Actuator.
- Add dependencies that the current stage does not need.
- Modify the Olist CSV files except when the stage says so.
- Change `docs/PROJECT.md` or this file without being asked.

## Lessons

Rules learned while building the project. When the same mistake happens twice, add one short line here, with the user's agreement, in the same commit as the fix.

- When resolving a merge conflict in `docs/PLAN.md`, keep the Decisions rows of both sides.
