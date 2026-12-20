package com.hunar.agent.android;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hunar.agent.core.Metrics;
import com.hunar.agent.core.RunRecord;
import com.hunar.agent.core.SkillDoc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Dense home: status strip, skill library, run log, engine. Hairlines, not cards. */
public final class MainActivity extends Activity implements Agent.Observer {
    private Agent agent;
    private LinearLayout content;
    private LinearLayout tabBar;
    private TextView[] tabViews;
    private int tab = 0;
    private final Map<String, EditText> slotFields = new LinkedHashMap<String, EditText>();
    private EditText endpointField;
    private EditText modelField;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Tokens.applyFor(this);
        agent = Agent.get(this);
        if (getIntent() != null && getIntent().hasExtra("tab")) {
            tab = getIntent().getIntExtra("tab", 0);
        }
        setContentView(scaffold());
        agent.addObserver(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onDestroy() {
        agent.removeObserver(this);
        super.onDestroy();
    }

    public void onAgentState() {
        runOnUiThread(new Runnable() {
            public void run() {
                refresh();
            }
        });
    }

    private View scaffold() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Tokens.WHITE);

        LinearLayout header = Ui.screenHeader(this, "Workspace", "On-device automation", this::finish);
        root.addView(header);
        root.addView(Ui.hairline(this));

        root.addView(statusStrip());
        root.addView(Ui.hairline(this));
        root.addView(tabBar());
        root.addView(Ui.hairline(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = Ui.column(this);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private View statusStrip() {
        LinearLayout strip = Ui.row(this);
        strip.setBackgroundColor(Tokens.SURFACE);
        strip.setPadding(0, 0, 0, 0);
        strip.addView(cell("Accessibility", HunarAccessibilityService.connected() ? "on" : "off",
                HunarAccessibilityService.connected() ? Tokens.GREEN : Tokens.RED));
        strip.addView(vrule());
        strip.addView(cell("Model", agent.engine.isLoaded() ? "loaded" : "unloaded",
                agent.engine.isLoaded() ? Tokens.ORANGE_DARK : Tokens.SLATE));
        strip.addView(vrule());
        Metrics m = agent.metrics();
        strip.addView(cell("Runs", m.runs + " / " + m.okRuns + " ok", Tokens.SLATE));
        return strip;
    }

    private View vrule() {
        View v = new View(this);
        v.setBackgroundColor(Tokens.HAIRLINE_DARK);
        v.setLayoutParams(new LinearLayout.LayoutParams(Math.max(1, Ui.dp(this, 0.6f)), Ui.dp(this, 36)));
        return v;
    }

    private View cell(String label, String value, int color) {
        LinearLayout c = Ui.column(this);
        c.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        c.addView(Ui.label(this, label));
        TextView v = Ui.mono(this, value, 11f, color);
        v.setSingleLine(true);
        c.addView(v);
        LinearLayout.LayoutParams lp = Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        c.setLayoutParams(lp);
        return c;
    }

    private View tabBar() {
        tabBar = Ui.row(this);
        tabBar.setBackgroundColor(Tokens.WHITE);
        String[] names = {"Skills", "Runs", "Engine"};
        tabViews = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout holder = Ui.column(this);
            holder.setGravity(Gravity.CENTER);
            TextView t = Ui.medium(this, names[i], 13.5f, Tokens.GRAY);
            t.setPadding(Ui.dp(this, 0), Ui.dp(this, 14), 0, Ui.dp(this, 10));
            View indicator = new View(this);
            indicator.setBackgroundColor(idx == tab ? Tokens.ORANGE : Tokens.WHITE);
            holder.addView(t);
            holder.addView(indicator, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 2)));
            holder.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    tab = idx;
                    for (int j = 0; j < tabViews.length; j++) {
                        tabViews[j].setTextColor(j == idx ? Tokens.NAVY : Tokens.GRAY);
                        View ind = ((LinearLayout) tabViews[j].getParent()).getChildAt(1);
                        ind.setBackgroundColor(j == idx ? Tokens.ORANGE : Tokens.WHITE);
                    }
                    refresh();
                }
            });
            tabViews[i] = t;
            t.setTextColor(i == tab ? Tokens.NAVY : Tokens.GRAY);
            tabBar.addView(holder, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return tabBar;
    }

    private void refresh() {
        if (content == null) return;
        content.removeAllViews();
        if (tab == 0) buildSkills();
        else if (tab == 1) buildRuns();
        else buildEngine();
    }

    // ---------- skills ----------
    private void buildSkills() {
        List<String> ids = agent.repo.ids();
        int shipped = 0, learned = 0;
        for (String id : ids) {
            if (agent.repo.current(id).isShipped()) shipped++;
            else learned++;
        }
        content.addView(statPair(shipped, learned));
        content.addView(originNote());
        content.addView(sectionHeader("Selected routine", "Ready to run"));
        SkillDoc skill = agent.repo.current(agent.activeSkillId);
        TextView selected = Ui.medium(this, skill.title(), 18, Tokens.NAVY);
        Ui.pad(selected,this,16,4,16,6);content.addView(selected);
        slotFields.clear();
        for (Map.Entry<String, Object> e : skill.slots().entrySet()) {
            String name = e.getKey();
            LinearLayout row = Ui.column(this);
            row.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 4));
            row.addView(Ui.mono(this, name + "  ->  {{" + name + "}}", 10f, Tokens.GRAY));
            EditText f = field(agent.defaultSlots(agent.activeSkillId).get(name));
            slotFields.put(name, f);
            row.addView(f, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
            content.addView(row);
        }
        content.addView(Ui.vspace(this, 10));

        LinearLayout buttons = Ui.column(this);
        buttons.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        TextView run = Ui.action(this, "Run skill", true);
        run.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                agent.runSkill(agent.activeSkillId, readSlots());
            }
        });
        buttons.addView(run, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        buttons.addView(Ui.vspace(this, 8));
        TextView rep = Ui.action(this, "Run 20 repeats", false);
        rep.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                agent.repeat(agent.activeSkillId, 20, readSlots());
            }
        });
        buttons.addView(rep, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        content.addView(buttons);

        content.addView(Ui.vspace(this, 14));
        content.addView(statusBlock());
        content.addView(Ui.vspace(this, 20));

        content.addView(sectionHeader("Workflows", "Native tools"));
        TextView travel=Ui.action(this,"Travel booking",false);
        travel.setOnClickListener(v -> startActivity(new Intent().setClassName(this,"com.hunar.agent.android.TravelActivity")));
        TextView orders=Ui.action(this,"Order desk",false);
        orders.setOnClickListener(v -> startActivity(new Intent(this,OrderDeskActivity.class)));
        LinearLayout featured=Ui.column(this);Ui.pad(featured,this,16,0,16,10);featured.addView(travel);featured.addView(Ui.vspace(this,7));featured.addView(orders);content.addView(featured);
        content.addView(sectionHeader("All skills", ids.size()+" available"));
        Map<String, List<String>> byApp = new LinkedHashMap<String, List<String>>();
        for (String id : ids) {
            String app = agent.repo.current(id).appLabel();
            List<String> group = byApp.get(app);
            if (group == null) { group = new ArrayList<String>(); byApp.put(app, group); }
            group.add(id);
        }
        for (Map.Entry<String, List<String>> group : byApp.entrySet()) {
            content.addView(appGroupHeader(group.getKey(), group.getValue().size()));
            for (String id : group.getValue()) { content.addView(skillRow(id)); content.addView(Ui.hairline(this)); }
        }
    }

    private Map<String, String> readSlots() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (Map.Entry<String, EditText> e : slotFields.entrySet()) {
            m.put(e.getKey(), e.getValue().getText().toString());
        }
        return m;
    }

    private View skillRow(final String id) {
        SkillDoc skill = agent.repo.current(id);
        LinearLayout row = Ui.column(this);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        if (id.equals(agent.activeSkillId)) row.setBackgroundColor(Tokens.SURFACE);
        LinearLayout top = Ui.row(this);
        top.addView(Ui.medium(this, skill.title(), 15f, Tokens.NAVY), Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(Ui.mono(this, "v" + skill.version(), 11.5f, Tokens.SLATE));
        row.addView(top);
        LinearLayout mid = Ui.row(this);
        mid.addView(Ui.sans(this, skill.appLabel(), 12f, Tokens.GRAY),
                Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mid.addView(Ui.chip(this, skill.isShipped() ? "shipped" : "learned",
                skill.isShipped() ? Tokens.SLATE : Tokens.ORANGE_DARK,
                skill.isShipped() ? Tokens.SAND : Tokens.SAND, 0));
        mid.addView(new View(this), Ui.lp(Ui.dp(this, 6), 1));
        mid.addView(Ui.chip(this, skill.guardCount() + (skill.guardCount() == 1 ? " guard" : " guards"),
                Tokens.ORANGE_DARK, Tokens.SAND, 0));
        row.addView(Ui.vspace(this, 4));
        row.addView(mid);
        String last = lastRunLine(id);
        if (last != null) {
            row.addView(Ui.vspace(this, 5));
            row.addView(Ui.mono(this, last, 10.5f, Tokens.GRAY));
        }
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // Choosing a row makes it the job the Run / Run 20 repeats section acts on.
                agent.activeSkillId = id;
                Intent i = new Intent(MainActivity.this, SkillDetailActivity.class);
                i.putExtra("skill_id", id);
                startActivity(i);
            }
        });
        return row;
    }

    private View statPair(int shipped, int learned) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 6));
        row.addView(bigStat(String.valueOf(shipped), "shipped"), Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(bigStat(String.valueOf(learned), "learned"), Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private View bigStat(String value, String label) {
        LinearLayout col = Ui.column(this);
        TextView v = Ui.mono(this, value, 32f, Tokens.NAVY);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(v);
        col.addView(Ui.sans(this, label, 11.5f, Tokens.GRAY));
        return col;
    }

    private View appGroupHeader(String app, int count) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 4));
        TextView name = Ui.sans(this, app, 12.5f, Tokens.NAVY);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(name, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.mono(this, String.valueOf(count), 11f, Tokens.GRAY));
        return row;
    }

    /** Says plainly where the library came from, so nothing reads as learned that was not. */
    private View originNote() {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 2), Ui.dp(this, 16), Ui.dp(this, 10));
        // The counts are in the header above; this line says what the difference means instead of
        // repeating them.
        box.addView(Ui.sans(this, "Approved skills run locally. Learned skills remember your corrections.",12f, Tokens.GRAY));
        return box;
    }

    private String lastRunLine(String id) {
        List<Map<String, Object>> runs = agent.log.all(60);
        for (Map<String, Object> m : runs) {
            if (id.equals(String.valueOf(m.get("skill_id")))) {
                RunRecord r = RunRecord.fromMap(m);
                return "last run  " + time(r.ts) + "  " + (r.ok ? "ok" : "stopped") + "  "
                        + (r.guardsFired.isEmpty() ? "no guard" : "guard " + r.guardsFired.get(0)) + "  "
                        + r.latencyMs + " ms";
            }
        }
        return null;
    }

    static String time(long ts) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("dd MMM HH:mm:ss", java.util.Locale.US);
        return f.format(new java.util.Date(ts));
    }

    private View statusBlock() {
        LinearLayout box = Ui.column(this);
        box.setBackgroundColor(Tokens.ICE);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        LinearLayout head = Ui.row(this);
        TextView st = Ui.label(this, "State");
        head.addView(st, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int color = "error".equals(agent.status) ? Tokens.RED
                : "done".equals(agent.status) ? Tokens.GREEN
                : "paused".equals(agent.status) || "staged".equals(agent.status) ? Tokens.ORANGE_DARK : Tokens.SLATE;
        head.addView(Ui.mono(this, agent.status, 11f, color));
        box.addView(head);
        box.addView(Ui.vspace(this, 4));
        box.addView(Ui.sans(this, agent.statusDetail == null || agent.statusDetail.isEmpty()
                ? "idle - press Run skill" : agent.statusDetail, 12.5f, Tokens.SLATE));
        if (!HunarAccessibilityService.connected()) {
            box.addView(Ui.vspace(this, 8));
            TextView open = Ui.action(this, "Enable Hunar in accessibility", false);
            open.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                }
            });
            box.addView(open, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));
        }
        if (agent.lastTrace != null && !agent.lastTrace.isEmpty()) {
            box.addView(Ui.vspace(this, 8));
            box.addView(Ui.hairline(this, Tokens.HAIRLINE_DARK));
            box.addView(Ui.vspace(this, 6));
            String[] lines = agent.lastTrace.split("\n");
            int shown = Math.min(lines.length, 8);
            StringBuilder sb = new StringBuilder();
            for (int i = Math.max(0, lines.length - shown); i < lines.length; i++) sb.append(lines[i]).append('\n');
            box.addView(Ui.mono(this, sb.toString().trim(), 10f, Tokens.GRAY));
        }
        return box;
    }

    // ---------- runs ----------
    private void buildRuns() {
        Metrics m = agent.metrics();
        content.addView(sectionHeader("Performance", "Device runs"));
        content.addView(metricGrid(m));
        content.addView(Ui.hairline(this));
        content.addView(sectionHeader("Run log", "newest first"));
        List<Map<String, Object>> runs = agent.log.all(60);
        if (runs.isEmpty()) {
            content.addView(emptyLine("no runs yet - open Skills and press Run skill"));
        }
        for (Map<String, Object> row : runs) {
            RunRecord r = RunRecord.fromMap(row);
            LinearLayout line = Ui.row(this);
            line.setPadding(Ui.dp(this, 16), Ui.dp(this, 9), Ui.dp(this, 16), Ui.dp(this, 9));
            line.addView(Ui.mono(this, time(r.ts).substring(7), 10.5f, Tokens.GRAY), Ui.lp(Ui.dp(this, 62), ViewGroup.LayoutParams.WRAP_CONTENT));
            line.addView(Ui.mono(this, r.path, 10.5f, Tokens.SLATE), Ui.lp(Ui.dp(this, 36), ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView ok = Ui.mono(this, r.ok ? "ok" : "stop", 10.5f, r.ok ? Tokens.GREEN : Tokens.RED);
            line.addView(ok, Ui.lp(Ui.dp(this, 40), ViewGroup.LayoutParams.WRAP_CONTENT));
            line.addView(Ui.mono(this, r.guardsFired.isEmpty() ? "-" : r.guardsFired.get(0), 10.5f, Tokens.ORANGE_DARK),
                    Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            line.addView(Ui.mono(this, r.latencyMs + " ms", 10.5f, Tokens.GRAY));
            content.addView(line);
            if (!r.ok && r.failureKind != null) {
                content.addView(indented(r.failureKind + " - " + (r.failureMessage == null ? "" : r.failureMessage), Tokens.RED));
            }
            content.addView(Ui.hairline(this));
        }
        content.addView(Ui.vspace(this, 20));
    }

    private View metricGrid(Metrics m) {
        LinearLayout grid = Ui.column(this);
        grid.addView(metricRow("Runs", String.valueOf(m.runs), "Passed", String.valueOf(m.okRuns), "Guard hits", String.valueOf(m.guardHits)));
        grid.addView(Ui.hairline(this));
        grid.addView(metricRow("Repeat failures", String.valueOf(m.recurringFailures), "Avg ms", String.valueOf(m.avgLatencyMs),
                "Guards", String.valueOf(m.guardsCommitted)));
        return grid;
    }

    private View metricRow(String l1, String v1, String l2, String v2, String l3, String v3) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, 0, 0, 0);
        row.addView(metricCell(l1, v1, Tokens.NAVY));
        row.addView(vrule());
        row.addView(metricCell(l2, v2, Tokens.ORANGE_DARK));
        row.addView(vrule());
        row.addView(metricCell(l3, v3, Tokens.SLATE));
        return row;
    }

    private View metricCell(String label, String value, int color) {
        LinearLayout c = Ui.column(this);
        c.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        c.addView(Ui.label(this, label));
        TextView v = Ui.mono(this, value, 20f, color);
        c.addView(v);
        c.setLayoutParams(Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return c;
    }

    // ---------- engine ----------
    private void buildEngine() {
        content.addView(sectionHeader("Adapter", "inference behind one interface"));
        content.addView(adapterRow("llama.cpp GGUF", EngineManager.K_LLAMA, "Qwen 3.5 4B Q4_K_M via llama-server, loopback"));
        content.addView(Ui.hairline(this));
        content.addView(adapterRow("LiteRT-LM", EngineManager.K_LITERT, "the blueprint's runtime - slot, not wired"));
        content.addView(Ui.hairline(this));
        content.addView(adapterRow("llama-bro", EngineManager.K_LLAMABRO, "Native Android GGUF runtime"));
        content.addView(Ui.hairline(this));
        content.addView(adapterRow("Stub", EngineManager.K_STUB, "no model; planner always stops"));
        content.addView(Ui.hairline(this));

        content.addView(sectionHeader("Model and settings", "attach, download, backend"));
        LinearLayout modelRow = Ui.row(this);
        modelRow.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        modelRow.addView(Ui.sans(this, "Open the model screen", 13.5f, Tokens.NAVY), Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        modelRow.addView(Ui.mono(this, ">", 12f, Tokens.GRAY));
        modelRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ModelActivity.class));
            }
        });
        content.addView(modelRow);
        content.addView(Ui.hairline(this));
        content.addView(sectionHeader("Endpoint", "llama-server"));
        LinearLayout ep = Ui.column(this);
        ep.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 12));
        ep.addView(Ui.label(this, "base url"));
        endpointField = field(agent.engine.endpoint());
        ep.addView(endpointField, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
        ep.addView(Ui.vspace(this, 8));
        ep.addView(Ui.label(this, "gguf path (managed mode only)"));
        modelField = field(agent.engine.modelPath());
        ep.addView(modelField, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
        content.addView(ep);
        content.addView(Ui.hairline(this));

        content.addView(sectionHeader("Model lifecycle", "loaded only for the slow path"));
        content.addView(Ui.kv(this, "loaded", String.valueOf(agent.engine.isLoaded()), agent.engine.isLoaded() ? Tokens.ORANGE_DARK : Tokens.SLATE));
        content.addView(Ui.hairline(this));
        content.addView(Ui.kv(this, "last load", agent.engine.lastLoadMs() + " ms", Tokens.SLATE));
        content.addView(Ui.hairline(this));
        content.addView(Ui.kv(this, "decode", agent.engine.lastTokPerSec() > 0
                ? String.format(java.util.Locale.US, "%.1f tok/s", agent.engine.lastTokPerSec()) : "-", Tokens.SLATE));
        content.addView(Ui.hairline(this));
        content.addView(Ui.kv(this, "app pss", agent.engine.pssMb() + " MB", Tokens.SLATE));
        content.addView(Ui.hairline(this));
        if (agent.engineNote != null && !agent.engineNote.isEmpty()) {
            content.addView(indented(agent.engineNote, Tokens.RED));
            content.addView(Ui.hairline(this));
        }

        LinearLayout btns = Ui.row(this);
        btns.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        TextView load = Ui.action(this, "Load model", false);
        load.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                saveEngineFields();
                new Thread(new Runnable() {
                    public void run() {
                        try {
                            agent.engine.load();
                            agent.engineNote = "loaded " + agent.engine.label() + " in " + agent.engine.lastLoadMs() + " ms";
                        } catch (Exception e) {
                            agent.engine.setLastError(e.getMessage());
                            agent.engineNote = "load failed: " + e.getMessage();
                        }
                        onAgentState();
                    }
                }).start();
            }
        });
        btns.addView(load, Ui.weightLp(0, Ui.dp(this, 56), 1f));
        TextView unload = Ui.action(this, "Unload", true);
        unload.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                agent.engine.unload();
                agent.engineNote = "unloaded; app pss " + agent.engine.pssMb() + " MB";
                refresh();
            }
        });
        LinearLayout.LayoutParams ulp = Ui.weightLp(0, Ui.dp(this, 56), 1f);
        ulp.setMargins(Ui.dp(this, 8), 0, 0, 0);
        btns.addView(unload, ulp);
        content.addView(btns);

        content.addView(Ui.vspace(this, 6));
        content.addView(indented(LiteRtLmEngineSlot.REASON, Tokens.GRAY));
        content.addView(Ui.vspace(this, 20));
    }

    private void saveEngineFields() {
        if (endpointField != null) agent.engine.setEndpoint(endpointField.getText().toString().trim());
        if (modelField != null) agent.engine.setModelPath(modelField.getText().toString().trim());
    }

    private View adapterRow(String name, final String kind, String sub) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        View bar = new View(this);
        bar.setBackgroundColor(kind.equals(agent.engine.kind()) ? Tokens.ORANGE : Tokens.WHITE);
        row.addView(bar, Ui.lp(Ui.dp(this, 3), Ui.dp(this, 34)));
        LinearLayout col = Ui.column(this);
        col.setPadding(Ui.dp(this, 12), 0, 0, 0);
        col.addView(Ui.mono(this, name, 12.5f, kind.equals(agent.engine.kind()) ? Tokens.NAVY : Tokens.SLATE));
        col.addView(Ui.mono(this, sub, 10.5f, Tokens.GRAY));
        row.addView(col, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.mono(this, kind.equals(agent.engine.kind()) ? "selected" : "", 10f, Tokens.ORANGE_DARK));
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                agent.engine.unload();
                agent.engine.setKind(kind);
                refresh();
            }
        });
        return row;
    }

    // ---------- bits ----------
    private View sectionHeader(String title, String right) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 8));
        row.addView(Ui.label(this, title), Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.mono(this, right, 10f, Tokens.GRAY));
        return row;
    }

    private View indented(String text, int color) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 2), Ui.dp(this, 16), Ui.dp(this, 8));
        box.addView(Ui.mono(this, text, 10.5f, color));
        return box;
    }

    private View emptyLine(String text) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 16));
        box.addView(Ui.sans(this, text, 12.5f, Tokens.GRAY));
        return box;
    }

    private EditText field(String value) {
        EditText e = new EditText(this);
        e.setText(value == null ? "" : value);
        e.setTextSize(13f);
        e.setTypeface(Tokens.MONO);
        e.setTextColor(Tokens.SLATE);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setBackground(Ui.bg(this, Tokens.WHITE, Tokens.HAIRLINE_DARK, 3));
        e.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        e.setSingleLine(true);
        return e;
    }
}
