# Order Desk — device verification

20 December 2026. Physical Huawei ADY-LX9, Android 12, connected through USB debugging. All customer names, messages and monetary values below are fictional test data. The existing Qwen 3.5 4B GGUF ran through Hunar's local llama.cpp adapter.

| Check | Device result |
| --- | --- |
| Learn a previously unseen order format | Meera's five fields were extracted correctly. The first attempt took 46.9 s. The recorded take took 27.9 s, including model loading and unloading. Approval saved format v1. |
| Replay v1 with changed values | Arjun's order matched v1, extracted five fields in 3 ms with zero model calls, and saved a second record after approval. |
| Unexpected input | Sana's differently structured message paused before any database write. The user entered five fields and approved the new format v2. |
| Replay the correction | Dev's order matched v2 and extracted all five fields in 2 ms with zero model calls. |
| Real Android handoff | Huawei Calendar opened a new event titled Deliver order · Meera on 24 December at 9 AM. The draft also had the event duration and the calendar app's default reminder. The demo discarded the fictional calendar draft after verification. |
| Fresh custom input | A fifth message, supplied using Android ACTION_SEND and absent from the sample buttons, matched v1 after an APK update/restart. Nikhil, 17 linen tote bags, INR 6375 and 29 December were parsed in 6 ms with zero model calls. |
| Duplicate protection | Sending the same fifth message again returned order #5 with an already-saved status. |
| Persistence | The final visible order book showed 5 records, INR 17375 total fictional order value, 3 model-free replays and 2 approved formats. |
| App memory | Android `dumpsys meminfo` reported 85,522 KB total PSS while the order book was foregrounded after the model had unloaded. |

The millisecond measurements are message matching and field binding durations. They exclude the person's review, database commit and interaction with Calendar. The record, skill, calendar and reply operations use separate explicit user actions. Messages are processed locally and a new structure requires review. The model must be attached for AI-assisted learning; entry by demonstration and matching approved formats need no model.

Verification on the desktop: all 275 JVM checks passed. `:app:assembleDebug`, `:app:lintDebug` and `:app:ktlintCheck` succeeded. The final updated APK was installed over the existing app, retaining both learned formats and all saved orders.

The submission demo is an edited and narrated screen recording of the physical device, with waiting and manual entry shortened. The two original recordings are retained separately. No calendar event or customer message was committed in an external app.
