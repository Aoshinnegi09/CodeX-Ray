# Controlled live verification
The operator confirmed Free tier and no billing link for the key project. The Google model catalog returned gemini-embedding-001 with embedContent and gemini-3.1-flash-lite with generateContent. The verification used Spring AI 1.1.2 through the Google compatibility endpoint. No account balance or billing details were requested. No paid model or paid fallback was selected.

The runner read only src/OrderService.java at committed fixture revision cf09325ee5c798570f611737faadb0227502e79e. It verified the file digest and line ranges before sending the fixed question and two source method bodies. The question was “What happens if the number of items is zero or negative?”

| Measurement | Observed |
|---|---|
| Embedding vectors | 3 × 256 dimensions |
| validateQuantity cosine | 0.7284 |
| loadOrder cosine | 0.6451 |
| Correct method ranked first | Yes, 1 of 1 |
| Chat requests | 1 |
| Cited range | src/OrderService.java L18–20 |
| Exact support | L19, conditional throw of IllegalArgumentException |

The model explained that a nonpositive quantity throws IllegalArgumentException. The returned quote matched the source text, including the comparison and exception type. The explanation was checked separately against that branch. The server assigns the path and range from the selected source. This verifies one example only. The manual harness compares two method embeddings in Java and passes the winning excerpt to the model. It does not benchmark the full SQL or graph pipeline with real embeddings. The offline test suite has separate synthetic vectors and a separate HTTP contract stub.

For deliberate manual reproduction see DEPLOYMENT_GUIDE.md. Check free-tier status afresh before any repeat. Do not save credentials in source, command arguments, screenshots or reports.

## Later study

See [the three-question comparison and incomplete planner test](RELEASE.md). Live requests are paused. The successful single answer described above belongs to the earlier run.