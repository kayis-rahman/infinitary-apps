# The budget of the checks on what a task fetches

This row belongs to the table of budgets in `docs/test-cohorts.md`.

| File | Depends on | Budget |
| --- | --- | --- |
| `src/core/workspace/taskFetch.integration.test.ts` | real git: task copies and clones of a project from a bare repository on disk, what a plain fetch there brings and what releasing its remote leaves, at the run's own priority | 15 s |
