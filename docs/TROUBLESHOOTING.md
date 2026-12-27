Port occupied — stop the earlier instance with scripts/stop.ps1 or identify the unrelated listener before starting. Check api.log, api-error.log, ui.log and ui-error.log. A stale process record can be cleared with the stop script, which compares PID and start time.

FAILED scan — confirm .cache/fixture/.git/refs/heads/main exists, use a simple branch and inspect repository limits. A missing .git folder, empty branch or exhausted budget fails the job.

403 — sign in again. A browser refresh loses the in-memory token. 409 — check duplicate branch or refresh after changing embedding models.

Missing Docker engine pipe — start Docker Desktop if enough memory is available or stay in native mode. Docker is unnecessary for offline tests.