# Revision and impact analysis
Index.Batch stores JavaParser facts for changed files. Unchanged blobs reuse previously extracted facts. Each fact carries an owner, signature, location, annotations and, for classes, field and constructor dependency types. Calls carry the declared receiver type, method name, number of arguments and line. A target is accepted only when a unique declaration matches these criteria. Implicit calls use the declaring type. Unknown receivers and ambiguous same-arity overloads remain unresolved. This is an inference and cannot establish dispatch, reflection, injection bindings or execution.

GET /api/v1/repos/{id}/impact?target=validateQuantity accepts an exact method, qualified signature, class or path. Incoming traversal visits each declaration once. Up to 60 incoming sites, four hops and 40 outgoing edges are returned. The unresolved count covers the repository, not just this target. The interface opens the relevant source line and allows a narrower hop limit.

Review priority is UNKNOWN without a declaration, HIGH with a reachable Spring mapping or five incoming sites, MEDIUM with two incoming sites or no detected tests, otherwise LOW. These are triage rules, not calibrated probabilities. Check related tests manually. The existing Neo4j projection and retrieval expansion remain name-based and may disagree with the more conservative impact view.

A changed commit saves the previous indexed file and symbol digest manifest inside the publish transaction. GET /api/v1/repos/{id}/changes reports added, modified and removed entries with before and after line numbers. A same-revision refresh leaves the manifest intact. The previous snapshot retains digests, not raw source. Renames appear as a removal and addition. This view does not represent arbitrary historical Git patches.

## Explore the call graph

1. Index the sample branch. Choose **Change impact** and search for `createOrder`. The graph opens by default. The separate GRAPH retrieval mode still runs a source search.
2. Read each arrow from the caller to the method it invokes. Mint marks the selected declaration, amber indicates a potentially affected caller and violet marks a direct dependency. The card label identifies the declaration role from Java annotations or conventional owner suffixes. These labels never create relationships.
3. Hover over or focus a card for its qualified signature and citation. Click the card or press Enter to open the declaration in the source viewer. Select a call-site line to check the invocation. **Analyze method** requests a new report for the displayed signature.
4. Drag the canvas to pan. Use the zoom and fit controls, or open **Fullscreen** for a larger workspace. Escape closes the top dialog. Narrow screens stack the graph vertically.
5. Search for `validateQuantity` and adjust **Maximum hops** from one to four. The two-hop controller disappears at one hop. Only the visible incoming edges change. The report priority, reasons and test recommendations still describe the full traversal. Switch to **Text** for individual call sites and annotation details.

React Flow loads on demand. The browser derives nodes from definitions and call endpoints in the existing workspace-scoped impact response. Identity combines file path, declaration line and full symbol. An arrow represents a distinct ordered pair, so repeated invocations share one arrow. The source viewer uses the report commit. External or unresolved methods have no invented nodes, including unindexed framework implementations. Large reports may need zooming or the text view.

[Desktop graph](impact.png) · [Mobile graph](impact-mobile.png)