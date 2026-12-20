package com.hunar.agent.android;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.hunar.agent.core.EngineStatus;
import com.hunar.agent.core.TraceEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The home screen, soft-ledger direction. A conversation where each agent turn is a short sentence,
 * a quiet one-line receipt for the steps it took, and, when something went wrong, the failure and
 * the guard in full. No system phrasing, no monospace outside the guard block.
 */
public final class ChatActivity extends Activity implements Agent.Observer {
    private static final int PICK_IMAGE = 71;

    private Agent agent;
    private LinearLayout thread;
    private ScrollView scroll;
    private EditText input;
    private TextView engineNote;
    private SpeechRecognizer speech;
    private TextView micState;
    private final Set<String> expanded = new HashSet<String>();
    private final Set<String> spoken = new HashSet<String>();
    private EditText fixField;
    private TextView stopBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Tokens.applyFor(this);
        agent = Agent.get(this);
        setContentView(scaffold());
        agent.addObserver(this);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Tokens.applyFor(this);
        if (getIntent() != null && getIntent().getBooleanExtra("approve_pending", false)) {
            getIntent().removeExtra("approve_pending");
            agent.approve();
        }
        render();
    }

    @Override
    protected void onDestroy() {
        agent.removeObserver(this);
        stopSpeech();
        super.onDestroy();
    }

    public void onAgentState() {
        runOnUiThread(new Runnable() {
            public void run() {
                render();
            }
        });
    }

    private View scaffold() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Tokens.WHITE);
        LinearLayout header = Ui.row(this);
        Ui.pad(header, this, 18, 12, 18, 12);
        TextView mark = Ui.medium(this, "H", 22, Tokens.ACCENT_TEXT);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(Ui.bg(this, Tokens.ACCENT_FILL, 0, 13));
        header.addView(mark, Ui.lp(Ui.dp(this, 43), Ui.dp(this, 43)));
        LinearLayout identity = Ui.column(this);
        Ui.pad(identity, this, 11, 0, 0, 0);
        identity.addView(Ui.medium(this, "Hunar", 23, Tokens.NAVY));
        engineNote = Ui.sans(this, "", 11.5f, Tokens.GRAY);
        identity.addView(engineNote);
        header.addView(identity, Ui.weightLp(0, -2, 1));
        stopBtn = Ui.medium(this, "Stop", 13, Tokens.RED);
        Ui.pad(stopBtn, this, 12, 8, 12, 8);
        stopBtn.setBackground(Ui.bg(this, Tokens.DANGER_TINT, 0, 10));
        stopBtn.setOnClickListener(v -> { agent.cancel(); micState.setText("Stopping at the next safe point."); });
        stopBtn.setVisibility(View.GONE);
        header.addView(stopBtn);
        root.addView(header);
        root.addView(Ui.hairline(this));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        thread = Ui.column(this);
        Ui.pad(thread, this, 20, 14, 20, 20);
        scroll.addView(thread);
        root.addView(scroll, Ui.weightLp(-1, 0, 1));

        LinearLayout composer = Ui.card(this);
        Ui.pad(composer, this, 12, 6, 12, 10);
        input = new EditText(this);
        input.setHint("Describe a task…");
        input.setTextSize(16);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(1);
        input.setMaxLines(3);
        input.setTextColor(Tokens.SLATE);
        input.setHintTextColor(Tokens.GRAY);
        input.setBackground(null);
        Ui.pad(input, this, 4, 8, 4, 8);
        composer.addView(input, Ui.lp(-1, -2));
        LinearLayout tools = Ui.row(this);
        View attach = Ui.icon(this,"attach",Tokens.NAVY,44,() -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i,"Attach"),PICK_IMAGE);
        },"Attach image");
        tools.addView(attach, Ui.lp(Ui.dp(this,40),Ui.dp(this,40)));
        View mic = Ui.icon(this,"mic",Tokens.NAVY,44,this::listen,"Voice input");
        LinearLayout.LayoutParams micLp=Ui.lp(Ui.dp(this,40),Ui.dp(this,40));micLp.setMargins(Ui.dp(this,6),0,0,0);tools.addView(mic,micLp);
        TextView teach = Ui.medium(this,"Teach",13,Tokens.ORANGE);
        teach.setGravity(Gravity.CENTER);Ui.pad(teach,this,12,8,12,8);
        teach.setOnClickListener(v -> teachTask());
        tools.addView(teach, Ui.lp(Ui.dp(this,72),Ui.dp(this,40)));
        tools.addView(new View(this),Ui.weightLp(0,1,1));
        View send=Ui.icon(this,"send",Tokens.ACCENT_TEXT,44,() -> {
            String text=input.getText().toString().trim(); input.setText("");
            if (!text.isEmpty()) agent.submit(text);
        },"Send task");
        send.setBackground(Ui.bg(this,Tokens.ACCENT_FILL,0,12));
        tools.addView(send,Ui.lp(Ui.dp(this,44),Ui.dp(this,44)));
        composer.addView(tools);
        LinearLayout.LayoutParams cp=Ui.lp(-1,-2);cp.setMargins(Ui.dp(this,16),Ui.dp(this,3),Ui.dp(this,16),Ui.dp(this,8));root.addView(composer,cp);
        micState=Ui.sans(this,"",11,Tokens.GRAY);Ui.pad(micState,this,20,0,20,2);root.addView(micState);
        root.addView(Ui.hairline(this));
        LinearLayout nav=Ui.row(this);Ui.pad(nav,this,8,5,8,5);
        nav.addView(Ui.navItem(this,"chat","Assistant",true,() -> scroll.smoothScrollTo(0,0)),Ui.weightLp(0,Ui.dp(this,54),1));
        nav.addView(Ui.navItem(this,"library","Skills",false,() -> startActivity(new Intent(this,MainActivity.class))),Ui.weightLp(0,Ui.dp(this,54),1));
        nav.addView(Ui.navItem(this,"runs","Activity",false,() -> startActivity(new Intent(this,MainActivity.class).putExtra("tab",1))),Ui.weightLp(0,Ui.dp(this,54),1));
        nav.addView(Ui.navItem(this,"model","Model",false,() -> startActivity(new Intent(this,ModelActivity.class))),Ui.weightLp(0,Ui.dp(this,54),1));
        root.addView(nav);
        return root;
    }

    private void teachTask() {
        String text=input.getText().toString().trim();
        if (text.isEmpty()) { input.requestFocus(); micState.setText("Describe the routine you want Hunar to learn."); return; }
        input.setText(""); agent.learn(text);
    }

    private View workspace() {
        LinearLayout panel=Ui.column(this);
        Ui.pad(panel,this,0,12,0,18);
        panel.addView(Ui.medium(this,"What should we do?",27,Tokens.NAVY));
        panel.addView(Ui.vspace(this,6));
        panel.addView(Ui.sans(this,"Run a workflow or teach a new task on your phone.",15,Tokens.GRAY));
        panel.addView(Ui.vspace(this,18));
        panel.addView(Ui.label(this,"Workflows"));
        panel.addView(Ui.vspace(this,9));
        panel.addView(workflow("route","Travel booking","Find a bus, select a seat and review checkout",() -> startActivity(new Intent().setClassName(this,"com.hunar.agent.android.TravelActivity"))));
        panel.addView(Ui.vspace(this,8));
        panel.addView(workflow("order","Order desk","Turn customer messages into reusable routines",() -> startActivity(new Intent(this,OrderDeskActivity.class))));
        panel.addView(Ui.vspace(this,8));
        panel.addView(workflow("teach","Teach a routine","Describe a task and let Hunar learn the steps",this::teachTask));
        panel.addView(Ui.vspace(this,16));
        LinearLayout state=Ui.row(this);Ui.pad(state,this,4,6,4,6);
        state.addView(Ui.dot(this,HunarAccessibilityService.connected()?Tokens.GREEN:Tokens.ORANGE));
        state.addView(Ui.sans(this,HunarAccessibilityService.connected()?"Phone control connected":"Phone control · setup needed",12,Tokens.GRAY),Ui.weightLp(0,-2,1));
        state.setOnClickListener(v -> startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        panel.addView(state);
        return panel;
    }

    private View workflow(String glyph,String title,String description,Runnable action) {
        LinearLayout row=Ui.row(this);Ui.pad(row,this,12,12,12,12);
        row.setBackground(Ui.bg(this,Tokens.SURFACE,Tokens.HAIRLINE,15));
        View icon=Ui.icon(this,glyph,Tokens.ORANGE,44,null,title);
        icon.setBackground(Ui.bg(this,Tokens.SAND,0,12));
        row.addView(icon,Ui.lp(Ui.dp(this,49),Ui.dp(this,49)));
        LinearLayout text=Ui.column(this);Ui.pad(text,this,12,0,10,0);
        text.addView(Ui.medium(this,title,16,Tokens.NAVY));
        text.addView(Ui.vspace(this,3));
        text.addView(Ui.sans(this,description,12.5f,Tokens.GRAY));
        row.addView(text,Ui.weightLp(0,-2,1));
        row.addView(Ui.icon(this,"arrow",Tokens.GRAY,26,null,"Open"),Ui.lp(Ui.dp(this,26),Ui.dp(this,26)));
        row.setOnClickListener(v -> action.run());row.setFocusable(true);
        return row;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_IMAGE && res == RESULT_OK && data != null && data.getData() != null) {
            agent.attachImage(data.getData());
        }
    }

    private void listen() {
        try {
            stopSpeech();
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                micState.setText("No speech recognizer here, so type it instead.");
                return;
            }
            speech = SpeechRecognizer.createSpeechRecognizer(this);
            speech.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle p) { micState.setText("Listening"); }

                public void onBeginningOfSpeech() { }

                public void onRmsChanged(float v) { }

                public void onBufferReceived(byte[] b) { }

                public void onEndOfSpeech() { micState.setText("One moment"); }

                public void onError(int e) { micState.setText("I could not hear that. Type it instead."); }

                public void onResults(Bundle r) {
                    ArrayList<String> list = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) {
                        micState.setText("Heard: " + list.get(0));
                        if (fixField != null && fixField.getText().toString().trim().isEmpty()) fixField.setText(list.get(0));
                        else input.setText(list.get(0));
                    }
                }

                public void onPartialResults(Bundle p) { }

                public void onEvent(int t, Bundle p) { }
            });
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
            speech.startListening(i);
        } catch (RuntimeException e) {
            micState.setText("Speech is unavailable here, so type it instead.");
        }
    }

    private void stopSpeech() {
        if (speech != null) {
            try {
                speech.destroy();
            } catch (RuntimeException ignored) {
                // already gone
            }
            speech = null;
        }
    }

    // ---------------- rendering ----------------

    private void render() {
        boolean active = "running".equals(agent.status) || "travel".equals(agent.status) || "compiling".equals(agent.status)
                || "learning".equals(agent.status) || "harness".equals(agent.status);
        if (active) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (stopBtn != null) stopBtn.setVisibility(active ? View.VISIBLE : View.GONE);
        if (engineNote != null) {
            ModelStore ms = new ModelStore(this);
            String state = EngineStatus.NOT_ATTACHED;
            if (agent.engine.isLoaded()) state = EngineStatus.LOADED;
            else if (ms.hasModel()) state = ms.verified() ? EngineStatus.VERIFIED : EngineStatus.ATTACHED;
            engineNote.setText(agent.engine.isLoaded() ? "Local model active" : ms.hasModel() ? "Local model attached" : "Model setup needed");
        }
        thread.removeAllViews();
        fixField = null;
        if (agent.thread.isEmpty() && !active) { thread.addView(workspace()); return; }
        String currentRun = null;
        List<TraceEvent> buf = new ArrayList<TraceEvent>();
        for (TraceEvent e : agent.thread) {
            if (e.runId == null || e.runId.isEmpty()) {
                if (currentRun != null) {
                    thread.addView(runBlock(currentRun, buf, false));
                    buf = new ArrayList<TraceEvent>();
                    currentRun = null;
                }
                if ("user".equals(e.kind)) thread.addView(userBubble(e.detail));
                else if (TraceEvent.SAY.equals(e.kind) || TraceEvent.NOTE.equals(e.kind)) thread.addView(sayBlock(e.detail));
                else if ("image".equals(e.kind)) thread.addView(imageTurn(e.detail));
                continue;
            }
            if (!e.runId.equals(currentRun)) {
                if (currentRun != null) thread.addView(runBlock(currentRun, buf, false));
                buf = new ArrayList<TraceEvent>();
                currentRun = e.runId;
            }
            buf.add(e);
        }
        if (currentRun != null) thread.addView(runBlock(currentRun, buf, true));
        if ("running".equals(agent.status) || "compiling".equals(agent.status)
                || "learning".equals(agent.status) || "harness".equals(agent.status)) {
            thread.addView(sayBlock(agent.statusDetail == null ? "Working on it." : agent.statusDetail));
        }
        scroll.post(new Runnable() {
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private View runBlock(final String runId, List<TraceEvent> events, boolean isLast) {
        LinearLayout block = Ui.column(this);
        block.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));

        String say = null;
        TraceEvent summary = null;
        boolean loud = false;
        List<TraceEvent> steps = new ArrayList<TraceEvent>();
        TraceEvent pause = null;
        TraceEvent staged = null;
        TraceEvent commit = null;
        TraceEvent image = null;
        String boundNote = null;
        for (TraceEvent e : events) {
            if (TraceEvent.SAY.equals(e.kind)) say = e.detail;
            else if (TraceEvent.SUMMARY.equals(e.kind)) summary = e;
            else if (TraceEvent.ACTION.equals(e.kind) || TraceEvent.GUARD.equals(e.kind) || TraceEvent.TOOL.equals(e.kind)) {
                steps.add(e);
                if (TraceEvent.GUARD.equals(e.kind)) loud = true;
            } else if (TraceEvent.PAUSE.equals(e.kind)) {
                pause = e;
                loud = true;
            } else if (TraceEvent.GUARD_STAGED.equals(e.kind)) staged = e;
            else if (TraceEvent.COMMIT.equals(e.kind)) commit = e;
            else if ("image".equals(e.kind)) image = e;
            else if (TraceEvent.NOTE.equals(e.kind) && "bound".equals(e.action)) boundNote = e.detail;
        }
        // Tactile rows are tall, so only the newest run is open by default. An older run opens on tap,
        // and the current failure stays open because it is always the newest run.
        boolean open = isLast || expanded.contains(runId);
        if (expanded.contains(runId) && isLast && !loud) open = true;

        if (image != null) block.addView(imageTurn(image.detail));
        if (say != null) block.addView(sayBlock(say));
        if (boundNote != null) block.addView(sayBlock(boundNote));
        if (open) {
            for (TraceEvent e : steps) {
                if (TraceEvent.TOOL.equals(e.kind)) block.addView(toolCard(e));
                else block.addView(stepRow(e));
            }
        }
        if (summary != null) {
            block.addView(summaryLine(runId, summary, open));
        }
        if (pause != null) block.addView(failCard(pause));
        if (staged != null) block.addView(guardCard(staged));
        if (commit != null) block.addView(commitLine(commit));
        return block;
    }

    private View sayBlock(String text) {
        LinearLayout box = Ui.column(this);
        box.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        TextView who = Ui.sans(this, "Hunar", 12.5f, Tokens.NAVY);
        who.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(who);
        box.addView(Ui.vspace(this, 3));
        box.addView(Ui.sans(this, text, 15f, Tokens.SLATE));
        return box;
    }

    private View userBubble(String text) {
        LinearLayout wrap = Ui.row(this);
        wrap.setGravity(Gravity.END);
        wrap.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        TextView t = Ui.sans(this, text, 15f, Tokens.SLATE);
        t.setBackground(Ui.bg(this, Tokens.ICE, 0, 18));
        t.setPadding(Ui.dp(this, 15), Ui.dp(this, 11), Ui.dp(this, 15), Ui.dp(this, 11));
        wrap.addView(t);
        return wrap;
    }

    /** Which run this is, how it ran, and what it cost. The contrast is the point. */
    private int runOrdinal(String runId) {
        int n = 0;
        String last = null;
        for (TraceEvent e : agent.thread) {
            if (e.runId == null || e.runId.isEmpty()) continue;
            if (!e.runId.equals(last)) {
                n++;
                last = e.runId;
                if (e.runId.equals(runId)) return n;
            }
        }
        return n;
    }

    private View summaryLine(final String runId, TraceEvent s, boolean open) {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.bg(this, Tokens.NAVY, 0, 20));
        card.setElevation(Ui.dp(this, 3));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 14));

        LinearLayout top = Ui.row(this);
        boolean harness = "harness".equals(s.path);
        String title = harness ? "Harness" : (s.modelConsulted ? "Slow attempt" : "Replay");
        TextView n = Ui.sans(this, title, 15f, Tokens.WHITE);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(n, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String chipText = harness ? "harness \u00b7 Qwen 3.5 4B"
                : (s.modelConsulted ? "slow path \u00b7 model" : "replay \u00b7 no model");
        top.addView(Ui.chip(this, chipText,
                s.modelConsulted ? Tokens.ORANGE_DARK : Tokens.NAVY,
                s.modelConsulted ? Tokens.SAND : Tokens.ICE, 0));
        card.addView(top);

        card.addView(Ui.vspace(this, 14));
        LinearLayout nums = Ui.row(this);
        nums.addView(bigNumber(s.modelConsulted ? String.valueOf(s.promptChars) : "0",
                s.modelConsulted ? "chars to the model" : "tokens"), Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String secondLabel = harness ? (s.guardsFired == 1 ? "tool call" : "tool calls")
                : (s.guardsFired == 1 ? "guard" : "guards");
        nums.addView(bigNumber(String.valueOf(s.guardsFired), secondLabel),
                Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(nums);

        card.addView(Ui.vspace(this, 12));
        LinearLayout foot = Ui.row(this);
        int rows = 0;
        try {
            rows = Integer.parseInt(s.detail);
        } catch (NumberFormatException ignored) {
            // no screen count, say nothing rather than "0 rows"
        }
        String footText = harness
                ? (s.stepId + (s.stepId.equals("1") ? " tool turn" : " tool turns") + "  \u00b7  model unloaded after")
                : (s.stepId + " steps  \u00b7  screen read " + (rows == 1 ? "1 row" : rows + " rows"));
        foot.addView(Ui.sans(this, footText, 11.5f, Tokens.ICE), Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        foot.addView(Ui.chip(this, s.ok ? "passed" : "stopped",
                s.ok ? Tokens.GREEN : Tokens.RED,
                s.ok ? Tokens.ICE : Tokens.DANGER_TINT, 0));
        card.addView(foot);

        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (expanded.contains(runId)) expanded.remove(runId);
                else expanded.add(runId);
                render();
            }
        });
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        card.setLayoutParams(lp);
        return card;
    }

    private View bigNumber(String value, String label) {
        LinearLayout col = Ui.column(this);
        TextView v = Ui.mono(this, value, 32f, Tokens.WHITE);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(v);
        col.addView(Ui.sans(this, label, 11.5f, Tokens.ICE));
        return col;
    }

    private View badge(String text, boolean alarm) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13f);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(alarm ? Tokens.RED : Tokens.NAVY);
        t.setBackground(Ui.bg(this, alarm ? Tokens.WHITE : Tokens.ICE, 0, 12));
        LinearLayout.LayoutParams lp = Ui.lp(Ui.dp(this, 34), Ui.dp(this, 34));
        t.setLayoutParams(lp);
        return t;
    }

    /** One structured tool call: name, network badge, latency, args, result, and code with Copy. */
    private View toolCard(final TraceEvent e) {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.bg(this, Tokens.WHITE, 0, 14));
        card.setElevation(Ui.dp(this, 1));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));

        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = Ui.mono(this, e.action == null ? "tool" : e.action, 13f, Tokens.NAVY);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(name, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        boolean fetch = "fetch".equals(e.net);
        top.addView(Ui.chip(this, fetch ? "NET: FETCH" : "NET: NONE",
                fetch ? Tokens.ORANGE_DARK : Tokens.SLATE, fetch ? Tokens.SAND : Tokens.ICE, 0));
        TextView ms = Ui.mono(this, "  " + e.latencyMs + " ms", 10.5f, Tokens.GRAY);
        top.addView(ms);
        card.addView(top);

        if (e.target != null && !e.target.isEmpty()) {
            card.addView(Ui.vspace(this, 5));
            card.addView(Ui.sans(this, e.target, 11.5f, Tokens.GRAY));
        }
        if (e.detail != null && !e.detail.isEmpty()) {
            card.addView(Ui.vspace(this, 4));
            card.addView(Ui.sans(this, e.detail, 12.5f, e.ok ? Tokens.SLATE : Tokens.RED));
        }
        if (e.code != null && !e.code.isEmpty()) {
            card.addView(Ui.vspace(this, 8));
            CodeView code = new CodeView(this);
            code.setBackground(Ui.bg(this, Tokens.ICE, 0, 12));
            code.setText(e.code);
            card.addView(code, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 240)));
            card.addView(Ui.vspace(this, 8));
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            final TextView copy = Ui.sans(this, "Copy code", 12.5f, Tokens.WHITE);
            copy.setTypeface(Typeface.DEFAULT_BOLD);
            copy.setGravity(Gravity.CENTER);
            copy.setBackground(Ui.bg(this, Tokens.NAVY, 0, 14));
            copy.setPadding(Ui.dp(this, 16), Ui.dp(this, 9), Ui.dp(this, 16), Ui.dp(this, 9));
            copy.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Hunar code", e.code));
                        copy.setText("Copied");
                        Toast.makeText(ChatActivity.this, "Code copied", Toast.LENGTH_SHORT).show();
                    }
                }
            });
            row.addView(copy);
            String meta = (e.language == null || e.language.isEmpty() ? "code" : e.language)
                    + (e.filename == null || e.filename.isEmpty() ? "" : "  \u00b7  workspace/" + e.filename);
            TextView f = Ui.sans(this, "  " + meta, 11.5f, Tokens.GRAY);
            row.addView(f, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(row);
        }
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        card.setLayoutParams(lp);
        return card;
    }

    private View stepRow(TraceEvent e) {
        boolean guard = TraceEvent.GUARD.equals(e.kind);
        boolean failed = !e.ok;

        LinearLayout row = Ui.row(this);

        FrameLayout gutter = new FrameLayout(this);
        View rule = new View(this);
        rule.setBackgroundColor(Tokens.HAIRLINE);
        FrameLayout.LayoutParams ruleLp = new FrameLayout.LayoutParams(Ui.dp(this, 1.5f), ViewGroup.LayoutParams.MATCH_PARENT);
        ruleLp.leftMargin = Ui.dp(this, 9);
        gutter.addView(rule, ruleLp);
        View dot = new View(this);
        dot.setBackground(Ui.bg(this, guard ? Tokens.ORANGE : (failed ? Tokens.RED : Tokens.NAVY), 0, 5));
        FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(Ui.dp(this, 10), Ui.dp(this, 10));
        dotLp.leftMargin = Ui.dp(this, 5);
        dotLp.topMargin = Ui.dp(this, 14);
        gutter.addView(dot, dotLp);
        row.addView(gutter, Ui.lp(Ui.dp(this, 22), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout col = Ui.column(this);
        col.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        if (guard) {
            LinearLayout callout = Ui.column(this);
            callout.setBackground(Ui.bg(this, Tokens.SAND, 0, 14));
            callout.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
            TextView g = Ui.sans(this, "Guard fired", 13.5f, Tokens.ORANGE_DARK);
            g.setTypeface(Typeface.DEFAULT_BOLD);
            callout.addView(g);
            callout.addView(Ui.vspace(this, 3));
            callout.addView(Ui.sans(this, e.detail == null || e.detail.isEmpty()
                    ? "guard fired before this step" : e.detail, 12.5f, Tokens.SLATE));
            col.addView(callout);
        } else {
            TextView action = Ui.sans(this, plainAction(e), 15f, Tokens.NAVY);
            action.setTypeface(Typeface.DEFAULT_BOLD);
            col.addView(action);
            col.addView(Ui.vspace(this, 2));
            col.addView(Ui.sans(this, failed && e.detail != null && !e.detail.isEmpty() ? e.detail : e.target,
                    12.5f, failed ? Tokens.RED : Tokens.SLATE));
        }
        row.addView(col, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    static String plainAction(TraceEvent e) {
        if (TraceEvent.GUARD.equals(e.kind)) return "Guard";
        if ("launch_app".equals(e.action)) return "Opened the app";
        if ("tap".equals(e.action)) return "Tapped";
        if ("type".equals(e.action)) {
            if (e.target != null && e.target.contains("editable_title")) return "Typed the title";
            if (e.target != null && e.target.contains("editable_note")) return "Typed the body";
            return "Typed";
        }
        return e.action;
    }

    private View failCard(final TraceEvent e) {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.bg(this, Tokens.DANGER_TINT, 0, 18));
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        TextView head = Ui.sans(this, "What should I do differently?", 15.5f, Tokens.NAVY);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(head);
        card.addView(Ui.vspace(this, 4));
        card.addView(Ui.sans(this, e.detail == null ? "" : e.detail, 13f, Tokens.GRAY));
        card.addView(Ui.vspace(this, 12));
        fixField = new EditText(this);
        fixField.setHint("Say it, or type it");
        fixField.setTextSize(14.5f);
        fixField.setSingleLine(true);
        fixField.setTextColor(Tokens.SLATE);
        fixField.setHintTextColor(Tokens.GRAY);
        fixField.setBackground(Ui.bg(this, Tokens.WHITE, 0, 16));
        fixField.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        card.addView(fixField, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));
        card.addView(Ui.vspace(this, 10));
        LinearLayout row = Ui.row(this);
        TextView speak = pillButton("Speak", false);
        speak.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                listen();
            }
        });
        row.addView(speak, Ui.weightLp(0, Ui.dp(this, 54), 1f));
        TextView send = pillButton("Send", true);
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String text = fixField == null ? "" : fixField.getText().toString().trim();
                if (text.isEmpty()) {
                    micState.setText("Type or say the fix first.");
                    return;
                }
                agent.submit(text);
            }
        });
        LinearLayout.LayoutParams slp = Ui.weightLp(0, Ui.dp(this, 54), 1f);
        slp.setMargins(Ui.dp(this, 10), 0, 0, 0);
        row.addView(send, slp);
        card.addView(row);
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 12), 0, Ui.dp(this, 6));
        card.setLayoutParams(lp);
        return card;
    }

    private TextView pillButton(String label, boolean filled) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15f);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(filled ? Tokens.WHITE : Tokens.NAVY);
        t.setBackground(Ui.bg(this, filled ? Tokens.NAVY : Tokens.ICE, 0, 16));
        t.setClickable(true);
        return t;
    }

    private View guardCard(TraceEvent e) {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.bg(this, Tokens.WHITE, 0, 20));
        card.setElevation(Ui.dp(this, 2));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        TextView tag = Ui.sans(this, "Guard ready  \u00b7  v" + (agent.stagedVersion - 1) + " \u2192 v" + agent.stagedVersion, 13f, Tokens.ORANGE);
        tag.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(tag);
        card.addView(Ui.vspace(this, 5));
        card.addView(Ui.sans(this, spokenWhy(e.detail), 14.5f, Tokens.SLATE));
        card.addView(Ui.vspace(this, 10));
        CodeView code = new CodeView(this);
        code.setBackground(Ui.bg(this, Tokens.ICE, 0, 14));
        code.setText(agent.stagedPreview);
        card.addView(code, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 132)));
        card.addView(Ui.vspace(this, 12));
        TextView approve = pillButton("Approve guard", true);
        approve.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                agent.approve();
            }
        });
        card.addView(approve, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        card.addView(Ui.vspace(this, 8));
        TextView later = pillButton("Not now", false);
        later.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                agent.discard();
            }
        });
        card.addView(later, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
        card.setLayoutParams(lp);
        Ui.fadeRise(card);
        return card;
    }

    static String spokenWhy(String why) {
        if (why == null) return "";
        String w = why.replace("failed once: ", "I failed once: ").replace("; hiding it before typing", ". Now I hide the keyboard before typing.");
        if (!w.endsWith(".")) w = w + ".";
        return w;
    }

    private View commitLine(TraceEvent e) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        TextView a = Ui.sans(this, "Saved as " + e.action, 12.5f, Tokens.GREEN);
        a.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(a);
        row.addView(Ui.sans(this, "  " + e.detail, 12f, Tokens.GRAY), Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView link = Ui.sans(this, "See the file", 12f, Tokens.GRAY);
        link.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(ChatActivity.this, SkillDetailActivity.class);
                i.putExtra("skill_id", agent.activeSkillId);
                startActivity(i);
            }
        });
        row.addView(link);
        return row;
    }

    private View imageTurn(String path) {
        LinearLayout wrap = Ui.row(this);
        wrap.setGravity(Gravity.END);
        wrap.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        LinearLayout box = Ui.column(this);
        box.setBackground(Ui.bg(this, Tokens.WHITE, 0, 18));
        box.setElevation(Ui.dp(this, 2));
        box.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        ImageView img = new ImageView(this);
        img.setImageBitmap(BitmapFactory.decodeFile(path));
        img.setAdjustViewBounds(true);
        box.addView(img, Ui.lp(Ui.dp(this, 160), ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.addView(box);
        return wrap;
    }
}
