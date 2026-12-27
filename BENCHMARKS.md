# Controlled retrieval experiments
Windows, Java 21, H2, JaCoCo instrumentation, one sequential pass per mode. Each positive query has one labeled filename. The cutoff is three distinct paths. Negative questions are evaluated separately. Times measure service retrieval with SQL, excluding citation audit, HTTP and indexing. Offline token hashing only. These tables exclude provider traffic.

## Orders corpus
| Mode | P@3 | Recall / hit@3 | MRR@3 | nDCG@3 | Abstained / 6 | Median ms | p95 ms |
|---|---|---|---|---|---|---|---|
| KEYWORD | 0.333 | 1.000 | 0.943 | 0.958 | 6 | 2.98 | 5.87 |
| VECTOR | 0.333 | 1.000 | 0.932 | 0.950 | 6 | 2.92 | 3.86 |
| HYBRID | 0.333 | 1.000 | 0.943 | 0.958 | 6 | 2.21 | 3.46 |
| GRAPH | 0.333 | 1.000 | 0.943 | 0.958 | 6 | 1.98 | 3.11 |

## Backend corpus
| Mode | P@3 | Recall / hit@3 | MRR@3 | nDCG@3 | Abstained / 2 | Median ms | p95 ms |
|---|---|---|---|---|---|---|---|
| KEYWORD | 0.200 | 0.600 | 0.417 | 0.463 | 2 | 15.63 | 27.59 |
| VECTOR | 0.100 | 0.300 | 0.167 | 0.200 | 2 | 24.98 | 36.24 |
| HYBRID | 0.150 | 0.450 | 0.275 | 0.320 | 2 | 24.01 | 28.45 |
| GRAPH | 0.150 | 0.450 | 0.275 | 0.320 | 2 | 21.90 | 31.15 |

The original 50 queries comprise 44 positives and 6 required abstentions. CodeX-Ray's own backend supplies 20 harder positive questions and 2 negatives. A filename label cannot measure complete multi-hop reasoning. The evaluator parses sources directly for ranking tests. The separate indexing trial uses Git, with stricter filtering.

The first orders run in checkpoint 5 measured MRR@3 of 0.943 keyword, 0.932 vector, 0.943 hybrid and 0.936 graph. Expansion previously awarded a second full rank contribution to some already-retrieved neighbors. Local expansion now fills missing candidates at half weight. Graph ties hybrid on both datasets. This avoids observed degradation on orders without demonstrating a graph advantage. Neo4j-specific ranking quality is unmeasured. On backend questions keyword wins, and adding noisy hash vectors hurts MRR. A live embedding study needs separate labels, quota and provider authorization.

The final run checked 1,275 excerpt occurrences against their original file and exact line ranges. All matched. This measures citation text validity, not the truth of generated claims. The separate [live check](docs/GEMINI_VERIFICATION.md) verified one answer by reading the branch and matching its quote. No aggregate LLM groundedness score is available.

## Indexing
One cold full scan of a temporary Git repository made from backend source took 578.51 ms. Warm unchanged refresh took 56.38 ms and replacing one Java file took 37.62 ms. Seventeen eligible files were stored. These are single observations with JVM warmup, H2 and no cloud or graph projection cost. Run IndexTimingTest for the same protocol. Do not extrapolate throughput or speedup.

## Database evidence
StoresIT exercised pgvector cosine and full-text retrieval, then nulled every embedding and confirmed the vector result disappeared. The HNSW and GIN indexes were present. Search materializes the repository scope for exact cosine. HNSW is installed for later measurement and is not claimed to accelerate this query. The combined live test also checked actual Neo4j neighbors, revision replacement and deletion.

## Earlier Gemini experiment
The catalog included both requested models. Three gemini-embedding-001 requests returned 256-dimensional vectors. On the controlled question, validateQuantity ranked first at 0.7284 cosine vs 0.6451 for loadOrder. A single gemini-3.1-flash-lite answer matched the exact exception guard. Only this fixture was sent. This is insufficient for an accuracy estimate or a comparison to the 72-question benchmark.

The [expanded three-question evaluation](docs/RELEASE.md) found equal top-one results across all three rankers. Live planning stopped before new generation measurements.