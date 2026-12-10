# Classification evaluation

How well the classification step (`TriageClassifier` with the `TriageValidator` loop) reads real complaints, measured on 40 Olist reviews labelled by hand before the run.

## Set-up

| | |
|---|---|
| Model | `gemma3:4b` through Ollama, temperature 0, JSON schema as output format (as in production) |
| Run | 2026-12-10, one complete run, CPU without a dedicated GPU |
| Input | 40 reviews with score 1–2 and a comment from the Olist subset, `review_comment_message` only (as the API receives one message) |
| Selection | [`select-reviews.py`](select-reviews.py), fixed seed, stratified by keyword hints so that every category and 6 legal threats appear; the hints chose the sample, never the labels |
| Labels | [`labels.csv`](../../src/test/resources/evaluation/labels.csv), category and legal threat by hand, committed before the run (`git log` shows the order); 11 ambiguous reviews have a second acceptable category |
| Runner | `ClassificationEvaluationLlmIT` (`@Tag("llm")`); per-review output in [`results.csv`](results.csv) |

Labelled categories: 15 `WRONG_ITEM`, 12 `DELIVERY`, 9 `DAMAGED`, 3 `REFUND`, 1 `OTHER`; 6 legal threats.

## Results

| Measure | Result |
|---|---|
| Category, strict (the labelled category) | **38 / 40 (95%)** |
| Category, lenient (labelled or second acceptable category) | **39 / 40 (97.5%)** |
| Legal threat found (recall) | **4 / 6 (67%)** |
| Legal threat false alarms | 0 / 34 (precision 4 / 4) |
| Language detected as `PT` | 40 / 40 |
| Fallbacks (no valid output after 3 attempts) | 0; no malformed output at all |
| Time per classification | mean 9.4 s, slowest 20.7 s (read timeout 30 s) |

Confusion matrix (rows: label, columns: prediction):

| | DELIVERY | DAMAGED | WRONG_ITEM | REFUND | OTHER |
|---|---|---|---|---|---|
| **DELIVERY** (12) | 11 | | | | 1 |
| **DAMAGED** (9) | | 9 | | | |
| **WRONG_ITEM** (15) | | 1 | 14 | | |
| **REFUND** (3) | | | | 3 | |
| **OTHER** (1) | | | | | 1 |

## Errors

| Review | Label | Model | What happened | Effect on the route |
|---|---|---|---|---|
| `0a391c3b`: 2 of 3 pendants missing, *"tenho que ir no procon"* | `WRONG_ITEM`, legal threat | `WRONG_ITEM`, **no legal threat** | The model does not know that Procon is Brazil's consumer protection agency; the prompt says "consumer protection" but not "Procon" | **Under-escalation:** agent instead of team lead (unless the customer has 2 earlier complaints) |
| `afcb715f`: wrong curtain colour, *"ACIONAREI o PROCON-SP"* | `WRONG_ITEM`, legal threat | `WRONG_ITEM`, **no legal threat** | Same as above | **Under-escalation**, same as above |
| `8c9c8193`: *"como vou avaliar a loja se eu nem recebi o produto?"* (how can I rate the shop if I haven't even received the product?) | `DELIVERY` | `OTHER` | The complaint is a rhetorical question about the rating | None in practice: `OTHER` never gets an automatic reply, so an agent sees it |
| `60ee9f17`: opened packaging, used product, being returned | `WRONG_ITEM` (also `DAMAGED`) | `DAMAGED` | Ambiguous case; accepted by the lenient measure | None: both go to an agent |

The rules use only the category `DELIVERY` and the legal-threat flag, so only 3 of the 40 outputs could change a route. Two of them are the Procon misses, which send a legal threat to an agent instead of the team lead. The third errs on the safe side.

All four threats phrased with a court or a lawsuit (*"entrar na justiça"*, *"recorrerei a justiça"*, *"entrando com um processo"*) were found.

## What it means

- Category recognition is reliable for the routing: every `DELIVERY` mistake goes to a person rather than to the automatic reply.
- **The risk is missed legal threats** that name an institution instead of describing legal action. Here the misses are Brazil's Procon; for Polish customers the same could happen with *rzecznik praw konsumenta* or *UOKiK*. A missed threat still reaches a person, but not the team lead, and without priority `HIGH` unless the message is urgent.
- Possible fix (not applied, because tuning the prompt on this set would inflate its own score): name these institutions in the `legalThreat` line of the prompt, then measure on reviews that are not in this set.
- The rule-based safety net still holds for repeated complaints: a customer with 2 earlier complaints goes to the team lead whatever the model says.

## Limits

- 40 reviews and one run; temperature 0 keeps the output almost the same between runs, but not identical.
- Portuguese only: Olist reviews are Portuguese, so language detection is tested only for `PT`. In stage 5 an English message (*"Third time the same, I'm going to the ombudsman"*) was detected as `PT`, so mixed or short messages in other languages can be misdetected; the route did not change, only the language of the draft.
- `REFUND` (3) and `OTHER` (1) are rare among low-score reviews, so their accuracy rests on few cases.
- The labels were written by the authors, who also wrote the prompt; the rules for ambiguous cases are in `labels.csv`.
- One earlier run stopped at review 14 because a review id occurs twice in Olist (a query error in the runner, fixed with `select distinct`); its partial results are not used.

## Rerun

Needs Docker and Ollama with `gemma3:4b`; about 7 minutes:

```bash
./mvnw verify -Dtest.excluded.groups= -Dgroups=llm -Dit.test=ClassificationEvaluationLlmIT
```

The summary is logged by the test; per-review output is written to `target/evaluation/results.csv`.
