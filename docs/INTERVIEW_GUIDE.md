# CodeX-Ray interview guide

## 30 seconds
I built a Java code explorer that reads a committed branch, identifies Java declarations and retrieves excerpts with precise source lines. I tested workspace isolation through REST and MCP. I tested a live Gemini answer against a specific Java guard. In offline tests, keyword search beat hash-based hybrid retrieval on the harder corpus.

## Two minutes
Start with the introduction. Walk through submitOrder calling createOrder and validateQuantity. Explain why matching a name does not prove runtime dispatch. Describe how the scheduler stages a new snapshot while a user can still read the old one. Show the difference between a cited declaration and a proposed test. Explain why an offline hash collision makes a vector result unreliable and why real provider evaluation is still required.

## Five-minute technical walkthrough
Spend the first minute on the two-minute explanation's order flow. In minute two open Source.java and trace the line bounds and overloaded signature in CoreTest. In minute three trace how a query becomes lexical and vector rankings and calculate two contributions of 1/61 for a shared first hit. In minute four inspect JourneyTest and show the authenticated MCP request and the second account's denied read. In the last minute show BENCHMARKS.md, discuss small-sample and warmup bias and outline a larger multi-repository experiment. Use DEMO_SCRIPT.md for the live run.

**1. Why use a modular monolith?** A single process reduces idle memory and keeps SQL publication transactional.

**2. Why use Java 21?** Records simplify immutable evidence and the runtime supports the selected Spring stack.

**3. How does Spring inject services?** Constructors receive JdbcTemplate and collaborators by type.

**4. Why use records for excerpts?** Each hit has a fixed schema and value equality for ranking maps.

**5. Why keep the controller thin?** REST and MCP can call the same scoped search.

**6. Which component owns scheduling?** Spring invokes Index.next on a fixed delay.

**7. Why avoid a long POST?** Indexing can outlive a browser request. POST returns a UUID.

**8. How is job ownership claimed?** A conditional update succeeds only for PENDING state.

**9. What recovers after restart?** SCANNING rows return to PENDING and rescan from the beginning.

**10. What breaks with multiple instances?** One instance could reset another's active work. Add leases before scaling out.

**11. Why use JGit?** It reads commit trees in-process without executing a repository build.

**12. Which version is searched?** The commit last published with the indexed branch.

**13. Are uncommitted files visible?** Tree walking only sees committed blobs.

**14. How are symlinks handled?** The worker accepts regular file mode only.

**15. What happens to executable files?** The same regular-mode filter skips them.

**16. Can a user choose any directory?** Only an operator sets the root. Requests select simple branch names.

**17. Why reject slash-containing branches?** The first version restricts the input grammar, excluding common feature branch names.

**18. How are secrets excluded?** Filename and content filters reduce exposure but cannot certify a clean corpus.

**19. What if a repository exceeds the total budget?** The scan fails before publishing partial results.

**20. How are deletions detected?** Previous chunk IDs left unmatched are removed transactionally.

**21. Why parse a Java AST?** Declarations give boundaries and invocation names that line windows miss.

**22. How are overloads distinguished?** The key includes owner and parameter signature.

**23. What if parsing fails?** Plain text windows retain source lines without semantic claims.

**24. How are constructors represented?** Callable declarations include constructors with their own signatures.

**25. Why preserve line numbers?** Reviewers can locate the evidence at the indexed commit.

**26. How do large methods fit?** Greedy line windows carry up to three overlapping lines.

**27. What if a line exceeds 2,000 characters?** The current parser skips that file.

**28. Which declarations might be missed?** Fields after a method and initializer blocks may fall outside emitted chunks.

**29. Why keep a body digest?** Repeated source can be deduplicated before display.

**30. What shifts when a line is inserted?** Start lines change chunk IDs even when body hashes match.

**31. What is an embedding?** A numeric representation compared in a shared coordinate space.

**32. How does offline hashing work?** A token increments one of 256 bins before normalization.

**33. Why can unrelated texts match?** Hash collisions share bins and frequent identifiers overlap.

**34. What makes real embeddings different?** A trained model learns associations from data.

**35. What is a transformer?** Attention mixes token representations using context-dependent weights.

**36. What is an LLM?** A language model predicts tokens conditioned on preceding context.

**37. Does this system generate LLM answers?** Offline reviews select evidence and deterministic actions. Optional cloud reviews use a Spring AI chat client tested against a local stub and the live Gemini demo.

**38. What does Spring AI provide?** The OpenAI embedding adapter and MCP tool publication.

**39. How is dimensionality checked?** Vectors.embed verifies length and finite values before storage.

**40. Why track model identity?** Equal dimensions alone do not guarantee compatible coordinates.

**41. What is cosine similarity?** The normalized dot product measures directional alignment.

**42. Why pgvector?** Vectors and source rows can share one transaction.

**43. Why choose exact search?** The current corpus cap limits candidates and there is no measured ANN advantage.

**44. When would HNSW help?** At larger scale compare latency and recall against exact search before enabling it.

**45. What does a GIN index do?** It maps lexemes to matching rows for full-text filtering.

**46. Why include lexical matching?** Identifiers and paths often require exact spelling.

**47. Why split camel case?** Natural-language words can match parts of a Java name.

**48. Why preserve whole names?** Splitting createOrder alone can give Order excessive weight.

**49. What is reciprocal rank fusion?** Each list contributes one divided by sixty plus the one-based rank.

**50. Why combine ranks?** Similarity scores and lexical counts have different units.

**51. What is reranking?** A second scoring step revisits shortlisted candidates. No trained reranker is installed.

**52. What does retrieval augmentation mean here?** Source excerpts constrain review workflows. Optional synthesis accepts a numbered source and matching quote. One live demo answer matched the guard, but general accuracy is unknown.

**53. How is context bounded?** Six distinct bodies and eight thousand characters cap source excerpts.

**54. What is a token budget?** A model-specific limit on encoded input and output. Character counts only approximate it.

**55. How can a missing symbol be handled?** The camel-case guard can abstain when the name is absent.

**56. Can the guard cause false negatives?** Yes. A valid paraphrase may lack shared terms.

**57. How do you avoid invented paths?** File names come from stored Git tree entries.

**58. How would you prevent prompt injection?** Treat excerpts as data, restrict tools and validate outputs independently.

**59. How should a prompt distinguish evidence?** Reference immutable source IDs and ask for explicit uncertainty.

**60. What remains unverified by citations?** A real line range alone cannot establish a causal claim.

**61. Why use Neo4j?** Relationship traversal is convenient for a derived call graph.

**62. What is the graph's source of truth?** SQL holds committed chunks and invocation names.

**63. Why store a graph revision?** Old edges must not be mixed into the current snapshot.

**64. How are cycles bounded?** The local search tracks seen sources and caps depth.

**65. Why might a call be wrong?** Two unrelated classes may declare the same method name.

**66. How does dynamic dispatch complicate analysis?** The concrete receiver can depend on runtime state.

**67. What if Neo4j fails?** Local graph expansion continues and failed projections wait 30 seconds before retry.

**68. What is a tombstone?** A queued null revision instructs projection to delete nodes.

**69. How do you recover a pending projection?** Restore connectivity and let the scheduled worker replay the SQL queue.

**70. Did graph expansion help?** Initially it lowered MRR. Giving local neighbors lower priority restored a tie with hybrid on both corpora.

**71. What is MCP?** A protocol for discovering and invoking capabilities across applications.

**72. Who is the client here?** JourneyTest uses the official Java SDK to initialize and call tools.

**73. Who is the server?** The Spring AI stateless WebMVC endpoint.

**74. How is MCP different from REST?** MCP defines discovery and invocation messages while REST exposes application resources.

**75. How does function calling fit?** A model may propose a call and a client can invoke the corresponding tool.

**76. Is a model required for MCP?** The integration test calls the tool directly.

**77. Why use a stateless transport?** Every request carries credentials and avoids server session affinity.

**78. What is an agent loop?** A planner repeatedly selects actions based on prior observations.

**79. Is Review an autonomous agent?** It routes once using deterministic intent checks.

**80. How are proposed tests constrained?** The generator requires a specific first-statement integer guard.

**81. Why use Mockito CALLS_REAL_METHODS?** The proposed fragment exercises a real guard without constructing dependencies.

**82. Why leave the fragment unexecuted?** Executing imported dependencies could run untrusted code.

**83. How are passwords stored?** BCrypt hashes with work factor eleven.

**84. Why hash bearer tokens?** A database read should not directly reveal usable credentials.

**85. What does logout do?** It removes the matching session digest.

**86. How is workspace identity assigned?** The session defaults to its private workspace. Switching requires ownership or current membership. Every authenticated request checks that join.

**87. What stops cross-account history reads?** History joins repos and checks the authenticated workspace.

**88. Why disable cookie CSRF checks?** Authentication requires an explicit bearer header and no ambient login cookie.

**89. Where is the token held?** React state in memory. Reload loses the session.

**90. What is the XSS risk?** Injected script could act with the current session.

**91. How is recall measured?** Count labeled files recovered among the first three distinct paths.

**92. Why does precision peak at one third?** The dataset supplies one relevant file and uses a fixed denominator of three.

**93. What does MRR reward?** Earlier first relevant hits receive larger reciprocal weights.

**94. How is nDCG calculated here?** Single-label gain is one over log base two of rank plus one.

**95. Why separate missing queries?** They test abstention instead of positive retrieval.

**96. How do you interpret p95?** The nearest-rank observation bounds roughly 95 percent of the sample.

**97. What biases latency measurements?** JVM warmup, small data and fixed mode order affect timings.

**98. How does Docker isolate services?** Only the frontend publishes a loopback port. Databases use the Compose network.

**99. What does CI attempt?** Maven verification, npm build, combined database checks, image builds and a filesystem scan.

**100. How would you scale to thousands of repositories?** Use leased jobs, indexed candidate selection, tenant quotas and measured ANN recall.

## Release questions

**101. How do I demonstrate tool choice?** Show Agent.choose, then JourneyTest. A scripted model returns different actions, the server checks a workflow allowlist and the loopback MCP server executes them. The second prompt includes counts. The real Gemini planner run stopped before a trace was available.

**102. What can a malicious comment influence?** It can bias a generated explanation. Tool selection receives a symbol and counts only. The host fixes authority and arguments. Exact quotes help check evidence but cannot prove that the interpretation follows.

**103. How does a branch review differ from a GitHub PR diff?** Two stored manifests provide before and after lines and method digests. A PR may compare against a merge base, so unrelated base changes may appear here.

**104. Why can the graph disagree with impact?** Graph projection expands method names. Static impact considers declared receivers, parent types and argument hints. Neither observes proxy dispatch. Demonstrate the interface test before discussing dynamic beans.

**105. What did real embeddings improve?** The small three-way study found no measured accuracy gain. It broke a lexical tie. Report the denominator, the order-based tie break, the latency and the unfinished generation stage.