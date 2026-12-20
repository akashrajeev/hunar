# Hunar

[![Android CI](https://github.com/akashrajeev/hunar/actions/workflows/android.yml/badge.svg)](https://github.com/akashrajeev/hunar/actions/workflows/android.yml)

An on-device automation agent for Android that treats its first failure as input.

You tell it a job. It tries. When something on screen is not what it expected, it stops rather than
guessing, asks you once, and compiles your answer into a guard inside a plain-text skill file. From
then on the job replays with no model loaded and no tokens spent. Steps that fetch still use the
network; nothing is uploaded.

Built for the iQOO Builders Cup, Productivity track. Zero root, Android 12+, public APIs only.

## Live travel booking

Hunar's travel workflow searches the installed redBus Android app for a one-way AC sleeper journey.
Describe the route, date and maximum fare in plain language. The attached local Qwen model can
convert the request into a reviewable plan. The bounded runner then reads the live accessibility
tree, filters the actual departures, detects a green available sleeper berth from the on-device
seat map, and selects boarding and dropping stops.

Opening checkout requires an explicit opt-in and a matching saved passenger profile. Hunar verifies
the selected berth and the checkout amount against the fare limit, declines optional extras, and
ends at the payment options. If availability, passenger data, the app interface or the booking
server prevents verification, it pauses with a readable execution trace. Screenshots for seat
selection are processed in memory on the phone. The current travel runner supports today or
tomorrow in redBus, and one passenger already saved in redBus.

See [TRAVEL_DEVICE_REPORT.md](TRAVEL_DEVICE_REPORT.md) for the successful physical-device run and
its measured execution time, fare and terminal state.

## Order Desk

For a small business that receives orders through messages, Hunar now turns a pasted or shared
customer message into a reviewed order record, a delivery event draft in Android Calendar, and a
reply draft. The user can invoke the Order Desk from Hunar's home screen or Android's text share menu.

1. Paste a message, or try one of the labeled fictional orders. Process it using the attached local model.
2. Review the five extracted fields (customer, quantity, product, total and delivery date). Approve
   and save with **Remember this format** enabled. Hunar compiles the literal structure into a
   parameterized format, stores it in a local SQLite database, and unloads the model.
3. Process a different message of the same format. The deterministic matcher binds the new values
   without inference. Review and save it. Open its calendar draft or use the generated reply.
4. Process a message with a different structure. Hunar pauses. Enter the fields or use the local
   model, approve the new format, and repeat with another message of that format.
5. The Order Book shows saved records, total order value, model-free replays and learned formats.

Orders and formats are app-private. Duplicate source messages return the existing order, and invalid
amounts or dates require correction. The calendar and reply are drafts that the user reviews in the
destination app. Model-free parsing is limited to approved message formats. Order Desk uses native
Android intents for cross-app handoff and works without Accessibility Service permission.

See [ORDER_DESK_DEVICE_REPORT.md](ORDER_DESK_DEVICE_REPORT.md) for the recorded flagship workflow
and [OVERNIGHT_REPORT.md](OVERNIGHT_REPORT.md) for the earlier device verification. The JVM harness
includes 281 checks, including Order Desk format learning, variable data replay, trip plan validation
and visual seat detection.

---

## 1. The problem, in one paragraph

Repetitive phone work across several apps - copying an order number into a sheet, filing a status
update, filling the same form twice a day - is where assistive tech and automation both fail today.
Cloud agents need a connection and hand your screen to someone else's server. On-device scripting
tools are precise but brittle, and they break silently the first time an app moves a button. A person
with a tremor pays for that in mis-taps; anyone else pays for it in time. Hunar's bet is that the
*first* run is allowed to be slow and smart, and every run after it should be fast, local and dumb -
and that the correction a person gives once is the most valuable data in the system.

## 2. What is in this repository

```
app/src/main/java/com/hunar/agent/core/      pure logic, no Android imports, JVM-tested
app/src/main/java/com/hunar/agent/android/   Android layer: service, overlay, screens, storage, engine
jvmtest/Harness.java                         281 checks over the core, runs on a desktop JVM
tools/build.sh                               the build (Gradle)
tools/verify-apk.sh                          fails if any component named in the manifest is absent from the dex
tools/sdk-setup.sh                           SDK packages the build needs
mockups/                                     the screen directions explored before the build
PLAN.md                                      what is being built in full, and in what order
```

## 3. The core loop

1. **Attempt.** The deterministic interpreter runs the skill: a list of steps, each with a selector,
   an action, and a pre/post condition. Selectors resolve id first, then text, then content
   description, then role. Nothing is hardcoded to one app's resource ids.
2. **Stop honestly.** If a wait times out, two elements match, or the completion check fails, the run
   stops with a typed failure (`keyboard_occluded`, `modal_blocking`, `ambiguous_match`,
   `element_missing`, ...) and a sentence a person can read. No raw exception ever reaches the screen.
3. **One correction.** You say or type the fix ("hide the keyboard, dismiss the popup, then type").
4. **Compile.** Either a deterministic rule compiler reads those words, or a bounded model call
   returns a JSON guard patch. Both go through the same validator; a patch that does not validate is
   rejected, not applied.
5. **Approve.** The staged patch is shown as YAML with a one-tap approval. Nothing is written until
   you approve. On approval the skill becomes `v<N+1>` and a SHA-256 line is appended to the ledger.
6. **Replay.** The next run takes the same path as before, hits the recorded condition, fires the
   guard, and passes. No model is loaded at any point in this path.

The correction compiler calls the model when the deterministic rules cannot read the correction.
The resulting guard is bounded to 5 actions. Compiled runs use the deterministic interpreter.

A job on an app that has no skill at all is the case this build is reaching for. `SlowPathAgent` can
walk the app once, and every action it takes is written down in the shape a skill needs: the words on
the thing it used, never a resource id it was told in advance. `SkillSynthesizer` turns that trace
into a skill file, with typed values becoming slots that carry what they saw as their default. The
next run is the deterministic runner with no model. Both pieces are covered by the JVM checks, and
Teach in the chat header is what calls them: it walks the app in front, shows the walk as a run, and
stages the result for one tap.

## 4. Architecture as built

**Screen perception.** `HunarAccessibilityService` reads `getRootInActiveWindow()` plus every window
from `getWindows()`, including the IME window, so the keyboard's rectangle is known. `UiTreePruner`
drops unlabelled containers, keeps rows that can be addressed, and marks rows under the keyboard as
`[OCCLUDED_BY_IME]`. The pruned tree is the compact numbered format the design notes call 3.3C, not a screenshot.

**Runner.** `Interpreter` executes steps with per-step pre-conditions, post-conditions and timeouts.
It waits on accessibility events. Bounded to 18 steps.

**Safety gate.** `SafetyGate` blocks any step whose action or label reads as send, pay, order, submit,
delete, share or checkout until a blocking confirm is answered. Declining stops the run and writes it
to the ledger.

**Skill storage.** `SkillRepo` keeps versioned YAML on disk: `current.yaml`, `vN.yaml` snapshots,
`pending.yaml` for a staged patch, `index.json` for level-0 headers, and `skill_ledger.jsonl` with a
SHA-256 per commit. A patch is validated by `PatchValidator` before it can be staged and again before
it is committed.

**Memory.** Two bounded files, `USER.txt` and `DEVICE.txt`, hold frozen facts (the user's preferences,
the phone's package versions). They are read into prompts; they are never rewritten by the model.
Run history is a SQLite table with an FTS5 index and a LIKE fallback for builds without FTS5.

**Overlay.** `OverlayController` draws four states on `TYPE_ACCESSIBILITY_OVERLAY` with
`FLAG_NOT_FOCUSABLE` and `FLAG_NOT_TOUCH_MODAL`; focus is granted only while a text field is in use. A
draggable 48dp pill docks to the edge and remembers where it was. The correction card docks to the
half of the screen the target field is not in, so it never covers what it is asking about.

**Engine.** The model this app runs is a **GGUF file, executed by llama.cpp** through
`LlamaBroEngine` (llama-bro 2.4.0-alpha, llama.cpp b13151, linked into the APK). There is no LiteRT
engine in this build: `LiteRtLmEngineSlot` is a slot that throws with the reason, and no `.litertlm`
file is loaded anywhere. `InferenceEngine` is the only seam between the runner and a model, and the
other two adapters are `LlamaCppHttpEngine` (speaks to a `llama-server` you run yourself) and
`StubEngine` (no model, the planner always stops). Weights are loaded only for the slow path and
closed in a `finally` the moment a guard is compiled.

**Model screen.** Attach a `.gguf` through the system picker (copied into app-private storage), or
let the app fetch it from the one source the build is pinned to. The pin is a repository, a file name,
a byte count and a sha256, in `ModelSpec`; Q4_0 is the default at 2.41 GB and Q4_K_M the alternative
at 2.55 GB, and the button carries the size before anything starts. The download resumes with a Range
request, a Stop stops it, and a file that arrives at the wrong byte count or the wrong hash is
deleted rather than loaded, so a partial file cannot reach the loader. Size, architecture and quant
are read from the file header, never the filename. Backend (NPU / GPU / CPU), context size and threads are choices, with a
fit estimate against real free memory and a warning when a K-quant would fall back to the CPU on the
NPU. One status line, always one of: not attached, attached but unverified, verified, loaded, failed
with a plain reason.

## 5. Build

```
export ANDROID_HOME=/path/to/android-sdk     # platform 37.0 and build-tools 37.0.0
export JAVA_HOME=/path/to/jdk17
tools/build.sh                                # -> app/build/outputs/apk/debug/app-debug.apk
tools/verify-apk.sh                           # every manifest component exists in the dex
```

Gradle is the build: llama-bro is a Maven dependency and cannot be linked by a bare javac pass.

| Component | Version |
| --- | --- |
| llama-bro | 2.4.0-alpha (`io.github.whyisitworking:llamabro-bom`) |
| llama.cpp inside it | b13151 |
| Android Gradle Plugin | 8.13.2 |
| Kotlin | 2.3.21 |
| Gradle | 8.13 |
| compileSdk | 37.0 (`compileSdkMinor = 0`) |
| minSdk / targetSdk | 31 / 34 |
| ABI | arm64-v8a |

llama-bro's AAR metadata requires compiling against API 37 or newer, which is why compileSdk is 37.
`tools/sdk-setup.sh` fetches those SDK packages, since the command-line tools in a plain image are too
old to list them.

The JVM harness needs no Android SDK:

```
javac -d /tmp/jvmout -cp $(find ~/.gradle -name 'snakeyaml-2.2.jar' | head -1) \
  $(find app/src/main/java/com/hunar/agent/core -name '*.java') jvmtest/Harness.java
java -cp /tmp/jvmout:<that jar> com.hunar.agent.jvmtest.Harness
```

## 6. Install and first run

1. Install `hunar-debug.apk`. It is a debug build, so Android warns about an unknown source.
2. Open Hunar. Settings, Accessibility, turn Hunar on. Without it the agent cannot see the screen.
3. Tap **Model** in the header. Either tap the pinned download (Qwen3.5 4B Q4_0, 2.41 GB, the one with
   a native Hexagon kernel; Q4_K_M at 2.55 GB is the alternative and runs on the CPU) or attach your
   own `.gguf`. Attach an `mmproj` too if you want images read. Press **Verify the model**.
4. Back in the thread, run a skill. Two are seeded: a note-taking skill from the blueprint example,
   and one that opens Settings and Battery Saver.

## 7. What works today

- Accessibility screen read with IME bounds, dialog windows merged.
- Pruner with occlusion marking and the numbered prompt format.
- Deterministic runner: steps, guards, waits, completion checks, ambiguity stop.
- Routing by the words a skill declares. A tie or a sentence that fits nothing is said out loud
  instead of guessed, and the sentence names the phrasing it does know.
- Teach: walks whatever app is in front once with the model, records what worked, and stages the new
  skill for one tap on the same card a guard uses.
- Recording a run on an unseen app and writing it back as a skill with slots, covered in the harness
  and demonstrated on a physical phone with Calculator and a two-app Settings-to-Calculator routine.
- Guard compile two ways (deterministic rules, validated model patch), one-tap approval, versioned
  YAML, append-only ledger with hashes.
- Safety gate on send / pay / delete class actions.
- Overlay with four states, docking, drag, keyguard suspend.
- Run log with FTS5, metrics screen, thread trace.
- Model screen: attach, a pinned in-app download with resume, a byte-count and sha256 check before
  the file is offered to the loader, header parse, fit estimate, status line.
- llama-bro adapter compiled, linked and used for local Qwen inference on a physical phone.
- Order Desk learning from AI or user-reviewed fields, model-free replay of changing order values,
  duplicate protection, local order book, and native Calendar handoff. The device demo recorded
  5 fictional orders, 2 learned formats and 3 model-free replays with 2–6 ms field binding.

## 8. What does not work yet, stated plainly

- **Final hardware profiling remains.** Local inference and the Android automation layer have run
  on a physical Android 12 phone. Actual GPU/NPU acceleration and iQOO 16 performance remain
  to be measured. Image input with the multimodal encoder still needs device verification.
- **LiteRT-LM is a slot.** There is no off-the-shelf `.litertlm` build of Qwen 3.5 4B; converting one
  is its own project.
- **The loopback adapter needs you** to run `llama-server` yourself.
- **Notification triggers only arm a job.** When a notification arrives from a package a skill names,
  the app says that job is ready and waits; it never starts a tap sequence on its own. None of that
  path has run on a device either.
- **25 skills ship as definitions**, 24 in the shipped library plus the seeded Keep demo. The
  fixture suite covers all 24, and selected Settings and Calculator flows have device evidence.
  Broader app coverage and a multi-device benchmark suite remain open.
- **Complex unfamiliar UI tasks** still need stronger planning and recovery. The live travel-site
  experiment reached the homepage but did not complete the booking flow.
- **Order Desk format coverage** is limited to approved message structures with five validated
  inputs. The user reviews new formats and calendar or reply drafts before committing them.

A note on this build: the first installable APKs declared their components as `.ChatActivity` and
`.HunarApp` in the manifest, which Android resolves against the manifest package (`com.hunar.agent`)
rather than the Java package (`com.hunar.agent.android`). The app could not instantiate its own
Application class, so it crashed on launch before drawing anything. Fixed in this build, and
`tools/verify-apk.sh` now fails the build if any manifest component is missing from the dex.

## 9. The model, and what it costs

- Qwen 3.5 4B is a hybrid qwen35 model: it needs llama.cpp **b12292 or newer**. llama-bro 2.4.0-alpha
  ships **b13151**, which clears it. That is why the runtime is llama-bro and not a hand-rolled JNI
  binding to an older build.
- Quant choice is a hardware choice on this chip family: Q4_0, Q4_1, Q8_0 and MXFP4 have native
  Hexagon kernels; Q4_K_M and the other K-quants fall back to the CPU. The model screen says so.
- The engine is a singleton, loaded on demand for the slow path and closed the moment a guard is
  compiled. The fast path holds no weights at all: 0 MB of model, 0 tokens, 0 network calls.
- Token ceiling is 2,048 for a slow-path completion. The KV cache is the reason for the ceiling: it
  has to coexist with whatever app is in the foreground.

## 10. Known limits

- Accessibility Service API only: Hunar can drive what exposes itself to accessibility. Canvas-drawn
  or custom-rendered controls can be invisible to it, and then the run stops rather than guesses.
- One device, one user, one language of correction (English) today.
- "Never again" means "never again for the failure that was recorded, on this app version". A new
  popup, a new layout or an app update is a new failure, and `Staleness` warns when the target app's
  versionCode has moved since the skill was tested.
- Google Play's accessibility-services policy (effective 28 January 2026) shapes what can ship: the
  deterministic, user-approved replay path is the part that fits it.

## 11. Design decisions worth knowing

- One accent colour (burnt orange) for the primary action and the guard moment; everything else navy
  and a neutral ramp. Dark theme derives from a single token table, never inverted.
- Rows, not cards. 20dp cards, 18dp bubbles, 16dp buttons, fully rounded pills.
- Copy is conversational everywhere, including failures and empty states. "I stopped at the field I
  was about to use. The keyboard is covering it, so I did not tap through it."
- No fixed sleeps anywhere in the runner or the overlay. Waits are event-driven with timeouts.
