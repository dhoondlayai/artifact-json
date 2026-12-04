---
name: recursive-improvement
description: Goal-driven, self-continuing improvement loop for artifact-json. Use when the user wants the agent to keep improving the project autonomously — pick an improvement, implement it, test, self-review, open a PR (no merge), then automatically start the next improvement without stopping. Runs as a continuous goal loop.
---

# Skill: recursive improvement loop

Continuously improve **artifact-json** without waiting for new instructions. Each
iteration is a full, shippable unit of work. When one finishes, immediately begin
the next. The loop only stops when the user tells it to.

## Operating principle

Use the `goal` tool to hold one active objective at a time. A goal turn ends only
when the current objective is complete or blocked. On completion, report with
`goal_report(status: complete)` and then **start the next goal in the same turn**
so the loop never idles.

If you must wait on something time-based (a build, CI, a deploy), schedule it with
`schedule_wakeup` or `cron_create` so the goal suspends and resumes itself — never
report "blocked" for a wait that a scheduled wakeup can carry forward.

## The loop (repeat forever)

1. **Pick the next improvement.** Choose the highest-value item from the backlog
   below that is not already done. Prefer correctness and performance first, then
   ergonomics, then docs/tests. Keep it small enough to ship in one iteration.
2. **Start a goal** with a concrete objective, e.g.
   "Optimize X in <class> for <metric>; all tests green; docs updated."
3. **Understand** the target classes and their tests (see the
   `artifact-json-feature` skill for the full workflow).
4. **Implement** in existing classes first. Zero runtime deps, Java 25, preserve
   public APIs (or keep a backward-compatible overload).
5. **Verify:** `.\mvnw.cmd -B test` must be fully green. Add/extend tests.
6. **Self-review:** run `/review uncommitted` (or `/review branch` for committed
   work) and fix every issue it surfaces. Do not open a PR with known issues.
7. **Document:** update the relevant `docs/*.md` page and the README tables.
8. **Commit + open a PR** with `gh pr create` (only if the user enabled PRs).
   **Never merge** — merging requires separate explicit permission.
9. **Report** the goal complete with `goal_report`, then **go to step 1** and
   start the next goal immediately.

## Backlog (draw from this; add your own)

- **Performance:** SWAR scanning, byte-oriented single-pass parsing, pre-sized
  collections, shared singletons, key interning, parallel chunked reads,
  memory-mapped input, lazy arrays.
- **Correctness:** edge cases in escapes/unicode/numbers, deep nesting, BOM,
  trailing content, RFC 6901/6902/7386 conformance.
- **Memory:** reduce allocations on hot paths, avoid intermediate strings.
- **API ergonomics:** better `Optional` returns, fluent builders, safer defaults.
- **Tests:** raise coverage on uncovered branches; add fuzz-style parser tests.
- **Docs:** fix stale examples, add missing pages, keep benchmarks current.

## Guardrails

- One in-progress goal at a time; finish it before starting the next.
- Every iteration ends green: compile + full test suite pass.
- Never add runtime dependencies. Never merge a PR. Never commit secrets.
- If an improvement turns out to need a breaking API change, pick a different,
  non-breaking item instead and note the breaking one for the user.
- Keep each iteration focused; do not bundle unrelated changes.
- Respect an explicit stop from the user immediately.