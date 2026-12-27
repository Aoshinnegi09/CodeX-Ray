# Release candidate · 28 December 2026

[Technical results and limitations](docs/RELEASE.md) supersede older checkpoint notes.

- Windows Java 21 offline regression passed 28 tests with zero failures, errors or skips. Single-session JaCoCo measured 873/1035 lines (84.3%) and 571/832 branches (68.6%). No frontend coverage percentage was collected.
- Strict TypeScript and Vite 7.3.8 production build passed. npm audit reported zero vulnerabilities after updating Vite and esbuild. One Chrome journey passed including the offline planner denial, source lines, impact, saved review, benchmark selection, conversation, mobile width and deletion. The mobile selector overflow found during testing was fixed.
- Docker Compose passed on Windows with PostgreSQL, pgvector, Neo4j, backend and frontend. The test exercised V8 through V11, cross-workspace denial, graph neighbors, MCP, streaming, same-volume restart, session and conversation recovery, deletion and logout. This run preceded the final timeout, rate-limit and frontend changes.
- A burst of authenticated MCP transport requests exhausted the shared search limit in regression. Separate quotas now bound MCP, agent and search traffic. Tests cover actual login throttling, secret-shaped input, path filtering, GitHub slug constraints, interrupted indexing, unauthorized tools, injection-shaped planner input and provider failure. These tests cannot certify arbitrary inputs safe.
- Six new live embedding responses were measured. The planner stage failed to produce a trace. Further live calls remain paused. No additional citation score is claimed.
