package com.hunar.agent.jvmtest;

import com.hunar.agent.core.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Off-device harness for the pure logic: pruner, YAML round-trip, guard compilation,
 * patch validation, the deterministic runner against a simulated Keep screen, metrics.
 * This is not a device test. It runs on a desktop JVM with fake screens.
 */
public final class Harness {
    static int pass, fail;
    static final StringBuilder log = new StringBuilder();

    public static void main(String[] args) throws Exception {
        testYamlRoundTrip();
        testPruner();
        testImeGuardLoop();
        testDialogGuardLoop();
        testAmbiguityStops();
        testSafetyGate();
        testHeuristicVariants();
        testMetrics();
        testSlowPathNoEngine();
        testDiff();
        testDock();
        testTraceSequence();
        testBinder();
        testKeyboardPlan();
        testPreflight();
        testSelfCorrect();
        testStaleness();
        testGgufHeader();
        testEngineStatus();
        testFit();
        testFastPathWithoutEngine();
        testShippedSkills();
        testShippedSkillsRun();
        testSettleCondition();
        testSynthesizeFromTrace();
        testRouter();
        testSkillPatch();
        testBookingPrimitives();
        testSlotAsk();
        testOvernightCore();
        testHarnessLoop();
        testBackUntil();
        testOrderRoutine();
        testTravelVision();
        System.out.println(log);
        System.out.println("PASS " + pass + "  FAIL " + fail);
        if (fail > 0) System.exit(1);
    }

    // ---------- helpers ----------
    static void testTravelVision(){
        TravelPlan plan=TravelPlan.fromJson("{\"from\":\"Bengaluru\",\"to\":\"Chennai\",\"day\":\"tomorrow\",\"budget\":1500}");
        check("travel: local plan validates route and budget",plan!=null&&plan.problem().isEmpty(),"invalid plan");
        check("travel: invalid budget is rejected",!new TravelPlan("Bengaluru","Chennai","tomorrow",-1).problem().isEmpty(),"budget was accepted");
        int w=600,h=800;int[] pixels=new int[w*h];java.util.Arrays.fill(pixels,0xffffffff);
        drawSeat(pixels,w,60,80,110,200,0xff008d2d);
        drawSeat(pixels,w,150,80,200,200,0xffe63f99);
        drawSeat(pixels,w,60,270,110,390,0xffdddddd);
        drawSeat(pixels,w,160,280,210,330,0xff008d2d);
        List<SeatMapVision.Seat> seats=SeatMapVision.availableSleeperSeats(pixels,w,h,10,10,310,700);
        eq("travel: only the green sleeper outline is selected",1,seats.size());
        if(!seats.isEmpty())check("travel: seat point is inside the detected rectangle",seats.get(0).cx()>60&&seats.get(0).cx()<110&&seats.get(0).cy()>80&&seats.get(0).cy()<200,"bad visual point");
        for(int y=80;y<=200;y++)for(int x=60;x<=110;x++)pixels[y*w+x]=0xff49a66d;
        eq("travel: filled sleeper is verified as already selected",1,SeatMapVision.selectedSleeperSeats(pixels,w,h,10,10,310,700).size());
        eq("travel: selected sleeper is not chosen again",0,SeatMapVision.availableSleeperSeats(pixels,w,h,10,10,310,700).size());
    }

    private static void drawSeat(int[] pixels,int width,int left,int top,int right,int bottom,int color){
        for(int y=top;y<=bottom;y++)for(int x=left;x<=right;x++)if(x<left+3||x>right-3||y<top+3||y>bottom-3)pixels[y*width+x]=color;
    }
    static void testOrderRoutine() {
        String first = "Order from Meera: 12 blue T-shirts. Total INR 4800. Delivery 24 Dec 2026.";
        OrderRoutine.Fields example = new OrderRoutine.Fields(Y.map("customer", "Meera", "quantity", "12",
                "item", "blue T-shirts", "amount", "4800", "due", "24 Dec 2026"));
        OrderRoutine.Template template = OrderRoutine.teach(first, example);
        check("orders: approved example compiles a reusable format", template != null, "could not teach");
        if (template == null) return;
        check("orders: format stores placeholders without customer values", !template.json().contains("Meera") && !template.json().contains("4800"), template.json());
        OrderRoutine.Template restored = OrderRoutine.Template.fromJson(template.json());
        OrderRoutine.Fields next = restored.match("Order from Arjun: 8 canvas bags. Total INR 3200. Delivery 26 Dec 2026.");
        check("orders: new message matches without the model", next != null, "could not match");
        if (next != null) {
            eq("orders: customer varies", "Arjun", next.get("customer"));
            eq("orders: quantity varies", "8", next.get("quantity"));
            eq("orders: amount varies", "3200", next.get("amount"));
            eq("orders: due date varies", "26 Dec 2026", next.dueLabel());
            check("orders: reply uses the current customer and product", next.reply().contains("Arjun") && next.reply().contains("canvas bags") && !next.reply().contains("Meera"), next.reply());
        }
        check("orders: different format pauses", restored.match("Customer: Sana | Delivery: 27 Dec 2026 | Items: 5 notebooks | Total: INR 750") == null, "unexpected match");
        check("orders: invalid delivery date pauses", restored.match("Order from Arjun: 8 canvas bags. Total INR 3200. Delivery 31 Feb 2026.") == null, "invalid date accepted");
        OrderRoutine.Fields correction = new OrderRoutine.Fields(Y.map("customer", "Sana", "quantity", "5", "item", "notebooks", "amount", "750", "due", "27 Dec 2026"));
        OrderRoutine.Template second = OrderRoutine.teach("Customer: Sana | Delivery: 27 Dec 2026 | Items: 5 notebooks | Total: INR 750", correction);
        check("orders: new format can be learned after correction", second != null, "could not teach corrected format");
        if (second != null) {
            OrderRoutine.Fields fourth = second.match("Customer: Dev | Delivery: 28 Dec 2026 | Items: 9 desk lamps | Total: INR 2250");
            check("orders: corrected format replays new values", fourth != null && fourth.get("customer").equals("Dev") && fourth.get("amount").equals("2250"), "replay incorrect");
        }
    }

    static void check(String name, boolean ok, String detail) {
        if (ok) { pass++; log.append("PASS  ").append(name).append('\n'); }
        else { fail++; log.append("FAIL  ").append(name).append("  <- ").append(detail).append('\n'); }
    }

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        check(name, ok, "want=" + want + " got=" + got);
    }

    /** A fake phone: Keep list, editor, soft keyboard that covers the note body, optional modal. */
    static final class FakeUi implements Interpreter.Ui {
        boolean appOpen, noteOpen, imeOpen;
        int imeTop = 1420;
        String title = "", body = "";
        String dialogTitle;
        boolean twoSaves;
        boolean imeOnType = true;

        public PruneResult snapshot() {
            PruneResult t = new PruneResult();
            t.pkg = appOpen ? "com.google.android.keep" : "com.android.launcher";
            t.imeOpen = imeOpen;
            t.imeTopY = imeOpen ? imeTop : 0;
            t.rawNodeCount = 214;
            t.rawCharCount = 214 * 62;
            if (dialogTitle != null && noteOpen) {
                addDialog(t, "TXT", "", dialogTitle, 40, 900, 1000, 1000);
                addDialog(t, "BTN", "", "Not now", 40, 1150, 400, 1240);
                addDialog(t, "BTN", "", "Sync now", 500, 1150, 1000, 1240);
                return t;
            }
            if (!appOpen) {
                add(t, "BTN", "", "Keep", "", 40, 400, 300, 600);
            } else if (!noteOpen) {
                add(t, "BTN", "com.google.android.keep:id/new_note_button", "Take a note", "", 40, 1900, 1000, 2020);
            } else {
                add(t, "EDIT", "com.google.android.keep:id/editable_title", title, "Title", 40, 320, 1040, 420);
                add(t, "EDIT", "com.google.android.keep:id/edit_note_text", body, "Note", 40, 1480, 1040, 1620);
                add(t, "BTN", "com.google.android.keep:id/menu_save", "Save", "", 900, 180, 1040, 260);
                if (twoSaves) add(t, "BTN", "com.google.android.keep:id/menu_save_alt", "Save", "", 600, 180, 740, 260);
            }
            for (PrunedNode n : t.nodes) {
                if (t.imeOpen && n.y2 > t.imeTopY && (n.editable || n.clickable)) n.occluded = true;
            }
            return t;
        }

        void add(PruneResult t, String role, String id, String text, String hint, int x1, int y1, int x2, int y2) {
            PrunedNode n = new PrunedNode();
            n.idx = t.nodes.size() + 1;
            n.role = role; n.viewId = id; n.text = text; n.hint = hint;
            n.x1 = x1; n.y1 = y1; n.x2 = x2; n.y2 = y2;
            n.clickable = role.equals("BTN"); n.editable = role.equals("EDIT");
            t.nodes.add(n);
        }

        void addDialog(PruneResult t, String role, String id, String text, int x1, int y1, int x2, int y2) {
            add(t, role, id, text, "", x1, y1, x2, y2);
            t.nodes.get(t.nodes.size() - 1).dialog = true;
        }

        public boolean launchApp(String pkg) {
            appOpen = "com.google.android.keep".equals(pkg);
            noteOpen = false;
            imeOpen = false;
            return appOpen;
        }

        public boolean tap(PrunedNode node) {
            if (node == null) return false;
            if (dialogTitle != null && node.label().equals("Not now")) { dialogTitle = null; return true; }
            if (dialogTitle != null && node.label().equals("Sync now")) { dialogTitle = null; return true; }
            if (node.simpleViewId().equals("new_note_button")) { noteOpen = true; return true; }
            return true;
        }

        public boolean tapText(String text) {
            if (dialogTitle != null && text.equals("Not now")) { dialogTitle = null; return true; }
            return true;
        }

        public boolean setText(PrunedNode node, String text) {
            if (node == null) return false;
            if (node.occluded) return false;
            if (node.simpleViewId().equals("editable_title")) title = text;
            else if (node.simpleViewId().equals("edit_note_text")) body = text;
            if (imeOnType) imeOpen = true;
            return true;
        }

        public boolean hideKeyboard() { imeOpen = false; return true; }

        public boolean back() { if (imeOpen) { imeOpen = false; return true; } return true; }

        public boolean scroll(PrunedNode node, boolean forward) { return true; }

        public boolean waitFor(Condition c, int timeoutMs) {
            for (int i = 0; i < 4; i++) if (Conditions.eval(c, snapshot())) return true;
            return false;
        }
    }

    static class Silent implements Interpreter.Listener {
        final List<String> lines = new ArrayList<String>();
        public void trace(String line) { lines.add(line); }
        public boolean confirm(String prompt) { return true; }
    }

    static Map<String, String> slots() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        m.put("title", "Order 4471 packed");
        m.put("body", "Packed 14:05, courier at 16:30");
        return m;
    }

    // ---------- tests ----------
    static void testYamlRoundTrip() {
        String yaml = DemoSeed.keepSkillV1Yaml();
        SkillDoc d = SkillDoc.parse(yaml);
        eq("yaml: id", "log_update_to_keep", d.id());
        eq("yaml: version", Integer.valueOf(1), Integer.valueOf(d.version()));
        eq("yaml: steps", Integer.valueOf(4), Integer.valueOf(d.steps().size()));
        eq("yaml: guards", Integer.valueOf(0), Integer.valueOf(d.guardCount()));
        String again = d.toYaml();
        SkillDoc d2 = SkillDoc.parse(again);
        eq("yaml: round-trip id", d.id(), d2.id());
        eq("yaml: round-trip steps", Integer.valueOf(d.steps().size()), Integer.valueOf(d2.steps().size()));
        check("yaml: text is readable", again.contains("skill_id: log_update_to_keep") && again.contains("edit_note_text"), again.substring(0, Math.min(200, again.length())));
        eq("yaml: sha stable", d.sha256(), d2.sha256());
    }

    static Node node(String cls, String id, String text, String hint, int x1, int y1, int x2, int y2,
                     boolean clickable, boolean editable) {
        Node n = new Node();
        n.pkg = "com.google.android.keep";
        n.cls = cls;
        n.viewId = "com.google.android.keep:id/" + id;
        n.text = text;
        n.hint = hint;
        n.x1 = x1; n.y1 = y1; n.x2 = x2; n.y2 = y2;
        n.clickable = clickable;
        n.editable = editable;
        return n;
    }

    static void testPruner() {
        Node root = new Node();
        root.pkg = "com.google.android.keep";
        root.cls = "FrameLayout";
        root.x1 = 0; root.y1 = 0; root.x2 = 1080; root.y2 = 2400;
        Node container = new Node();
        container.cls = "LinearLayout";
        container.x1 = 0; container.y1 = 0; container.x2 = 1080; container.y2 = 400;
        Node note = node("EditText", "edit_note_text", "", "Note", 40, 1480, 1040, 1620, false, true);
        container.children.add(note);
        root.children.add(node("Button", "new_note_button", "Take a note", "", 40, 1900, 1000, 2020, true, false));
        root.children.add(node("EditText", "editable_title", "", "Title", 40, 320, 1040, 420, false, true));
        root.children.add(container);
        PruneResult t = new UiTreePruner().prune(root, "com.google.android.keep", 1420, 214, 14);
        eq("pruner: keeps the three addressable rows", Integer.valueOf(3), Integer.valueOf(t.prunedCount()));
        PrunedNode noteRow = null;
        for (PrunedNode p : t.nodes) if (p.simpleViewId().equals("edit_note_text")) noteRow = p;
        check("pruner: finds the note field", noteRow != null, t.promptText());
        check("pruner: marks it covered by the keyboard", noteRow != null && noteRow.occluded, t.promptText());
        check("pruner: prompt names the IME", t.promptText().contains("IME_OPEN: true"), t.promptText());
        check("pruner: prompt is compact", t.promptChars() < 1200, "chars=" + t.promptChars());
        check("pruner: reduction over 60%", t.reductionPercent() > 60, "pct=" + t.reductionPercent());
        check("pruner: rows are addressable by index", t.byIdx(1) != null && t.byIdx(1).idx == 1, t.promptText());
    }

    static void testImeGuardLoop() {
        FakeUi ui = new FakeUi();
        ui.dialogTitle = null;
        SkillDoc v1 = SkillDoc.parse(DemoSeed.keepSkillV1Yaml());
        Interpreter interp = new Interpreter();
        Interpreter.Outcome cold = interp.run(v1, slots(), ui, new Silent());
        check("cold: run 1 stops instead of tapping through the keyboard", !cold.ok, cold.trace.toString());
        eq("cold: failure kind", FailureRecord.IME_OCCLUSION, cold.failureKind);
        eq("cold: failure step", "s4", cold.failure.stepId);

        GuardPatch patch = HeuristicCompiler.compile("hide the keyboard, then type", cold.failure, v1);
        List<String> problems = PatchValidator.problems(patch, v1);
        check("patch: validates", problems.isEmpty(), problems.toString());
        eq("patch: attaches to the failed step", "s4", patch.targetStepId);
        eq("patch: when", Conditions.IME_COVERS_TARGET, patch.whenCondition);

        String guardId = "g" + (v1.guardCount() + 1);
        Map<String, Object> v2root = patch.applyTo(v1.root, guardId);
        SkillDoc v2 = new SkillDoc(v2root);
        eq("patch: version bumped", Integer.valueOf(2), Integer.valueOf(v2.version()));
        eq("patch: guard count", Integer.valueOf(1), Integer.valueOf(v2.guardCount()));
        check("patch: guard is readable yaml", v2.toYaml().contains("hide_keyboard") && v2.toYaml().contains("why:"), v2.toYaml());

        FakeUi ui2 = new FakeUi();
        Interpreter.Outcome warm = new Interpreter().run(v2, slots(), ui2, new Silent());
        check("warm: run 2 passes with the guard", warm.ok, warm.trace.toString());
        eq("warm: guard fired", 1, warm.guardsFired.size());
        eq("warm: guard id", guardId, warm.guardsFired.get(0));
        eq("warm: note body written", "Packed 14:05, courier at 16:30", ui2.body);

        // 20 repeats: the recorded failure must not come back.
        int repeats = 0;
        boolean allOk = true;
        for (int i = 0; i < 20; i++) {
            FakeUi u = new FakeUi();
            Interpreter.Outcome o = new Interpreter().run(v2, slots(), u, new Silent());
            if (!o.ok) { allOk = false; repeats++; }
        }
        check("warm: 20 of 20 pass with no repeat of the recorded failure", allOk, "failures=" + repeats);
    }

    static void testDialogGuardLoop() {
        FakeUi ui = new FakeUi();
        ui.dialogTitle = "Sync now?";
        ui.imeOnType = false;
        SkillDoc v1 = SkillDoc.parse(DemoSeed.keepSkillV1Yaml());
        Interpreter.Outcome cold = new Interpreter().run(v1, slots(), ui, new Silent());
        check("dialog: run 1 stops on the modal", !cold.ok, cold.trace.toString());
        eq("dialog: failure kind", FailureRecord.DIALOG_BLOCKING, cold.failureKind);
        eq("dialog: captured modal text", "Sync now?", cold.failure.dialogText);

        GuardPatch patch = HeuristicCompiler.compile("dismiss the popup by tapping \"Not now\"", cold.failure, v1);
        check("dialog: patch validates", PatchValidator.problems(patch, v1).isEmpty(), PatchValidator.problems(patch, v1).toString());
        eq("dialog: when", Conditions.DIALOG_TEXT_PRESENT, patch.whenCondition);
        eq("dialog: verify", Conditions.DIALOG_DISMISSED, patch.verifyCondition);
        SkillDoc v2 = new SkillDoc(patch.applyTo(v1.root, "g1"));

        FakeUi ui2 = new FakeUi();
        ui2.dialogTitle = "Sync now?";
        ui2.imeOnType = false;
        Interpreter.Outcome warm = new Interpreter().run(v2, slots(), ui2, new Silent());
        check("dialog: run 2 passes", warm.ok, warm.trace.toString());
        eq("dialog: modal dismissed", null, ui2.dialogTitle);
    }

    static void testAmbiguityStops() {
        FakeUi ui = new FakeUi();
        ui.appOpen = true;
        ui.noteOpen = true;
        ui.twoSaves = true;
        Map<String, Object> root = DemoSeed.keepSkillV1();
        List<Object> steps = Y.list(
                Y.map("id", "s1", "action", "tap", "selector", Y.map("text", "Save")));
        root.put("steps", steps);
        root.put("completion_check", Y.list());
        SkillDoc skill = new SkillDoc(root);
        Interpreter.Outcome o = new Interpreter().run(skill, slots(), ui, new Silent());
        check("ambiguity: two matches stops the run", !o.ok, o.trace.toString());
        eq("ambiguity: failure kind", FailureRecord.AMBIGUOUS_MATCH, o.failureKind);
    }

    static void testSafetyGate() {
        ActionSpec send = ActionSpec.from(Y.map("action", "tap", "selector", Y.map("text", "Send")));
        check("safety: send needs a confirm", SafetyGate.needsConfirm(send), send.describe());
        ActionSpec harmless = ActionSpec.from(Y.map("action", "tap", "selector", Y.map("text", "Take a note")));
        check("safety: ordinary tap does not", !SafetyGate.needsConfirm(harmless), harmless.describe());
        ActionSpec pay = ActionSpec.from(Y.map("action", "pay"));
        check("safety: pay needs a confirm", SafetyGate.needsConfirm(pay), pay.describe());

        // A declined confirm must stop the run.
        Map<String, Object> root = DemoSeed.keepSkillV1();
        root.put("steps", Y.list(Y.map("id", "s1", "action", "tap", "selector", Y.map("text", "Send"), "requires_confirm", Boolean.TRUE)));
        root.put("completion_check", Y.list());
        Interpreter.Outcome o = new Interpreter().run(new SkillDoc(root), slots(), new FakeUi(), new Interpreter.Listener() {
            public void trace(String line) { }
            public boolean confirm(String prompt) { return false; }
        });
        eq("safety: declined confirm stops the run", FailureRecord.CONFIRM_DENIED, o.failureKind);
    }

    static void testHeuristicVariants() {
        FailureRecord f = new FailureRecord(FailureRecord.TARGET_NOT_FOUND, "s2", "not on screen");
        String[] fixes = {"hide the keyboard", "close the popup", "scroll down a bit", "wait a second", "tap \"Take a note\"", "asdfgh"};
        for (String fix : fixes) {
            GuardPatch p = HeuristicCompiler.compile(fix, f, SkillDoc.parse(DemoSeed.keepSkillV1Yaml()));
            List<String> problems = PatchValidator.problems(p, SkillDoc.parse(DemoSeed.keepSkillV1Yaml()));
            check("heuristic: \"" + fix + "\" compiles a valid guard", problems.isEmpty(), problems.toString());
        }
        GuardPatch q = HeuristicCompiler.compile("tap \"Take a note\"", f, SkillDoc.parse(DemoSeed.keepSkillV1Yaml()));
        eq("heuristic: reads the quoted target", "Take a note", q.whenValue);
        GuardPatch waitPatch = HeuristicCompiler.compile("wait a second for it", f, SkillDoc.parse(DemoSeed.keepSkillV1Yaml()));
        eq("heuristic: a wait fix watches the foreground app", Conditions.APP_IN_FOREGROUND, waitPatch.whenCondition);
        check("heuristic: a wait fix waits for the real field",
                !Y.map(waitPatch.fixActions.get(0), "selector").isEmpty(), waitPatch.fixActions.get(0).toString());
        GuardPatch def = HeuristicCompiler.compile("asdfgh", f, SkillDoc.parse(DemoSeed.keepSkillV1Yaml()));
        eq("heuristic: unknown words fall back honestly", "rule-default", def.source);
    }

    static void testMetrics() {
        List<Map<String, Object>> runs = new ArrayList<Map<String, Object>>();
        List<Map<String, Object>> ledger = new ArrayList<Map<String, Object>>();
        long t0 = 1000, t1 = 2000, t2 = 3000;
        RunRecord slow = new RunRecord();
        slow.ts = t0; slow.skillId = "log_update_to_keep"; slow.path = "slow"; slow.ok = false;
        slow.failureKind = FailureRecord.IME_OCCLUSION; slow.latencyMs = 4200; slow.llmLoaded = true;
        runs.add(slow.toMap());
        ledger.add(Y.map("type", "guard", "ts", Long.valueOf(t1), "skill_id", "log_update_to_keep", "failure_kind", FailureRecord.IME_OCCLUSION));
        RunRecord fast = new RunRecord();
        fast.ts = t1 + 1; fast.skillId = "log_update_to_keep"; fast.ok = true; fast.latencyMs = 900;
        fast.guardsFired.add("g1");
        runs.add(fast.toMap());
        RunRecord again = new RunRecord();
        again.ts = t2; again.skillId = "log_update_to_keep"; again.ok = false;
        again.failureKind = FailureRecord.IME_OCCLUSION; again.latencyMs = 800;
        runs.add(again.toMap());
        Metrics m = Metrics.compute(runs, ledger);
        eq("metrics: runs", Integer.valueOf(3), Integer.valueOf(m.runs));
        eq("metrics: guard hits", Integer.valueOf(1), Integer.valueOf(m.guardHits));
        eq("metrics: repeat of a recorded failure counted once", Integer.valueOf(1), Integer.valueOf(m.recurringFailures));
        eq("metrics: guards committed", Integer.valueOf(1), Integer.valueOf(m.guardsCommitted));
    }

    static void testSlowPathNoEngine() {
        SlowPathAgent a = new SlowPathAgent();
        SlowPathAgent.Result r = a.explore("save a note", SkillDoc.parse(DemoSeed.keepSkillV1Yaml()), slots(), new FakeUi(), null, new Silent());
        eq("slow path: no engine is a clean stop", FailureRecord.NO_ENGINE, r.failure.kind);

        InferenceEngine giveUp = new InferenceEngine() {
            public String name() { return "stub"; }
            public void load() { }
            public String complete(String prompt, int maxTokens) { return "{\"action\":\"give_up\",\"why\":\"two candidates\"}"; }
            public void close() { }
            public boolean isLoaded() { return true; }
            public long loadMillis() { return 0; }
            public double tokensPerSecond() { return 0; }
            public int tokenCeiling() { return 2048; }
        };
        SlowPathAgent.Result r2 = a.explore("save a note", SkillDoc.parse(DemoSeed.keepSkillV1Yaml()), slots(), new FakeUi(), giveUp, new Silent());
        eq("slow path: a model give-up is a clean stop", FailureRecord.UNKNOWN, r2.failure.kind);
        check("slow path: give-up reason is kept", r2.failure.message.contains("two candidates"), r2.failure.message);

        String prompt = SlowPathAgent.buildPrompt("save a note", new FakeUi().snapshot(), 0);
        check("slow path: prompt carries the tree", prompt.contains("APP:") && prompt.contains("Goal: save a note"), prompt);
        check("slow path: prompt is bounded to 5 actions", prompt.contains("5"), prompt);
    }

    static void testDiff() {
        String a = DemoSeed.keepSkillV1Yaml();
        SkillDoc v1 = SkillDoc.parse(a);
        GuardPatch p = HeuristicCompiler.compile("hide the keyboard", new FailureRecord(FailureRecord.IME_OCCLUSION, "s4", "x"), v1);
        String b = new SkillDoc(p.applyTo(v1.root, "g1")).toYaml();
        List<Diff.Line> d = Diff.lines(a, b);
        check("diff: shows added lines", Diff.added(d) > 0, "added=" + Diff.added(d));
        check("diff: guard text appears in the diff", diffText(d).contains("hide_keyboard"), diffText(d));
    }

    static void testTraceSequence() {
        final java.util.List<com.hunar.agent.core.TraceEvent> events = new ArrayList<com.hunar.agent.core.TraceEvent>();
        Interpreter.Listener collector = new Interpreter.Listener() {
            public void trace(String line) { }
            public boolean confirm(String prompt) { return true; }
            public void onEvent(com.hunar.agent.core.TraceEvent e) { events.add(e); }
        };
        SkillDoc v1 = SkillDoc.parse(DemoSeed.keepSkillV1Yaml());
        Interpreter.Outcome cold = new Interpreter().run(v1, slots(), new FakeUi(), collector);
        check("trace: run 1 fails with no guard", !cold.ok && cold.guardsFired.isEmpty(), cold.trace.toString());
        int stops = 0;
        for (com.hunar.agent.core.TraceEvent e : events) {
            if (com.hunar.agent.core.TraceEvent.ACTION.equals(e.kind) && !e.ok) stops++;
            check("trace: no guard row on a run with no guards", !com.hunar.agent.core.TraceEvent.GUARD.equals(e.kind), e.line());
        }
        eq("trace: run 1 records one stop", Integer.valueOf(1), Integer.valueOf(stops));

        events.clear();
        GuardPatch patch = HeuristicCompiler.compile("hide the keyboard, then type", cold.failure, v1);
        SkillDoc v2 = new SkillDoc(patch.applyTo(v1.root, "g1"));
        Interpreter.Outcome warm = new Interpreter().run(v2, slots(), new FakeUi(), collector);
        check("trace: run 2 passes", warm.ok, warm.trace.toString());
        boolean guardFired = false;
        boolean guardFollowedByStop = false;
        for (int i = 0; i < events.size(); i++) {
            com.hunar.agent.core.TraceEvent e = events.get(i);
            if (com.hunar.agent.core.TraceEvent.GUARD.equals(e.kind)) {
                guardFired = true;
                for (int j = i + 1; j < events.size(); j++) {
                    com.hunar.agent.core.TraceEvent n = events.get(j);
                    if (com.hunar.agent.core.TraceEvent.ACTION.equals(n.kind) && !n.ok) guardFollowedByStop = true;
                }
            }
        }
        check("trace: run 2 shows the guard firing", guardFired, "events=" + events.size());
        check("trace: a guard that fired is never followed by a stopped step", !guardFollowedByStop, events.toString());
    }

    static void testSelfCorrect() {
        // a skill whose recorded id no longer exists on this build of the app
        Map<String, Object> root = DemoSeed.keepSkillV1();
        List<Object> steps = Y.list(
                Y.map("id", "s1", "action", "launch_app", "package", "com.google.android.keep"),
                Y.map("id", "s2", "action", "tap", "selector", Y.map("view_id", "com.google.android.keep:id/gone", "text_fallback", "Take a note")),
                Y.map("id", "s3", "action", "type", "value", "{{title}}",
                        "selector", Y.map("view_id", "com.google.android.keep:id/also_gone")));
        root.put("steps", steps);
        root.put("completion_check", Y.list());
        final java.util.List<com.hunar.agent.core.TraceEvent> events = new ArrayList<com.hunar.agent.core.TraceEvent>();
        Interpreter.Listener collector = new Interpreter.Listener() {
            public void trace(String line) { }
            public boolean confirm(String prompt) { return true; }
            public void onEvent(com.hunar.agent.core.TraceEvent e) { events.add(e); }
        };
        Interpreter.Outcome o = new Interpreter().run(new SkillDoc(root), slots(), new FakeUi(), collector);
        check("self-correct: a stale id does not stop the run", o.ok, o.trace.toString());
        boolean announced = false;
        for (com.hunar.agent.core.TraceEvent e : events) {
            if ("bound".equals(e.action) && e.detail != null && !e.detail.isEmpty()) announced = true;
        }
        check("self-correct: the thread is told how it found the field", announced, events.toString());
    }

    static byte[] gguf(String arch, int ftype) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        try {
            o.write(new byte[]{0x47, 0x47, 0x55, 0x46}); // "GGUF"
            le32(o, 3);                                   // version
            le64(o, 291);                                 // tensor count
            le64(o, 2);                                   // kv count
            leStr(o, "general.architecture");
            le32(o, 8);                                   // string type
            leStr(o, arch);
            leStr(o, "general.file_type");
            le32(o, 4);                                   // uint32 type
            le32(o, ftype);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return o.toByteArray();
    }

    static void le32(java.io.ByteArrayOutputStream o, long v) {
        o.write((int) (v & 0xff));
        o.write((int) ((v >> 8) & 0xff));
        o.write((int) ((v >> 16) & 0xff));
        o.write((int) ((v >> 24) & 0xff));
    }

    static void le64(java.io.ByteArrayOutputStream o, long v) {
        le32(o, v & 0xffffffffL);
        le32(o, (v >>> 32) & 0xffffffffL);
    }

    static void leStr(java.io.ByteArrayOutputStream o, String s) {
        try {
            byte[] b = s.getBytes("UTF-8");
            le64(o, b.length);
            o.write(b);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static void testGgufHeader() {
        GgufHeader g = GgufHeader.parse(gguf("qwen35", 15));
        check("gguf: parses a real header", g.ok, g.say);
        eq("gguf: architecture from the header", "qwen35", g.architecture);
        eq("gguf: quant from the header", "Q4_K_M", g.quant);
        check("gguf: K quants are not native on the NPU", !g.nativeNpu(), g.quant);
        GgufHeader q4 = GgufHeader.parse(gguf("qwen35", 2));
        eq("gguf: Q4_0 recognised", "Q4_0", q4.quant);
        check("gguf: Q4_0 is native on the NPU", q4.nativeNpu(), q4.quant);
        GgufHeader bad = GgufHeader.parse("not a model at all".getBytes());
        check("gguf: a non-model is rejected", !bad.ok, bad.say);
        check("gguf: the rejection is a plain sentence", bad.say.endsWith(".") && !bad.say.contains("Exception"), bad.say);
        GgufHeader shortFile = GgufHeader.parse(new byte[]{0x47, 0x47});
        check("gguf: a truncated file is rejected, not thrown", !shortFile.ok, shortFile.say);
    }

    static void testEngineStatus() {
        check("status: not attached is honest about what still works",
                EngineStatus.line(EngineStatus.NOT_ATTACHED, null).contains("works without one"), "");
        check("status: attached says it is unverified", EngineStatus.line(EngineStatus.ATTACHED, "qwen35 Q4_K_M").contains("Not verified"), "");
        check("status: failed carries a plain reason",
                EngineStatus.line(EngineStatus.FAILED, "the file is truncated").contains("truncated"), "");
        check("status: only verified and loaded are usable",
                !EngineStatus.usable(EngineStatus.ATTACHED) && EngineStatus.usable(EngineStatus.VERIFIED), "");
    }

    static void testFit() {
        FitEstimate fits = FitEstimate.compute(2740, 670, 4096, 18, 8000, 700);
        check("fit: a roomy phone fits", fits.fits, fits.say);
        FitEstimate tight = FitEstimate.compute(2740, 670, 32768, 18, 4000, 700);
        check("fit: a big context does not fit", !tight.fits, tight.say);
        check("fit: the warning says what to do", tight.say.contains("Lower the context"), tight.say);
    }

    /** The hard rule: the deterministic path, guard replay and the ledger need no engine at all. */
    static void testFastPathWithoutEngine() {
        SkillDoc v1 = SkillDoc.parse(DemoSeed.keepSkillV1Yaml());
        Interpreter.Outcome cold = new Interpreter().run(v1, slots(), new FakeUi(), new Silent());
        GuardPatch patch = HeuristicCompiler.compile("hide the keyboard, then type", cold.failure, v1);
        SkillDoc v2 = new SkillDoc(patch.applyTo(v1.root, "g1"));
        FakeUi ui = new FakeUi();
        Interpreter.Outcome warm = new Interpreter().run(v2, slots(), ui, new Silent());
        check("no engine: guard replay still completes the job", warm.ok, warm.trace.toString());
        check("no engine: the guard is what made it pass", warm.guardsFired.size() == 1, warm.guardsFired.toString());
        List<Map<String, Object>> ledger = new ArrayList<Map<String, Object>>();
        ledger.add(Y.map("type", "guard", "ts", Long.valueOf(1), "skill_id", v2.id(),
                "failure_kind", FailureRecord.IME_OCCLUSION, "version", Integer.valueOf(2)));
        RunRecord r = new RunRecord();
        r.skillId = v2.id();
        r.ok = true;
        r.skillVersion = 2;
        r.guardsFired.add("g1");
        r.latencyMs = 900;
        List<Map<String, Object>> runs = new ArrayList<Map<String, Object>>();
        runs.add(r.toMap());
        Metrics m = Metrics.compute(runs, ledger);
        eq("no engine: metrics still count the run", Integer.valueOf(1), Integer.valueOf(m.runs));
        eq("no engine: metrics still count the guard hit", Integer.valueOf(1), Integer.valueOf(m.guardHits));
        SlowPathAgent.Result slow = new SlowPathAgent().explore("log a note", v2, slots(), new FakeUi(), null, new Silent());
        check("no engine: the slow path says it needs a model, in words",
                slow.failure.kind.equals(FailureRecord.NO_ENGINE) && slow.failure.message.contains("no inference engine"), slow.failure.message);
    }

    static void testStaleness() {
        check("stale: same version is quiet", !Staleness.check("com.google.android.keep", 100, 100).warn, "");
        check("stale: a newer app warns but runs", Staleness.check("com.google.android.keep", 100, 101).warn
                && !Staleness.check("com.google.android.keep", 100, 101).block, "");
        check("stale: an older app blocks", Staleness.check("com.google.android.keep", 100, 99).block, "");
        check("stale: unknown tested version warns without blocking",
                Staleness.check("com.google.android.keep", 0, 100).warn && !Staleness.check("com.google.android.keep", 0, 100).block, "");
        check("stale: the sentence names the app and has no exception",
                Staleness.check("com.google.android.keep", 100, 99).say.contains("keep")
                        && !Staleness.check("com.google.android.keep", 100, 99).say.contains("Exception"), "");
    }

    static void testBinder() {
        FakeUi ui = new FakeUi();
        ui.appOpen = true;
        ui.noteOpen = true;
        PruneResult t = ui.snapshot();
        ElementBinder.Binding byId = ElementBinder.bind(Selector.byViewId("com.google.android.keep:id/edit_note_text"), t, true, 0);
        check("binder: exact id wins", byId.found() && byId.exact(), byId.how);
        ElementBinder.Binding byText = ElementBinder.bind(Selector.byViewId("com.google.android.keep:id/wrong_id"), t, true, 0);
        check("binder: a wrong id falls through to what is on screen", byText.found(), byText.how);
        check("binder: it says how it found it", byText.note != null && !byText.note.isEmpty(), byText.note);
        ElementBinder.Binding nothing = ElementBinder.bind(Selector.byText("no such button"), t, false, 0);
        check("binder: an impossible match reports a plain miss", !nothing.found() && !nothing.note.isEmpty(), nothing.note);
        PruneResult empty = new PruneResult();
        ElementBinder.Binding none = ElementBinder.bind(Selector.byViewId("x"), empty, true, 0);
        check("binder: empty screen never throws", !none.found(), "ok");
    }

    static void testKeyboardPlan() {
        java.util.List<KeyboardPlan.Step> steps = KeyboardPlan.steps();
        eq("keyboard: four strategies", Integer.valueOf(4), Integer.valueOf(steps.size()));
        eq("keyboard: back first", KeyboardPlan.BACK, steps.get(0).strategy);
        eq("keyboard: give up last", KeyboardPlan.GIVE_UP, steps.get(3).strategy);
        eq("keyboard: back is verified by the keyboard being gone", Conditions.KEYBOARD_HIDDEN,
                KeyboardPlan.verify(KeyboardPlan.BACK, null).name);
        eq("keyboard: scrolling is verified by the field clearing the keyboard", Conditions.NODE_VISIBLE_ABOVE_IME,
                KeyboardPlan.verify(KeyboardPlan.SCROLL_CLEAR, Selector.byViewId("a/b")).name);
    }

    static void testPreflight() {
        java.util.List<Preflight.Check> bad = Preflight.modelChecks("armeabi-v7a", 8L * 1024 * 1024 * 1024, 2740L * 1024 * 1024, 4000, 2600);
        check("preflight: 32-bit phone blocks the slow path", Preflight.blocked(bad), Preflight.summary(bad));
        check("preflight: the sentence is plain", !Preflight.summary(bad).contains("Exception"), Preflight.summary(bad));
        java.util.List<Preflight.Check> tight = Preflight.modelChecks("arm64-v8a", 1000L * 1024 * 1024, 2740L * 1024 * 1024, 8000, 2600);
        check("preflight: not enough storage blocks", Preflight.blocked(tight), Preflight.summary(tight));
        java.util.List<Preflight.Check> lowRam = Preflight.modelChecks("arm64-v8a", 8L * 1024 * 1024 * 1024, 2740L * 1024 * 1024, 1200, 2600);
        check("preflight: low memory warns without blocking", !Preflight.blocked(lowRam), Preflight.summary(lowRam));
        java.util.List<Preflight.Check> good = Preflight.modelChecks("arm64-v8a", 12L * 1024 * 1024 * 1024, 2740L * 1024 * 1024, 8000, 2600);
        check("preflight: a good phone passes", !Preflight.blocked(good), Preflight.summary(good));
    }

    static void testDock() {
        // note field low on a 2400 px screen: card must go to the top half
        OverlayDock low = OverlayDock.compute(2400, 1480, 1620, 620, 16, 96);
        eq("dock: target low -> card on top", Integer.valueOf(OverlayDock.TOP), Integer.valueOf(low.side));
        check("dock: top half has room", low.fits, low.describe());
        // field high on screen: card must go to the bottom half
        OverlayDock high = OverlayDock.compute(2400, 300, 420, 620, 16, 96);
        eq("dock: target high -> card at the bottom", Integer.valueOf(OverlayDock.BOTTOM), Integer.valueOf(high.side));
        // both halves tight: pick the larger and say it is clamped
        OverlayDock tight = OverlayDock.compute(1200, 500, 700, 900, 16, 96);
        check("dock: tight screen reports the clamp", !tight.fits, tight.describe());
        eq("dock: tight screen picks the larger half", Integer.valueOf(OverlayDock.BOTTOM), Integer.valueOf(tight.side));
        check("dock: never returns a null side", low.side == OverlayDock.TOP || low.side == OverlayDock.BOTTOM, "");
    }

    /** The shipped library: same format as a learned skill, text selectors only, every step offline. */
    static void testShippedSkills() {
        List<Map<String, Object>> all = ShippedSkills.all();
        check("shipped: at least twenty skills", all.size() >= 20, "count=" + all.size());
        java.util.Set<String> ids = new java.util.HashSet<String>();
        java.util.Set<String> apps = new java.util.HashSet<String>();
        boolean allText = true, allOffline = true, allComplete = true, allShipped = true, roundTrips = true;
        for (Map<String, Object> raw : all) {
            SkillDoc d = new SkillDoc(raw);
            ids.add(d.id());
            apps.add(d.targetPkg());
            if (!ShippedSkills.ORIGIN.equals(Y.str(raw, "origin", ""))) allShipped = false;
            if (d.completion().isEmpty()) allComplete = false;
            for (Map<String, Object> step : d.steps()) {
                if (!"none".equals(Y.str(step, "net", ""))) allOffline = false;
                Map<String, Object> sel = Y.map(step, "selector");
                if (!sel.isEmpty() && !sel.containsKey("text")) allText = false;
            }
            if (!new SkillDoc(SkillYaml.load(d.toYaml())).id().equals(d.id())) roundTrips = false;
        }
        check("shipped: every id is unique", ids.size() == all.size(), "ids=" + ids.size());
        check("shipped: across real apps", apps.size() >= 8, "apps=" + apps.size());
        check("shipped: every step is offline", allOffline, "");
        check("shipped: every selector is text", allText, "no resource ids invented");
        check("shipped: every skill has a completion check", allComplete, "");
        check("shipped: every skill is tagged shipped", allShipped, "");
        check("shipped: all round-trip through YAML", roundTrips, "");

        // Every condition and action a shipped skill names has to exist in the runner. This is the
        // check that would have caught "idle" before a phone did.
        java.util.Set<String> badConditions = new java.util.TreeSet<String>();
        java.util.Set<String> badActions = new java.util.TreeSet<String>();
        for (Map<String, Object> raw : all) {
            SkillDoc d = new SkillDoc(raw);
            collectBad(d, badConditions, badActions);
        }
        collectBad(new SkillDoc(DemoSeed.keepSkillV1()), badConditions, badActions);
        check("shipped: every condition named is known to the runner", badConditions.isEmpty(), badConditions.toString());
        check("shipped: every action named is known to the runner", badActions.isEmpty(), badActions.toString());
    }

    static void collectBad(SkillDoc d, java.util.Set<String> badConditions, java.util.Set<String> badActions) {
        for (Map<String, Object> step : d.steps()) {
            String act = Y.str(step, "action", "");
            if (!ActionSpec.known(act)) badActions.add(d.id() + ":" + act);
            Map<String, Object> wf = Y.map(step, "wait_for");
            String c = Y.str(wf, "condition", "");
            if (!c.isEmpty() && !Conditions.known(c)) badConditions.add(d.id() + ":" + c);
        }
        for (Map<String, Object> c : d.completion()) {
            String name = Y.str(c, "condition", "");
            if (!name.isEmpty() && !Conditions.known(name)) badConditions.add(d.id() + ":done:" + name);
        }
        for (Map<String, Object> g : d.guards()) {
            String when = Y.str(Y.map(g, "when"), "condition", "");
            if (!when.isEmpty() && !Conditions.known(when)) badConditions.add(d.id() + ":when:" + when);
            String verify = Y.str(Y.map(g, "verify"), "condition", "");
            if (!verify.isEmpty() && !Conditions.known(verify)) badConditions.add(d.id() + ":verify:" + verify);
            for (Map<String, Object> a : Y.maps(g, "do")) {
                String act = Y.str(a, "action", "");
                if (!ActionSpec.known(act)) badActions.add(d.id() + ":guard:" + act);
            }
        }
    }

    /**
     * Runs every shipped skill to its completion check on a fixture screen that carries every string
     * the skill mentions. Not a device: it proves the steps, conditions and completion checks are
     * coherent, which is what a shipped definition can be checked for without hardware.
     */
    static void testShippedSkillsRun() {
        List<Map<String, Object>> all = ShippedSkills.all();
        int passed = 0;
        StringBuilder failures = new StringBuilder();
        for (Map<String, Object> raw : all) {
            SkillDoc d = new SkillDoc(raw);
            FixtureUi ui = new FixtureUi(fixtureScreen(d));
            Interpreter.Outcome o = new Interpreter().run(d, new java.util.HashMap<String, String>(), ui, new Silent());
            if (o.ok) passed++;
            else failures.append(d.id()).append(':').append(o.failureKind).append(' ').append(o.failureMessage).append("; ");
        }
        eq("shipped: every skill runs to its completion check", Integer.valueOf(all.size()), Integer.valueOf(passed));
        check("shipped: no skill stopped on the fixture screen", failures.length() == 0, failures.toString());
    }

    /** A screen holding every string and id a skill refers to, settled, with taps that work. */
    static PruneResult fixtureScreen(SkillDoc d) {
        PruneResult t = new PruneResult();
        t.pkg = d.targetPkg();
        t.settled = true;
        t.quietMs = 500;
        java.util.Set<String> wanted = new java.util.LinkedHashSet<String>();
        for (Map<String, Object> s : d.steps()) {
            Selector sel = Selector.from(Y.map(s, "selector"));
            if (sel.text != null) wanted.add(sel.text);
            if (sel.textFallback != null) wanted.add(sel.textFallback);
            if (sel.desc != null) wanted.add(sel.desc);
            String v = Y.str(s, "value", null);
            if (v != null && !v.contains("{{")) wanted.add(v);
            String wfv = Y.str(Y.map(s, "wait_for"), "value", null);
            if (wfv != null) wanted.add(wfv);
        }
        for (Map<String, Object> c : d.completion()) {
            String v = Y.str(c, "value", null);
            if (v != null && !v.contains("{{")) wanted.add(v);
        }
        int i = 1;
        for (String w : wanted) {
            PrunedNode n = new PrunedNode();
            n.idx = i;
            n.role = "BTN";
            n.text = w;
            n.viewId = "fixture:id/" + w.replaceAll("[^A-Za-z0-9]", "_");
            n.clickable = true;
            n.editable = true;
            n.enabled = true;
            n.x1 = 20; n.y1 = 90 * i; n.x2 = 900; n.y2 = 90 * i + 80;
            t.nodes.add(n);
            i++;
        }
        PrunedNode list = new PrunedNode();
        list.idx = i;
        list.role = "LIST";
        list.viewId = "fixture:id/list";
        list.scrollable = true;
        list.enabled = true;
        list.x1 = 0; list.y1 = 0; list.x2 = 1000; list.y2 = 1800;
        t.nodes.add(list);
        return t;
    }

    static final class FixtureUi implements Interpreter.Ui {
        final PruneResult t;
        FixtureUi(PruneResult t) { this.t = t; }
        public PruneResult snapshot() { return t; }
        public boolean launchApp(String pkg) { return true; }
        public boolean tap(PrunedNode n) { return n != null; }
        public boolean tapText(String s) { return true; }
        public boolean setText(PrunedNode n, String s) {
            if (s == null || s.isEmpty()) return true;
            for (PrunedNode e : t.nodes) if (s.equals(e.text)) return true;
            PrunedNode typed = new PrunedNode();
            typed.idx = t.nodes.size() + 1;
            typed.role = "TXT";
            typed.text = s;
            typed.enabled = true;
            typed.x1 = 20; typed.y1 = 10; typed.x2 = 900; typed.y2 = 80;
            t.nodes.add(typed);
            return true;
        }
        public boolean hideKeyboard() { return true; }
        public boolean back() { return true; }
        public boolean scroll(PrunedNode n, boolean f) { return true; }
        public boolean waitFor(Condition c, int ms) { return Conditions.eval(c, t); }
    }

    /**
     * Settling is a condition, not a sleep: a screen that is still moving must not fail the step that
     * just ran, and a settled screen must satisfy the condition immediately.
     */
    static void testSettleCondition() {
        check("settle: idle is a condition the runner knows", Conditions.known(Conditions.IDLE), Conditions.IDLE);
        check("settle: idle is advisory, element conditions are not",
                Conditions.advisory(Conditions.IDLE) && !Conditions.advisory(Conditions.NODE_VISIBLE), "");

        SkillDoc d = SkillDoc.parse(DemoSeed.keepSkillV1Yaml());
        SkillDoc settledSkill = SkillDoc.parse(d.toYaml());
        List<Object> steps = new ArrayList<Object>(Y.list(settledSkill.root, "steps"));
        Map<String, Object> s2 = Json.asMap(steps.get(1));
        s2.put("wait_for", Y.map("condition", "idle", "timeout_ms", Integer.valueOf(300)));
        steps.set(1, s2);
        settledSkill.root.put("steps", steps);

        PruneResult moving = fixtureScreen(settledSkill);
        moving.settled = false;
        Interpreter.Outcome busy = new Interpreter().run(settledSkill, slots(), new FixtureUi(moving), new Silent());
        check("settle: a screen that never settles does not fail the step", busy.ok, busy.trace.toString());

        PruneResult calm = fixtureScreen(settledSkill);
        calm.settled = true;
        Interpreter.Outcome quiet = new Interpreter().run(settledSkill, slots(), new FixtureUi(calm), new Silent());
        check("settle: a settled screen passes at once", quiet.ok, quiet.trace.toString());
    }

    /** The trace without the closing "done in N ms" line, which is the only thing that varies. */
    static String withoutTiming(List<String> trace) {
        StringBuilder sb = new StringBuilder();
        for (String l : trace) {
            if (l.startsWith("done in ")) continue;
            sb.append(l).append('\n');
        }
        return sb.toString();
    }

    static String diffText(List<Diff.Line> d) {
        StringBuilder sb = new StringBuilder();
        for (Diff.Line l : d) sb.append(l.op).append(l.text).append('\n');
        return sb.toString();
    }
    // ---------- new app, new job, one run, then no model ----------

    /** A rail app nobody wrote a skill for. Three screens, nothing hardcoded. */
    static final class RailUi implements Interpreter.Ui {
        int screen = 0;                 // 0 home, 1 form, 2 results
        String from = "";
        final java.util.List<String> typed = new java.util.ArrayList<String>();

        public PruneResult snapshot() {
            PruneResult t = new PruneResult();
            t.pkg = "com.example.rail";
            t.settled = true;
            t.quietMs = 400;
            if (screen == 0) {
                add(t, "BTN", "", "Search trains", "", 40, 300, 900, 400);
            } else if (screen == 1) {
                add(t, "EDIT", "com.example.rail:id/from", from, "From station", 40, 300, 900, 400);
                add(t, "BTN", "", "Find trains", "", 40, 500, 900, 600);
            } else {
                add(t, "TXT", "", "Ernakulam", "", 40, 300, 900, 360);
                add(t, "TXT", "", "Departs 06:15", "", 40, 380, 900, 440);
            }
            return t;
        }

        void add(PruneResult t, String role, String id, String text, String hint, int x1, int y1, int x2, int y2) {
            PrunedNode n = new PrunedNode();
            n.idx = t.nodes.size() + 1;
            n.role = role; n.viewId = id; n.text = text; n.hint = hint;
            n.x1 = x1; n.y1 = y1; n.x2 = x2; n.y2 = y2;
            n.clickable = role.equals("BTN"); n.editable = role.equals("EDIT");
            n.enabled = true;
            t.nodes.add(n);
        }

        public boolean launchApp(String pkg) { screen = 0; from = ""; return true; }
        public boolean tap(PrunedNode n) {
            if (n == null) return false;
            if (n.label().equals("Search trains")) { screen = 1; return true; }
            if (n.label().equals("Find trains")) { screen = 2; return true; }
            return true;
        }
        public boolean tapText(String s) {
            if ("Search trains".equals(s)) { screen = 1; return true; }
            if ("Find trains".equals(s)) { screen = 2; return true; }
            return true;
        }
        public boolean setText(PrunedNode n, String s) { typed.add(s); from = s; return true; }
        public boolean hideKeyboard() { return true; }
        public boolean back() { return true; }
        public boolean scroll(PrunedNode n, boolean f) { return true; }
        public boolean waitFor(Condition c, int ms) { return Conditions.eval(c, snapshot()); }
    }

    /** Stands in for a 4B model: answers one fixed JSON action per turn. */
    static final class ScriptedEngine implements InferenceEngine {
        final String[] replies;
        int at = 0;
        ScriptedEngine(String[] replies) { this.replies = replies; }
        public String name() { return "scripted"; }
        public void load() { }
        public String complete(String prompt, int maxTokens) {
            return at < replies.length ? replies[at++] : "{\"action\":\"give_up\",\"why\":\"out of turns\"}";
        }
        public void close() { }
        public boolean isLoaded() { return false; }
        public long loadMillis() { return 0; }
        public double tokensPerSecond() { return 0; }
        public int tokenCeiling() { return 2048; }
    }

    static void testSynthesizeFromTrace() {
        String pkg = "com.example.rail";
        String goal = "book a train to Kochi";
        String[] replies = {
                "{\"action\":\"tap\",\"text\":\"Search trains\"}",
                "{\"action\":\"type\",\"view_id\":\"com.example.rail:id/from\",\"value\":\"Ernakulam\"}",
                "{\"action\":\"tap\",\"text\":\"Find trains\"}",
                "{\"action\":\"done\"}"
        };
        RailUi ui = new RailUi();
        SlowPathAgent.Result slow = new SlowPathAgent().explore(goal, null,
                new java.util.HashMap<String, String>(), ui, new ScriptedEngine(replies), new Silent());
        eq("new app: three actions recorded", Integer.valueOf(3), Integer.valueOf(slow.recorded.size()));
        check("new app: the model said it was finished", slow.reachedGoal, String.valueOf(slow.failure == null ? "" : slow.failure.message));

        SkillSynthesizer.Result syn = SkillSynthesizer.fromTrace(goal, pkg, "Rail", slow.recorded, "Ernakulam");
        check("new app: a skill was written from the run", syn.ok(), syn.problem);
        if (!syn.ok()) return;
        SkillDoc d = syn.skill;
        check("new app: the skill passes the same checks a written one does",
                SkillSynthesizer.problems(d).isEmpty(), SkillSynthesizer.problems(d).toString());
        eq("new app: four steps, launch plus the three it took", Integer.valueOf(4), Integer.valueOf(d.steps().size()));
        eq("new app: it is tagged learned", SkillSynthesizer.ORIGIN, d.origin());
        eq("new app: it is tied to the app it was learned in", pkg, d.targetPkg());
        check("new app: the title is the words the person used", d.title().toLowerCase().contains("train"), d.title());

        // The typed literal became a slot with itself as the default, and the field is named by the
        // words on it rather than by a resource id.
        check("new app: the typed value became a slot", d.slots().containsKey("from_station"),
                d.slots().keySet().toString());
        eq("new app: the slot carries the value it saw", "Ernakulam",
                Y.str(Json.asMap(d.slots().get("from_station")), "default", ""));
        Map<String, Object> typeStep = d.steps().get(2);
        Map<String, Object> typeSel = Y.map(typeStep, "selector");
        eq("new app: the field is named by its own words", "From station", Y.str(typeSel, "hint", ""));
        check("new app: no resource id was written into the skill", !typeSel.containsKey("view_id"), typeSel.toString());
        eq("new app: the step types the slot", "{{from_station}}", Y.str(typeStep, "value", ""));

        // Replay, with no engine anywhere in the path.
        Map<String, String> slots = new java.util.HashMap<String, String>();
        slots.put("from_station", "Ernakulam");
        RailUi replayUi = new RailUi();
        Interpreter.Outcome first = new Interpreter().run(d, slots, replayUi, new Silent());
        check("replay: the learned skill finishes the job with no model", first.ok, first.trace.toString());
        check("replay: it typed what the slot said", replayUi.typed.contains("Ernakulam"), replayUi.typed.toString());

        // Same skill, different value, no rewrite.
        Map<String, String> other = new java.util.HashMap<String, String>();
        other.put("from_station", "Thrissur");
        RailUi otherUi = new RailUi();
        Interpreter.Outcome second = new Interpreter().run(d, other, otherUi, new Silent());
        check("replay: the same skill runs with a different value", second.ok && otherUi.typed.contains("Thrissur"),
                second.trace.toString() + " typed=" + otherUi.typed);

        // Determinism: the same skill, the same slots, the same path.
        RailUi thirdUi = new RailUi();
        Interpreter.Outcome third = new Interpreter().run(d, slots, thirdUi, new Silent());
        eq("replay: two runs take the same path", withoutTiming(first.trace), withoutTiming(third.trace));
        eq("replay: two runs type the same thing", replayUi.typed.toString(), thirdUi.typed.toString());

        // It refuses a job it cannot fit rather than writing a skill that stops halfway.
        java.util.List<RecordedStep> tooLong = new java.util.ArrayList<RecordedStep>();
        for (int i = 0; i < Interpreter.MAX_STEPS; i++) tooLong.add(RecordedStep.of(ActionSpec.BACK));
        SkillSynthesizer.Result refused = SkillSynthesizer.fromTrace(goal, pkg, "Rail", tooLong, "Ernakulam");
        check("new app: a job longer than the runner's bound is refused, not truncated",
                !refused.ok() && refused.problem.contains("bounded"), refused.problem);
    }

    /** The router: the words pick the job, and a tie is said out loud instead of guessed. */
    static void testRouter() {
        java.util.List<SkillRouter.Candidate> skills = new java.util.ArrayList<SkillRouter.Candidate>();
        skills.add(SkillRouter.Candidate.of("log_update_to_keep", "Log an update to Keep", "Keep",
                Y.list("save update to keep", "log note")));
        skills.add(SkillRouter.Candidate.of("open_battery_saver", "Open battery saver", "Settings",
                Y.list("open battery saver")));
        skills.add(SkillRouter.Candidate.of("set_alarm_seven", "Set a 7 am alarm", "Clock",
                Y.list("set a 7 am alarm")));
        skills.add(SkillRouter.Candidate.of("open_wifi_settings", "Open Wi-Fi settings", "Settings",
                Y.list("open wi-fi settings")));

        SkillRouter.Match m = SkillRouter.route("log note", skills);
        check("router: a declared phrase picks that job", m.confident() && "log_update_to_keep".equals(m.skill.id),
                m.skill == null ? "no match" : m.skill.id + " score=" + m.score);
        eq("router: it says which words it went on", "you said \"log note\"", m.why);

        m = SkillRouter.route("please save update to keep", skills);
        check("router: the phrase still wins inside a longer sentence",
                m.confident() && "log_update_to_keep".equals(m.skill.id), m.skill == null ? "no match" : m.skill.id);

        m = SkillRouter.route("open battery saver", skills);
        check("router: a settings job is picked over its neighbours",
                m.confident() && "open_battery_saver".equals(m.skill.id), m.skill == null ? "no match" : m.skill.id);

        m = SkillRouter.route("set a 7 am alarm", skills);
        check("router: the alarm job is picked", m.confident() && "set_alarm_seven".equals(m.skill.id),
                m.skill == null ? "no match" : m.skill.id);

        m = SkillRouter.route("open wi-fi settings", skills);
        check("router: the wifi job is picked", m.confident() && "open_wifi_settings".equals(m.skill.id),
                m.skill == null ? "no match" : m.skill.id);

        m = SkillRouter.route("book a train to Kochi", skills);
        check("router: a job it does not have matches nothing", !m.confident() && m.skill == null,
                m.skill == null ? "" : m.skill.id + " score=" + m.score);
        m = SkillRouter.route("open", skills);
        check("router: one vague word matches nothing", !m.confident(), m.skill == null ? "" : m.skill.id);
        java.util.List<SkillRouter.Candidate> gmail = new java.util.ArrayList<SkillRouter.Candidate>();
        gmail.add(SkillRouter.Candidate.of("gmail_search_inbox", "Search the inbox", "Gmail", Y.list("search the inbox")));
        m = SkillRouter.route("search the web for today's gold price in India", gmail);
        check("router: one shared word does not hijack a chat question into a skill", !m.confident(),
                m.skill == null ? "no match" : m.skill.id + " score=" + m.score);
        m = SkillRouter.route("", skills);
        check("router: an empty sentence matches nothing", !m.confident() && m.skill == null, "");

        // Two jobs that answer to the same words: the app asks which, it does not pick.
        java.util.List<SkillRouter.Candidate> twins = new java.util.ArrayList<SkillRouter.Candidate>();
        twins.add(SkillRouter.Candidate.of("a", "Open wifi", "Settings", Y.list("open wifi")));
        twins.add(SkillRouter.Candidate.of("b", "Open wifi again", "Settings", Y.list("open wifi")));
        m = SkillRouter.route("open wifi", twins);
        check("router: a tie is refused, not guessed", !m.confident() && m.skill != null && m.runnerUp != null,
                m.skill == null ? "no match" : m.skill.id + " vs " + (m.runnerUp == null ? "-" : m.runnerUp.id)
                        + " " + m.score + "/" + m.runnerUpScore);
    }

    /** A correction can change the steps, not only decorate them. */
    static void testSkillPatch() {
        java.util.List<RecordedStep> trace = new java.util.ArrayList<RecordedStep>();
        RecordedStep tap = RecordedStep.of(ActionSpec.TAP);
        tap.text = "Search trains";
        trace.add(tap);
        RecordedStep type = RecordedStep.of(ActionSpec.TYPE);
        type.hint = "From station";
        type.fieldLabel = "From station";
        type.value = "Ernakulam";
        trace.add(type);
        SkillSynthesizer.Result syn = SkillSynthesizer.fromTrace("book a train to Kochi", "com.example.rail",
                "Rail", trace, "Ernakulam");
        check("patch: the skill under test was built", syn.ok(), syn.problem);
        if (!syn.ok()) return;
        SkillDoc d = syn.skill;
        FailureRecord f = new FailureRecord(FailureRecord.TARGET_NOT_FOUND, "s2", "cannot type into it");

        SkillPatch rename = SkillPatch.fromText("the field is called \"To station\"", f, d);
        eq("patch: a rename reads as a selector change", SkillPatch.SET_SELECTOR, rename.op);
        check("patch: the rename validates", rename.problems(d).isEmpty(), rename.problems(d).toString());
        Map<String, Object> afterRename = rename.applyTo(d.root);
        SkillDoc renamed = new SkillDoc(afterRename);
        eq("patch: the step now looks for the new words", "To station",
                Y.str(Y.map(renamed.stepById("s2"), "selector"), "text", ""));
        eq("patch: the version moved on", Integer.valueOf(d.version() + 1), Integer.valueOf(renamed.version()));

        SkillPatch insert = SkillPatch.fromText("tap \"Search trains\" first", f, d);
        eq("patch: a first tap reads as an inserted step", SkillPatch.INSERT_STEP, insert.op);
        check("patch: the insert validates", insert.problems(d).isEmpty(), insert.problems(d).toString());
        SkillDoc withInsert = new SkillDoc(insert.applyTo(d.root));
        eq("patch: one step was added", Integer.valueOf(d.steps().size() + 1), Integer.valueOf(withInsert.steps().size()));
        java.util.Set<String> ids = new java.util.HashSet<String>();
        for (Map<String, Object> s : withInsert.steps()) ids.add(Y.str(s, "id", ""));
        eq("patch: every step id is still unique", Integer.valueOf(withInsert.steps().size()), Integer.valueOf(ids.size()));

        SkillPatch drop = SkillPatch.fromText("skip that", f, d);
        eq("patch: a skip reads as a dropped step", SkillPatch.DROP_STEP, drop.op);
        check("patch: the drop validates", drop.problems(d).isEmpty(), drop.problems(d).toString());
        SkillDoc dropped = new SkillDoc(drop.applyTo(d.root));
        eq("patch: one step was removed", Integer.valueOf(d.steps().size() - 1), Integer.valueOf(dropped.steps().size()));

        SkillPatch keyboard = SkillPatch.fromText("hide the keyboard", f, d);
        eq("patch: the old guard corrections still work", SkillPatch.GUARD, keyboard.op);

        SkillDoc tiny = SkillSynthesizer.fromTrace("open it", "com.example.rail", "Rail",
                java.util.Collections.singletonList(tap), "Search trains").skill;
        SkillPatch tooSmall = SkillPatch.fromText("skip that", new FailureRecord(FailureRecord.TARGET_NOT_FOUND, "s2", ""), tiny);
        check("patch: it will not leave a job with nothing in it", !tooSmall.problems(tiny).isEmpty(),
                tooSmall.problems(tiny).toString());
        SkillPatch noStep = SkillPatch.of(SkillPatch.DROP_STEP, "nope", null, "why");
        check("patch: it will not change a step that is not there", !noStep.problems(d).isEmpty(),
                noStep.problems(d).toString());
        SkillPatch noWords = SkillPatch.of(SkillPatch.SET_SELECTOR, "s2", "  ", "why");
        check("patch: it will not look for nothing", !noWords.problems(d).isEmpty(), noWords.problems(d).toString());
    }

    /** A list that needs scrolling, a row whose words matter, and a value typed from it. */
    static final class ListUi implements Interpreter.Ui {
        int scrolls = 0;
        String typed = "";
        final java.util.List<String> rows = new java.util.ArrayList<String>();

        ListUi() {
            rows.add("06:00 Kottayam");
            rows.add("06:15 Ernakulam");
            rows.add("07:40 Thrissur");
            rows.add("09:05 Palakkad");
            rows.add("11:20 Coimbatore");
            rows.add("14:00 Salem");
        }

        public PruneResult snapshot() {
            PruneResult t = new PruneResult();
            t.pkg = "com.example.rail";
            t.settled = true;
            PrunedNode list = new PrunedNode();
            list.idx = 1; list.role = "LIST"; list.viewId = "com.example.rail:id/trains";
            list.scrollable = true; list.enabled = true;
            list.x1 = 0; list.y1 = 200; list.x2 = 1000; list.y2 = 1600;
            t.nodes.add(list);
            PrunedNode field = new PrunedNode();
            field.idx = 2; field.role = "EDIT"; field.hint = "Note"; field.editable = true; field.enabled = true;
            field.x1 = 20; field.y1 = 1650; field.x2 = 900; field.y2 = 1750;
            t.nodes.add(field);
            for (int i = scrolls; i < Math.min(rows.size(), scrolls + 2); i++) {
                PrunedNode n = new PrunedNode();
                n.idx = t.nodes.size() + 1; n.role = "TXT"; n.text = rows.get(i);
                n.x1 = 20; n.y1 = 300 + 200 * (i - scrolls); n.x2 = 900; n.y2 = 420 + 200 * (i - scrolls);
                n.enabled = true;
                t.nodes.add(n);
            }
            return t;
        }

        public boolean launchApp(String pkg) { return true; }
        public boolean tap(PrunedNode n) { return true; }
        public boolean tapText(String s) { return true; }
        public boolean setText(PrunedNode n, String s) { typed = s; return true; }
        public boolean hideKeyboard() { return true; }
        public boolean back() { return true; }
        public boolean scroll(PrunedNode n, boolean forward) { scrolls++; return true; }
        public boolean waitFor(Condition c, int ms) { return Conditions.eval(c, snapshot()); }
        public boolean openUrl(String url) { return true; }
    }

    static void testBookingPrimitives() {
        Map<String, Object> root = Y.map(
                "skill_id", "read_a_fare", "title", "Read the fare", "origin", "learned", "version", Integer.valueOf(1),
                "target_app", Y.map("package", "com.example.rail", "tested_version_code", Long.valueOf(0)),
                "slots", Y.map("departs", Y.map("type", "text", "required", Boolean.FALSE)),
                "steps", Y.list(
                        Y.map("id", "s1", "action", "launch_app", "package", "com.example.rail",
                                "wait_for", Y.map("condition", "idle", "timeout_ms", Integer.valueOf(1000))),
                        Y.map("id", "s2", "action", "scroll_until",
                                "selector", Y.map("text", "07:40 Thrissur"), "tries", Integer.valueOf(4)),
                        Y.map("id", "s3", "action", "read",
                                "selector", Y.map("text", "07:40 Thrissur"), "value", "{{departs}}"),
                        Y.map("id", "s4", "action", "type",
                                "selector", Y.map("hint", "Note"), "value", "{{departs}}")),
                "guards", Y.list(),
                "completion_check", Y.list(Y.map("condition", "text_present", "value", "07:40 Thrissur",
                        "timeout_ms", Integer.valueOf(1000))),
                "on_fail", Y.map("action", "halt_notify_and_rollback", "fallback_version", Integer.valueOf(0)));
        SkillDoc d = new SkillDoc(root);
        check("primitives: the skill is valid to the same checks", SkillSynthesizer.problems(d).isEmpty(),
                SkillSynthesizer.problems(d).toString());

        ListUi ui = new ListUi();
        Map<String, String> slots = new java.util.HashMap<String, String>();
        Interpreter.Outcome o = new Interpreter().run(d, slots, ui, new Silent());
        check("primitives: scroll_until finds a row that is two screens down", o.ok, o.trace.toString());
        eq("primitives: it scrolled exactly as far as it needed", Integer.valueOf(1), Integer.valueOf(ui.scrolls));
        eq("primitives: the row's words were read into the slot", "07:40 Thrissur", slots.get("departs"));
        eq("primitives: the value that was read is what got typed", "07:40 Thrissur", ui.typed);

        ListUi missUi = new ListUi();
        missUi.rows.clear();
        missUi.rows.add("06:00 Kottayam");
        Interpreter.Outcome miss = new Interpreter().run(d, new java.util.HashMap<String, String>(), missUi, new Silent());
        check("primitives: a row that never appears stops the run", !miss.ok, miss.trace.toString());
        check("primitives: and says what it looked for in plain words",
                miss.failureMessage != null && miss.failureMessage.contains("never appeared"), String.valueOf(miss.failureMessage));
    }

    /** A required slot with no default is the person's to answer; nothing invents it. */
    static void testSlotAsk() {
        Map<String, Object> slotsSpec = Y.map(
                "otp", Y.map("type", "text", "required", Boolean.TRUE),
                "route", Y.map("type", "text", "required", Boolean.FALSE, "default", "Kochi"));
        Map<String, String> filled = new java.util.HashMap<String, String>();
        filled.put("route", "Kochi");
        List<String> missing = SlotBinder.missingRequired(slotsSpec, filled);
        eq("slots: a required slot with no value is reported missing", 1, missing.size());
        eq("slots: and it is the one that was asked for", "otp", missing.isEmpty() ? "" : missing.get(0));
        filled.put("otp", "482913");
        check("slots: once the person answers, nothing is missing", SlotBinder.missingRequired(slotsSpec, filled).isEmpty(), "");
        eq("slots: the answer is what the step types", "482913", SlotBinder.fill("{{otp}}", filled));
    }

    // ---------- overnight additions: safety, loops, cross-app synthesis, open_url ----------

    /** A screen that never changes, so the same action is offered again and again. */
    static class StuckUi implements Interpreter.Ui {
        public PruneResult snapshot() {
            PruneResult t = new PruneResult();
            t.pkg = "com.example.stuck";
            t.settled = true;
            PrunedNode n = new PrunedNode();
            n.idx = 1; n.role = "BTN"; n.text = "Retry"; n.x1 = 0; n.y1 = 0; n.x2 = 500; n.y2 = 100;
            n.clickable = true; n.enabled = true;
            t.nodes.add(n);
            return t;
        }
        public boolean launchApp(String pkg) { return true; }
        public boolean tap(PrunedNode n) { return true; }
        public boolean tapText(String s) { return true; }
        public boolean setText(PrunedNode n, String s) { return true; }
        public boolean hideKeyboard() { return true; }
        public boolean back() { return true; }
        public boolean scroll(PrunedNode n, boolean forward) { return true; }
        public boolean waitFor(Condition c, int ms) { return Conditions.eval(c, snapshot()); }
    }

    /** A browser page with one link, for open_url skills. */
    static class WebUi implements Interpreter.Ui {
        boolean opened;
        public PruneResult snapshot() {
            PruneResult t = new PruneResult();
            t.pkg = "com.android.chrome";
            t.settled = true;
            PrunedNode n = new PrunedNode();
            n.idx = 1; n.role = "BTN"; n.text = "Search"; n.x1 = 0; n.y1 = 0; n.x2 = 500; n.y2 = 100;
            n.clickable = true; n.enabled = true;
            t.nodes.add(n);
            return t;
        }
        public boolean launchApp(String pkg) { return true; }
        public boolean tap(PrunedNode n) { return true; }
        public boolean tapText(String s) { return true; }
        public boolean setText(PrunedNode n, String s) { return true; }
        public boolean hideKeyboard() { return true; }
        public boolean back() { return true; }
        public boolean scroll(PrunedNode n, boolean forward) { return true; }
        public boolean waitFor(Condition c, int ms) { return Conditions.eval(c, snapshot()); }
        public boolean openUrl(String url) { opened = true; return true; }
    }

    static void testOvernightCore() {
        // Duplicate rows in the accessibility tree (Huawei Settings) collapse to one control.
        Node root = new Node();
        root.cls = "android.widget.FrameLayout";
        root.x1 = 0; root.y1 = 0; root.x2 = 1080; root.y2 = 2400;
        Node a = node("android.widget.TextView", "title", "Wi-Fi", "", 100, 500, 300, 560, false, false);
        Node b = node("android.widget.TextView", "title", "Wi-Fi", "", 100, 500, 300, 560, false, false);
        root.children.add(a);
        root.children.add(b);
        PruneResult pruned = new UiTreePruner().prune(root, "com.android.settings", 0, 3, 1);
        eq("pruner: an identical duplicate row is kept once", Integer.valueOf(1), Integer.valueOf(pruned.nodes.size()));

        // Calculator: the display and the key both say "8"; only the key is clickable.
        PruneResult calc = new PruneResult();
        PrunedNode display = new PrunedNode();
        display.idx = 1; display.role = "TXT"; display.text = "8"; display.enabled = true; display.clickable = false;
        PrunedNode key = new PrunedNode();
        key.idx = 2; key.role = "BTN"; key.text = "8"; key.enabled = true; key.clickable = true;
        calc.nodes.add(display);
        calc.nodes.add(key);
        Selector eight = Selector.byText("8");
        check("selector: same words on a display and a key resolves to the key",
                eight.pick(calc) == key && eight.matchCount(calc) == 2, "");
        PrunedNode key2 = new PrunedNode();
        key2.idx = 3; key2.role = "BTN"; key2.text = "8"; key2.enabled = true; key2.clickable = true;
        calc.nodes.add(key2);
        check("selector: two real controls with the same words stay ambiguous", eight.pick(calc) == null, "");

        // Safety gate: payment-looking actions need confirm, ordinary taps do not.
        ActionSpec search = new ActionSpec();
        search.action = ActionSpec.TAP;
        search.selector = Selector.byText("Search buses");
        check("safety: searching buses is not a sensitive action", !SafetyGate.needsConfirm(search), search.describe());
        String[] blocked = {"Proceed to Pay", "Pay Now", "UPI", "Credit Card", "Confirm Booking", "Place Order", "Enter OTP", "Book Now"};
        boolean allBlocked = true;
        for (String label : blocked) {
            ActionSpec pay = new ActionSpec();
            pay.action = ActionSpec.TAP;
            pay.selector = Selector.byText(label);
            if (!SafetyGate.needsConfirm(pay)) { allBlocked = false; log.append("  not blocked: ").append(label).append('\n'); }
        }
        check("safety: pay / UPI / card / booking / OTP labels all need confirm", allBlocked, "");
        PruneResult payScreen = new PruneResult();
        PrunedNode payNode = new PrunedNode();
        payNode.idx = 1; payNode.text = "Proceed to Pay"; payNode.enabled = true;
        payScreen.nodes.add(payNode);
        check("safety: a payment screen is recognised before any tap",
                SafetyGate.isPaymentScreen(payScreen) && "proceed to pay".equals(SafetyGate.paymentScreenSignal(payScreen)),
                String.valueOf(SafetyGate.paymentScreenSignal(payScreen)));
        PruneResult plain = new PruneResult();
        PrunedNode plainNode = new PrunedNode();
        plainNode.idx = 1; plainNode.text = "Search buses"; plainNode.enabled = true;
        plain.nodes.add(plainNode);
        check("safety: an ordinary screen is not flagged as payment", !SafetyGate.isPaymentScreen(plain), "");

        // Slow path: done is success, not a failure.
        String[] doneReplies = {"{\"action\":\"tap\",\"text\":\"Retry\"}", "{\"action\":\"done\"}"};
        SlowPathAgent.Result done = new SlowPathAgent().explore("do the thing", null,
                new HashMap<String, String>(), new StuckUi(), new ScriptedEngine(doneReplies), new Silent(), 5);
        check("slow path: done means the job finished cleanly", done.ok && done.reachedGoal && done.failure == null,
                String.valueOf(done.failure == null ? "" : done.failure.message));
        eq("slow path: the finished walk keeps its recorded steps", Integer.valueOf(1), Integer.valueOf(done.recorded.size()));
        String withHistory = SlowPathAgent.buildPrompt("goal", new PruneResult(), 1, 5,
                java.util.Arrays.asList("1. tap \"Retry\" -> ok"));
        check("slow path: the prompt carries the steps already done", withHistory.contains("Steps already done") && withHistory.contains("1. tap \"Retry\""), withHistory);

        // Slow path: the same action on the same screen twice is a loop; the third try stops.
        String[] loopReplies = {"{\"action\":\"tap\",\"text\":\"Retry\"}", "{\"action\":\"tap\",\"text\":\"Retry\"}",
                "{\"action\":\"tap\",\"text\":\"Retry\"}", "{\"action\":\"tap\",\"text\":\"Retry\"}"};
        SlowPathAgent.Result loop = new SlowPathAgent().explore("loop forever", null,
                new HashMap<String, String>(), new StuckUi(), new ScriptedEngine(loopReplies), new Silent(), 6);
        check("slow path: a repeating action loop is detected and stopped",
                !loop.ok && loop.failure != null && FailureRecord.LOOP_DETECTED.equals(loop.failure.kind), String.valueOf(loop.failure == null ? "" : loop.failure.kind));
        eq("slow path: the loop stop happens before the third identical tap", Integer.valueOf(2), Integer.valueOf(loop.actions));

        // Slow path: a payment screen stops the walk before the model is asked anything.
        final class PayUi extends StuckUi {
            public PruneResult snapshot() {
                PruneResult t = super.snapshot();
                t.nodes.get(0).text = "Proceed to Pay";
                return t;
            }
        }
        SlowPathAgent.Result payStop = new SlowPathAgent().explore("book a bus", null,
                new HashMap<String, String>(), new PayUi(), new ScriptedEngine(new String[]{"{\"action\":\"tap\",\"text\":\"Proceed to Pay\"}"}), new Silent(), 6);
        check("slow path: payment screen hard-stops with SAFETY_BLOCKED",
                !payStop.ok && payStop.blockedBySafety && payStop.failure != null
                        && FailureRecord.SAFETY_BLOCKED.equals(payStop.failure.kind), String.valueOf(payStop.failure == null ? "" : payStop.failure.kind));
        eq("slow path: nothing was tapped on the payment screen", Integer.valueOf(0), Integer.valueOf(payStop.actions));

        // Slow path: ask_user pauses honestly instead of guessing.
        SlowPathAgent.Result ask = new SlowPathAgent().explore("login wall", null,
                new HashMap<String, String>(), new StuckUi(), new ScriptedEngine(new String[]{"{\"action\":\"ask_user\",\"why\":\"the app wants a login code\"}"}), new Silent(), 5);
        check("slow path: ask_user is an honest pause",
                !ask.ok && ask.failure != null && FailureRecord.ASK_USER.equals(ask.failure.kind)
                        && "the app wants a login code".equals(ask.askUser), String.valueOf(ask.askUser));

        // Slow path: extract/read saves a visible row into a slot; index-based taps resolve from the tree.
        final Map<String, String> webSlots = new HashMap<String, String>();
        String[] webReplies = {"{\"action\":\"open_url\",\"url\":\"https://example.com\"}",
                "{\"action\":\"extract\",\"index\":1,\"save_as\":\"heading\"}", "{\"action\":\"done\"}"};
        SlowPathAgent.Result web = new SlowPathAgent().explore("read the page", null, webSlots,
                new WebUi(), new ScriptedEngine(webReplies), new Silent(), 5);
        check("slow path: open_url + extract + done succeeds", web.ok && web.recorded.size() == 2
                && "Search".equals(webSlots.get("heading")), webSlots + " rec=" + web.recorded.size());
        SkillSynthesizer.Result webSyn = SkillSynthesizer.fromTrace("read the page", "com.hunar.agent", "Hunar", web.recorded, "");
        check("open_url: a browser walk synthesises with no launch package", webSyn.ok() && "".equals(webSyn.skill.targetPkg()),
                webSyn.problem + " pkg=" + (webSyn.ok() ? webSyn.skill.targetPkg() : "?"));
        if (webSyn.ok()) {
            check("open_url: the first step is open_url tagged net fetch",
                    ActionSpec.OPEN_URL.equals(Y.str(webSyn.skill.steps().get(0), "action", ""))
                            && "fetch".equals(Y.str(webSyn.skill.steps().get(0), "net", "")), webSyn.skill.toYaml());
            check("extract: the read step carries a slot", webSyn.skill.slots().containsKey("heading")
                    && webSyn.skill.toYaml().contains("{{heading}}"), webSyn.skill.toYaml());
            WebUi replayUi = new WebUi();
            Map<String, String> replaySlots = new HashMap<String, String>();
            Interpreter.Outcome replay = new Interpreter().run(webSyn.skill, replaySlots, replayUi, new Silent());
            check("open_url: replay opens the URL with no model and reads the slot",
                    replay.ok && replayUi.opened && "Search".equals(replaySlots.get("heading")), replay.trace.toString());
        }

        // Cross-app: a recorded launch_app in the middle becomes its own step.
        List<RecordedStep> cross = new ArrayList<RecordedStep>();
        RecordedStep l1 = RecordedStep.of(ActionSpec.LAUNCH_APP);
        l1.pkg = "com.example.calc";
        RecordedStep r1 = RecordedStep.of(ActionSpec.READ);
        r1.text = "42"; r1.slot = "answer";
        RecordedStep l2 = RecordedStep.of(ActionSpec.LAUNCH_APP);
        l2.pkg = "com.example.notes";
        RecordedStep t2 = RecordedStep.of(ActionSpec.TYPE);
        t2.hint = "Title"; t2.fieldLabel = "Title"; t2.value = "Answer is 42";
        cross.add(l1); cross.add(r1); cross.add(l2); cross.add(t2);
        SkillSynthesizer.Result crossSyn = SkillSynthesizer.fromTrace("calc then note", "com.hunar.agent", "Hunar", cross, "");
        check("cross-app: synthesis keeps both apps' launch steps", crossSyn.ok() && "com.example.calc".equals(crossSyn.skill.targetPkg())
                && crossSyn.skill.toYaml().contains("package: com.example.notes"), crossSyn.problem + (crossSyn.ok() ? crossSyn.skill.toYaml() : ""));
        if (crossSyn.ok()) {
            check("cross-app: the read slot is declared and used", crossSyn.skill.slots().containsKey("answer")
                    && crossSyn.skill.toYaml().contains("{{answer}}"), crossSyn.skill.toYaml());
            check("cross-app: the typed value becomes its own slot", crossSyn.skill.slots().containsKey("title"), crossSyn.skill.toYaml());
            check("cross-app: completion expects the last app opened",
                    "com.example.notes".equals(Y.str(crossSyn.skill.completion().get(0), "value", "")),
                    crossSyn.skill.completion().toString());
        }

        // home and wait are known actions, and Interpreter dispatches home.
        check("actions: home and wait are known to the runner", ActionSpec.known(ActionSpec.HOME) && ActionSpec.known(ActionSpec.WAIT), "");
        final boolean[] homed = new boolean[]{false};
        WebUi homeUi = new WebUi() {
            public boolean home() { homed[0] = true; return true; }
        };
        Map<String, Object> homeSkill = Y.map(
                "skill_id", "go_home", "title", "Go home", "version", Integer.valueOf(1),
                "target_app", Y.map("package", "", "tested_version_code", Long.valueOf(0)),
                "slots", Y.map(), "guards", Y.list(),
                "steps", Y.list(Y.map("id", "s1", "action", "home", "net", "none"),
                        Y.map("id", "s2", "action", "wait", "timeout_ms", Integer.valueOf(50), "net", "none")),
                "completion_check", Y.list(Y.map("condition", "idle", "timeout_ms", Integer.valueOf(200))),
                "on_fail", Y.map("action", "halt_notify_and_rollback"));
        Interpreter.Outcome homeOut = new Interpreter().run(new SkillDoc(homeSkill), new HashMap<String, String>(), homeUi, new Silent());
        check("actions: home + wait run on the fast path", homeOut.ok && homed[0], homeOut.trace.toString());

        // Conditions: text_absent is the inverse of text_present and is known to validators.
        check("conditions: text_absent is known", Conditions.known(Conditions.TEXT_ABSENT), "");
        Condition absent = new Condition();
        absent.name = Conditions.TEXT_ABSENT;
        absent.value = "Wi-Fi";
        PruneResult emptyScreen = new PruneResult();
        check("conditions: text_absent is true when the words are missing", Conditions.eval(absent, emptyScreen), "");
        PruneResult wifiScreen = new PruneResult();
        PrunedNode wnode = new PrunedNode();
        wnode.idx = 1; wnode.text = "Wi-Fi"; wnode.enabled = true;
        wifiScreen.nodes.add(wnode);
        check("conditions: text_absent is false when the words are there", !Conditions.eval(absent, wifiScreen), "");

        // "go back first" compiles to a conditional BACK guard verified by the start page text.
        SkillDoc wifi = null;
        for (Map<String, Object> raw : ShippedSkills.all()) {
            SkillDoc d = new SkillDoc(raw);
            if ("open_wifi_settings".equals(d.id())) wifi = d;
        }
        FailureRecord startFail = new FailureRecord(FailureRecord.VERIFY_FAILED, "s1", "wait_for did not pass: text_present \"Wi-Fi\"");
        GuardPatch backPatch = HeuristicCompiler.compile("go back first, the screen is wrong", startFail, wifi);
        check("heuristic: a back correction compiles to a text_absent -> back guard",
                Conditions.TEXT_ABSENT.equals(backPatch.whenCondition) && "Wi-Fi".equals(backPatch.whenValue)
                        && Conditions.TEXT_PRESENT.equals(backPatch.verifyCondition) && "Wi-Fi".equals(backPatch.verifyValue),
                backPatch.whenCondition + "/" + backPatch.whenValue + " verify " + backPatch.verifyCondition + "/" + backPatch.verifyValue);
        check("heuristic: the back guard validates", PatchValidator.problems(backPatch, wifi).isEmpty(), PatchValidator.problems(backPatch, wifi).toString());
        Map<String, Object> v2root = backPatch.applyTo(wifi.root, "g1");
        SkillDoc v2 = new SkillDoc(v2root);
        Map<String, Object> g1 = v2.guards().get(0);
        check("heuristic: the back guard's verify carries the text", "Wi-Fi".equals(Y.str(Y.map(g1, "verify"), "value", "")), String.valueOf(g1));
    }

    // ---------- all-in-one harness: tools, web parsing, loop ----------

    static final class PromptEngine implements InferenceEngine {
        final String[] replies;
        final List<String> prompts = new ArrayList<String>();
        int at;
        PromptEngine(String[] replies) { this.replies = replies; }
        public String name() { return "prompt-recorder"; }
        public void load() { }
        public String complete(String prompt, int maxTokens) {
            prompts.add(prompt);
            return at < replies.length ? replies[at++] : "{\"tool\":\"answer_user\",\"args\":{\"answer\":\"out of turns\"}}";
        }
        public void close() { }
        public boolean isLoaded() { return true; }
        public long loadMillis() { return 1; }
        public double tokensPerSecond() { return 10; }
        public int tokenCeiling() { return 2048; }
    }

    static ToolRegistry fakeRegistry() {
        ToolRegistry reg = new ToolRegistry();
        reg.register(new ToolSpec("answer_user", "answer", ToolSpec.NET_NONE, "{\"answer\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) { return ToolResult.of(Y.str(args, "answer", "")); }
        });
        reg.register(new ToolSpec("web_search", "search", ToolSpec.NET_FETCH, "{\"query\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                ToolResult r = ToolResult.of("Search results for \"" + Y.str(args, "query", "") + "\":\n1. Example\nhttps://example.com\nAn example result.");
                r.preview = "1 results for \"q\" - top: Example";
                return r;
            }
        });
        reg.register(new ToolSpec("write_code", "code", ToolSpec.NET_NONE, "{\"language\":\"...\",\"filename\":\"...\",\"code\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                ToolResult r = new ToolResult();
                r.code = Y.str(args, "code", "");
                r.language = Y.str(args, "language", "");
                r.filename = Y.str(args, "filename", "");
                r.output = "Saved workspace/" + r.filename;
                r.preview = "Saved workspace/" + r.filename;
                r.say = "Here is the code.";
                return r;
            }
        });
        reg.register(new ToolSpec("automate_phone", "automate", ToolSpec.NET_NONE, "{\"goal\":\"...\"}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) {
                ToolResult r = ToolResult.of("Handing off: " + Y.str(args, "goal", ""));
                r.finish = true;
                r.say = "I'll handle that on the phone now: " + Y.str(args, "goal", "");
                return r;
            }
        });
        return reg;
    }

    static void testHarnessLoop() {
        // Web search tool call, then a grounded answer; the NET: FETCH badge rides on the event.
        PromptEngine e1 = new PromptEngine(new String[]{
                "{\"tool\":\"web_search\",\"args\":{\"query\":\"today gold price\"}}",
                "{\"tool\":\"answer_user\",\"args\":{\"answer\":\"Gold is around the quoted level.\"}}"});
        final List<TraceEvent> events = new ArrayList<TraceEvent>();
        List<Map<String, Object>> convo = new ArrayList<Map<String, Object>>();
        HarnessLoop.Result r1 = HarnessLoop.run(e1, fakeRegistry(), "what is today's gold price?",
                convo, "Name: Akash. Prefers short answers.", "Phone: ADY-LX9", HarnessLoop.MAX_TOOL_TURNS,
                new HarnessLoop.Listener() { public void onToolEvent(TraceEvent ev) { events.add(ev); } }, null);
        eq("harness: one tool call was recorded", Integer.valueOf(1), Integer.valueOf(r1.toolTurns));
        eq("harness: the tool event is web_search", "web_search", events.isEmpty() ? "" : events.get(0).action);
        eq("harness: the search event carries NET: FETCH", "fetch", events.isEmpty() ? "" : events.get(0).net);
        check("harness: the final answer is the model's answer", r1.answer.contains("Gold is around"), r1.answer);
        check("harness: the prompt lists tools, memory and the user sentence",
                e1.prompts.get(0).contains("web_search") && e1.prompts.get(0).contains("Name: Akash")
                        && e1.prompts.get(0).contains("what is today's gold price?"), e1.prompts.get(0));
        check("harness: the second turn sees the tool observation",
                e1.prompts.size() > 1 && e1.prompts.get(1).contains("Observation from web_search"), e1.prompts.toString());

        // write_code returns code + metadata and ends the turn.
        PromptEngine e2 = new PromptEngine(new String[]{
                "{\"tool\":\"write_code\",\"args\":{\"language\":\"python\",\"filename\":\"avg.py\",\"code\":\"print(1)\"}}"});
        HarnessLoop.Result code = HarnessLoop.run(e2, fakeRegistry(), "write python", convo, "", "", 6, null, null);
        check("harness: write_code returns the code and filename",
                "print(1)".equals(code.code) && "avg.py".equals(code.filename) && "python".equals(code.language)
                        && !code.answer.isEmpty(), code.answer + " " + code.filename);

        // An unknown tool becomes an observation, not a crash; the next prompt says what happened.
        PromptEngine e3 = new PromptEngine(new String[]{
                "{\"tool\":\"nope\",\"args\":{}}",
                "{\"tool\":\"answer_user\",\"args\":{\"answer\":\"Recovered.\"}}"});
        HarnessLoop.Result unknown = HarnessLoop.run(e3, fakeRegistry(), "try a bad tool", convo, "", "", 6, null, null);
        check("harness: an unknown tool is reported back to the model",
                "Recovered.".equals(unknown.answer) && e3.prompts.size() > 1
                        && e3.prompts.get(1).contains("no tool called"), e3.prompts.toString());

        // Plain prose (not JSON) is a fine answer, with markdown fences stripped.
        PromptEngine e4 = new PromptEngine(new String[]{"```\nHello there, I am Hunar.\n```"});
        HarnessLoop.Result prose = HarnessLoop.run(e4, fakeRegistry(), "hi", convo, "", "", 6, null, null);
        eq("harness: prose reply is used as the answer with fences stripped", "Hello there, I am Hunar.", prose.answer);

        // A language-labelled code fence is routed to write_code without any JSON escaping.
        PromptEngine eFence = new PromptEngine(new String[]{"Here you go:\n```python csv_avg.py\nprint('hi')\n```\n"});
        HarnessLoop.Result fenced = HarnessLoop.run(eFence, fakeRegistry(), "write python", convo, "", "", 6, null, null);
        check("harness: a fenced code reply becomes a write_code result",
                "print('hi')".equals(fenced.code.trim()) && "csv_avg.py".equals(fenced.filename)
                        && "python".equals(fenced.language) && fenced.toolTurns == 1, fenced.answer + " " + fenced.filename);

        // A cut-off JSON tool call is reported honestly instead of shown raw.
        PromptEngine eCut = new PromptEngine(new String[]{"{\"tool\":\"write_code\",\"args\":{\"code\":\"print(1"});
        HarnessLoop.Result cut = HarnessLoop.run(eCut, fakeRegistry(), "write", convo, "", "", 6, null, null);
        check("harness: a truncated tool call gives a plain sentence, not raw JSON",
                cut.answer.contains("ran out of room") && !cut.answer.contains("{\"tool\""), cut.answer);
        PromptEngine eBare = new PromptEngine(new String[]{"def f():\n    return 1\n"});
        HarnessLoop.Result bare = HarnessLoop.run(eBare, fakeRegistry(), "write a python function f", convo, "", "", 6, null, null);
        PromptEngine eWrap = new PromptEngine(new String[]{
                "{\"tool\":\"answer_user\",\"args\":{\"answer\":\"```python\\nprint(1)\\n```\"}}"});
        HarnessLoop.Result wrapped = HarnessLoop.run(eWrap, fakeRegistry(), "write a python script", convo, "", "", 6, null, null);
        check("harness: code wrapped inside an answer_user reply is still shown as code",
                "print(1)".equals(wrapped.code.trim()) && wrapped.toolTurns == 1, wrapped.answer + " code=" + wrapped.code);
        check("harness: bare code in a coding request still becomes a write_code result",
                bare.code.contains("def f():") && "python".equals(bare.language), bare.answer + " lang=" + bare.language);
        check("harness: coding requests are recognised, chat is not",
                HarnessLoop.isCodeRequest("write a python script to parse a csv")
                        && HarnessLoop.isCodeRequest("create a kotlin function to sort a list")
                        && !HarnessLoop.isCodeRequest("who won the match yesterday")
                        && !HarnessLoop.isCodeRequest("write a note about today"), "");
        HarnessLoop.Fence malformed = HarnessLoop.salvageCodeJson(
                "{\"tool\":\"write_code\",\"args\":{\"language\":\"python\",\"filename\":\"a.py\",\"code\":\"print(\"x\")\\nprint(2)\"}}");
        check("harness: a malformed write_code JSON still yields clean code",
                malformed != null && "python".equals(malformed.language) && "a.py".equals(malformed.filename)
                        && malformed.code.contains("print(\"x\")\nprint(2)"), malformed == null ? "null" : malformed.code);

        // A cancelled turn stops before calling the model.
        PromptEngine e5 = new PromptEngine(new String[]{"{\"tool\":\"answer_user\",\"args\":{\"answer\":\"never\"}}"});
        HarnessLoop.Result cancelled = HarnessLoop.run(e5, fakeRegistry(), "stop", convo, "", "", 6, null, new HarnessLoop.Cancel() {
            public boolean cancelled() { return true; }
        });
        check("harness: cancel stops before the model is called", cancelled.cancelled && e5.prompts.isEmpty(), cancelled.answer);

        // automate_phone hands the goal back to Agent.
        PromptEngine e6 = new PromptEngine(new String[]{
                "{\"tool\":\"automate_phone\",\"args\":{\"goal\":\"Book a bus ticket from Pune to Bengaluru for tomorrow\"}}"});
        HarnessLoop.Result handoff = HarnessLoop.run(e6, fakeRegistry(), "book a bus", convo, "", "", 6, null, null);
        check("harness: automate_phone returns a pending goal",
                handoff.pendingGoal.contains("Pune to Bengaluru") && handoff.answer.contains("on the phone"), handoff.pendingGoal);
        check("harness: the tool loop is capped at six turns", HarnessLoop.MAX_TOOL_TURNS == 6, "");

        // Rolling history keeps only the most recent exchanges.
        List<Map<String, Object>> rolling = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < 6; i++) HarnessLoop.appendExchange(rolling, "u" + i, "a" + i);
        eq("harness: rolling history is bounded", Integer.valueOf(HarnessLoop.MAX_HISTORY_MESSAGES), Integer.valueOf(rolling.size()));
        eq("harness: rolling history keeps the newest exchange", "a5", Y.str(rolling.get(rolling.size() - 1), "content", ""));

        // Web parsing: readable text, entity decoding, results with redirect URLs.
        String html = "<html><head><style>body{color:red}</style><script>alert(1)</script></head><body><h1>Hi &amp; welcome</h1><p>First&nbsp;line.</p><p>Second &lt;line&gt;.</p></body></html>";
        String text = WebTools.toReadableText(html, 3000);
        check("web: scripts and styles are stripped", !text.contains("alert") && !text.contains("color:red"), text);
        check("web: entities are decoded", text.contains("Hi & welcome") && text.contains("Second <line>."), text);
        String capped = WebTools.toReadableText("<p>" + new String(new char[5000]).replace('\0', 'a') + "</p>", 100);
        check("web: fetched text is capped", capped.length() < 140 && capped.contains("shortened"), "len=" + capped.length());
        String ddg = "<div class=\"result\"><a rel=\"nofollow\" class=\"result__a\" href=\"//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fgold&amp;rut=abc\">Gold <b>price</b> today</a>"
                + "<a class=\"result__snippet\" href=\"x\">Live gold rate is <b>72,000</b> per 10g.</a></div>";
        List<String[]> hits = WebTools.parseSearchResults(ddg, 5);
        check("web: search results parse title, url and snippet",
                hits.size() == 1 && "https://example.com/gold".equals(hits.get(0)[1])
                        && hits.get(0)[0].contains("Gold price today") && hits.get(0)[2].contains("72,000"), hits.isEmpty() ? "none" : hits.get(0)[0] + " " + hits.get(0)[1]);
        check("web: the search URL encodes the query", WebTools.searchUrl("gold price").endsWith("q=gold+price"), WebTools.searchUrl("gold price"));
        check("web: formatted results carry numbered lines", WebTools.formatResults(hits).startsWith("1. Gold"), WebTools.formatResults(hits));

        // A tool that throws comes back as a failed result, not an exception out of the loop.
        ToolRegistry bad = new ToolRegistry();
        bad.register(new ToolSpec("boom", "always fails", ToolSpec.NET_NONE, "{}"), new ToolRegistry.Handler() {
            public ToolResult call(Map<String, Object> args) { throw new IllegalStateException("kaboom"); }
        });
        ToolResult boom = bad.call("boom", new LinkedHashMap<String, Object>());
        check("tools: a throwing handler becomes a failed result", !boom.ok && boom.output.contains("kaboom"), boom.output);
    }

    // ---------- back_until and guard fallthrough ----------

    /** A search overlay with the keyboard up over the Wi-Fi settings page: two Backs to get home. */
    static final class BackUi implements Interpreter.Ui {
        int stage; // 0 search + keyboard, 1 search keyboard hidden, 2 settings main, 3 wifi page
        int backs;
        public PruneResult snapshot() {
            PruneResult t = new PruneResult();
            t.pkg = "com.android.settings";
            t.settled = true;
            PrunedNode n = new PrunedNode();
            n.idx = 1; n.role = "TXT"; n.enabled = true; n.x1 = 0; n.y1 = 0; n.x2 = 500; n.y2 = 100;
            if (stage >= 3) n.text = "Wi-Fi";
            else if (stage == 2) n.text = "Wi-Fi";
            else n.text = "accessi";
            t.nodes.add(n);
            return t;
        }
        public boolean launchApp(String pkg) { return true; }
        public boolean tap(PrunedNode n) { stage = 3; return true; }
        public boolean tapText(String s) { stage = 3; return true; }
        public boolean setText(PrunedNode n, String s) { return true; }
        public boolean hideKeyboard() { return true; }
        public boolean back() { backs++; if (stage == 0) stage = 1; else if (stage == 1) stage = 2; return true; }
        public boolean scroll(PrunedNode n, boolean forward) { return true; }
        public boolean waitFor(Condition c, int ms) { return Conditions.eval(c, snapshot()); }
    }

    static Map<String, Object> wifiWithGuard(boolean fallthrough) {
        List<Object> guards = new ArrayList<Object>();
        if (fallthrough) {
            guards.add(Y.map("id", "g1", "attached_to", "s1", "phase", "pre",
                    "when", Y.map("condition", "text_absent", "value", "Wi-Fi"),
                    "why", "back once", "do", Y.list(Y.map("action", "back"), Y.map("action", "retry_step")),
                    "verify", Y.map("condition", "text_present", "value", "Wi-Fi", "timeout_ms", Integer.valueOf(500))));
            guards.add(Y.map("id", "g2", "attached_to", "s1", "phase", "pre",
                    "when", Y.map("condition", "text_absent", "value", "Wi-Fi"),
                    "why", "back until Wi-Fi shows",
                    "do", Y.list(Y.map("action", "back_until", "value", "Wi-Fi", "tries", Integer.valueOf(4)), Y.map("action", "retry_step")),
                    "verify", Y.map("condition", "text_present", "value", "Wi-Fi", "timeout_ms", Integer.valueOf(500))));
        } else {
            guards.add(Y.map("id", "g1", "attached_to", "s1", "phase", "pre",
                    "when", Y.map("condition", "text_absent", "value", "Wi-Fi"),
                    "why", "back until Wi-Fi shows",
                    "do", Y.list(Y.map("action", "back_until", "value", "Wi-Fi", "tries", Integer.valueOf(4)), Y.map("action", "retry_step")),
                    "verify", Y.map("condition", "text_present", "value", "Wi-Fi", "timeout_ms", Integer.valueOf(500))));
        }
        return Y.map("skill_id", "wifi_guard_test", "title", "Wi-Fi", "version", Integer.valueOf(2),
                "target_app", Y.map("package", "com.android.settings", "tested_version_code", Long.valueOf(0)),
                "slots", Y.map(), "guards", Y.list(guards.toArray()),
                "steps", Y.list(Y.map("id", "s1", "action", "launch_app", "package", "com.android.settings", "net", "none",
                                "wait_for", Y.map("condition", "text_present", "value", "Wi-Fi", "timeout_ms", Integer.valueOf(500))),
                        Y.map("id", "s2", "action", "tap", "net", "none", "selector", Y.map("text", "Wi-Fi"))),
                "completion_check", Y.list(Y.map("condition", "text_present", "value", "Wi-Fi", "timeout_ms", Integer.valueOf(500))),
                "on_fail", Y.map("action", "halt_notify_and_rollback"));
    }

    static void testBackUntil() {
        check("actions: back_until is known to the runner", ActionSpec.known(ActionSpec.BACK_UNTIL), "");
        BackUi ui = new BackUi();
        Interpreter.Outcome o = new Interpreter().run(new SkillDoc(wifiWithGuard(false)), new HashMap<String, String>(), ui, new Silent());
        check("back_until: one back_until clears keyboard + search overlay and the job completes",
                o.ok && ui.backs == 2 && o.guardsFired.size() == 1, o.trace.toString() + " backs=" + ui.backs);

        // g1 (a single back) cannot verify with the keyboard up; g2 (back_until) can, so the run passes
        // and the trace keeps g1's failed verify row honest.
        BackUi ui2 = new BackUi();
        List<TraceEvent> events = new ArrayList<TraceEvent>();
        final List<TraceEvent> sink = events;
        Interpreter.Outcome o2 = new Interpreter().run(new SkillDoc(wifiWithGuard(true)), new HashMap<String, String>(), ui2,
                new Silent() { public void onEvent(TraceEvent e) { sink.add(e); } });
        boolean g1Failed = false, g2Fired = false;
        for (TraceEvent e : events) {
            if ("g1".equals(e.stepId) && !e.ok) g1Failed = true;
            if ("g2".equals(e.stepId) && e.ok) g2Fired = true;
        }
        check("guards: a failed verify is recorded, and a later guard for the same step can still clear the snag",
                o2.ok && g1Failed && g2Fired && o2.guardsFired.contains("g1") && o2.guardsFired.contains("g2"),
                o2.trace.toString());
        check("back_until: the heuristic compiles a back_until action with the start text",
                "back_until".equals(Y.str(HeuristicCompiler.compile("go back first", new FailureRecord(FailureRecord.VERIFY_FAILED, "s1", "x"),
                        new SkillDoc(wifiWithGuard(false))).fixActions.get(0), "action", "")), "");

        // A model that puts visible words in view_id ("Wi-Fi") still taps the right row.
        SlowPathAgent.Result mislabel = new SlowPathAgent().explore("tap wifi", null, new HashMap<String, String>(), new StuckUi() {
            public PruneResult snapshot() {
                PruneResult t = super.snapshot();
                t.nodes.get(0).text = "Wi-Fi";
                t.nodes.get(0).viewId = "android:id/title";
                return t;
            }
        }, new ScriptedEngine(new String[]{"{\"action\":\"tap\",\"view_id\":\"Wi-Fi\"}", "{\"action\":\"done\"}"}), new Silent(), 5);
        check("slow path: words placed in view_id are treated as text, not a missing id",
                mislabel.ok && mislabel.recorded.size() == 1 && "Wi-Fi".equals(mislabel.recorded.get(0).text),
                String.valueOf(mislabel.failure == null ? "" : mislabel.failure.message));

        // Calculator: the display and the key both say "7". A walk that tapped by resource id must
        // record the id alongside the words so replay binds the key, not an ambiguity.
        CalcUi calc = new CalcUi();
        SlowPathAgent.Result walk = new SlowPathAgent().explore("press 7", null, new HashMap<String, String>(), calc,
                new ScriptedEngine(new String[]{"{\"action\":\"tap\",\"view_id\":\"com.huawei.calculator:id/digit_7\"}", "{\"action\":\"done\"}"}),
                new Silent(), 5);
        check("calc: the walk tapped the key by id and finished", walk.ok && walk.recorded.size() == 1, String.valueOf(walk.failure == null ? "" : walk.failure.message));
        SkillSynthesizer.Result syn = SkillSynthesizer.fromTrace("press 7", "com.huawei.calculator", "Calculator", walk.recorded, "");
        check("calc: skill synthesis succeeds", syn.ok(), syn.problem);
        if (syn.ok()) {
            Map<String, Object> sel = Y.map(syn.skill.steps().get(1), "selector");
            check("calc: an ambiguous label keeps the view id next to the words",
                    "7".equals(Y.str(sel, "text", "")) && Y.str(sel, "view_id", "").endsWith("digit_7"), sel.toString());
            CalcUi replayUi = new CalcUi();
            Interpreter.Outcome replay = new Interpreter().run(syn.skill, new HashMap<String, String>(), replayUi, new Silent());
            check("calc: fast-path replay binds the key, not the display", replay.ok && replayUi.keyTapped && replayUi.displayTapped == false,
                    replay.trace.toString());
        }
    }

    /** Calculator screen where both the display and the key read "7"; only the key has id digit_7. */
    static final class CalcUi implements Interpreter.Ui {
        boolean keyTapped, displayTapped;
        public PruneResult snapshot() {
            PruneResult t = new PruneResult();
            t.pkg = "com.huawei.calculator";
            t.settled = true;
            PrunedNode display = new PrunedNode();
            display.idx = 1; display.role = "TXT"; display.text = "7"; display.enabled = true;
            display.x1 = 600; display.y1 = 100; display.x2 = 900; display.y2 = 200;
            PrunedNode key = new PrunedNode();
            key.idx = 2; key.role = "BTN"; key.text = "7"; key.viewId = "com.huawei.calculator:id/digit_7";
            key.enabled = true; key.clickable = true; key.x1 = 50; key.y1 = 1500; key.x2 = 250; key.y2 = 1700;
            t.nodes.add(display);
            t.nodes.add(key);
            return t;
        }
        public boolean launchApp(String pkg) { return true; }
        public boolean tap(PrunedNode n) {
            if (n != null && n.viewId.endsWith("digit_7")) keyTapped = true;
            else displayTapped = true;
            return true;
        }
        public boolean tapText(String s) { return true; }
        public boolean setText(PrunedNode n, String s) { return true; }
        public boolean hideKeyboard() { return true; }
        public boolean back() { return true; }
        public boolean scroll(PrunedNode n, boolean forward) { return true; }
        public boolean waitFor(Condition c, int ms) { return Conditions.eval(c, snapshot()); }
    }

}
