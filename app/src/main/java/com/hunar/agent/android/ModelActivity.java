package com.hunar.agent.android;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hunar.agent.core.ModelSpec;

/**
 * The model screen. First-class, not a hidden setting: attach a file, attach the vision encoder,
 * choose backend, context and threads, see whether it fits, and read one honest status line.
 */
public final class ModelActivity extends Activity {
    private static final int PICK_MODEL = 81;
    private static final int PICK_MMPROJ = 82;

    private ModelStore store;
    private android.widget.EditText urlField;
    private LinearLayout body;
    private TextView footnote;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Tokens.applyFor(this);
        store = new ModelStore(this);
        setContentView(scaffold());
        render();
    }

    private View scaffold() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Tokens.WHITE);

        LinearLayout head = Ui.row(this);
        head.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 10));
        TextView title = Ui.sans(this, "Model", 20f, Tokens.NAVY);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView done = Ui.sans(this, "Done", 14f, Tokens.NAVY);
        done.setTypeface(Typeface.DEFAULT_BOLD);
        done.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), 0, Ui.dp(this, 8));
        done.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        head.addView(done);
        root.addView(head);

        ScrollView scroll = new ScrollView(this);
        body = Ui.column(this);
        body.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), Ui.dp(this, 20));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        footnote = Ui.sans(this, "", 12.5f, Tokens.GRAY);
        footnote.setPadding(Ui.dp(this, 18), Ui.dp(this, 6), Ui.dp(this, 18), Ui.dp(this, 10));
        root.addView(footnote);
        return root;
    }

    private void render() {
        syncEngine();
        body.removeAllViews();
        body.addView(statusCard());
        body.addView(gap(18));

        body.addView(sectionTitle("Model file"));
        body.addView(fileRow(false));
        body.addView(gap(14));

        body.addView(sectionTitle("Vision encoder"));
        body.addView(fileRow(true));
        body.addView(gap(4));
        body.addView(hint(store.visionReady()
                ? "Both files are here, so an attached image can be read."
                : "An attached image is shown in the thread but not read until the encoder is attached."));
        body.addView(gap(18));

        body.addView(sectionTitle("Backend"));
        body.addView(chips(new String[]{"CPU", "GPU", "NPU"}, store.backend(), new OnPick() {
            public void pick(String v) {
                store.setBackend(v);
                render();
            }
        }));
        String note = ModelSpec.backendNote(store.quant(), store.backend());
        if (!note.isEmpty()) {
            body.addView(gap(6));
            body.addView(hint(note));
        }
        body.addView(gap(16));

        body.addView(sectionTitle("Context"));
        body.addView(chips(new String[]{"4096", "8192", "16384", "32768"}, String.valueOf(store.context()), new OnPick() {
            public void pick(String v) {
                try {
                    store.setContext(Integer.parseInt(v));
                } catch (RuntimeException ignored) {
                    // keep the previous value
                }
                render();
            }
        }));
        body.addView(gap(16));

        body.addView(sectionTitle("Threads"));
        body.addView(chips(new String[]{"4", "6", "8"}, String.valueOf(store.threads()), new OnPick() {
            public void pick(String v) {
                try {
                    store.setThreads(Integer.parseInt(v));
                } catch (RuntimeException ignored) {
                    // keep the previous value
                }
                render();
            }
        }));
        body.addView(gap(16));

        body.addView(sectionTitle("Will it fit"));
        body.addView(hint(store.fitLine(freeRamMb())));
        body.addView(gap(18));

        if (store.hasModel()) {
            TextView verify = pill("Verify the model", true);
            verify.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    footnote.setText(store.verify());
                    render();
                }
            });
            body.addView(verify, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        }

        body.addView(gap(18));
        body.addView(sectionTitle("Or let Hunar fetch it"));
        body.addView(hint("One tap, from the one source this build is pinned to. It resumes if it stops, and the file is checked against a checksum built into the app before anything is loaded. A file that does not match is deleted."));
        body.addView(gap(8));
        final com.hunar.agent.core.ModelSpec pinned = com.hunar.agent.core.ModelSpec.primary();
        urlField = new android.widget.EditText(this);
        urlField.setHint(pinned.url());
        urlField.setText(pinned.url());
        urlField.setFocusable(false);
        urlField.setTextSize(11.5f);
        urlField.setSingleLine(true);
        urlField.setTextColor(Tokens.SLATE);
        urlField.setHintTextColor(Tokens.GRAY);
        urlField.setBackground(Ui.bg(this, Tokens.WHITE, 0, 14));
        urlField.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        body.addView(urlField, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));
        body.addView(gap(10));
        TextView dl = pill("Download " + pinned.label + " " + pinned.quant + " - " + pinned.sizeLabel(), false);
        dl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startDownload();
            }
        });
        body.addView(dl, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));
        body.addView(gap(8));
        TextView stop = pill("Stop the download", false);
        stop.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (downloader != null) downloader.cancel();
            }
        });
        body.addView(stop, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
    }

    /** Whatever the screen shows is what the engine uses. */
    private void syncEngine() {
        Agent a = Agent.get(this);
        if (store.hasModel()) {
            a.engine.setModelPath(store.modelPath());
            a.engine.setKind(EngineManager.K_LLAMABRO);
        } else if (EngineManager.K_LLAMABRO.equals(a.engine.kind())) {
            // The model was removed: do not leave the slow path pointing at a file that is gone.
            a.engine.setModelPath("");
            a.engine.setKind(EngineManager.K_STUB);
        }
    }

    private ModelDownloader downloader;

    /** Pinned: the address, the size and the checksum all come from the build, never from the screen. */
    private void startDownload() {
        final com.hunar.agent.core.ModelSpec spec = com.hunar.agent.core.ModelSpec.primary();
        if (spec == null || !spec.pinned()) {
            footnote.setText("This build has no pinned model file, so I will not download one.");
            return;
        }
        final java.io.File target = new java.io.File(store.dir(), "model.gguf");
        footnote.setText("Starting " + spec.label + " " + spec.quant + ", " + spec.sizeLabel() + ".");
        downloader = new ModelDownloader();
        downloader.download(spec.url(), target, spec.sha256, spec.sizeBytes, new ModelDownloader.Progress() {
            public void onProgress(final long done, final long total) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        long all = total > 0 ? total : spec.sizeBytes;
                        int pct = all > 0 ? (int) (100 * done / all) : 0;
                        footnote.setText("Downloading " + ModelStore.Preflight_gb(done) + " of "
                                + ModelStore.Preflight_gb(all) + " GB  -  " + pct + "%");
                    }
                });
            }

            public void onDone(final String say) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        footnote.setText(say);
                        store.adoptDownloaded(target);
                        render();
                    }
                });
            }

            public void onFailed(final String say) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        footnote.setText(say);
                    }
                });
            }
        });
    }

    private View statusCard() {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.bg(this, Tokens.ICE, 0, 20));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        LinearLayout row = Ui.row(this);
        View dot = new View(this);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        d.setColor(store.verified() ? Tokens.GREEN : (store.hasModel() ? Tokens.ORANGE : Tokens.GRAY));
        dot.setBackground(d);
        LinearLayout.LayoutParams dlp = Ui.lp(Ui.dp(this, 9), Ui.dp(this, 9));
        dlp.setMargins(0, 0, Ui.dp(this, 9), 0);
        row.addView(dot, dlp);
        row.addView(Ui.sans(this, store.verified() ? "Verified" : (store.hasModel() ? "Attached, not verified" : "Not attached"), 14f, Tokens.NAVY));
        card.addView(row);
        card.addView(gap(6));
        card.addView(Ui.sans(this, store.statusLine(), 14.5f, Tokens.SLATE));
        card.addView(gap(6));
        card.addView(hint("Everything except the slow path works with no model at all."));
        return card;
    }

    private View fileRow(final boolean mmproj) {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.bg(this, Tokens.WHITE, 0, 18));
        card.setElevation(Ui.dp(this, 1.5f));
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));

        boolean present = mmproj ? store.hasMmproj() : store.hasModel();
        String name = mmproj ? "mmproj.gguf" : "model.gguf";
        java.io.File f = new java.io.File(mmproj ? store.mmprojPath() : store.modelPath());
        TextView title = Ui.sans(this, present ? name : (mmproj ? "No vision encoder attached" : "No model attached"),
                15f, present ? Tokens.NAVY : Tokens.GRAY);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);
        if (present) {
            String meta = ModelStore.Preflight_gb(f.length()) + " GB";
            if (!mmproj) meta = store.arch() + "  \u00b7  " + store.quant() + "  \u00b7  " + meta;
            card.addView(gap(3));
            card.addView(hint(meta));
        }
        card.addView(gap(12));
        LinearLayout row = Ui.row(this);
        TextView attach = pill(present ? "Replace" : "Attach", !present);
        attach.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, mmproj ? PICK_MMPROJ : PICK_MODEL);
            }
        });
        row.addView(attach, Ui.weightLp(0, Ui.dp(this, 48), 1f));
        if (present) {
            TextView remove = pill("Remove", false);
            LinearLayout.LayoutParams rlp = Ui.weightLp(0, Ui.dp(this, 48), 1f);
            rlp.setMargins(Ui.dp(this, 10), 0, 0, 0);
            remove.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (mmproj) store.removeMmproj();
                    else store.removeModel();
                    render();
                }
            });
            row.addView(remove, rlp);
        }
        card.addView(row);
        return card;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        ModelStore.Attach a = store.attach(uri, req == PICK_MMPROJ);
        footnote.setText(a.say);
        render();
    }

    private interface OnPick {
        void pick(String value);
    }

    private View chips(String[] values, String selected, final OnPick cb) {
        LinearLayout row = Ui.row(this);
        for (int i = 0; i < values.length; i++) {
            final String v = values[i];
            boolean on = v.equals(selected);
            TextView chip = pill(v, on);
            if (i > 0) {
                LinearLayout.LayoutParams lp = Ui.weightLp(0, Ui.dp(this, 46), 1f);
                lp.setMargins(Ui.dp(this, 8), 0, 0, 0);
                row.addView(chip, lp);
            } else {
                row.addView(chip, Ui.weightLp(0, Ui.dp(this, 46), 1f));
            }
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    cb.pick(v);
                }
            });
        }
        return row;
    }

    private TextView pill(String label, boolean filled) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(14.5f);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(filled ? Tokens.WHITE : Tokens.NAVY);
        t.setBackground(Ui.bg(this, filled ? Tokens.NAVY : Tokens.ICE, 0, 16));
        t.setClickable(true);
        return t;
    }

    private TextView sectionTitle(String text) {
        TextView t = Ui.sans(this, text, 13f, Tokens.GRAY);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, 0, 0, Ui.dp(this, 8));
        return t;
    }

    private TextView hint(String text) {
        return Ui.sans(this, text, 13f, Tokens.GRAY);
    }

    private View gap(int dp) {
        return Ui.vspace(this, dp);
    }

    private long freeRamMb() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            return mi.availMem / (1024 * 1024);
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
