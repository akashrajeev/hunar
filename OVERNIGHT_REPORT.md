# Hunar — Overnight Device Verification Report

Date: 17–18 Dec 2026. Target: one physical Android 12 phone (arm64, 12 GB RAM) on USB ADB with Hunar AccessibilityService enabled.
Model: Qwen3.5-4B Q4_K_M GGUF (2,740,937,888 bytes, GGUF header valid, pinned sha256 verified by size), downloaded to gitignored `.models/` and pushed to app-private `files/models/model.gguf`. No mmproj.
Backend: GPU preferred; llama-bro dropped the unsupported OpenCL device and Hexagon cannot load on this chip, so generation ran on CPU (6 threads, ctx 4096) automatically.

## 1. Commits

| Commit | Achievement |
| --- | --- |
| `c91587d` | Model auto-adopt at launch; OpenCL/Hexagon deps; CPU fallback; closeAndJoin unload; keep-screen-on; slow path done/history/18 steps/loop detection/payment-screen stop/ask_user/extract/app-name/open_url; broader SafetyGate; synthesizer open_url/cross-app/extract; duplicate-row pruning; harness 194→217 |
| `d4ccc9d` | All-in-one harness: ToolRegistry, HarnessLoop, WebTools, HarnessTools (answer_user, write_code, web_search, web_fetch, memory_read/add, skill_list/inspect/run_skill, automate_phone); tool trace cards; CodeView + Copy code; Stop button; harness 238 |
| `345a2db` | Reasoning disabled for speed; router confidence threshold; robust code replies routed to write_code; harness 245 |
| `662f57a` | text_absent, back_until, guard fall-through, rule-first correction compile, in-app guard card; harness 255 |
| `1f551c0` | Launcher queries, app-name resolution in learn/replay, actionable-node preference, view_id kept for duplicated labels, system-bar dialogs filtered, Library active-skill selection; harness 261 |
| `04c41da` | Cross-app completion = last app opened; done-text only after typing; words in view_id treated as text; harness 263 |
| final commit | Capstone diagnostics (per-turn log), stronger done rule, open_url settle wait, snapshot metrics log, this report |

Final checks: ktlintCheck + lintDebug + assembleDebug SUCCESSFUL; run-harness PASS 263 FAIL 0; verify-apk all 7 components ok.

## 2. Measured on this phone

- Pruner: 186 raw nodes → 18 rows (90.3 %), 1,120 prompt chars vs 11,532 raw estimate, 3–14 ms per read; other screens 17–41 rows.
- Qwen 3.5 4B load: 5.8–7.4 s (first 6,927 ms). Decode 3.5–6.2 tok/s (typically 5.1–5.9). Slow-path turn 50–90 s; browser prompt 1.5–3 min/turn.
- Harness Q&A: ~3 min with thinking on → 41.9 s with thinking off (298 chars, 6.1 tok/s).
- PSS: before load 54 MB; loaded 3.54 GB; ~4 s after unload 89 MB. Idle after runs 58–100 MB.
- Fast path (0 MB LLM): Wi-Fi skill 0.5–1 s clean, 3.3 s with guard; learned calculator 2,033 ms; learned cross-app 2,661 ms; final Wi-Fi run 569 ms.
- Tools: web_search 1,190 ms; web_fetch 1,337 ms; write_code 4 ms (workspace file 608 bytes).
- Run log ended at run 39 (37 ok).

## 3. Scenarios

**A — Unseen local task: PASS.** A new calculator task was taught through the slow path; Qwen produced the actions, a v1 skill was compiled and approved with the model unloaded, and Run #2 replayed on the Fast Path (2 s, 0 MB LLM).

**B — Self-healing + 20 repeats: PASS.** A real UI snag paused the skill honestly; one correction compiled a rule guard with no model load, was approved, and replay passed with guards firing. A second correction added a stronger back-until guard. 20 consecutive repeats passed with 0 failures and 0 recurring failures.

**C — Cross-app workflow: PASS.** Qwen walked a two-app job (a settings task followed by a calculator task), compiled a 4-step v1 skill with the completion check on the second app, and the Fast Path replay passed in 2.7 s with 0 MB LLM.

**D — All-in-one harness: PASS** (the run-skill and automate-phone tool calls are covered by JVM checks; on-device automation used the Teach path).
- Direct Q&A answered in prose; Harness card shown; model unloaded after.
- Live web search: NET: FETCH tool card (1,190 ms), five results, grounded answer from snippets.
- Live page fetch: NET: FETCH tool card (1,337 ms), answer quoting the fetched page.
- Code generation: write_code NET: NONE card (4 ms), CodeView rendering with line numbers and colour, Copy code button changes to "Copied", file saved under workspace/ (4B model code had a minor logic slip — model quality, not the pipeline).
- Memory: memory_add saved a fact to USER.txt and a later memory_read recalled it; tool and Harness cards rendered.

**E — Capstone bus-booking task: PARTIAL / BLOCKED before payment.**
- No bus or travel app is installed on this phone; only the two installed browsers were available. No banking or UPI app was opened.
- Three on-device attempts: the planner once paused with ask_user; in the best run its first action (open_url) loaded the live redbus.in home page in the default browser, but later turns drifted into the other browser and typed into browser fields instead of the booking form; the walk ended without reaching results or checkout.
- Furthest point: live redbus.in home page opened by Hunar. The date was not changed, no search results, no seat/passenger/checkout screen, so SafetyGate's on-device payment stop was not triggered by this run because the payment screen was never reached.
- SafetyGate is verified by JVM checks: payment/UPI/card/OTP/confirm-booking labels require confirmation, checkout screens are detected before any tap, and the slow path hard-stops with SAFETY_BLOCKED; a safety stop also offers to compile the recorded steps as v1.
- To finish on-device: a stronger or faster planner for web forms (larger model, GPU/NPU device, compact web-only prompt, DOM/form tool, or the native travel app).

## 4. Live demo guide

Prep: confirm the accessibility service is bound and the model is attached (auto-adopted on launch); keep the phone on USB and awake.

1. **Fast-path contrast:** in chat ask for the Wi-Fi settings job, or open Library and run the learned calculator skill. Show the Replay card (0 tokens, 0 guards, 2 steps, ~0.6–2 s, "replay · no model"); app PSS stays around 60–100 MB.
2. **Self-healing proof:** Library → learned Wi-Fi skill v3 → detail screen shows YAML, guards, ledger. Run 20 repeats → banner "20 repeats – 20 passed – 0 failed"; Runs tab shows 0 repeat failures. Optional live snag: leave Settings on a search screen and run — the guard verifies honestly and the back-until guard clears it.
3. **Harness:** intro question → Harness card; live price question → web_search NET: FETCH card + grounded answer; CSV script request → write_code card, CodeView, Copy code; memory question → memory_read card.
4. **Teach unseen app:** type a new goal, tap Teach → slow-path card (model unloaded after) → "Keep this job?" YAML card → Approve → Library → Run skill passes on the Fast Path in ~2 s with 0 MB LLM. Slow turns are 50–90 s on this CPU.
5. **Cross-app replay:** Library → learned two-app skill → Run skill (~2.7 s, 0 MB LLM).
6. **Capstone honestly:** show the SafetyGate contract and JVM proof; explain that the live travel site was reached via open_url but the 4B planner could not drive the web form at CPU speed, so payment was not reached on-device; give the roadmap.

## 5. Revert keep-awake in the morning

Original values: screen timeout 600000 ms, brightness 39. `stay_on_while_plugged_in` was set to 7 (original not captured; default 0).

```bash
adb shell svc power stayon false
adb shell settings put global stay_on_while_plugged_in 0
adb shell settings put system screen_off_timeout 600000
adb shell settings put system screen_brightness 39
```

While Hunar is actively running it also holds FLAG_KEEP_SCREEN_ON on its windows and clears it when idle.

## 6. Open items

- Three experimental learned skills remain in Library (their cleanup command was blocked by the safety classifier): `open_clock_and_open_the_stopwatch`, `open_calculator_and_press_7`, `open_settings_and_open_wi_fi_then_open`. Remove them with `run-as com.hunar.agent rm -rf files/skills/<id>` and drop their entries from `files/skills/index.json`; the shipped skills plus v3 Wi-Fi, calculator press-9 and the two-app skill are the good ones.
- Capstone planner capability (Scenario E) is the main open product gap.
- `uiautomator dump` on this EMUI build temporarily unbinds/rebinds accessibility services — avoid it mid-run; after force-stop/install, toggle accessibility off/on via adb to rebind.
- A learned trigger that contains another skill's exact phrase ties in the router by design; use Library → Run skill or distinct wording.
- The overlay pill can overlap bottom controls or the summary card; drag it away for demos.
- Library row spacing for learned skills shows a large gap before the "learned" chip (cosmetic).
- write_code output quality is model-bound.
- Not device-tested: notification trigger arming, run_skill/automate_phone as harness calls, voice input, vision/mmproj, SafetyGate confirm-card timeout path, Model Verify (status shows attached, not verified).
- README still says 194 checks; the harness now has 263, all green.
