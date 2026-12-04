---
name: artifact-json-feature
description: Workflow for planning and implementing a new feature or optimization in the artifact-json library. Use when the user asks to add a feature, improve performance, refactor, or change behavior. Covers understanding the codebase, planning, implementing in existing classes first, testing, updating docs, committing, and creating a pull request (never merging).
---

# Skill: artifact-json feature workflow

A repeatable workflow for shipping a feature or optimization in **artifact-json**
(a zero-dependency JSON library for Java 25). Follow the phases in order. Do not
skip verification.

## Hard rules

- **Zero runtime dependencies.** Never add a third-party runtime dependency.
  Test dependencies (JUnit) are fine.
- **Java 25.** Use modern constructs (records, sealed types, pattern matching,
  virtual threads) where they improve clarity or speed.
- **Prefer improving existing classes** over introducing new ones. Only add a new
  class when no existing type can carry the responsibility cleanly.
- **Preserve public APIs** unless the user explicitly approves a breaking change.
  When you must change a record/class signature, keep a backward-compatible
  overload or constructor that delegates with sensible defaults.
- **No comments** in code unless the user asks. Match surrounding style.
- **Never commit or push** unless the user explicitly asks. Creating a PR is the
  end of the workflow; **do not merge** (merging requires separate, explicit
  permission).

## Phase 1 — Understand

1. Read `README.md`, `pom.xml`, and `AGENTS.md` (if present).
2. Locate the relevant packages under
   `src/main/java/io/github/dhoondlayai/artifact/json/`
   (`streaming`, `model`, `query`, `convert`, `databind`, `reactive`, ...).
3. Read the concrete classes you will touch plus their neighbors and the
   matching tests under `src/test/...`.
4. Identify the hot path and the current behavior you must preserve.

## Phase 2 — Plan

- Write a short plan: goal, non-goals, the exact classes/methods to change,
  new `ParseOptions` fields (if any), API sketch, and success criteria.
- Break the work into phases that each end in a green build.
- Prefer changes that are internal to existing classes.

## Phase 3 — Implement

- Make the smallest change that satisfies the goal, in existing classes first.
- For performance work, favor: SWAR/branch-free scanning, byte-oriented parsing
  over char decoding, single-pass (no double parse), pre-sized collections,
  shared immutable singletons, and optional key interning.
- Keep allocations low on the happy path; avoid `substring`/exceptions per token.
- If you add a `ParseOptions` component, update `DEFAULT`, the compact
  constructor validation, all `with...` methods, and keep the old constructor
  signature as a delegating overload.

## Phase 4 — Verify

- Compile: `.\mvnw.cmd -B compile` (Windows) or `./mvnw -B compile`.
- Run the full suite: `.\mvnw.cmd -B test`. All tests must pass.
- Add or extend tests for the new behavior (parser, streaming, options).
- For performance claims, extend `bench/JsonBenchmark.java` and note how to run it.

## Phase 5 — Document

- Update the affected pages under `docs/` (e.g. `parsing.md`, `streaming.md`,
  `benchmarks.md`) and the `README.md` capability/benchmark tables.
- Keep examples compilable and consistent with the real API.

## Phase 6 — Commit and open a PR

Only if the user asked for it:

1. Inspect state: `git status`, `git diff`, `git log --oneline -10`.
2. Stage only intended files (never secrets). Write a concise commit message in
   the repo style.
3. Push the branch and open a PR with `gh pr create` summarizing the change,
   tests run, and docs updated.
4. **Stop at PR creation. Do not merge.** Merging needs separate explicit
   permission from the user.

## Definition of done

- Code compiles, full test suite is green.
- Public API preserved (or breaking change explicitly approved).
- Docs and README updated.
- A PR exists (if requested), left unmerged.