# Evidence-backed portfolio wording
- AI engineer — Evaluated four retrieval modes on 72 labeled queries across two corpora with MRR, nDCG and abstention checks (EvaluationTest, BENCHMARKS.md).
- Generative AI engineer — Exposed commit-linked source excerpts via Spring AI MCP and tested discovery with the Java SDK (Api, JourneyTest).
- Backend developer — Implemented durable Git indexing and transactional reconciliation with Spring JDBC and Flyway (Index, JourneyTest).
- Java developer — Extracted overloaded signatures, invocation names and source ranges with JavaParser (Source, CoreTest).
- Full-stack developer — Connected a strict TypeScript React explorer to a Spring Boot branch indexing and search API (main.tsx, Api).
- Software engineer — Tested cross-account isolation and deletion through real HTTP requests against an embedded database (JourneyTest).

## Additional verified claims
- Validated PostgreSQL 16 with pgvector and Neo4j 5.26 in a paired Docker integration test covering failed projection, replay, stale revision replacement and deletion (StoresIT).
- Implemented a Spring AI MCP retrieval workflow with workspace-scoped excerpt verification and tested the browser experience using Playwright and Chrome (ToolRun, Evidence and frontend/journey.mjs).
- Measured source accuracy over 1,275 returned excerpt occurrences and recorded a negative hybrid-search result against a keyword baseline (EvaluationTest and BENCHMARKS.md).

- Verified 256-dimensional Gemini embeddings and a source-quoted response in one controlled Java retrieval case (GeminiDemo and GEMINI_VERIFICATION.md).
- Implemented 12 read-only MCP tools, four-hop change-impact traversal and server-sent conversation events. Verified isolation, indirect callers and exact line navigation with JUnit and Chrome (JourneyTest, ImpactTest and journey.mjs).
- Built a Spring AI planner for five scoped Java review workflows and exercised two-step tool execution through an authenticated MCP server using a local model double.
- Verified persistence of indexed revisions, graph retrieval and conversations across a four-service Docker Compose restart on Windows.
- Measured 84.3% line coverage and 68.6% branch coverage across 28 passing Java tests using JaCoCo.