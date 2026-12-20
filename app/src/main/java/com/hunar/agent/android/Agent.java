package com.hunar.agent.android;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.hunar.agent.core.FailureRecord;
import com.hunar.agent.core.GuardPatch;
import com.hunar.agent.core.HarnessLoop;
import com.hunar.agent.core.HeuristicCompiler;
import com.hunar.agent.core.Interpreter;
import com.hunar.agent.core.Json;
import com.hunar.agent.core.Metrics;
import com.hunar.agent.core.OrderRoutine;
import com.hunar.agent.core.PatchValidator;
import com.hunar.agent.core.PruneResult;
import com.hunar.agent.core.RunRecord;
import com.hunar.agent.core.SafetyGate;
import com.hunar.agent.core.SkillDoc;
import com.hunar.agent.core.SkillRouter;
import com.hunar.agent.core.SkillPatch;
import com.hunar.agent.core.SkillSynthesizer;
import com.hunar.agent.core.SkillYaml;
import com.hunar.agent.core.SlowPathAgent;
import com.hunar.agent.core.ToolRegistry;
import com.hunar.agent.core.TraceEvent;
import com.hunar.agent.core.TravelPlan;
import com.hunar.agent.core.Y;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Orchestrates one job end to end: deterministic run, stop on a snag, compile one guard,
 * ask for one tap, unload the model, then replay with zero LLM.
 */
public final class Agent {
    private static final String TAG = "HunarAgent";
    private static Agent instance;

    public interface Observer {
        void onAgentState();
    }

    public final SkillRepo repo;
    public final RunLogDb log;
    public final EngineManager engine;

    private final Context ctx;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final CopyOnWriteArrayList<Observer> observers = new CopyOnWriteArrayList<Observer>();
    private final Handler main = new Handler(Looper.getMainLooper());

    public volatile String status = "idle";
    public volatile String statusDetail = "";
    public volatile String lastBanner = "";
    public volatile String lastTrace = "";
    public volatile String engineNote = "";
    public volatile FailureRecord lastFailure;
    public volatile String stagedPreview = "";
    public volatile String stagedWhy = "";
    public volatile String stagedRunId = "";
    public volatile int stagedVersion;
    public volatile String activeSkillId = "";
    /** Set when a job cannot start until the person gives one value, such as a one-time code. */
    public volatile String waitingSlot = "";
    private volatile String waitingSkillId = "";
    public final java.util.List<com.hunar.agent.core.TraceEvent> thread =
            new java.util.concurrent.CopyOnWriteArrayList<com.hunar.agent.core.TraceEvent>();
    public volatile String lastImagePath = "";
    public final com.hunar.agent.core.VisionEngine vision = new com.hunar.agent.core.VisionSlot();
    public volatile int lastRepeatPass;
    public volatile int lastRepeatTotal;
    public final List<String> travelEvents=new CopyOnWriteArrayList<>();
    public volatile boolean travelRunning;
    public volatile TravelRunner.Result travelResult;

    private Agent(Context c) {
        ctx = c.getApplicationContext();
        repo = new SkillRepo(ctx);
        log = new RunLogDb(ctx);
        engine = new EngineManager(ctx);
        repo.seedIfEmpty();
        List<String> ids = repo.ids();
        activeSkillId = ids.isEmpty() ? "" : ids.get(0);
    }

    public static synchronized Agent get(Context c) {
        if (instance == null) instance = new Agent(c);
        return instance;
    }

    interface OrderDraftCallback {
        void finished(OrderRoutine.Fields fields, long elapsedMs, String error);
    }

    /** Order learning uses the same serialized, phone-local engine as the other slow paths. */
    void draftOrder(String message, OrderDraftCallback callback) {
        io.execute(() -> {
            long started = android.os.SystemClock.elapsedRealtime();
            OrderRoutine.Fields fields = null;
            String error = "";
            if (!EngineManager.K_LLAMABRO.equals(engine.kind())) {
                error = "Attach the local model in Model, or enter the fields yourself.";
            } else {
                try {
                    engine.load();
                    String reply = engine.engine().complete(OrderRoutine.prompt(message), 220);
                    fields = OrderRoutine.Fields.fromJson(reply);
                } catch (Exception exception) {
                    error = "The local model could not read this order. Enter the fields to teach me.";
                    Log.w(TAG, "Order extraction failed", exception);
                } finally {
                    try {
                        engine.unload();
                    } catch (RuntimeException exception) {
                        fields = null;
                        error = "The model did not finish cleanly. Enter the fields to teach me.";
                        Log.w(TAG, "Order model unload failed", exception);
                    }
                }
            }
            OrderRoutine.Fields result = fields;
            String reason = error;
            long elapsedMs = android.os.SystemClock.elapsedRealtime() - started;
            main.post(() -> callback.finished(result, elapsedMs, reason));
        });
    }

    interface TripPlanCallback { void finished(TravelPlan plan,String error); }
    void planTrip(String request,TripPlanCallback callback){
        io.execute(() -> {
            TravelPlan draft=null;String error="";
            if(!EngineManager.K_LLAMABRO.equals(engine.kind()))error="Attach the local model or enter the trip fields directly.";
            else try{
                engine.load();draft=TravelPlan.fromJson(engine.engine().complete(TravelPlan.prompt(request),180));
                if(draft==null)error="The local model did not return a trip plan.";
                else if(!draft.problem().isEmpty())error=draft.problem();
            }catch(Exception ex){error="Local planning failed. Enter the trip fields directly.";}
            finally{engine.unload();}
            TravelPlan result=draft;String reason=error;main.post(()->callback.finished(result,reason));
        });
    }

    void runTravel(TravelPlan plan,String passenger,boolean allowCheckout){
        if(travelRunning)return;
        travelEvents.clear();travelResult=null;travelRunning=true;cancelRequested=false;
        status="travel";statusDetail="Preparing live booking";notifyObservers();
        io.execute(()->{
            HunarAccessibilityService svc=HunarAccessibilityService.get();
            if(svc==null){
                TravelRunner.Result missing=new TravelRunner.Result();missing.outcome="Enable Hunar accessibility to run the booking workflow.";
                travelResult=missing;travelRunning=false;status="paused";statusDetail=missing.outcome;notifyObservers();return;
            }
            keepAwake(svc,true);
            if(svc.overlay()!=null)svc.overlay().hideAll();
            TravelRunner.Result result;
            try{
                result=new TravelRunner(svc,plan,passenger,allowCheckout,()->cancelRequested,message->{
                    travelEvents.add(message);statusDetail=message;
                    if(svc.overlay()!=null)svc.overlay().showBanner("Hunar · "+message,!message.startsWith("Paused"));
                    notifyObservers();
                }).run();
            }finally{keepAwake(svc,false);}
            travelResult=result;travelRunning=false;status=result.paymentReady?"done":"paused";statusDetail=result.outcome;
            RunRecord record=new RunRecord();record.skillId="travel_redbus";record.skillVersion=1;record.path="fast";
            record.ok=result.paymentReady;record.stepsRun=result.actions;record.latencyMs=result.elapsedMs;
            record.note="Live redBus workflow · verified screen transitions · "+(result.visionUsed?"visual seat detection":"seat not selected");
            if(!result.paymentReady){record.failureKind="travel_paused";record.failureMessage=result.outcome;}
            log.insert(record);
            if(svc.overlay()!=null){svc.overlay().showPill();svc.overlay().setPill(result.paymentReady?"Hunar · checkout ready":"Hunar · paused");}
            notifyObservers();
        });
    }

    public void addObserver(Observer o) {
        if (!observers.contains(o)) observers.add(o);
    }

    public void removeObserver(Observer o) {
        observers.remove(o);
    }

    public void notifyObservers() {
        main.post(new Runnable() {
            public void run() {
                for (Observer o : observers) o.onAgentState();
            }
        });
    }

    public Metrics metrics() {
        List<Map<String, Object>> ledger = new ArrayList<Map<String, Object>>();
        for (String id : repo.ids()) ledger.addAll(repo.ledger(id));
        return Metrics.compute(log.all(500), ledger);
    }

    /** One user turn in the thread, and the entry point the chat bar calls. */
    public void submit(final String text) {
        if (text == null || text.trim().isEmpty()) return;
        final String said = text.trim();
        com.hunar.agent.core.TraceEvent turn = new com.hunar.agent.core.TraceEvent();
        turn.kind = "user";
        turn.detail = said;
        thread.add(turn);
        notifyObservers();

        if (!waitingSlot.isEmpty() && "needs_value".equals(status)) {
            String slot = waitingSlot;
            String id = waitingSkillId;
            Map<String, String> slots = defaultSlots(id);
            slots.put(slot, said);
            waitingSlot = "";
            waitingSkillId = "";
            runSkill(id, slots);
            return;
        }
        if ("staged".equals(status)
                && SkillRepo.KIND_CREATE.equals(Y.str(repo.pendingMeta(activeSkillId), "kind", ""))) {
            say("That new job is waiting on the card. Tap Keep if it looks right, or Discard.");
            return;
        }
        if ("paused".equals(status) || "staged".equals(status)) {
            compileFix(said);
            return;
        }
        if (isLearnRequest(said)) {
            learn(learnGoal(said));
            return;
        }
        SkillRouter.Match m = route(said);
        if (m.confident()) {
            Map<String, String> slots = defaultSlots(m.skill.id);
            if (slots.containsKey("body")) slots.put("body", said);
            runSkill(m.skill.id, slots);
            return;
        }
        if (m.skill != null && m.runnerUp != null) {
            say("That could be \"" + m.skill.title + "\" or \"" + m.runnerUp.title
                    + "\". Tell me which one and I will run it.");
            return;
        }
        // No saved skill fits: hand the sentence to the on-device harness (chat, tools, web, code,
        // or a hand-off to automate_phone). The model is the compiler here, not the fast path.
        harness(said);
    }

    /** Stops a running harness or slow-path walk at the next safe point. */
    public void cancel() {
        cancelRequested = true;
        statusDetail = "stopping...";
        notifyObservers();
    }

    public volatile boolean cancelRequested;

    private final java.util.List<Map<String, Object>> conversation = new ArrayList<Map<String, Object>>();

    /** The all-in-one harness: chat, code, live web, memory and skills through Qwen 3.5 4B. */
    public void harness(final String text) {
        if (text == null || text.trim().isEmpty()) return;
        final String said = text.trim();
        io.execute(new Runnable() {
            public void run() {
                HunarAccessibilityService svc = HunarAccessibilityService.get();
                String kind = engine.kind();
                if (kind == null || kind.isEmpty() || EngineManager.K_STUB.equals(kind)) {
                    say("Chat, web and tools need the local Qwen model. Open Model and attach or download one; "
                            + "saved skills still run on the fast path without it.");
                    return;
                }
                final String runId = "harness-" + System.currentTimeMillis();
                final long started = System.currentTimeMillis();
                status = "harness";
                statusDetail = "thinking with Qwen 3.5 4B";
                cancelRequested = false;
                keepAwake(svc, true);
                notifyObservers();
                HarnessLoop.Result res = null;
                String failure = "";
                try {
                    engine.load();
                    ToolRegistry reg = HarnessTools.build(ctx, Agent.this);
                    res = HarnessLoop.run(engine.engine(), reg, said, conversation, repo.userMemory(), repo.deviceMemory(),
                            HarnessLoop.MAX_TOOL_TURNS, new HarnessLoop.Listener() {
                                public void onToolEvent(com.hunar.agent.core.TraceEvent ev) {
                                    com.hunar.agent.core.TraceEvent e = new com.hunar.agent.core.TraceEvent(TraceEvent.TOOL,
                                            ev.stepId, ev.action, ev.target, ev.result, ev.ok, ev.latencyMs);
                                    e.runId = runId;
                                    e.net = ev.net;
                                    e.detail = ev.detail;
                                    e.code = ev.code;
                                    e.language = ev.language;
                                    e.filename = ev.filename;
                                    thread.add(e);
                                    notifyObservers();
                                }
                            }, new HarnessLoop.Cancel() {
                                public boolean cancelled() { return cancelRequested; }
                            });
                } catch (Exception e) {
                    String why = e.getMessage();
                    failure = "The model could not start: " + (why == null || why.trim().isEmpty() ? "unknown error" : why);
                } finally {
                    engine.unload();
                    keepAwake(svc, false);
                }
                if (res == null) {
                    say(failure);
                    status = "idle";
                    statusDetail = "";
                    cancelRequested = false;
                    notifyObservers();
                    return;
                }
                String answer = res.answer;
                HarnessLoop.appendExchange(conversation, said, answer);
                com.hunar.agent.core.TraceEvent say = new com.hunar.agent.core.TraceEvent();
                say.kind = TraceEvent.SAY;
                say.runId = runId;
                say.detail = answer;
                thread.add(say);
                com.hunar.agent.core.TraceEvent summary = new com.hunar.agent.core.TraceEvent();
                summary.kind = TraceEvent.SUMMARY;
                summary.runId = runId;
                summary.stepId = String.valueOf(res.toolTurns);
                summary.detail = "0";
                summary.ok = !res.cancelled;
                summary.path = "harness";
                summary.modelConsulted = true;
                summary.promptChars = res.promptChars;
                summary.guardsFired = res.toolTurns;
                summary.latencyMs = System.currentTimeMillis() - started;
                thread.add(summary);
                status = "idle";
                statusDetail = "";
                cancelRequested = false;
                notifyObservers();

                if (res.cancelled) return;
                if (!res.pendingSkillId.isEmpty() && repo.currentYaml(res.pendingSkillId) != null) {
                    runSkill(res.pendingSkillId, defaultSlots(res.pendingSkillId));
                    return;
                }
                if (!res.pendingGoal.isEmpty()) {
                    SkillRouter.Match m = route(res.pendingGoal);
                    if (m.confident()) {
                        Map<String, String> slots = defaultSlots(m.skill.id);
                        if (slots.containsKey("body")) slots.put("body", res.pendingGoal);
                        runSkill(m.skill.id, slots);
                    } else {
                        learn(res.pendingGoal);
                    }
                }
            }
        });
    }

    public static final String LEARN_WORD = "learn";
    public static final String TEACH_WORD = "teach me";

    /** "learn book a train" or "teach me book a train" both start a walk. */
    static boolean isLearnRequest(String said) {
        String s = said == null ? "" : said.trim().toLowerCase();
        return s.equals(LEARN_WORD) || s.equals("teach") || s.startsWith(LEARN_WORD + " ")
                || s.startsWith(TEACH_WORD + " ") || s.startsWith("teach ");
    }

    static String learnGoal(String said) {
        String s = said == null ? "" : said.trim();
        String lower = s.toLowerCase();
        if (lower.startsWith(TEACH_WORD)) return s.substring(TEACH_WORD.length()).trim();
        if (lower.startsWith("teach")) return s.substring(5).trim();
        if (lower.startsWith(LEARN_WORD)) return s.substring(LEARN_WORD.length()).trim();
        return s;
    }

    /** The skills the router chooses between, from the level-0 headers. */
    public java.util.List<SkillRouter.Candidate> candidates() {
        java.util.List<SkillRouter.Candidate> out = new java.util.ArrayList<SkillRouter.Candidate>();
        for (Map<String, Object> header : repo.index()) {
            String id = Y.str(header, "skill_id", "");
            if (id.isEmpty()) continue;
            String title = Y.str(header, "title", "");
            String app = Y.str(header, "app_label", "");
            List<Object> phrases = Y.list(header, "voice_phrases");
            if (title.isEmpty() || phrases.isEmpty()) {
                // an index written by an older build: read that one skill instead
                SkillDoc d = repo.current(id);
                if (title.isEmpty()) title = d.title();
                if (app.isEmpty()) app = d.appLabel();
                if (phrases.isEmpty()) phrases = d.voicePhrases();
            }
            out.add(SkillRouter.Candidate.of(id, title, app, phrases));
        }
        return out;
    }

    public SkillRouter.Match route(String said) {
        return SkillRouter.route(said, candidates());
    }

    /** Plain sentence in the thread. */
    void say(String text) {
        com.hunar.agent.core.TraceEvent t = new com.hunar.agent.core.TraceEvent();
        t.kind = com.hunar.agent.core.TraceEvent.SAY;
        t.detail = text;
        thread.add(t);
        notifyObservers();
    }

    String appLabel(String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return "";
        try {
            android.content.pm.PackageManager pm = ctx.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg.trim(), 0)));
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Walks whatever app is in front, once, with the model, and writes down what worked as a skill.
     * Nothing is saved until the person keeps it: the draft waits on the same one-tap card a guard
     * does.
     */
    public void learn(final String goal) {
        final String g = goal == null ? "" : goal.trim();
        if (g.isEmpty()) {
            say("Tell me the job first, then tap Teach.");
            return;
        }
        io.execute(new Runnable() {
            public void run() {
                HunarAccessibilityService svc = HunarAccessibilityService.get();
                if (svc == null) {
                    status = "error";
                    statusDetail = "Accessibility service is off. Turn Hunar on in Settings > Accessibility.";
                    say(statusDetail);
                    notifyObservers();
                    return;
                }
                if (EngineManager.K_STUB.equals(engine.kind())) {
                    say("Learning a new job needs a model. Attach one under Model, then ask me again.");
                    return;
                }
                String pkg = svc.foregroundPackage();
                String label = appLabel(pkg);
                status = "learning";
                statusDetail = "walking " + (label.isEmpty() ? "this app" : label) + " once";
                say("I will try this once, slowly, and write down what worked.");
                notifyObservers();

                final int[] lastRows = new int[]{0};
                keepAwake(svc, true);
                final ExecutorUi live = new ExecutorUi(svc);
                Interpreter.Ui counting = new Interpreter.Ui() {
                    public PruneResult snapshot() {
                        PruneResult t = live.snapshot();
                        if (t != null) lastRows[0] = t.prunedCount();
                        return t;
                    }
                    public boolean launchApp(String p) { return live.launchApp(p); }
                    public boolean tap(com.hunar.agent.core.PrunedNode n) { return live.tap(n); }
                    public boolean tapText(String s) { return live.tapText(s); }
                    public boolean setText(com.hunar.agent.core.PrunedNode n, String s) { return live.setText(n, s); }
                    public boolean hideKeyboard() { return live.hideKeyboard(); }
                    public boolean back() { return live.back(); }
                    public boolean scroll(com.hunar.agent.core.PrunedNode n, boolean f) { return live.scroll(n, f); }
                    public boolean waitFor(com.hunar.agent.core.Condition c, int ms) { return live.waitFor(c, ms); }
                    public boolean openUrl(String url) { return live.openUrl(url); }
                    public boolean home() { return live.home(); }
                    public String resolveApp(String nameOrPkg) { return live.resolveApp(nameOrPkg); }
                };
                long startedAt = System.currentTimeMillis();
                SlowPathAgent.Result r;
                try {
                    engine.load();
                    r = new SlowPathAgent().explore(g, null, new LinkedHashMap<String, String>(),
                            counting, engine.engine(), new LiveListener(svc),
                            SlowPathAgent.MAX_LEARN_ACTIONS);
                } catch (Exception e) {
                    String why = e.getMessage();
                    if (why == null || why.trim().isEmpty()) why = "the model did not answer.";
                    say("I could not walk it. " + why);
                    status = "idle";
                    statusDetail = "";
                    notifyObservers();
                    return;
                } finally {
                    engine.unload();
                    keepAwake(svc, false);
                }

                // The walk is shown as a run block, so the person can see what it did before keeping it.
                String runId = "learn-" + System.currentTimeMillis();
                for (int i = 0; i < thread.size(); i++) {
                    com.hunar.agent.core.TraceEvent e = thread.get(i);
                    if (e.runId.isEmpty() && (com.hunar.agent.core.TraceEvent.ACTION.equals(e.kind)
                            || com.hunar.agent.core.TraceEvent.GUARD.equals(e.kind)
                            || com.hunar.agent.core.TraceEvent.NOTE.equals(e.kind))) {
                        e.runId = runId;
                    }
                }
                com.hunar.agent.core.TraceEvent summary = new com.hunar.agent.core.TraceEvent();
                summary.kind = com.hunar.agent.core.TraceEvent.SUMMARY;
                summary.runId = runId;
                summary.stepId = String.valueOf(r.recorded.size());
                summary.detail = String.valueOf(lastRows[0]);
                summary.ok = r.reachedGoal || r.blockedBySafety;
                summary.path = "slow";
                summary.modelConsulted = true;
                summary.latencyMs = System.currentTimeMillis() - startedAt;
                thread.add(summary);

                // A clean finish or a clean safety stop is a walk worth writing down. A login/CAPTCHA
                // wall or a loop pauses honestly for the person instead.
                if (!r.reachedGoal && !r.blockedBySafety) {
                    String why = r.askUser != null && !r.askUser.trim().isEmpty() ? r.askUser
                            : (r.failure == null ? "something did not look right" : r.failure.message);
                    if (FailureRecord.ASK_USER.equals(r.failure == null ? "" : r.failure.kind)) {
                        say("I need you for this step: " + why);
                    } else if (FailureRecord.LOOP_DETECTED.equals(r.failure == null ? "" : r.failure.kind)) {
                        say("I stopped: " + why);
                    } else {
                        say("I stopped: " + why);
                    }
                    lastFailure = r.failure == null ? new FailureRecord(FailureRecord.UNKNOWN, "", why) : r.failure;
                    status = "paused";
                    statusDetail = why;
                    notifyObservers();
                    return;
                }
                // A typed value proves the finish only when typing was the last thing the walk did
                // (a note body still on screen). After a launch/tap, the final app in the foreground
                // is the honest completion check, not an earlier typed word.
                String done = "";
                com.hunar.agent.core.RecordedStep lastRec = r.recorded.isEmpty() ? null : r.recorded.get(r.recorded.size() - 1);
                if (lastRec != null && com.hunar.agent.core.ActionSpec.TYPE.equals(lastRec.action)
                        && lastRec.value != null && !lastRec.value.trim().isEmpty()) {
                    done = lastRec.value.trim();
                }
                // A browser job that only opened a URL has no launch package to name as its app.
                String startLabel = label;
                String startPkg = pkg;
                for (com.hunar.agent.core.RecordedStep rs : r.recorded) {
                    if (com.hunar.agent.core.ActionSpec.LAUNCH_APP.equals(rs.action) && rs.pkg != null && !rs.pkg.trim().isEmpty()) {
                        startPkg = rs.pkg.trim();
                        String l = appLabel(startPkg);
                        startLabel = l.isEmpty() ? startPkg : l;
                        break;
                    }
                }
                SkillSynthesizer.Result syn = SkillSynthesizer.fromTrace(g, startPkg, startLabel, r.recorded, done);
                if (!syn.ok()) {
                    if (r.blockedBySafety) {
                        say(SafetyGate.BLOCK_HEADLINE + ". I stopped before any payment step and did not write a skill because "
                                + syn.problem + ".");
                    } else {
                        say("I stopped before writing that down. " + syn.problem + ".");
                    }
                    status = r.blockedBySafety ? "paused" : "idle";
                    statusDetail = r.blockedBySafety ? SafetyGate.BLOCK_HEADLINE : "";
                    if (r.blockedBySafety) lastFailure = r.failure;
                    notifyObservers();
                    return;
                }
                String id = syn.skill.id();
                if (repo.currentYaml(id) != null) {
                    say("I already have a job called \"" + syn.skill.title() + "\", so I did not overwrite it.");
                    status = "idle";
                    statusDetail = "";
                    notifyObservers();
                    return;
                }
                String where = startLabel.isEmpty() ? startPkg : startLabel;
                String whyStage = r.blockedBySafety
                        ? SafetyGate.BLOCK_HEADLINE + " - learned the flow up to the payment screen in " + where + ", and it will stop there again"
                        : "learned from one run in " + where;
                repo.stagePending(id, syn.skill.toYaml(), "", "", whyStage,
                        "model", SkillRepo.KIND_CREATE);
                activeSkillId = id;
                stagedWhy = whyStage;
                stagedPreview = SkillSynthesizer.preview(syn.skill);
                stagedVersion = 1;
                status = "staged";
                statusDetail = r.blockedBySafety ? SafetyGate.BLOCK_HEADLINE : "a new job is waiting for one tap";
                if (r.blockedBySafety) {
                    say(SafetyGate.BLOCK_HEADLINE + ". I walked " + r.recorded.size()
                            + " steps to the payment page and did not tap anything there. Keep it if you want those steps replayed without the model.");
                } else {
                    say("That took " + r.recorded.size() + " steps. Keep it and it runs from the file next time, with no model.");
                }
                if (svc.overlay() != null) {
                    svc.overlay().showApproval(r.blockedBySafety ? "Payment blocked - keep this flow?" : "Keep this job?",
                            stagedWhy, stagedPreview, "new skill - " + id, approveCallbacks(svc));
                    svc.overlay().setPill(r.blockedBySafety ? "Hunar - stopped at payment" : "Hunar - keep this job?");
                }
                notifyObservers();
            }
        });
    }

    /** An attached image is a turn. Reading it needs a vision model, so the slot answers honestly. */
    public void attachImage(final android.net.Uri uri) {
        io.execute(new Runnable() {
            public void run() {
                try {
                    java.io.InputStream in = ctx.getContentResolver().openInputStream(uri);
                    java.io.File dir = new java.io.File(ctx.getFilesDir(), "images");
                    dir.mkdirs();
                    java.io.File out = new java.io.File(dir, "turn-" + System.currentTimeMillis() + ".jpg");
                    java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                    fos.close();
                    in.close();
                    lastImagePath = out.getAbsolutePath();
                    com.hunar.agent.core.TraceEvent t = new com.hunar.agent.core.TraceEvent();
                    t.kind = "image";
                    t.detail = lastImagePath;
                    t.result = "attached";
                    thread.add(t);
                    ModelStore ms = new ModelStore(ctx);
                    if (EngineManager.K_LLAMABRO.equals(engine.kind()) && ms.visionReady()) {
                        com.hunar.agent.core.TraceEvent v = new com.hunar.agent.core.TraceEvent();
                        v.kind = com.hunar.agent.core.TraceEvent.VISION;
                        v.detail = "reading the image with the vision encoder";
                        v.result = "running";
                        thread.add(v);
                        notifyObservers();
                        try {
                            engine.load();
                            com.hunar.agent.core.InferenceEngine e = engine.engine();
                            if (e instanceof LlamaBroEngine) {
                                byte[] bytes = java.nio.file.Files.readAllBytes(out.toPath());
                                String answer = ((LlamaBroEngine) e).completeWithImage(bytes,
                                        "What is on this screen? Name the app and the controls you can see. "
                                                + "Two sentences at most.", 256);
                                com.hunar.agent.core.TraceEvent say = new com.hunar.agent.core.TraceEvent();
                                say.kind = com.hunar.agent.core.TraceEvent.SAY;
                                say.detail = (answer == null || answer.trim().isEmpty())
                                        ? "I looked at the image and got nothing back." : answer.trim();
                                thread.add(say);
                            }
                        } catch (Exception ex) {
                            String why = ex.getMessage();
                            if (why == null || why.isEmpty()) why = "the model did not answer.";
                            com.hunar.agent.core.TraceEvent v2 = new com.hunar.agent.core.TraceEvent();
                            v2.kind = com.hunar.agent.core.TraceEvent.VISION;
                            v2.ok = false;
                            v2.detail = "I could not read that image. " + why;
                            thread.add(v2);
                        } finally {
                            engine.unload();
                            notifyObservers();
                        }
                    } else {
                        com.hunar.agent.core.TraceEvent v = new com.hunar.agent.core.TraceEvent(
                                com.hunar.agent.core.TraceEvent.VISION, "-", "vision", "no vision model in this build", "slot", false, 0);
                        v.detail = vision.unavailableReason();
                        thread.add(v);
                    }
                } catch (Exception e) {
                    com.hunar.agent.core.TraceEvent t = new com.hunar.agent.core.TraceEvent();
                    t.kind = "note";
                    t.detail = "could not attach that image: " + e.getMessage();
                    t.ok = false;
                    thread.add(t);
                }
                notifyObservers();
            }
        });
    }

    public void runSkill(final String skillId, final Map<String, String> slots) {
        activeSkillId = skillId;
        io.execute(new Runnable() {
            public void run() {
                HunarAccessibilityService svc = HunarAccessibilityService.get();
                if (svc == null) {
                    status = "error";
                    statusDetail = "Accessibility service is off. Turn Hunar on in Settings > Accessibility.";
                    notifyObservers();
                    return;
                }
                status = "running";
                statusDetail = "";
                lastTrace = "";
                notifyObservers();
                if (svc.overlay() != null) svc.overlay().setPill("Hunar - running");
                keepAwake(svc, true);

                final String runId = "run-" + System.currentTimeMillis();
                SkillDoc skill = repo.current(skillId);
                List<String> missing = com.hunar.agent.core.SlotBinder.missingRequired(skill.slots(), slots);
                if (!missing.isEmpty()) {
                    String slot = missing.get(0);
                    waitingSlot = slot;
                    waitingSkillId = skillId;
                    status = "needs_value";
                    statusDetail = "waiting for " + spokenSlot(slot);
                    say("I need " + spokenSlot(slot) + " before I can start. Type it here and I will go straight on, "
                            + "and I will not keep it after this run.");
                    keepAwake(svc, false);
                    notifyObservers();
                    return;
                }
                String note = "";
                long tested = skill.testedVersionCode();
                long installed = installedVersionCode(skill.targetPkg());
                if (tested > 0 && installed > 0 && tested != installed) {
                    note = "target app changed: tested on " + tested + ", installed " + installed;
                    repo.appendDeviceFact(skill.targetPkg() + " versionCode " + installed + " (skill tested on " + tested + ")");
                }

                com.hunar.agent.core.Staleness stale = com.hunar.agent.core.Staleness.check(
                        skill.targetPkg(), skill.testedVersionCode(), installedVersionCode(skill.targetPkg()));
                if (stale.block) {
                    com.hunar.agent.core.TraceEvent say = new com.hunar.agent.core.TraceEvent();
                    say.kind = com.hunar.agent.core.TraceEvent.SAY;
                    say.detail = stale.say;
                    thread.add(say);
                    status = "idle";
                    statusDetail = stale.say;
                    keepAwake(svc, false);
                    notifyObservers();
                    return;
                }
                if (stale.warn) {
                    com.hunar.agent.core.TraceEvent say = new com.hunar.agent.core.TraceEvent();
                    say.kind = com.hunar.agent.core.TraceEvent.SAY;
                    say.detail = stale.say;
                    thread.add(say);
                }

                Interpreter interp = new Interpreter();
                Interpreter.Outcome o = interp.run(skill, slots, new ExecutorUi(svc), new LiveListener(svc));

                RunRecord r = new RunRecord();
                r.skillId = skillId;
                r.skillVersion = skill.version();
                r.path = "fast";
                r.ok = o.ok;
                r.failureKind = o.failureKind;
                r.failureMessage = o.failureMessage;
                r.stepsRun = o.stepsRun;
                r.guardsFired.addAll(o.guardsFired);
                r.latencyMs = o.latencyMs();
                r.llmLoaded = engine.isLoaded();
                r.note = note;
                log.insert(r);

                lastTrace = join(o.trace);
                for (int i = 0; i < thread.size(); i++) {
                    com.hunar.agent.core.TraceEvent e = thread.get(i);
                    if (e.runId.isEmpty() && (com.hunar.agent.core.TraceEvent.ACTION.equals(e.kind)
                            || com.hunar.agent.core.TraceEvent.GUARD.equals(e.kind)
                            || com.hunar.agent.core.TraceEvent.PAUSE.equals(e.kind)
                            || com.hunar.agent.core.TraceEvent.NOTE.equals(e.kind))) {
                        e.runId = runId;
                    }
                }
                com.hunar.agent.core.TraceEvent say = new com.hunar.agent.core.TraceEvent();
                say.kind = com.hunar.agent.core.TraceEvent.SAY;
                say.runId = runId;
                say.detail = o.ok ? spokenSuccess(skill) : spokenFailure(o.failure);
                thread.add(say);
                com.hunar.agent.core.TraceEvent summary = new com.hunar.agent.core.TraceEvent();
                summary.kind = com.hunar.agent.core.TraceEvent.SUMMARY;
                summary.runId = runId;
                summary.stepId = String.valueOf(o.stepsRun);
                summary.latencyMs = o.latencyMs();
                summary.detail = String.valueOf(o.lastScreenRows);
                summary.ok = o.ok;
                summary.path = r.path;
                summary.modelConsulted = r.llmLoaded || r.promptChars > 0;
                summary.promptChars = r.promptChars;
                summary.guardsFired = o.guardsFired.size();
                thread.add(summary);
                if (o.ok) {
                    com.hunar.agent.core.TraceEvent foot = new com.hunar.agent.core.TraceEvent();
                    foot.kind = com.hunar.agent.core.TraceEvent.NOTE;
                    foot.action = "footer";
                    foot.detail = "0 MB LLM  0 tokens  "
                            + String.format(java.util.Locale.US, "%.1fs", o.latencyMs() / 1000.0)
                            + "  " + o.lastScreenRows + " rows read";
                    thread.add(foot);
                    status = "done";
                    lastBanner = r.banner();
                    statusDetail = lastBanner;
                    lastFailure = null;
                    if (svc.overlay() != null) {
                        svc.overlay().showBanner(lastBanner + " - " + skill.id(), true);
                        svc.overlay().setPill("Hunar - idle");
                    }
                } else {
                    lastFailure = o.failure;
                    status = "paused";
                    statusDetail = o.failure == null ? o.failureMessage : o.failure.headline();
                    if (svc.overlay() != null) {
                        svc.overlay().setPill("Hunar - needs a fix");
                        svc.overlay().showFixCapture(o.failure.headline(), o.failureMessage, fixCallbacks(svc));
                    }
                }
                keepAwake(svc, false);
                notifyObservers();
            }
        });
    }

    private static void keepAwake(HunarAccessibilityService svc, boolean on) {
        if (svc != null && svc.overlay() != null) svc.overlay().setKeepScreenOn(on);
    }

    private OverlayController.Callbacks fixCallbacks(final HunarAccessibilityService svc) {
        return new OverlayController.Callbacks() {
            public void onApprove() { }

            public void onCancel() {
                status = "idle";
                statusDetail = "cancelled";
                if (svc.overlay() != null) svc.overlay().setPill("Hunar - idle");
                notifyObservers();
            }

            public void onCompile(String fixText) {
                compileFix(fixText);
            }
        };
    }

    /** Compiles one guard from the user's own words. The model, if any, is unloaded before this returns. */
    public void compileFix(final String fixText) {
        io.execute(new Runnable() {
            public void run() {
                status = "compiling";
                statusDetail = "working out the change";
                notifyObservers();
                HunarAccessibilityService svc = HunarAccessibilityService.get();
                keepAwake(svc, true);
                SkillDoc skill = repo.current(activeSkillId);
                FailureRecord failure = lastFailure == null
                        ? new FailureRecord(FailureRecord.UNKNOWN, "", "no recorded failure") : lastFailure;
                PruneResult tree = svc == null ? null : svc.snapshot();
                SkillPatch patch = null;
                String source = "rule";
                engineNote = "";

                // A correction the rule compiler understands is compiled on the phone with no model
                // load at all. The model is only consulted when no specific rule recognises the words.
                SkillPatch rulePatch = SkillPatch.fromText(fixText, failure, skill);
                boolean specificRule = rulePatch.source != null && !"rule-default".equals(rulePatch.source);

                if (!specificRule && !EngineManager.K_STUB.equals(engine.kind())) {
                    try {
                        engine.load();
                        String prompt = SlowPathAgent.buildPatchPrompt(failure, tree, fixText, skill);
                        String reply = engine.engine().complete(prompt, 640);
                        Map<String, Object> parsed = Json.parseObjectLoose(reply);
                        SkillPatch fromModel = SkillPatch.fromJson(parsed);
                        List<String> problems = fromModel == null
                                ? java.util.Collections.singletonList("empty patch")
                                : fromModel.problems(skill);
                        if (problems.isEmpty()) {
                            patch = fromModel;
                            source = "model";
                        } else {
                            engineNote = "model patch rejected: " + problems;
                        }
                    } catch (Exception e) {
                        engineNote = "engine unavailable: " + e.getMessage();
                        Log.w(TAG, "compile via engine failed: " + e.getMessage());
                    } finally {
                        // the model goes away the moment the change is worked out
                        engine.unload();
                    }
                }
                if (patch == null) {
                    patch = rulePatch;
                    source = patch.source == null ? "rule" : patch.source;
                }
                List<String> problems = patch.problems(skill);
                if (!problems.isEmpty()) {
                    say("I could not turn that into a change I trust: " + problems.get(0) + ".");
                    status = "paused";
                    statusDetail = problems.get(0);
                    keepAwake(svc, false);
                    notifyObservers();
                    return;
                }

                Map<String, Object> newRoot = patch.applyTo(skill.root);
                String yaml = SkillYaml.dump(newRoot);
                repo.stagePending(activeSkillId, yaml, patch.label(), failure.kind, patch.why, source,
                        SkillRepo.KIND_GUARD);

                final String fixRunId = "fix-" + System.currentTimeMillis();
                stagedRunId = fixRunId;
                com.hunar.agent.core.TraceEvent staged = new com.hunar.agent.core.TraceEvent();
                staged.kind = com.hunar.agent.core.TraceEvent.GUARD_STAGED;
                staged.runId = fixRunId;
                staged.detail = patch.why;
                staged.action = patch.label();
                staged.result = source;
                thread.add(staged);
                stagedPreview = patch.preview();
                stagedWhy = patch.why;
                stagedVersion = skill.version() + 1;
                status = "staged";
                statusDetail = "a change is waiting for one tap";
                if (svc != null && svc.overlay() != null) {
                    svc.overlay().showApproval("Staged change - v" + skill.version() + " to v" + stagedVersion,
                            stagedWhy, stagedPreview,
                            source + " - " + patch.label() + " - " + (engine.isLoaded() ? "model loaded" : "0 MB LLM"),
                            approveCallbacks(svc));
                    svc.overlay().setPill("Hunar - approve change");
                }
                keepAwake(svc, false);
                notifyObservers();
            }
        });
    }

    private OverlayController.Callbacks approveCallbacks(final HunarAccessibilityService svc) {
        return new OverlayController.Callbacks() {
            public void onApprove() {
                approve();
            }

            public void onCancel() {
                discard();
            }

            public void onCompile(String fixText) { }
        };
    }

    public void approve() {
        io.execute(new Runnable() {
            public void run() {
                boolean creating = SkillRepo.KIND_CREATE.equals(
                        Y.str(repo.pendingMeta(activeSkillId), "kind", SkillRepo.KIND_GUARD));
                int v = repo.commitPending(activeSkillId);
                status = "idle";
                statusDetail = v < 0 ? "nothing staged" : "committed v" + v + " - model unloaded";
                if (v > 0 && creating) {
                    say("Kept. \"" + repo.current(activeSkillId).title()
                            + "\" is in the library now, and it runs without the model.");
                }
                if (v > 0) {
                    String sha = repo.ledger(activeSkillId).isEmpty() ? ""
                            : String.valueOf(repo.ledger(activeSkillId).get(repo.ledger(activeSkillId).size() - 1).get("sha256"));
                    lastBanner = "guard committed - v" + v + " - sha " + (sha.length() > 12 ? sha.substring(0, 12) : sha);
                    com.hunar.agent.core.TraceEvent c = new com.hunar.agent.core.TraceEvent();
                    c.kind = com.hunar.agent.core.TraceEvent.COMMIT;
                    c.runId = stagedRunId;
                    c.action = "v" + v;
                    c.result = "committed";
                    c.detail = "sha256 " + (sha.length() > 12 ? sha.substring(0, 12) : sha);
                    thread.add(c);
                    HunarAccessibilityService svc = HunarAccessibilityService.get();
                    if (svc != null && svc.overlay() != null) {
                        svc.overlay().showBanner(lastBanner, true);
                        svc.overlay().setPill("Hunar - idle");
                    }
                }
                notifyObservers();
            }
        });
    }

    public void discard() {
        repo.discardPending(activeSkillId);
        status = "idle";
        statusDetail = "patch discarded";
        HunarAccessibilityService svc = HunarAccessibilityService.get();
        if (svc != null && svc.overlay() != null) svc.overlay().setPill("Hunar - idle");
        notifyObservers();
    }

    /** The 20-repeat check the deck publishes. */
    public void repeat(final String skillId, final int times, final Map<String, String> slots) {
        io.execute(new Runnable() {
            public void run() {
                HunarAccessibilityService svc = HunarAccessibilityService.get();
                if (svc == null) {
                    status = "error";
                    statusDetail = "Accessibility service is off";
                    notifyObservers();
                    return;
                }
                status = "running";
                notifyObservers();
                keepAwake(svc, true);
                SkillDoc skill = repo.current(skillId);
                int pass = 0;
                int repeats = 0;
                for (int i = 0; i < times; i++) {
                    statusDetail = "repeat " + (i + 1) + " of " + times;
                    notifyObservers();
                    Interpreter.Outcome o = new Interpreter().run(skill, slots, new ExecutorUi(svc), new LiveListener(svc));
                    RunRecord r = new RunRecord();
                    r.skillId = skillId;
                    r.skillVersion = skill.version();
                    r.ok = o.ok;
                    r.failureKind = o.failureKind;
                    r.failureMessage = o.failureMessage;
                    r.stepsRun = o.stepsRun;
                    r.guardsFired.addAll(o.guardsFired);
                    r.latencyMs = o.latencyMs();
                    r.note = "repeat " + (i + 1) + " of " + times;
                    log.insert(r);
                    if (o.ok) pass++;
                    else repeats++;
                }
                lastRepeatPass = pass;
                lastRepeatTotal = times;
                status = "done";
                lastBanner = times + " repeats - " + pass + " passed - " + repeats + " failed";
                statusDetail = lastBanner;
                if (svc.overlay() != null) {
                    svc.overlay().showBanner(lastBanner, repeats == 0);
                    svc.overlay().setPill("Hunar - idle");
                }
                keepAwake(svc, false);
                notifyObservers();
            }
        });
    }

    public long installedVersionCode(String pkg) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(pkg, 0);
            return android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return -1;
        }
    }

    static String join(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append('\n');
        return sb.toString();
    }

    /** Live trace plus a blocking confirm, so a send/pay step can never slip through. */
    private final class LiveListener implements Interpreter.Listener {
        private final HunarAccessibilityService svc;

        LiveListener(HunarAccessibilityService svc) {
            this.svc = svc;
        }

        public void trace(String line) {
            Log.i(TAG, line);
        }

        public void onEvent(com.hunar.agent.core.TraceEvent event) {
            if (event == null) return;
            if (com.hunar.agent.core.TraceEvent.PAUSE.equals(event.kind)) {
                com.hunar.agent.core.TraceEvent p = new com.hunar.agent.core.TraceEvent();
                p.kind = com.hunar.agent.core.TraceEvent.PAUSE;
                p.stepId = event.stepId;
                p.action = event.target;
                p.result = event.result;
                p.detail = event.detail;
                p.ok = false;
                thread.add(p);
            } else {
                thread.add(event);
            }
            notifyObservers();
        }

        public boolean confirm(final String prompt) {
            final CountDownLatch latch = new CountDownLatch(1);
            final boolean[] yes = new boolean[]{false};
            if (svc == null || svc.overlay() == null) return false;
            main.post(new Runnable() {
                public void run() {
                    svc.overlay().showApproval("Confirm this step", prompt, "requires_confirm: true",
                            "safety gate", new OverlayController.Callbacks() {
                                public void onApprove() {
                                    yes[0] = true;
                                    latch.countDown();
                                }

                                public void onCancel() {
                                    latch.countDown();
                                }

                                public void onCompile(String fixText) { }
                            });
                }
            });
            try {
                if (!latch.await(90, TimeUnit.SECONDS)) return false;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
            return yes[0];
        }
    }

    public Map<String, String> defaultSlots(String skillId) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        SkillDoc d = repo.current(skillId);
        for (Map.Entry<String, Object> e : d.slots().entrySet()) {
            // A learned skill carries the value it saw as the slot default, so a replay works
            // straight away and the person can change it before running again.
            Map<String, Object> spec = Json.asMap(e.getValue());
            String def = Y.str(spec, "default", null);
            // A required slot with no default is the person's to answer: the run waits for it rather
            // than inventing a value. That is how a one-time code works, with nothing stored.
            if (def == null && Y.b(spec, "required", false)) continue;
            m.put(e.getKey(), def == null ? demoValue(e.getKey()) : def);
        }
        return m;
    }

    /** Plain words, never system phrasing. This is the voice that carries the product. */
    static String spokenSuccess(SkillDoc skill) {
        String app = skill == null ? "" : skill.appLabel();
        if (app == null || app.trim().isEmpty()) return "Done. That finished without stopping.";
        return "Done. I finished that in " + app.trim() + ".";
    }

    static String spokenFailure(FailureRecord f) {
        if (f == null) return "I stopped before touching anything else.";
        if (FailureRecord.IME_OCCLUSION.equals(f.kind)) {
            return "I stopped at the field I was about to use. The keyboard is covering it, so I did not tap through it.";
        }
        if (FailureRecord.DIALOG_BLOCKING.equals(f.kind)) {
            String d = f.dialogText == null ? "A dialog" : "\"" + f.dialogText + "\"";
            return "I stopped at the field I was about to use. " + d + " was in the way, and I would rather stop than tap something I did not expect.";
        }
        if (FailureRecord.AMBIGUOUS_MATCH.equals(f.kind)) {
            return "I stopped because two things on screen looked like the target. I will not guess between them.";
        }
        if (FailureRecord.TARGET_NOT_FOUND.equals(f.kind)) {
            return "I stopped because the field I needed was not on screen.";
        }
        if (FailureRecord.CONFIRM_DENIED.equals(f.kind)) {
            return "You said no to that step, so I stopped there.";
        }
        return "I stopped: " + (f.message == null ? "something did not look right." : f.message);
    }

    /** otp -> "the one-time code", passenger_name -> "the passenger name". */
    static String spokenSlot(String slot) {
        if (slot == null || slot.trim().isEmpty()) return "one more thing";
        String s = slot.replace('_', ' ').trim();
        if ("otp".equals(slot) || "code".equals(slot) || "one time code".equals(s)) return "the one-time code";
        return "the " + s;
    }

    static String demoValue(String slot) {
        if ("title".equals(slot)) return "Order 4471 packed";
        if ("body".equals(slot)) return "Packed 14:05, courier pickup 16:30";
        return "value";
    }
}
