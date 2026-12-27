# Release candidate verification

## Running a review

Index a branch, select Change impact and enter validateQuantity. Inspect the incoming calls and source lines. After refreshing a changed commit, use the revision review for a checklist. For a pull request, index both accessible branch heads and select the head first, then its base. GET /api/v1/repos/{head}/review/{base} checks workspace ownership for both before reading manifests in one repeatable-read transaction. File blobs and declaration digests expose additions, removals and modifications with before and after lines. At most eight changed head methods get risk, callers and test recommendations. Removed methods need base-side inspection. The review compares tips directly. Merge bases, automatic PR metadata, branch names containing slashes and rename attribution remain unsupported.

## Agent contract

POST /api/v1/repos/{id}/agent takes a workflow and a symbol, for example `{"workflow":"IMPACT","target":"validateQuantity"}`. The browser offers the same modes under Cloud planner. Use only with permission to transmit the symbol to the configured provider. The offline profile declines planning with HTTP 503. The existing Ask and save workflow still performs deterministic routing with optional grounded chat.

| Workflow | Model choices | Interpretation |
| --- | --- | --- |
| DEBUG | callers, callees, definitions | Check possible paths against the actual failure |
| ARCHITECTURE | graph, definitions, callees | Inspect dependency direction |
| IMPACT | impact report, tests, callers | Identify consumers and candidate tests |
| SECURITY | definitions, callers, graph | Adds repository-wide control inventory. No assurance of enforcement |
| TEST | tests, definitions, impact report | Also retrieves evidence for a narrow integer guard JUnit template. Never executes generated code |

The model chooses two distinct actions. The second request includes the first tool name and count. Source text cannot supply tool arguments. The host owns the repository, target, authorization header and loopback endpoint. Each step checks the revision and uses authenticated MCP discovery and execution. Two concurrent runs, eight starts per workspace per fixed minute, a 60-second planning and execution deadline and the shared provider request budget bound usage. Cancellation is best effort for in-flight network calls. Success returns per-step observations and timings. The audit table stores tool names and elapsed times. The TEST evidence call is additional and deterministic. No general autonomous remediation or generated debugging diagnosis is claimed.

JourneyTest drives a local Spring AI-compatible HTTP responder through the planner and real MCP for all five workflows. It checks the returned choice, length and rejection of an unauthorized action. It also exercises viewer and workspace denials. This verifies orchestration independently of model quality.

## Static analysis

V11 invalidates cached analysis flags. Refresh existing branches to extract parent declarations and argument hints. Exact primitive and string literals, casts, constructions and declared variables can resolve same-arity calls. Traversal follows up to four parent levels. A constructor-injected interface field resolves to the declared contract. Multiple implementations, proxy dispatch, boxing, widening, varargs, generic substitution, local shadowing and duplicate simple names can miss or misattribute edges. Unknown arguments can fall back to a unique receiver, name and arity. The separate graph projection is less precise.

## Provider experiment

After local tests, `./scripts/gemini-demo.ps1 -Study` checks the original fixture commit and three labels, runs local baselines and exercises loopback MCP. A new demo commit has a different ID and will fail closed. No live calls are needed to build or test. The explicit ConfirmedFreeProject switch permits a fresh catalog request and at most eleven inference calls. Never use it without a new budget and confirmation of free-tier access.

The December study used the original cf09325 fixture and one method each from OrderService, OrderController and OrderServiceTest. Columns show cosine similarities in that order for gemini-embedding-001 at 256 dimensions. Time includes query embedding and local scoring.

| Question | Guard | Controller | Test | ms |
| --- | ---: | ---: | ---: | ---: |
| Where is quantity rejected | .710 | .576 | .697 | 1483 |
| Which endpoint calls createOrder | .587 | .713 | .633 | 493 |
| Which test rejects zero | .641 | .567 | .743 | 428 |

Embedding the three documents took 2551 ms. All three rankers achieved 3/3 top-one accuracy on the same three method bodies. Keyword overlap tied the guard and test on the first question and used document order. Hashed tokens and semantic vectors both separated them. This narrow, selected sample demonstrates no uplift. It excludes full corpus search, pgvector and hybrid fusion.

The study stopped after retrieval before reporting a completed tool trace. The sanitized failure did not establish why. Six embedding calls and discovery succeeded, up to two planner calls may have been attempted. No new chat citation, groundedness or answer latency estimate is available. Further calls are paused. The earlier single guard answer had one verified supporting quote and correct line range. Exact quotation checks alone cannot establish entailment.

## Deployment boundaries

Use a trusted workstation, public fixtures and loopback networking. Keep credentials out of configuration files. Windows tests exercise the offline H2 application. The Compose test also verifies PostgreSQL, pgvector, Neo4j, session and conversation recovery after an orderly stop and restart. It does not simulate power loss or guarantee atomic cross-store writes. Hosted checks and current counts are tracked separately in the test report.