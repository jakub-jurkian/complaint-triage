# Plan

Stages of the project. The agent reads this file before every session, works on one stage at a time, and updates the checkboxes and status in the same commit as the code.

- **Status:** `todo` · `in progress` · `done`
- **Owner:** Tomasz = data, rules, CI, slides · Jakub = AI, error handling, evaluation, video · Both = shared stage
- Stages 2–3 (Tomasz) and 4 (Jakub) can run in parallel sessions on separate branches, because the shared contracts are defined in stage 1.

| Milestone | Stages | Dates (from the git history) |
|---|---|---|
| Setup and skeleton | 0–1 | 5–8 Dec 2026 |
| Data, rules, AI | 2–4 | 8–11 Dec 2026 |
| Pipeline and quality | 5–6 | 9–13 Dec 2026 |
| Materials | 7 | 12–13 Dec 2026 |
| Final version | – | 13 Dec 2026 |

---

## Stage 0 — Repository and steering files

**Owner:** Both · **Status:** done

- [x] `CLAUDE.md` with stack, commands, conventions and "do not" rules
- [x] `docs/PLAN.md` with stages, owners and acceptance criteria
- [x] `.gitignore` (including `.env`), `.env.example` without values, `.gitattributes` (LF for shell scripts)
- [x] README stub linking to `docs/PROJECT.md`
- [x] Git conventions (branches, commits, pull requests) in `CLAUDE.md` and a pull request template
- [x] Package layout, configuration property names, definition of done and a Lessons section in `CLAUDE.md`
- [x] Both authors reviewed and accepted `CLAUDE.md` and this plan
- [x] Local git repository with the first commit
- [x] Public GitHub repository created and pushed

## Stage 1 — Project skeleton and shared contracts

**Owner:** Both · **Status:** done

- [x] Spring Boot project with Maven wrapper; Java 25; versions of Spring Boot, Spring AI and springdoc checked for compatibility and pinned
- [x] `mvnw` committed with LF line endings and the executable bit; verified to run on Linux
- [x] Shared contracts as records and enums, without logic: `Category`, `Urgency`, `Language`, `TriageResult`, `OrderFacts`, `Route`, `Decision`, `TicketStatus` (fields as in `docs/PROJECT.md`, packages as in `CLAUDE.md`), including the fixed fallback constant `TriageResult.FALLBACK` (`OTHER`, `NORMAL`, no legal threat)
- [x] PostgreSQL in `docker-compose.yml` with `extra_hosts: host.docker.internal:host-gateway` for the app and `.env` as an optional env file; `Dockerfile` for the application
- [x] Flyway configured with a first migration: the `tickets` table with request and decision columns
- [x] `TriageProperties` with the property names from `CLAUDE.md`; Ollama base URL and model name from environment variables; Spring AI retry and the model client timeout configured explicitly
- [x] `docker compose up` starts the database and the application without a `.env` file, and the application connects to the database
- [x] Surefire runs `*Test`, Failsafe runs `*IT`; both exclude the `llm` tag by default
- [x] Testcontainers set up; one `*IT` test starts the context against PostgreSQL
- [x] Hook in `.claude/settings.json` runs the unit tests when the agent finishes a turn, only if files under `src/` changed
- [x] GitHub Actions workflow runs `./mvnw verify` on push and pull request

## Stage 2 — Olist data

**Owner:** Tomasz · **Status:** done

- [x] Clock date chosen so that many orders are still in transit on that day; recorded in configuration; `ClockConfig` starts the clock at that date and keeps it running
- [x] Subset of five Olist files (orders, customers, order items, payments, reviews) from the months around the clock date, without canceled and unavailable orders, under 10 MB in total, as application resources, with referential integrity and attribution
- [x] Flyway Java migration loads them with `COPY ... FROM STDIN`
- [x] Distribution of `payment_value` analysed; high-value threshold in BRL chosen and set as a configuration property
- [x] `OrderFacts` query with `JdbcClient`, computed relative to the clock and not from `order_status`: order value, delivered, estimated delivery date, delay in days, number of earlier complaints (`tickets` by `customer_unique_id`)
- [x] Orders purchased after the clock date are treated as unknown
- [x] Integration tests: an order delivered before the clock date, one delivered after it (in transit today), a late one and one purchased after it return correct facts; an unknown `orderId` returns nothing

## Stage 3 — Decision rules and reply templates

**Owner:** Tomasz · **Status:** done

- [x] Unit tests written first for all example decisions in `docs/PROJECT.md`, including the delivered-order case and both fallback cases, and for rule order (e.g. legal threat on a high-value order goes to team lead)
- [x] `DecisionRules` implements the ordered rule table and the priority rule; it returns the route, priority and a justification
- [x] Automatic-reply templates in Polish, English and Portuguese, filled with the estimated delivery date; English when the language is unsure
- [x] Demo seed: two earlier tickets for one customer, marked as demonstration data
- [x] One order id per example case selected for the README and the demo, a different order (and customer) for each case so the cases do not affect each other
- [x] Full unit coverage of `DecisionRules`

## Stage 4 — AI classification

**Owner:** Jakub · **Status:** done

- [x] Spring AI with Ollama; model chosen (small, JSON output, tested on Polish, English and Portuguese messages); read timeout measured and set; model kept loaded between requests (`keep_alive`); documented in the README
- [x] Classification prompt with the complaint in a delimited block; only the message text is sent
- [x] `TriageResult` (category, urgency, legal threat, language, summary) returned through `.entity(TriageResult.class)`
- [x] `TriageValidator` and the validation loop: malformed output retried at most twice, then fallback; a transport failure after Spring AI retry goes straight to fallback
- [x] `chaos` profile: stub model client returning invalid output; the same stub used in unit tests
- [x] Unit tests on the stub: valid output, malformed then valid, always malformed leads to fallback
- [x] `@Tag("llm")` test: a real low-score Olist review is classified into a valid category; how to run it is in the README

## Stage 5 — End-to-end pipeline

**Owner:** Both · **Status:** done

- [x] `TicketService` calling the seven step classes in order: `OrderFactsQuery`, `TicketIntake`, `TriageClassifier`, `TriageValidator`, `DecisionRules`, `ReplyWriter`, `DecisionRecorder`
- [x] `POST /tickets {orderId, message}` with request validation; unknown order returns `404` and nothing is stored
- [x] Response contains ticket id, status, route, priority, category, summary, reply and justification
- [x] Reply step: template for the automatic-reply route; AI draft for other routes (delimited complaint, aggregated facts and route, language of the message, no promises beyond the facts)
- [x] Fallback routes through `DecisionRules` with the fallback classification, stores status `FALLBACK` without a reply, and alerts
- [x] Draft failure keeps the route and stores the ticket without a draft
- [x] Decision and justification persisted in one short transaction; model calls outside transactions
- [x] Discord alert after persisting for team-lead, senior-agent and fallback cases, with a short timeout; its failure is caught; without a webhook alerts are only logged
- [x] Integration test: a ticket goes through end to end on the stub model; an unreachable Discord does not block persisting

## Stage 6 — Quality

**Owner:** Tomasz: CI · Jakub: evaluation · **Status:** done

- [x] Swagger UI available and the main scenarios runnable from it with the demo order ids
- [x] CI green on the main branch
- [x] Optional: 30–50 Olist reviews labelled by hand (category, legal threat) before the run; classification accuracy recorded for the risks slide

## Stage 7 — Materials

**Owner:** Tomasz: slides · Jakub: video · **Status:** in progress

- [x] README: prerequisites (Docker, Ollama and the model), how to run, demo order ids for each example case, how to reset the demo data (`docker compose down -v`), how to run `llm` tests, pipeline diagram, design decisions, out-of-scope extensions, Olist licence and attribution
- [x] Slides in the repository: problem and pipeline steps; risks and bottlenecks of AI
- [x] Demo video (2–3 min) on YouTube: a correct ticket end to end, then a failure with the `chaos` profile
- [ ] Submission form sent with links to the repository and the video

---

## Decisions

Decisions taken during the project, newest last. Record each one in the same commit as the change it affects; the README and slides are written from this list.

| Date | Decision | Why |
|---|---|---|
| 2026-12-04 | Local model through Ollama by default; cloud model only by configuration | No API keys, no customer data leaves the machine |
| 2026-12-04 | Olist subset committed to the repository | No manual download; the CC BY-NC-SA licence allows it with attribution |
| 2026-12-04 | Routing and priority only in `DecisionRules`; the model never decides | Deterministic, testable, resistant to prompt injection |
| 2026-12-04 | Automatic replies from code templates; model drafts only for routes handled by people | Model-written text never reaches a customer unreviewed |
| 2026-12-04 | Fallback still runs `DecisionRules` on facts | Repeated complaints and high-value orders are escalated even when the AI is down |
| 2026-12-04 | Order facts are read before the ticket is stored | `404` before storing; the current ticket is not counted as an earlier complaint |
| 2026-12-04 | One `tickets` table; Olist read through `JdbcClient` only | Less code; Olist is read-only |
| 2026-12-04 | Application clock starts at the clock date and keeps running; tests use a fixed clock | "Today" stays inside the dataset period while ticket timestamps still differ |
| 2026-12-04 | No `LICENSE` file for the code | Not needed for a course project; the Olist attribution is in the README |
| 2026-12-05 | Tomasz owns data, rules, CI and slides; Jakub owns AI, error handling, evaluation and video | Agreed by both authors when accepting the plan |
| 2026-12-05 | Public repository `jakub-jurkian/complaint-triage` | Required for submission; both authors work on it |
| 2026-12-07 | Spring Boot 4.2.0, Spring AI 2.1.0, springdoc 3.2.1, PostgreSQL 18, Maven 3.9.16 | Latest GA releases; Spring AI 2.1 is built on Boot 4.2 and springdoc 3.2.1 on Boot 4.2.0; Boot 4.2 supports Java 25 |
| 2026-12-07 | Model read timeout set with `spring.http.clients.read-timeout` (60 s for now) | Standard Boot 4.2 property (`spring.http.client.*` is deprecated); the Ollama client uses Boot's `RestClient.Builder`; value measured in stage 4 |
| 2026-12-07 | Spring AI retry: 2 attempts, backoff 500 ms ×2, at most 1 s | Defaults are 10 attempts with a 2 s ×5 backoff, which can wait for minutes |
| 2026-12-07 | Provisional model `qwen3:4b` as the `OLLAMA_MODEL` default | Placeholder so the application starts; the model is chosen in stage 4 |
| 2026-12-07 | All stack dependencies added in stage 1 | Parallel branches of stages 2–4 do not need to edit `pom.xml` |
| 2026-12-07 | `OrderFacts` holds exactly the five facts of `docs/PROJECT.md`; earlier complaints are counted by joining `tickets.order_id` to Olist orders and customers | `tickets` holds only the request and the decision, without customer identifiers |
| 2026-12-07 | `TriageResult.legalThreat` is a `Boolean` | The validator can detect a missing value instead of reading it as `false` |
| 2026-12-07 | `TriageResult.FALLBACK` uses language `EN` and no summary | English when unsure; the model returned nothing to summarise |
| 2026-12-07 | Ticket id is a `bigint` identity | Simplest key; no need for ids generated outside the database |
| 2026-12-07 | Migration versions reserved: `V1` tickets, `V2` Olist (stage 2), `V3` demo seed (stage 3) | Branches built in parallel do not collide on Flyway versions |
| 2026-12-07 | The database port is not published by Docker Compose | The application reaches it on the Compose network; avoids clashes with other local databases |
| 2026-12-07 | Unit-test hook keys on a hash of the contents of `src/`, stored with `git rev-parse --git-path`, and records it only after green tests | Works in worktrees, ignores commits, and reports a red build again on the next turn without looping within one turn |
| 2026-12-07 | CI runs on push to `main` and on pull requests | A push to a branch with an open PR does not run CI twice |
| 2026-12-08 | Model `gemma3:4b`, temperature 0, `keep-alive` 30 min | Best of four small models on nine PL/EN/PT complaints (9/9 correct); measurements in the README |
| 2026-12-08 | Model read timeout 30 s | About twice the slowest measured classification (14.5 s) on a CPU without a dedicated GPU |
| 2026-12-08 | Structured output through Ollama's `format` (`useProviderStructuredOutput()`) | The model is constrained to the JSON schema of `TriageResult`, so small models keep to the enums |
| 2026-12-08 | `TriageValidator` owns the validation loop and calls `TriageClassifier` (one model call) up to 3 times; `TicketService` calls the validator for steps 3–4 and gets an empty result for the fallback | One place decides retry or fallback; the contracts stay unchanged |
| 2026-12-08 | Malformed output is a Jackson `JacksonException` or a missing field or summary; any other exception from the call means the model is unavailable and goes straight to fallback | Spring AI rethrows the original transport exception after its own retry |
| 2026-12-08 | `chaos` profile sets `spring.ai.model.chat: none` and registers `StubChatModel` | Only one `ChatModel` bean exists, without a demo flag in production code |
| 2026-12-08 | Complaint tags inside the message are removed before it is placed in the `<complaint>` block | A message cannot close the delimited block and add instructions after it |
| 2026-12-08 | `spring.ai.retry.max-attempts: 1` (corrects the stage 1 value `2`) | In Spring AI 2.1 the value is the number of retries (`RetryPolicy.maxRetries`), so `1` gives the intended 2 attempts; an unreachable model now waits at most about 61 s (2 × 30 s timeout + 500 ms backoff) |
| 2026-12-08 | Clock date 2018-04-01 | Among dates twice a month from 2017-06 to 2018-08, one of the most orders in transit (3,852) and the most late orders in transit (652, of which 353 more than 7 days) |
| 2026-12-08 | Subset: orders purchased 2018-02-15 to 2018-04-14, 13,538 orders, 8.0 MB | Largest window around the clock date under 10 MB; on the clock date 6,688 are delivered, 3,199 in transit on time, 592 late (295 more than 7 days) and 3,059 not purchased yet |
| 2026-12-08 | Besides canceled and unavailable orders, orders without a delivery date or a payment are left out | Without a delivery date they would look endlessly late; without a payment there is no order value |
| 2026-12-08 | High-value threshold 1000 BRL | Order value (sum of payments) in the subset: median 106, 95th percentile 463, 99th 1,028, maximum 4,175 BRL; 160 orders (1.2%) are above 1000 |
| 2026-12-08 | Olist tables prefixed `olist_`, with every CSV column and foreign keys | `COPY` needs all columns; the foreign keys check referential integrity while loading |
| 2026-12-08 | `V2__LoadOlist` is a Spring bean in `.order` | Spring Boot passes `JavaMigration` beans to Flyway, so no extra Flyway location is needed |
| 2026-12-08 | PostgreSQL driver in compile scope | The migration uses the driver's `COPY` API (`PGConnection`) |
| 2026-12-08 | Clock in UTC; an order purchased on the clock date is known, one purchased later is unknown | The same "today" on every machine and container |
| 2026-12-08 | CSV files are stored byte for byte (`*.csv -text` in `.gitattributes`) | Line breaks inside review comments stay unchanged, and `COPY` reads the same bytes on Windows and Linux |
| 2026-12-08 | Subset script in `docs/olist-subset.py` | The subset can be rebuilt and reviewed |
| 2026-12-09 | "Not late" means `delayDays <= 0`; "above the threshold" means `>`; "more than 7 days late" means `delayDays > 7` | An order due today still gets the automatic reply; a value equal to the threshold is not high value |
| 2026-12-09 | Justifications are written in English and name the facts behind the route and a raised priority | They are read by employees and stored for audit; the route never depends on them |
| 2026-12-09 | Reply templates: Brazilian Portuguese (as Olist), dates `dd.MM.yyyy` (PL), `dd/MM/yyyy` (PT), `d MMMM yyyy` (EN) | The usual date format of each language; the template mentions only the estimated date |
| 2026-12-09 | Demo seed `V3` marks its two tickets with `[DEMO]` in the message and a justification saying it is demonstration data | No extra column; `docker compose down -v` resets the demo |
| 2026-12-09 | Both fallback-with-history and legal-threat demo cases use the seeded customer | The plan seeds one customer; the route stays team lead even after more tickets, and the fallback demo runs in the `chaos` profile after a reset |
| 2026-12-09 | Full coverage of `DecisionRules` checked once with JaCoCo from the command line (36/36 lines, 34/34 branches), without a build plugin | No dependency the stage does not need |
| 2026-12-09 | The `llm` test reads Olist review `c54629f4…` (score 1, Portuguese, product not received) from the loaded subset by its id | A real review from the dataset rather than a copy in the test; the expected category, language and legal threat are unambiguous |
| 2026-12-09 | After a fallback the ticket stores no category, urgency, legal threat, language or summary, only the route, priority and justification from the rules; the response shows `category: null` | The model returned nothing; storing the fixed fallback classification would look like a real one |
| 2026-12-09 | `TicketService` returns an empty `Optional` for an unknown order and the controller answers `404` | No exception class for an expected case; nothing is stored and the model is not called |
| 2026-12-09 | `DecisionRecorder` stores the decision in one `TransactionTemplate` transaction and sends the alert after the commit | A slow or unreachable Discord never holds a database connection or rolls back a decision |
| 2026-12-09 | The justification starts with "Fallback: …" after a fallback and ends with "No draft reply: …" when the draft failed | `DecisionRules` sees only the fallback classification; the stored ticket says what happened |
| 2026-12-09 | Discord timeout through `SimpleClientHttpRequestFactory` on its own `RestClient`; a failure logs only the root cause | Separate from the 30 s model read timeout; the exception message would contain the webhook URL, which is a secret |
| 2026-12-09 | V3 demo tickets dated 2018-03-29 and 2018-03-31 (were 03-20 and 03-27) | The seeded order was bought on 03-23 and delivered on 03-27; the old dates came before the purchase. The checksum changed: an existing local database needs `docker compose down -v` |
| 2026-12-09 | The draft prompt names the reply language detected by the classification, states delivery as "late" or "not late", describes the route in words and forbids mentioning internal teams | Checked against `gemma3:4b` on the demo orders: asked for "the language of the complaint" it answered English messages in Polish, apologised for orders that were on time and wrote `TEAM_LEAD` into the reply |
| 2026-12-10 | Evaluation on 40 Olist reviews (score 1–2 with a comment), drawn with a fixed seed and stratified by keyword hints (`docs/evaluation/select-reviews.py`), with 6 legal threats | Every category and enough threats to measure recall; the hints choose the sample, never the labels |
| 2026-12-10 | Labels committed before the run; one main category, the problem wins over a refund request; Procon, a lawyer, court or a lawsuit count as a legal threat; strict and lenient accuracy (second acceptable category for 11 ambiguous reviews) | The history shows the labels were not adjusted to the results; the rule matches the example decision "damaged, I want a refund" → `DAMAGED` |
| 2026-12-10 | Only the review message is classified, not its title | The API receives one message |
| 2026-12-10 | The evaluation test asserts no accuracy threshold | Model output varies; a threshold would make the test flaky without telling more than the logged numbers |
| 2026-12-10 | Result: category 38/40 strict, 39/40 lenient; legal threat 4/6, no false alarms; the prompt is not changed after the evaluation | Both misses name Procon; tuning the prompt on the same 40 reviews would inflate its own score (see `docs/evaluation/RESULTS.md`) |
| 2026-12-12 | The demo orders of the README are OpenAPI examples of `POST /tickets`, with `201`, `400` and `404` documented | Every example decision runs from Swagger UI without copying order ids; the fallback examples say they need the `chaos` profile |
| 2026-12-12 | Slides and the video narration are in Polish, an exception to "docs in English"; the slides are in `docs/slides/` as PowerPoint and PDF | The presentation is given in Polish; PDF opens directly on GitHub, PowerPoint stays editable |
| 2026-12-13 | The HIGH-priority note of a late order says "late by more than 7 days" instead of repeating the delay | The agent reason already names the delay; the demo showed "the delivery is 9 days late" twice in one justification |
| 2026-12-13 | The team-lead demo message is "Third time the same thing, I'm going to the ombudsman." (was "Third time the same, I'm going to the ombudsman") | `gemma3:4b` detected the short form as Portuguese every time, so the English demo got a Portuguese draft; four reworded variants were all detected as English. `docs/PROJECT.md` keeps the original example |
| 2026-12-13 | No cloud model: `CLOUD_MODEL_API_KEY` removed from `.env.example`, and `docs/PROJECT.md` no longer says a cloud model can be enabled by configuration | Nothing read the variable and there is no cloud model dependency; supporting one would need a new Spring AI starter |
| 2026-12-13 | The draft prompt gives the estimated delivery date written out in English ("23 March 2018") | Given `2018-03-29`, the model copied the ISO date into replies to customers |
| 2026-12-13 | The draft prompt describes the team-lead route as "an experienced colleague" and gives a delivered order its delivery date instead of the estimated one | Live drafts said "The team lead is investigating", stated the estimated date as the delivery date, and with no date said "delivered today" |
| 2026-12-13 | The demo video is 4:48, longer than the planned 2–3 min, and stays at that length | It shows the two correct tickets and the `chaos` failure with its log lines, as recorded by Jakub |
