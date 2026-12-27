# HTTP contract
Base /api/v1. Send JSON. Register or login with POST /register or /login using login and password. Supply Authorization with Bearer followed by the returned token. POST /logout revokes the current session.

| Method | Path | Result |
|---|---|---|
| GET | /repos | Owner's indexed branches and state |
| POST | /repos?branch=main | UUID of queued job and repository |
| POST | /repos/{id}/refresh or /cancel | Requeue or cancel |
| GET | /repos/{id}/search?q=createOrder&mode=GRAPH | Ranked evidence, shared revision, inferred edges |
| POST | /repos/{id}/ask | JSON query field, routed report saved to history |
| GET | /repos/{id}/history | Last ten saved reports, serialized response field |
| GET | /repos/{id}/compare/{other} | Indexed symbol changes between two owned snapshots |
| DELETE | /repos/{id} | Remove index and messages, queue graph cleanup |

Other search modes are KEYWORD, VECTOR and HYBRID. Query limit 500 characters. Duplicate branch returns 409. Invalid credentials return 401. Missing bearer returns 403. An inaccessible search returns 404.

POST /repos also accepts github=owner/repo for a small public repository. The default branch is main. Use GET /repos/{id}/source?commit={fullHash}&path={urlEncodedPath} to open a citation against its original indexed version. Missing or superseded versions return 404. POST /repos/{id}/ask now invokes an authenticated MCP client. HTTP 429 means a quota or concurrency limit was reached. A failed tool or invalid snapshot can produce 502.

## Workspace and session scope
GET /workspaces lists available workspaces with active and permission fields. POST /workspaces/{id}/select switches the bearer session. An owner is ADMIN. POST /workspaces/members accepts login and permission (MEMBER, VIEWER or REVOKE). Only the owner grants access and imports or deletes repositories. Members can refresh, cancel and write reviews. Viewers can browse indexed evidence. Revocation resets affected sessions to the user's own workspace.

## Conversations
Under /repos/{id}/threads use GET to list, POST with a title to create and GET or DELETE /{thread} to read or remove. POST /{thread}/stream with a JSON query yields server-sent progress, sources, and report or failure events. It does not synthesize token-by-token generation. POST /{thread}/cancel cancels a pending workflow. Interrupting a call does not guarantee provider-side cancellation. Follow-up context adds only the last cited symbol if the commit still matches. The history endpoint returns the latest 12 messages.

See IMPACT.md for /impact and /changes. On upgraded installations refresh repositories once to populate declarations.

GET /evaluation returns the packaged offline benchmark measurements. Run scripts/benchmark.ps1 followed by scripts/publish-metrics.ps1 and rebuild the jar to refresh them. No live model calls are triggered by viewing results.

GET /repos/{id}/review combines the latest indexed change manifest, up to eight changed method impact reports and regression suggestions. GET /repos/{id}/controls returns the names of recognized Spring/Jakarta security annotations, with a source path and declaration line. It exposes declarations including class-level annotations inherited by the displayed methods. Runtime enforcement and missing controls are outside this check.

## Release endpoints

- GET /api/v1/repos/{head}/review/{base} compares indexed tips and includes a bounded checklist. Both IDs must belong to the workspace.
- POST /api/v1/repos/{id}/agent requires ADMIN or MEMBER, an approved commit and a configured provider. See [payload and limits](RELEASE.md). Offline requests return 503. Invalid input returns 400. Scope mismatches return 404. A changed revision returns 409. Timeouts can return 504.