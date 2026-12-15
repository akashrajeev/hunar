# Hunar - the full build plan

This is what we are building, in full, and the order it lands in. It is written against the design notes
for this build and against the code as it exists in this repository. Where
the two disagree, the code section says so.

---

## 1. The product in one line

An Android agent that is allowed to fail once, learns from the one correction you give it, and then
replays the job locally with no model and no tokens. A step that fetches still uses the network;
nothing is uploaded.

## 2. The core loop

```
        job
         |
         v
   [ deterministic attempt ]  ----------------- passing ----------------> done, 0 tokens
         |
      something is not what we expected
         |
         v
   [ stop with a typed failure + a plain sentence ]
         |
      one correction (voice or text)
         |
         v
   [ compile a guard ]
        |            \
   rule compiler    bounded model call (5 actions max, JSON only)
        \            /
         v          v
     [ validate ] -- invalid --> reject, keep v(N), say why
         |
      one-tap approval
         |
         v
   [ skill becomes v(N+1), SHA-256 appended to the ledger ]
         |
         v
   [ replay: the same path now fires the guard and passes, 0 tokens ]
```

Four properties make this different from a macro recorder:

1. **The failure is typed.** `keyboard_occluded`, `modal_blocking`, `ambiguous_match`,
   `element_missing`, `guard_failed`, `completion_failed`. A type is what makes a guard targetable.
2. **The correction is compiled, not recorded.** A guard is `when <condition> then <actions>`, so it
   fires on the condition, not on a replay of yesterday's pixels.
3. **The patch is validated before it can be approved**, and again before it can be committed. A
   model that returns a plausible but invalid patch changes nothing.
4. **The fast path is model-free by construction**, not by promise: the interpreter has no reference
   to an engine, and the engine is unloaded before the next run starts.

## 3. Memory: facts and skills are different things

| Store | Holds | Written by | Size |
| --- | --- | --- | --- |
| `USER.txt` | Frozen facts about the person: preferences, phrasing, "always confirm before sending" | The user, through the app | ~2k characters, hard cap |
| `DEVICE.txt` | Frozen facts about the phone: package names, versionCodes seen, screen quirks | The app, from `PackageManager` and completed runs | small, appended |
| `skills/<id>/current.yaml` | The live skill, with its guards | Approval only | one file per skill |
| `skills/<id>/vN.yaml` | Immutable snapshot of every approved version | Approval only | grows by one file per fix |
| `skills/<id>/skill_ledger.jsonl` | Append-only: what changed, why, SHA-256 | Approval only | append-only |
| run log (SQLite + FTS5) | Every run: path, ok, failure kind, guards fired, latency, tokens | The runner | prunable |

The split matters. **Facts** are things a person told us; they are read into prompts and never
rewritten by a model. **Skills** are procedures that must be reproducible and auditable; they are
versioned text with hashes. **Logs** are evidence; they are the only place run history lives, and
they are searchable so a person can ask "when did this last fail".

## 4. Network is a per-step property, not a mode

Every step declares `net: none | fetch | send`.

- `none` is the default and covers everything the runner does on screen.
- `fetch` is a read that needs a connection (an API, a lookup).
- `send` is anything that leaves the phone or commits something (a message, a form submit, a payment).

Consequences, by design:

- A skill whose steps are all `none` is provably offline, and the app can say so.
- The overlay shows a network badge for the step that is running, so "is this using the internet" is
  answered by looking, not by trusting.
- Any `send` step also trips the safety gate and needs an explicit confirm, even on a guarded replay.
- The product claim is therefore precise: **on-device first, offline by default, network only where a
  step says so.** Not "no network ever".

## 5. The honest bound on "never again"

"Never again" is a claim about one recorded failure, on one app version, on one device. It is not a
promise that the app will never fail.

What it does mean:

- The exact failure that was recorded - the same condition, the same step - does not recur. The guard
  fires on the condition, and the run log counts recurrences, so the claim is measurable rather than
  rhetorical.
- Across 20 consecutive runs of a guarded skill, a recurrence of the recorded failure is a defect.
  A *new* failure is not: it is the next thing to fix.

What it does not mean:

- It does not survive an app update that changes the layout in a new way. `Staleness` compares the
  target app's versionCode against the version the skill was tested on and warns, and blocks when the
  installed version is older than the tested one.
- It does not cover conditions nobody recorded. Two matching elements on a different screen is a
  different failure.
- It does not make the model unnecessary forever: the model is what compiles the *next* guard.

The metric that keeps us honest is the recurring-error rate, not the pass rate. A skill that passes
19 of 20 runs but repeats the recorded failure once is worse than a skill that stops honestly.

## 6. Staged build plan

Mapped to the blueprint's own stages. Stage dates are the blueprint's; what lands in each is what the
code actually has or needs.

### Stage 1 - Hands and brain (Dec 16-17)

- AccessibilityService screen read: active window plus every window including the IME. **Built.**
- UI tree pruner with occlusion marking and the numbered prompt format. **Built.**
- Deterministic interpreter with typed failures. **Built.**
- Bounded slow-path planner: one JSON action per turn, 5 actions maximum, stops on ambiguity. **Built,
  with no real model behind it until Stage 2's engine work.**
- Safety gate on send / pay / delete. **Built.**

### Stage 2 - The guard loop (Dec 18-19)

- Correction capture: voice and text. **Built** (text path complete; speech is wired through the
  platform recognizer).
- Guard patch compiler: deterministic rules plus a validated model patch. **Built.**
- One-tap approval card with the YAML diff. **Built.**
- Fast-path replay with the guard, and rollback on a failed guard. **Built.**
- Real model behind the slow path: llama-bro, model screen, mmproj for vision. **Built and linked;
  needs a device run to be called working.**

### Stage 3 - Proof and video (Dec 20)

- Two real apps end to end. **One and a half:** the note skill from the blueprint and a Settings skill
  with text selectors. The Settings path has not been run on a device.
- 20-repeat recurrence check. **Harness-level only** (the repeat loop and the metric exist and are
  tested on the JVM); no device run yet.
- Unedited demo video. **Not built here** - that is a capture job once the device run is green.

### Stage 4 - Cross-app and memory (Dec 26, hours 0-18)

- NotificationListener trigger firing a run. **Built** (a notification from the configured package
  starts the mapped skill). Needs device verification.
- Two-app chained skills. **Not built.** The skill format has no handoff step yet; this is the next
  real feature.
- Room FTS5 run-log search. **Built as SQLite + FTS5 with a LIKE fallback** - same capability, no Room
  dependency, because Room needs an annotation processor and this build has no Kotlin compiler in the
  loop for it.
- versionCode staleness check. **Built**, with warn and block modes.

### Stage 5 - Benchmark and pitch (Dec 27, hours 18-30)

- 12-job / 4-app benchmark suite. **Not built.** Needs the device, the apps and a harness that runs
  each job N times and reports the three metrics.
- Thermal and battery measurement. **Not built.** The blueprint's HackTracker numbers are the ones to
  measure, not to assume.
- Live jury demo. **Blocked on the device run.**

## 7. What we are deliberately not building

- **A screenshot + vision-language-model loop as the primary perception path.** The pruned
  accessibility tree is cheaper, exposes viewIds and editability, and does not send the screen
  anywhere. Vision is a fallback for images the user attaches, not the way the agent sees.
- **A cloud agent.** The whole point is that the slow path can run with the radio off.
- **A general natural-language automation tool.** The correction is bounded to one step's condition
  and actions, because an unbounded edit is not reviewable in one tap.
- **Root, Xposed, or accessibility hacks outside the public API.** Policy and trust both rule it out.

## 8. Risks, and what we do about each

| Risk | What we do |
| --- | --- |
| The model's patch is plausible but wrong | Validate against the schema; reject with a sentence; the skill stays at v(N) |
| The native engine fails on a specific phone | Report one plain sentence, keep the deterministic path working, log the failure as an engine failure not a skill failure |
| An app update moves a control | Version-code staleness warning; selectors resolve id then text then description then role, so text survives many updates |
| The keyboard covers the target | The pruner marks occlusion and the guard's first action is to clear the IME, verified by the IME being gone |
| A guard fires but the step still fails | Guard rows are written after verification and say "verify failed"; a guard that fired is never followed by the same step stopping (this was a real bug, fixed and now covered by a check) |
| The user cannot tell what it is doing | Every run is a trace in the thread: screen read, action, guard, pause, commit; the overlay shows the state; the run log keeps the evidence |

## 9. Definition of done for the prototype

1. Two apps, two skills, one of them guarded after a real correction.
2. 20 consecutive runs of a guarded skill with zero recurrences of the recorded failure, on a device,
   with the run log as evidence.
3. The fast path measured with the model unloaded: 0 tokens, 0 network calls, and a latency number
   that comes from the device rather than from a slide.
4. The slow path measured once: time to first guard, tokens, peak memory.
5. A 90-second unedited capture of 1, 2 and 3.

Until item 1 has run on a phone, nothing in this repository is device-verified.
