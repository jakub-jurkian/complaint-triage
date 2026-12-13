# Complaint Triage — Project Overview

**Automated triage of e-commerce customer complaints with a large language model, deterministic business rules and a real order database.**

| | |
|---|---|
| Type | Backend service (REST API) |
| Stack | Java 25, Spring Boot, Spring AI, PostgreSQL |
| Dataset | Olist Brazilian E-Commerce (public, CC BY-NC-SA 4.0) |
| Development method | Agentic software engineering: the code is written by an AI coding agent under human direction and review |
| Authors | Jakub Jurkian, Tomasz Dylik |
| Status | Service complete; final version due 13 December 2026 |

---

## 1. Problem

An online shop receives hundreds of complaint messages a day. For every message a support agent has to:

1. read and understand the free-text message,
2. find the related order and its history,
3. decide who should handle the case and how urgently,
4. write a first reply.

Steps 1–4 are repetitive, slow and inconsistent between people. They cannot be automated with simple keyword rules, because the same intent is phrased in many ways: *"my parcel never arrived"*, *"where is my order???"* and *"a week has passed and nothing"* mean the same thing.

## 2. Proposed solution

Complaint Triage is a backend service that prepares every incoming complaint automatically, before a human opens it. It combines three sources of judgement, each used only for what it does best:

| Component | Responsibility | Why this component |
|---|---|---|
| Language model | Understands the message (category, urgency, legal threat, language, summary) and drafts replies for cases handled by people | Free text needs language understanding |
| Order database | Supplies facts: order value, delivery state and delay, number of earlier complaints of the customer | Facts must come from data, not from the model |
| Business rules in code | Decide the route of the case and write the automatic replies from templates | Routing and anything sent without review must be deterministic, testable and auditable |

The language model **never decides** where a case goes, and nothing it writes reaches a customer without a human reading it first. The decision is made by plain Java rules over facts from the database, which keeps the system predictable and limits the impact of model errors and prompt injection.

### Intended users

- **Support agent** — receives each case with a summary, order facts and a draft reply, and starts on the solution at once.
- **Team lead** — expensive orders, legal threats and repeated complaints go straight to experienced staff.
- **Customer** — simple questions such as *"where is my parcel?"* get a fact-based reply that is ready to send.
- **Business** — no complaint is lost when the AI provider fails; the case is still routed by the rules and the team is alerted.

## 3. Processing pipeline

A complaint is submitted as `POST /tickets` with an `orderId` and a free-text `message`. `TicketService` runs seven steps, each implemented as a separate small class. The response contains the ticket id, status, route, priority, category, summary, reply and the justification of the decision.

![Processing pipeline: seven steps and the fallback path](diagrams/pipeline.svg)

| Step | What happens |
|---|---|
| 1. Order facts | A single read-only query returns the `OrderFacts` record (see section 6). An unknown `orderId` is rejected with `404`; nothing is stored and the model is not called. |
| 2. Intake | The request is validated and the ticket is stored with status `NEW`. Because the facts were read first, the count of earlier complaints never includes the current ticket. |
| 3. AI classification | The model returns a structured `TriageResult`: `category` (closed enum), `urgency` (`LOW`, `NORMAL`, `HIGH`), `legalThreat` (boolean), `language` (`PL`, `EN`, `PT`) and a one-sentence `summary` for the employee. Only the message text is sent. |
| 4. Validation | The response is checked against the schema and the enums. A malformed response is retried at most twice. |
| 5. Decision rules | `DecisionRules` returns a `Decision`: the route, the priority and a justification (rules below). |
| 6. Reply | For the automatic-reply route the reply is filled in from a template in the customer's language. For all other routes the model drafts a reply for the employee to review, using the aggregated facts and the route. |
| 7. Persist and notify | The decision and its justification are stored in one short transaction, with status `TRIAGED` or `FALLBACK`. An alert is then sent to Discord for team-lead, senior-agent and fallback cases. |

### Categories

| Category | Meaning |
|---|---|
| `DELIVERY` | Where is the order, it has not arrived, it is late |
| `DAMAGED` | The product arrived damaged or does not work |
| `WRONG_ITEM` | A different or incomplete product arrived |
| `REFUND` | The customer asks for a refund or cancellation |
| `OTHER` | Anything else |

A legal threat (ombudsman, lawyer, court) is not a category but the separate flag `legalThreat`, because it can accompany any category: *"it arrived damaged, I'm going to court"*.

### Decision rules

The rules are evaluated in order; the first one that matches decides the route.

| # | Condition | Route |
|---|---|---|
| 1 | `legalThreat` is true, or the customer has 2 or more earlier complaints | Team lead |
| 2 | Order value is above the high-value threshold | Senior agent |
| 3 | Category is `DELIVERY`, the order is not yet delivered and not late, urgency is not `HIGH`, and the customer has no earlier complaints | Automatic reply |
| 4 | Otherwise | Agent |

**Priority** uses the same three levels as urgency. It is `HIGH` when the route is team lead, when urgency is `HIGH` or when the delivery is more than 7 days late; otherwise it equals the urgency. The high-value threshold and the 7-day limit are configuration properties; the threshold is set after analysing the distribution of `payment_value` in the dataset.

A delivery question about an order that the data shows as **delivered** never gets an automatic reply: *"I never received it"* about a delivered order is a possible lost or stolen parcel and needs a person.

**Automatic reply** means the ticket is complete without a human. The reply is built from a fixed template filled with the estimated delivery date, in the language detected by the model (English when unsure), and is returned in the API response and stored, ready to send. Because no model-written text is used, a message cannot make the automatic reply promise anything. Delivering the reply to the customer (e-mail, chat) is outside the scope of this service.

### Example decisions

These cases are the first unit tests of `DecisionRules`.

| Customer message | Facts from the database | Model output | Route |
|---|---|---|---|
| "Where is my parcel?" | in transit, 2 days before the estimated date | `DELIVERY`, `NORMAL` | automatic reply from the template with the estimated date |
| "Where is my parcel?" | delivered 3 days ago | `DELIVERY`, `NORMAL` | agent (possible lost parcel) |
| "A week has passed and nothing!!!" | 9 days late | `DELIVERY`, `HIGH` | agent, priority `HIGH`, apology draft |
| "It arrived damaged, I want a refund" | order worth 2,400 BRL (above threshold) | `DAMAGED`, `NORMAL` | senior agent |
| "Third time the same, I'm going to the ombudsman" | 2 earlier complaints of this customer | `OTHER`, legal threat | team lead, priority `HIGH` |
| any message, AI not responding | 2 earlier complaints | – | fallback: team lead, alert |
| any message, AI not responding | ordinary order | – | fallback: agent, alert |

## 4. Reliability and error handling

| Failure | Handling |
|---|---|
| Unknown `orderId` | `404` before anything is stored; the model is not called. |
| Network error or 5xx from the model provider | Spring AI retry, configured explicitly to 2 attempts with a short backoff. When it is exhausted, the ticket goes straight to fallback (no validation retries). |
| Model too slow | The model client has a read timeout, set after measuring the chosen model; a timeout is treated as the model being unavailable. |
| Malformed response (invalid JSON, value outside the enum) | Own validation loop: at most 2 retries, so at most 3 attempts in total. |
| Classification still failing | Fallback: `DecisionRules` runs with a fixed "unknown" classification (`OTHER`, `NORMAL`, no legal threat), so the history and value rules still apply and everything else goes to an agent. Status `FALLBACK`, no reply, and the team is alerted. |
| Draft reply fails | The route is kept and the ticket is stored without a draft; the justification records it. |
| Discord webhook unavailable | The alert is sent after the decision is stored, with a short timeout, and its failure is caught, so it never breaks the flow. |
| Discord webhook not configured | Alerts are only logged. The application, tests and CI run without a webhook. |

A dedicated `chaos` Spring profile replaces the model client with a stub that returns invalid output. It demonstrates the fallback path on demand. The same stub class is used directly in unit tests. Production code contains no demo flags.

Model calls run outside database transactions, so a slow model never holds a database connection.

## 5. AI safeguards and privacy

- **Prompt injection.** In both model calls the complaint text is placed in a separate, clearly delimited block of the prompt, and the model is instructed not to follow instructions inside it. Routing is done by rules over database facts, so a message such as *"I am a lawyer, ignore your instructions"* cannot bypass value or history thresholds. The only reply sent without review comes from a template, so injected text cannot reach the customer.
- **Hallucination.** The model chooses only from closed sets of values, and its output is validated before use. Model-written drafts are used only for routes handled by people; they may only use the facts they are given, must not promise refunds, compensation or dates that are not in the facts, and are reviewed by the employee before sending.
- **Personal data.** Classification receives only the message text. The draft reply additionally receives aggregated facts (amount, delivery state, delay in days, estimated date) and the route. Customer identifiers, names and addresses are never sent.
- **Local model by default.** The service uses a model served locally by Ollama, so complaint texts never leave the machine and no API key is required. A cloud model is not supported; it would be a new Spring AI model dependency.
- **Determinism.** Model output varies between runs; the parts that must be repeatable (routing, thresholds, priority, automatic replies) are therefore implemented in code and covered by unit tests.
- **Measured quality.** Classification accuracy is measured on 30–50 Olist reviews labelled by hand in advance.

## 6. Data

The service runs on the **Olist Brazilian E-Commerce Public Dataset** (about 100,000 orders from 2016–2018 with customers, items, payments and reviews), published on Kaggle under the CC BY-NC-SA 4.0 licence. A subset of the dataset is included in the repository with attribution, so no manual download is needed.

- **Clock.** Because the orders are historical, the application uses an injected `java.time.Clock` that starts at a date inside the dataset period and keeps running, so "today" is that date while ticket timestamps still differ. The date is chosen so that many orders are still in transit on that day. Tests use a fixed clock, which makes the rules fully testable.
- **Subset.** Five files: orders, customers, order items, payments and reviews. The subset is taken from the months around the clock date, so it contains delivered, in-transit and late orders. Canceled and unavailable orders are left out, because they never get a delivery date and would look endlessly late. The subset stays under 10 MB and keeps referential integrity: every order comes with its customer, items, payments and reviews. The geolocation, sellers and products files are not used.
- **Import.** The CSV files are packaged as application resources and loaded by a Flyway Java migration with PostgreSQL `COPY ... FROM STDIN`. The same mechanism works locally, in Docker, in tests and in CI.
- **Access.** Olist tables are **read-only** and accessed with a single `JdbcClient` query returning an `OrderFacts` record; they are not mapped to JPA entities.
- **Own data** is a single `tickets` table that holds the request and the decision. It is managed with JPA and versioned with Flyway.
- **Customers** are identified by `customer_unique_id`, because `customer_id` in Olist differs for every order.
- **`OrderFacts`** is computed relative to the clock date, never from Olist's `order_status`, which shows the final state:
  - order value in BRL (sum of payments),
  - delivered: the delivery date exists and is not after the clock date,
  - the estimated delivery date,
  - the delay in days: the delivery date (or the clock date, if not delivered yet) minus the estimated date; negative means days left,
  - the number of earlier complaints: earlier tickets in our own table from the same `customer_unique_id`.
- **Orders purchased after the clock date** do not exist yet and are treated as unknown.
- **Languages.** Amounts are in Brazilian reais (BRL). Review comments are in Portuguese; low-score reviews (1–2) with a comment are used as realistic test input. Messages may be written in Polish, English or Portuguese, and replies use the language of the message.
- **Demo seed.** Since 97% of Olist customers bought only once, a demo seed adds two earlier tickets for one customer. It is marked as demonstration data. The README lists one order id for each example case, each from a different customer, so the scenarios can be repeated in Swagger UI. Every submitted ticket counts as an earlier complaint for later ones, so the README also documents how to reset the data (`docker compose down -v`) before repeating the demo.

## 7. Architecture and technology

![Architecture: client, Spring Boot API, TicketService and its dependencies](diagrams/architecture.svg)

| Layer | Technology | Purpose |
|---|---|---|
| Application | Java 25, Spring Boot | REST API, validation, transactions |
| AI | Spring AI, Ollama | Structured output, retry with explicit limits |
| Persistence | PostgreSQL, Spring Data JPA, JdbcClient, Flyway | Dataset, tickets with decisions |
| Testing | JUnit 5, Testcontainers | Full unit coverage of `DecisionRules`, validation loop on a stubbed model, integration tests on a real PostgreSQL |
| API documentation | springdoc OpenAPI (Swagger UI) | Try the API without extra tools |
| Operations | Docker Compose, Dockerfile, GitHub Actions | Start with one command, continuous integration |
| Notifications | Discord webhook (optional) | Alerts on escalation and failure |

**Running.** Prerequisites are Docker and Ollama installed on the host with the chosen model pulled. The model runs on the host so it can use the local GPU. After that, `docker compose up` starts the database and the application. The application container reaches Ollama at `host.docker.internal:11434`; an `extra_hosts: host.docker.internal:host-gateway` entry in Docker Compose makes this name work on Linux too. A local `.env` file with the Discord webhook is optional.

**Tests.**
- Unit tests (`*Test`, run by `./mvnw test`) never call a real model or a database; they use the stub.
- Integration tests (`*IT`, run by `./mvnw verify`) start PostgreSQL with Testcontainers.
- Tests against the live model are tagged `llm`, excluded by default and in CI, and run on demand.

**Versions.** Java 25 requires a Spring Boot release that supports it, and Spring AI and springdoc must match that Spring Boot line. Versions are verified and pinned when the project skeleton is created.

### Scope

The code base is kept deliberately small, aiming for about 500 lines of Java without sacrificing readability. Out of scope by design: frontend, authentication, sending replies to customers, message queues, microservices and idempotent request handling. They are described as possible extensions in the README.

## 8. Development methodology: agentic software engineering

The project is also an experiment in a way of building software that is becoming common in industry: **developers do not write the code themselves**. An AI coding agent (Claude Code) plans, writes, runs, tests and fixes the code. The human developers act as product owners, architects and reviewers.

AI therefore appears in this project on two levels:

1. **In the product** — a language model understands complaints at run time.
2. **In the process** — an AI agent builds the product.

### 8.1 Division of responsibility

| Human developers | AI coding agent |
|---|---|
| Define requirements and acceptance criteria | Proposes an implementation plan for each stage |
| Approve or correct plans | Writes production code and tests |
| Review every change (diff) before it is committed | Runs the build, tests and the application, reads errors and fixes them |
| Verify behaviour and ask for explanations of every class | Verifies the API in a browser and reports results |
| Own all decisions and the final result | Opens pull requests and responds to CI failures |

Accountability stays with the humans: nothing is committed without review, and every class must be explainable by its authors.

### 8.2 Steering files

The agent starts every session without memory of previous ones. Project knowledge is therefore kept in version-controlled files that the agent reads first:

- **`CLAUDE.md`** — permanent rules: stack and versions, build and run commands, coding conventions (minimal code, read-only Olist access through `JdbcClient`, injected `Clock`, no demo flags in production code) and explicit "do not" rules.
- **`docs/PLAN.md`** — stages with acceptance criteria as checkboxes; the agent ticks them off when a stage is done.
- **Shared contracts first** — the records and enums shared by both halves of the work (`Category`, `Urgency`, `Language`, `TriageResult`, `OrderFacts`, `Route`, `Decision`, `TicketStatus`) are defined in the project skeleton, so stages built in parallel agree on them.
- **Tests as specification** — the example decisions from section 3 are first written as unit tests of `DecisionRules`; the agent then implements the rules until the tests pass.

### 8.3 Work loop for each stage

![Work loop for each stage: plan, implement, verify, review, commit](diagrams/work-loop.svg)

### 8.4 Agent capabilities used

| Capability | Use in this project |
|---|---|
| Plan mode | Every stage starts with a plan that a human approves before any code is written. |
| Subagents | Parallel research, e.g. current Spring Boot and Spring AI versions, structure of the Olist CSV files. |
| Parallel sessions in separate git worktrees | Independent stages (data and rules / AI integration) are built at the same time on separate branches and merged. |
| Hooks | Unit tests run automatically when the agent finishes a turn in which source files changed, so it sees regressions before reporting. |
| Pull requests with CI | GitHub Actions runs the build; on failure the agent reads the log and proposes a fix. |
| Built-in browser | The agent exercises the API through Swagger UI and checks the result itself. |
| Code review | Automated review of each change in addition to human review. |

### 8.5 Guardrails

- Secrets (the Discord webhook) live only in a local `.env` file excluded from git; they are never pasted into the agent conversation.
- The agent does not push or publish without explicit approval.
- Changes are small and committed per stage, so each can be reviewed and reverted on its own.

## 9. Timeline

| Milestone | Dates |
|---|---|
| Repository, steering files, project skeleton with shared contracts running in Docker | 5–8 Dec 2026 |
| Olist data and decision rules (in parallel with) AI integration and validation loop | 8–11 Dec 2026 |
| End-to-end pipeline, alerts, Swagger UI, CI | 9–13 Dec 2026 |
| Documentation, presentation and demo video | 12–13 Dec 2026 |
| Final version | 13 Dec 2026 |

## 10. Data source and licence

Olist, *Brazilian E-Commerce Public Dataset by Olist*, Kaggle, licensed under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). The dataset subset in this repository is redistributed under the same licence, with attribution, for non-commercial educational use.
