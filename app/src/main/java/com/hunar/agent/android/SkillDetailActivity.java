package com.hunar.agent.android;

import android.app.Activity;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hunar.agent.core.Diff;
import com.hunar.agent.core.Hashing;
import com.hunar.agent.core.Json;
import com.hunar.agent.core.SkillDoc;
import com.hunar.agent.core.Y;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The skill file as a file: line numbers, colour, a real v1 -> v2 diff, and the sha ledger. */
public final class SkillDetailActivity extends Activity {
    private String skillId;
    private Agent agent;
    private int tab = 0;
    private LinearLayout body;
    private TextView[] tabs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Tokens.applyFor(this);
        skillId = getIntent().getStringExtra("skill_id");
        agent = Agent.get(this);
        setContentView(scaffold());
    }

    private View scaffold() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Tokens.WHITE);
        SkillDoc skill = agent.repo.current(skillId);

        root.addView(Ui.screenHeader(this,skill.title(),"Skill details",this::finish));

        LinearLayout header = Ui.column(this);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 12));
        LinearLayout top = Ui.row(this);
        TextView name = Ui.sans(this, skill.isShipped()?"Shipped skill":"Learned skill", 14f, Tokens.NAVY);
        top.addView(name, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(Ui.mono(this, "v" + skill.version(), 12f, Tokens.SLATE));
        header.addView(top);
        header.addView(Ui.vspace(this, 8));
        header.addView(meta("package", skill.targetPkg()));
        header.addView(meta("tested versionCode", String.valueOf(skill.testedVersionCode())));
        header.addView(meta("guards", String.valueOf(skill.guardCount())));
        header.addView(meta("sha256", Hashing.shortHash(skill.toYaml()) + "..."));
        long installed = agent.installedVersionCode(skill.targetPkg());
        if (skill.testedVersionCode() > 0 && installed > 0 && installed != skill.testedVersionCode()) {
            header.addView(Ui.vspace(this, 6));
            header.addView(Ui.mono(this, "stale: installed versionCode is " + installed, 10.5f, Tokens.RED));
        }
        root.addView(header);
        root.addView(Ui.hairline(this));
        root.addView(tabRow());
        root.addView(Ui.hairline(this));

        ScrollView scroll = new ScrollView(this);
        body = Ui.column(this);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        render();
        return root;
    }

    private View meta(String k, String v) {
        LinearLayout row = Ui.row(this);
        TextView key = Ui.label(this, k);
        key.setLayoutParams(Ui.lp(Ui.dp(this, 130), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(key);
        row.addView(Ui.mono(this, v, 11f, Tokens.SLATE), Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setMinimumHeight(Ui.dp(this, 20));
        return row;
    }

    private View tabRow() {
        LinearLayout bar = Ui.row(this);
        String[] names = {"File", "Diff", "Ledger"};
        tabs = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout holder = Ui.column(this);
            holder.setGravity(Gravity.CENTER);
            TextView t = Ui.medium(this, names[i], 13.5f, Tokens.NAVY);
            t.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 9));
            View ind = new View(this);
            ind.setBackgroundColor(idx == tab ? Tokens.ORANGE : Tokens.WHITE);
            holder.addView(t);
            holder.addView(ind, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 2)));
            holder.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    tab = idx;
                    for (int j = 0; j < tabs.length; j++) {
                        tabs[j].setTextColor(j == idx ? Tokens.NAVY : Tokens.GRAY);
                        ((LinearLayout) tabs[j].getParent()).getChildAt(1)
                                .setBackgroundColor(j == idx ? Tokens.ORANGE : Tokens.WHITE);
                    }
                    render();
                }
            });
            tabs[i] = t;
            t.setTextColor(i == tab ? Tokens.NAVY : Tokens.GRAY);
            bar.addView(holder, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return bar;
    }

    private void render() {
        body.removeAllViews();
        if (tab == 0) {
            CodeView code = new CodeView(this);
            code.setText(agent.repo.currentYaml(skillId));
            body.addView(code);
        } else if (tab == 1) {
            SkillDoc now = agent.repo.current(skillId);
            int v = now.version();
            if (v <= 1) {
                body.addView(note("No earlier version yet. The first approved guard creates v2 and this view shows the diff."));
            } else {
                String prev = agent.repo.versionYaml(skillId, v - 1);
                String cur = agent.repo.currentYaml(skillId);
                List<Diff.Line> lines = Diff.lines(prev == null ? "" : prev, cur);
                List<String> texts = new ArrayList<String>();
                List<Character> ops = new ArrayList<Character>();
                for (Diff.Line l : lines) {
                    texts.add(l.text);
                    ops.add(Character.valueOf(l.op));
                }
                body.addView(note("v" + (v - 1) + " -> v" + v + "   +" + Diff.added(lines) + " lines   -" + Diff.removed(lines) + " lines"));
                CodeView code = new CodeView(this);
                code.setDiff(texts, ops);
                body.addView(code);
            }
        } else {
            List<Map<String, Object>> ledger = agent.repo.ledger(skillId);
            if (ledger.isEmpty()) body.addView(note("Ledger is empty."));
            SimpleDateFormat f = new SimpleDateFormat("dd MMM HH:mm:ss", Locale.US);
            for (int i = ledger.size() - 1; i >= 0; i--) {
                Map<String, Object> e = ledger.get(i);
                LinearLayout row = Ui.column(this);
                row.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
                LinearLayout head = Ui.row(this);
                head.addView(Ui.mono(this, f.format(new Date(Json.l(e, "ts", 0))), 10.5f, Tokens.GRAY),
                        Ui.lp(Ui.dp(this, 96), ViewGroup.LayoutParams.WRAP_CONTENT));
                head.addView(Ui.mono(this, Y.str(e, "type", "?"), 10.5f, Tokens.NAVY),
                        Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                head.addView(Ui.mono(this, "v" + Y.i(e, "version", 0), 10.5f, Tokens.SLATE));
                row.addView(head);
                row.addView(Ui.vspace(this, 3));
                String sha = Y.str(e, "sha256", "");
                row.addView(Ui.mono(this, "sha256 " + (sha.length() > 24 ? sha.substring(0, 24) : sha), 10f, Tokens.GRAY));
                String why = Y.str(e, "why", "");
                if (!why.isEmpty()) {
                    row.addView(Ui.vspace(this, 2));
                    row.addView(Ui.sans(this, why, 11.5f, Tokens.SLATE));
                }
                body.addView(row);
                body.addView(Ui.hairline(this));
            }
        }
    }

    private View note(String text) {
        LinearLayout box = Ui.column(this);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        box.addView(Ui.sans(this, text, 12f, Tokens.GRAY));
        return box;
    }
}
