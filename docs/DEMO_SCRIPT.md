# Live walkthrough
1. Start the native application per README. Create an account and index main. Explain that progress becomes chunk count on completion.
2. Search submitOrder in KEYWORD. Read the controller excerpt and point to the shared revision.
3. Try createOrder in GRAPH. Follow name-based links and verify each in the source before inferring behavior.
4. Search missingPayment and demonstrate abstention.
5. Select Ask & save via MCP. Enter impact createOrder, then test validateQuantity. Explain that no proposed test was run.
6. Run scripts/benchmark.ps1. Compare keyword and graph MRR and mention the five-file orders fixture and harder backend questions.

7. Choose Change impact, enter validateQuantity and select Search. Follow the incoming calls through createOrder to submitOrder. Select a line button to inspect the exact caller statement.
8. Open Conversations, create a thread and ask about validateQuantity. Try a follow-up with “What does it reject?” The server sends progress, sources and a report as separate events.
9. Open Retrieval benchmarks to compare both offline corpora. For the separately verified live example read GEMINI_VERIFICATION.md. The UI uses offline mode by default.
10. Delete the index, sign out and stop the processes.