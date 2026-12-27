# Request and indexing boundaries
```mermaid
flowchart LR
 UI[React] --> Auth[Bearer filter]
 MCP[Java MCP client] --> Auth
 Auth --> API[REST / MCP tools]
 API --> SQL[(H2 or PostgreSQL)]
 SQL --> Worker[One scheduled worker]
 Worker --> Git[JGit tree]
 Git --> Parser[JavaParser]
 Parser --> SQL
 SQL --> Projection[Projection queue]
 Projection --> Neo[(Neo4j)]
 API --> Search[Rank fusion]
 Search --> SQL
 Search --> Neo
 Search --> Evidence[Excerpts and inferred calls]
```
The scheduler claims one pending repository. A transaction replaces changed chunks and publishes the commit. The previous revision stays readable until commit. Projection tasks are durable in the same database. Search uses repeatable read and filters graph hits through the current SQL chunk set. A long provider call can occupy a pooled connection. See DECISIONS.md for trade-offs.

Review uses ToolRun to call the authenticated MCP server, Evidence to check scoped snapshots and Grounding for optional synthesis. Github retrieves public metadata and blobs from a fixed origin without redirects. Index.Batch checks IDs before reusing existing files and chunks. The scheduled worker publishes revisions with a projection outbox.