package com.hunar.agent.android;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.hunar.agent.core.OverlayDock;

import java.util.ArrayList;

/**
 * The two tremor-facing surfaces: a floating pill and a staged-guard card with big buttons.
 * Rendered as an accessibility overlay, so no SYSTEM_ALERT_WINDOW permission is needed.
 */
public final class OverlayController {
    private static final String TAG = "HunarOverlay";

    public interface Callbacks {
        void onApprove();

        void onCancel();

        void onCompile(String fixText);
    }

    private final HunarAccessibilityService svc;
    private final WindowManager wm;
    private final android.content.SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());

    private View pill;
    private View banner;
    private View card;
    private TextView pillText;
    private Callbacks callbacks;
    private SpeechRecognizer speech;
    private boolean suspendedByDialog;
    private EditText fixField;
    private TextView micState;
    private boolean keepScreenOn;

    public OverlayController(HunarAccessibilityService svc) {
        this.svc = svc;
        this.wm = (WindowManager) svc.getSystemService(Context.WINDOW_SERVICE);
        this.prefs = svc.getSharedPreferences("hunar", Context.MODE_PRIVATE);
    }

    /**
     * Keeps the display awake while a run is executing (and clears it once idle), so an overnight
     * test or a live demo never locks mid-task. The flag rides on the overlay windows, which stay
     * on screen while another app is being driven.
     */
    public void setKeepScreenOn(final boolean on) {
        keepScreenOn = on;
        main.post(new Runnable() {
            public void run() {
                View[] views = new View[]{pill, banner, card};
                for (View v : views) {
                    if (v == null) continue;
                    ViewGroup.LayoutParams raw = v.getLayoutParams();
                    if (!(raw instanceof WindowManager.LayoutParams)) continue;
                    WindowManager.LayoutParams p = (WindowManager.LayoutParams) raw;
                    if (on) p.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
                    else p.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
                    try {
                        wm.updateViewLayout(v, p);
                    } catch (RuntimeException ignored) {
                        // window already gone
                    }
                }
            }
        });
    }

    /**
     * Every overlay window is non-focusable and non-modal by default. A focusable overlay takes
     * focus from the app underneath, the target window stops reporting as active, and the agent
     * loses the screen it is trying to drive. Focus is granted only while a text field is in use.
     */
    static final int BASE_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
    static final int TEXT_ENTRY_FLAGS = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;

    private WindowManager.LayoutParams lp(int gravity, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams();
        p.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        p.format = PixelFormat.TRANSLUCENT;
        p.gravity = gravity;
        p.flags = flags | (keepScreenOn ? WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : 0);
        p.width = WindowManager.LayoutParams.WRAP_CONTENT;
        p.height = WindowManager.LayoutParams.WRAP_CONTENT;
        return p;
    }

    private boolean suspended() {
        try {
            android.app.KeyguardManager km = (android.app.KeyguardManager) svc.getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && km.isKeyguardLocked()) return true;
        } catch (RuntimeException ignored) {
            // treat as unlocked
        }
        return suspendedByDialog;
    }

    /** True while a system permission dialog is up: our overlay must not sit over it. */
    public void onForegroundPackage(String pkg) {
        if(pill!=null) {
            String active=svc.foregroundPackage();
            boolean own=svc.getPackageName().equals(active)||svc.getPackageName().equals(pkg);
            pill.setVisibility(own||Agent.get(svc).travelRunning?View.GONE:View.VISIBLE);
        }
        boolean perm = pkg != null && (pkg.contains("permissioncontroller") || pkg.contains("packageinstaller"));
        if (perm != suspendedByDialog) {
            suspendedByDialog = perm;
            if (perm) {
                hideCard();
                removeBanner();
            }
        }
    }

    public void showPill() {
        main.post(new Runnable() {
            public void run() {
                if (pill != null) return;
                LinearLayout box = Ui.row(svc);
                box.setBackground(Ui.bg(svc, Tokens.ICE, Tokens.HAIRLINE_DARK, 18));
                box.setPadding(Ui.dp(svc, 14), Ui.dp(svc, 12), Ui.dp(svc, 16), Ui.dp(svc, 12));
                box.setMinimumHeight(Ui.dp(svc, 48));
                box.addView(Ui.dot(svc, Tokens.ORANGE));
                pillText = Ui.medium(svc, "Hunar · ready", 11.5f, Tokens.NAVY);
                box.addView(pillText);
                box.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        Agent a=Agent.get(svc);
                        Intent i = new Intent(svc, a.travelResult!=null&&"done".equals(a.status)?TravelActivity.class:MainActivity.class);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        svc.startActivity(i);
                    }
                });
                WindowManager.LayoutParams p = lp(Gravity.BOTTOM | Gravity.START, BASE_FLAGS);
                p.x = prefs.getInt("pill_x", svc.getResources().getDisplayMetrics().widthPixels - Ui.dp(svc, 190));
                p.y = Ui.dp(svc, 96);
                makeDraggable(box, p);
                try {
                    wm.addView(box, p);
                    pill = box;
                    if(svc.getPackageName().equals(svc.foregroundPackage())||Agent.get(svc).travelRunning)box.setVisibility(View.GONE);
                } catch (RuntimeException e) {
                    Log.w(TAG, "pill failed: " + e.getMessage());
                }
            }
        });
    }

    public void setPill(final String text) {
        main.post(new Runnable() {
            public void run() {
                if (pillText != null) pillText.setText(text);
            }
        });
    }

    /** Thin status strip at the top: "v2 - guard g1 fired - 0 MB LLM - 4.2s". */
    public void showBanner(final String text, final boolean ok) {
        main.post(new Runnable() {
            public void run() {
                removeBanner();
                LinearLayout box = Ui.row(svc);
                box.setBackgroundColor(ok ? Tokens.ICE : Tokens.SAND);
                box.setPadding(Ui.dp(svc, 16), Ui.dp(svc, 10), Ui.dp(svc, 16), Ui.dp(svc, 10));
                TextView t = Ui.medium(svc, text, 12f, ok ? Tokens.GREEN : Tokens.ORANGE);
                box.addView(t);
                WindowManager.LayoutParams p = lp(Gravity.TOP | Gravity.START,
                        BASE_FLAGS | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                p.width = WindowManager.LayoutParams.MATCH_PARENT;
                try {
                    wm.addView(box, p);
                    banner = box;
                } catch (RuntimeException e) {
                    Log.w(TAG, "banner failed: " + e.getMessage());
                }
            }
        });
        main.postDelayed(new Runnable() {
            public void run() {
                removeBanner();
            }
        }, 6000);
    }

    private void removeBanner() {
        if (banner != null) {
            try {
                wm.removeView(banner);
            } catch (RuntimeException ignored) {
                // already gone
            }
            banner = null;
        }
    }

    public void hideAll() {
        main.post(new Runnable() {
            public void run() {
                removeBanner();
                hideCardInternal();
                if (pill != null) {
                    try {
                        wm.removeView(pill);
                    } catch (RuntimeException ignored) {
                        // already gone
                    }
                    pill = null;
                }
            }
        });
    }

    public void hideCard() {
        main.post(new Runnable() {
            public void run() {
                hideCardInternal();
            }
        });
    }

    private void hideCardInternal() {
        stopSpeech();
        if (card != null) {
            try {
                wm.removeView(card);
            } catch (RuntimeException ignored) {
                // already gone
            }
            card = null;
        }
        card = null;
    }

    /** The staged-guard card: what will be written, why, and two big buttons. */
    public void showApproval(final String headline, final String why, final String yamlPreview,
                             final String meta, final Callbacks cb) {
        main.post(new Runnable() {
            public void run() {
                Tokens.applyFor(svc);
                hideCardInternal();
                callbacks = cb;
                LinearLayout root = Ui.column(svc);
                root.setBackground(Ui.bg(svc, Tokens.SURFACE, Tokens.HAIRLINE_DARK, 16));
                root.setPadding(Ui.dp(svc, 16), Ui.dp(svc, 14), Ui.dp(svc, 16), Ui.dp(svc, 14));

                LinearLayout head = Ui.row(svc);
                TextView tag = Ui.label(svc, headline);
                tag.setTextColor(Tokens.ORANGE);
                head.addView(tag, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                head.addView(Ui.mono(svc, meta, 10f, Tokens.GRAY));
                root.addView(head);
                root.addView(Ui.vspace(svc, 8));

                root.addView(Ui.sans(svc, why, 13f, Tokens.SLATE));
                root.addView(Ui.vspace(svc, 10));

                CodeView code = new CodeView(svc);
                code.setBackground(Ui.bg(svc, Tokens.MONO_GUTTER, Tokens.HAIRLINE, 4));
                code.setText(yamlPreview);
                root.addView(code, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(svc, 140)));
                root.addView(Ui.vspace(svc, 12));

                TextView approve = Ui.action(svc, "Approve guard", true);
                approve.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        hideCardInternal();
                        if (callbacks != null) callbacks.onApprove();
                    }
                });
                root.addView(approve, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(svc, 56)));
                root.addView(Ui.vspace(svc, 8));
                TextView cancel = Ui.action(svc, "Cancel", false);
                cancel.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        hideCardInternal();
                        if (callbacks != null) callbacks.onCancel();
                    }
                });
                root.addView(cancel, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(svc, 56)));

                if (suspended()) {
                    OverlayFallback.post(svc, "Guard staged", why + " - open Hunar to approve");
                    return;
                }
                addCard(root, 560, headline + " " + why, false);
            }
        });
    }

    /** After a stop: one field, one mic, one button. The correction is the product. */
    public void showFixCapture(final String failureHeadline, final String detail, final Callbacks cb) {
        main.post(new Runnable() {
            public void run() {
                Tokens.applyFor(svc);
                hideCardInternal();
                callbacks = cb;
                LinearLayout root = Ui.column(svc);
                root.setBackground(Ui.bg(svc, Tokens.SURFACE, Tokens.HAIRLINE_DARK, 16));
                root.setPadding(Ui.dp(svc, 16), Ui.dp(svc, 14), Ui.dp(svc, 16), Ui.dp(svc, 14));

                LinearLayout head = Ui.row(svc);
                TextView tag = Ui.label(svc, "Paused - guide it once");
                tag.setTextColor(Tokens.ORANGE);
                head.addView(tag, Ui.weightLp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                root.addView(head);
                root.addView(Ui.vspace(svc, 6));
                root.addView(Ui.medium(svc, failureHeadline, 14f, Tokens.NAVY));
                root.addView(Ui.vspace(svc, 4));
                root.addView(Ui.sans(svc, detail, 12f, Tokens.GRAY));
                root.addView(Ui.vspace(svc, 10));

                fixField = new EditText(svc);
                fixField.setHint("Say what to do differently, in your words");
                fixField.setTextSize(14f);
                fixField.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                fixField.setTextColor(Tokens.SLATE);
                fixField.setHintTextColor(Tokens.GRAY);
                fixField.setBackground(Ui.bg(svc, Tokens.WHITE, Tokens.HAIRLINE_DARK, 4));
                fixField.setPadding(Ui.dp(svc, 12), Ui.dp(svc, 10), Ui.dp(svc, 12), Ui.dp(svc, 10));
                root.addView(fixField, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(svc, 56)));
                root.addView(Ui.vspace(svc, 8));

                LinearLayout row = Ui.row(svc);
                TextView mic = Ui.action(svc, "Speak", true);
                mic.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        listen();
                    }
                });
                row.addView(mic, Ui.weightLp(0, Ui.dp(svc, 56), 1f));
                TextView compile = Ui.action(svc, "Compile guard", false);
                compile.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        String text = fixField == null ? "" : fixField.getText().toString().trim();
                        if (text.isEmpty()) {
                            if (micState != null) micState.setText("Type or say the fix first.");
                            return;
                        }
                        hideCardInternal();
                        if (callbacks != null) callbacks.onCompile(text);
                    }
                });
                LinearLayout.LayoutParams clp = Ui.weightLp(0, Ui.dp(svc, 56), 1.4f);
                clp.setMargins(Ui.dp(svc, 8), 0, 0, 0);
                row.addView(compile, clp);
                root.addView(row);
                root.addView(Ui.vspace(svc, 6));

                micState = Ui.mono(svc, "voice: system recognizer, offline preferred", 10f, Tokens.GRAY);
                root.addView(micState);

                if (suspended()) {
                    OverlayFallback.post(svc, "Hunar paused", failureHeadline + " - open Hunar to give the fix");
                    return;
                }
                addCard(root, 620, failureHeadline, true);
            }
        });
    }

    /**
     * Docks the card in the half of the screen the agent is not working in, read from the current
     * target field's bounds. Focus is granted only for the text-entry card.
     */
    private void addCard(final View root, int cardHeightDp, final String fallbackTitle, boolean focusable) {
        android.util.DisplayMetrics dm = svc.getResources().getDisplayMetrics();
        int[] tb = targetBounds();
        int screenH = dm.heightPixels;
        int top = tb == null ? screenH / 2 : tb[0];
        int bottom = tb == null ? screenH / 2 : tb[1];
        OverlayDock dock = OverlayDock.compute(screenH, top, bottom, Ui.dp(svc, cardHeightDp), Ui.dp(svc, 12), Ui.dp(svc, 40));
        int gravity = (dock.side == OverlayDock.TOP ? Gravity.TOP : Gravity.BOTTOM) | Gravity.START;
        WindowManager.LayoutParams p = lp(gravity, focusable ? TEXT_ENTRY_FLAGS : BASE_FLAGS);
        p.width = WindowManager.LayoutParams.MATCH_PARENT;
        p.x = Ui.dp(svc, 12);
        p.y = Ui.dp(svc, 12);
        p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        Log.i(TAG, "card docked " + dock.describe());
        try {
            wm.addView(root, p);
            card = root;
            Ui.fadeRise(root);
            if (focusable && fixField != null) fixField.requestFocus();
        } catch (RuntimeException e) {
            Log.w(TAG, "card failed, falling back to a notification: " + e.getMessage());
            OverlayFallback.post(svc, "Hunar", fallbackTitle);
        }
    }

    private int[] targetBounds() {
        try {
            com.hunar.agent.core.PruneResult t = svc.snapshot();
            for (com.hunar.agent.core.PrunedNode n : t.nodes) {
                if (n.editable) return new int[]{n.y1, n.y2};
            }
        } catch (RuntimeException ignored) {
            // no screen to read
        }
        return null;
    }

    /** 48dp pill that can be dragged and snaps to the nearer edge. */
    private void makeDraggable(final View pillView, final WindowManager.LayoutParams p) {
        pillView.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float downX, downY;
            private boolean moved;

            public boolean onTouch(View v, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        startX = p.x;
                        startY = p.y;
                        downX = e.getRawX();
                        downY = e.getRawY();
                        moved = false;
                        return false;
                    case android.view.MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - downX);
                        int dy = (int) (e.getRawY() - downY);
                        if (Math.abs(dx) > Ui.dp(svc, 6) || Math.abs(dy) > Ui.dp(svc, 6)) moved = true;
                        p.x = startX + dx;
                        p.y = startY + dy;
                        try {
                            wm.updateViewLayout(v, p);
                        } catch (RuntimeException ignored) {
                            // view went away
                        }
                        return moved;
                    case android.view.MotionEvent.ACTION_UP:
                        if (moved) {
                            int screenW = svc.getResources().getDisplayMetrics().widthPixels;
                            int mid = p.x + v.getWidth() / 2;
                            p.x = mid < screenW / 2 ? Ui.dp(svc, 12) : screenW - v.getWidth() - Ui.dp(svc, 12);
                            p.y = Math.max(Ui.dp(svc, 40), Math.min(p.y, svc.getResources().getDisplayMetrics().heightPixels - v.getHeight() - Ui.dp(svc, 40)));
                            prefs.edit().putInt("pill_x", p.x).putInt("pill_y", p.y).apply();
                            try {
                                wm.updateViewLayout(v, p);
                            } catch (RuntimeException ignored) {
                                // view went away
                            }
                        }
                        return moved;
                    default:
                        return false;
                }
            }
        });
    }

    private void listen() {
        try {
            stopSpeech();
            if (!SpeechRecognizer.isRecognitionAvailable(svc)) {
                if (micState != null) micState.setText("no speech recognizer on this device - type instead");
                return;
            }
            speech = SpeechRecognizer.createSpeechRecognizer(svc);
            speech.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle params) {
                    if (micState != null) micState.setText("listening...");
                }

                public void onBeginningOfSpeech() { }

                public void onRmsChanged(float rmsdB) { }

                public void onBufferReceived(byte[] buffer) { }

                public void onEndOfSpeech() {
                    if (micState != null) micState.setText("thinking...");
                }

                public void onError(int error) {
                    if (micState != null) micState.setText("recognizer error " + error + " - type instead");
                }

                public void onResults(Bundle results) {
                    ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty() && fixField != null) {
                        fixField.setText(list.get(0));
                        if (micState != null) micState.setText("heard: " + list.get(0));
                    }
                }

                public void onPartialResults(Bundle partialResults) { }

                public void onEvent(int eventType, Bundle params) { }
            });
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
            speech.startListening(i);
        } catch (RuntimeException e) {
            Log.w(TAG, "speech failed: " + e.getMessage());
            if (micState != null) micState.setText("speech unavailable - type instead");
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
}
