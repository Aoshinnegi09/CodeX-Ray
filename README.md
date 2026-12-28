# CodeX-Ray
A local Java source explorer for following an order request from controller to service and checking the exact commit and lines behind a search result. [Release evidence and limitations](docs/RELEASE.md) cover static analysis, branch review, the optional planner and live evaluation. It runs offline with no model or API key. The default vector method hashes tokens for testing. Search is extractive. Saved reviews optionally use Spring AI chat after authenticated MCP retrieval and excerpt checks.

![Source explorer captured in Chrome](docs/explorer.png)

## Run on Windows
Use PowerShell at the project root with Java 21, Git, Node 24 and npm on PATH. The first build downloads packages. No global Maven is required.

```powershell
.\scripts\setup.ps1
.\scripts\start.ps1
```

Open [the explorer](http://127.0.0.1:5173). Choose a username and a password of at least 12 characters, click **Create account**, then **Index branch** for main. When it completes, search for createOrder. Choose **Ask & save via MCP** and enter test validateQuantity. Inspect the cited method and proposed test. Stop with `.\scripts\stop.ps1`. Run `.\scripts\test.ps1` and `.\scripts\benchmark.ps1` for verification.

## Explore an indexed change
Select **Change impact** and search for validateQuantity. Click an incoming caller or a line number to inspect evidence. The four-hop view uses declared types, method names and argument counts. See [how risk and dependencies are inferred](docs/IMPACT.md).

![Impact analysis in Chrome](docs/impact.png)

Open **Conversations** for repository-specific follow-ups and streamed source reports. **Retrieval benchmarks** shows the last packaged offline evaluation. Workspace administrators can grant read access or membership to existing accounts. Refresh older snapshots after migrating to populate declaration metadata. The optional private import configuration is described in the deployment guide.

## Architecture
```mermaid
flowchart LR
 React --> Spring[Spring Boot / Security]
 Spring --> Review[Bounded review workflow]
 Review --> MCP[Spring AI MCP]
 MCP --> Search
 Review --> Grounding[Quote verification and optional Gemini chat]
 Spring --> Search[Scoped retrieval]
 Spring --> Jobs[Scheduled JGit scan]
 Jobs --> JavaParser --> SQL[(H2 or PostgreSQL)]
 SQL --> Search --> Evidence[Source excerpts]
 SQL --> Graph[Optional Neo4j projection]
 Graph --> Search
```
A branch is indexed from committed regular files only. Refresh reconciles deterministic chunk keys. Search fuses identifier, lexical and vector ranks. Graph mode follows inferred method calls. The MCP client discovers search_code and supplies the same bearer credentials as REST. See [architecture](docs/ARCHITECTURE.md), [retrieval](docs/RAG_ENGINE.md), [schema](docs/GRAPH_SCHEMA.md), [MCP](docs/MCP_GUIDE.md) and [API](docs/API_GUIDE.md).

## Evidence and operations
Read [test results](TEST_REPORT.md), [measurements](BENCHMARKS.md), [Windows help](docs/WINDOWS_SETUP.md), [provider and Docker configuration](docs/DEPLOYMENT_GUIDE.md), [security](SECURITY.md) and [remaining work](KNOWN_LIMITATIONS.md). Use a trusted workstation with public data only. Leave GitHub blank for the sample or try octocat/Spoon-Knife on main. For an older local database, refresh each existing index to populate file snapshots. Browser tests use frontend/journey.mjs with Playwright Core and installed Chrome. Run it from frontend against an isolated native session. Set RAY_PUBLIC_SMOKE=true to include the GitHub test.

### Verified scope
The previous combined integration test exercised PostgreSQL with pgvector and Neo4j. The 28-test Windows suite covered 870 of 1,032 lines and 572 of 834 branches. Keyword retrieval outperformed hybrid on the backend questions. A [controlled live Gemini run](docs/GEMINI_VERIFICATION.md) ranked the validation method above a lookup and produced a source-checked answer. Follow [the optional provider guide](docs/DEPLOYMENT_GUIDE.md) and keep the default offline mode until cost and data handling are approved. See [live demo](docs/DEMO_SCRIPT.md), [interview practice](docs/INTERVIEW_GUIDE.md) and [portfolio claims](docs/RESUME_BULLETS.md).

## Follow a change
Choose **Change impact** and search for `createOrder` to see upstream callers and direct dependencies. Click a method to open its indexed source. Try `validateQuantity` and adjust the maximum hops to follow indirect callers. [Graph controls and mobile example](docs/IMPACT.md#explore-the-call-graph) include the text view and source citation workflow. You can also index another branch and compare it with the selected head. The cloud planner offers five workflows with two model-selected MCP calls. Its orchestration passed with a local provider double. Live tool selection remains unverified.

![Callers and source evidence](docs/impact.png)

## Contribution and license
Use a topic branch, run both suites, document changes to evidence and open a reviewed pull request. No project license has been selected by the owner. The Apache Maven Wrapper scripts retain their Apache license headers. Dependencies retain their respective licenses. See backend/pom.xml and frontend/package-lock.json. Complete the third-party notice review before redistribution.