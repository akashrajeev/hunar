# Live redBus travel workflow verification

## Recorded result

The final physical-device run on December 20, 2026 used the installed redBus Android app on a Huawei ADY-LX9 running Android 12. The journey request was an AC sleeper from Bengaluru to Hyderabad on December 21, with a maximum fare of ₹1,800.

| Measurement | Observed result |
| --- | --- |
| Local Qwen trip planning | 21.8 seconds |
| Live inventory after AC and sleeper filters | 273 departures |
| Selected berth | ₹900 |
| Final redBus payment-page amount | ₹945.00 |
| Workflow execution after planning | 33.0 seconds |
| Recorded phone actions | 38 |
| Terminal state | Payment options displayed |

After the initial request and explicit saved-passenger consent, Hunar performed the route entry, date selection, live filtering and sorting, bus selection, visual berth selection, boarding and dropping selection, saved passenger review, optional add-on declines and checkout handoff. The final screen offered Google Pay and UPI. The runner stopped without selecting a payment method. The selected berth was subsequently cleared through the redBus UI.

The demonstration video contains footage from this successful run. Waiting time is shortened, seat selection is slowed for readability, and personal passenger/contact information and wallet balance are hidden. The execution receipt is the in-app result of the same run.

## Implementation

- The native Android UI uses the existing orange and navy palette with unified navigation for the assistant, skills, activity and model.
- Local Qwen parses the requested route and fare, then releases the model. The redBus runner uses bounded accessibility selectors and a verified sequence of application screens.
- On an identified seat-map screen, an Android accessibility screenshot is processed in memory to detect a green sleeper outline. A filled green sleeper can also verify a selection restored by redBus.
- The runner requires an approved saved passenger match and verifies the fare and payment-page amount against the budget. It recognizes optional checkout confirmation sheets and handles delayed payment-page loading.

## Verification and limitations

`assembleDebug` and `lintDebug` completed successfully. The desktop JVM harness returned **281 PASS, 0 FAIL**.

Earlier device runs uncovered redBus seat-map and checkout loading delays, expired or failed tentative reservations, and restored seat selections. Those cases led to bounded waiting, retry of unavailable seat maps, verification of existing selections, and explicit pause messages. One earlier Bengaluru-to-Hyderabad run reached payment options after the initial timeout. The final run completed within the updated verification window and recorded success.

This travel workflow targets the installed redBus Android app, today or tomorrow, one AC sleeper berth and an existing saved passenger. Its inventory, availability, optional prompts and payment-page load times are determined by redBus. The general teach-and-replay engine and Order Desk remain available elsewhere in Hunar.
