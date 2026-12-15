# Deck renders

These scripts draw the illustrative screens used in the pitch deck. They are not screenshots: no
device ran the app to produce them. Each output carries that statement on the image itself.

They exist so the images are reproducible and reviewable rather than hand-made once. Every string,
colour and dimension is taken from the app: the palette is `Tokens`, the copy is the copy in
`ChatActivity`, `Agent`, `OverlayController` and `EngineStatus`, the skill rows come from
`ShippedSkills`, and the two numbers that could have been invented were printed out of the code
instead:

- `648 chars to the model` is `SlowPathAgent.buildPrompt(...).length()` on the harness screen.
- the guard diff is `Diff.lines(v1Yaml, v2Yaml)` after `HeuristicCompiler.compile(...)`.

Run one screen:

```
python3 deck/s1.py      # writes /downloads/deck-1-entry.png
python3 deck/sheet.py   # the four-up slide sheet, needs the four screens rendered first
```

Requires Pillow and DejaVu fonts. Nothing here ships in the APK.
