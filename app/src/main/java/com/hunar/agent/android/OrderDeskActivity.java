package com.hunar.agent.android;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.CalendarContract;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.hunar.agent.core.OrderRoutine;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A complete phone-native workflow for incoming customer orders, with review before every write. */
public final class OrderDeskActivity extends Activity {
    private static final String[] SAMPLES = {
            "Order from Meera: 12 blue T-shirts. Total INR 4800. Delivery 24 Dec 2026.",
            "Order from Arjun: 8 canvas bags. Total INR 3200. Delivery 26 Dec 2026.",
            "Customer: Sana | Delivery: 27 Dec 2026 | Items: 5 notebooks | Total: INR 750",
            "Customer: Dev | Delivery: 28 Dec 2026 | Items: 9 desk lamps | Total: INR 2250"
    };
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final Map<String, EditText> inputs = new LinkedHashMap<>();
    private OrderStore store;
    private Agent agent;
    private LinearLayout content;
    private EditText messageInput;
    private String message = "";
    private long started;
    private boolean learning;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Tokens.applyFor(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        agent = Agent.get(this);
        store = new OrderStore(this);
        if (state != null) message = state.getString("message", "");
        if (Intent.ACTION_SEND.equals(getIntent().getAction())) {
            CharSequence shared = getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (shared != null) message = shared.toString();
        }
        newOrder("");
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("message", messageInput == null ? message : messageInput.getText().toString());
    }

    @Override protected void onDestroy() {
        timer.removeCallbacksAndMessages(null);
        store.close();
        super.onDestroy();
    }

    private void scaffold(String tab) {
        messageInput = null;
        inputs.clear();
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Tokens.WHITE);
        root.setFocusableInTouchMode(true);
        LinearLayout header = Ui.row(this);
        Ui.pad(header, this, 18, 7, 18, 7);
        TextView back = Ui.medium(this, "‹  Hunar", 15, Tokens.NAVY);
        back.setOnClickListener(v -> finish());
        Ui.pad(back, this, 0, 10, 12, 10);
        header.addView(back, Ui.weightLp(0, -2, 1));
        header.addView(Ui.chip(this, "PHONE-LOCAL", Tokens.GREEN, Tokens.ICE, 0));
        root.addView(header);
        root.addView(Ui.hairline(this));

        LinearLayout tabs = Ui.row(this);
        Ui.pad(tabs, this, 18, 6, 18, 6);
        TextView create = tab("Order desk", tab.equals("order"));
        create.setOnClickListener(v -> { if (!learning) newOrder(""); });
        TextView book = tab("Order book", tab.equals("book"));
        book.setOnClickListener(v -> { if (!learning) orderBook(); });
        tabs.addView(create, Ui.weightLp(0, Ui.dp(this, 40), 1));
        tabs.addView(book, Ui.weightLp(0, Ui.dp(this, 40), 1));
        root.addView(tabs);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = Ui.column(this);
        Ui.pad(content, this, 18, 12, 18, 24);
        scroll.addView(content);
        root.addView(scroll, Ui.weightLp(-1, 0, 1));
        setContentView(root);
        root.requestFocus();
    }

    private TextView tab(String label, boolean selected) {
        TextView text = Ui.medium(this, label, 14, selected ? Tokens.NAVY : Tokens.GRAY);
        text.setGravity(Gravity.CENTER);
        text.setBackground(Ui.bg(this, selected ? Tokens.ICE : Tokens.WHITE, 0, 12));
        return text;
    }

    private void heading(String title, String subtitle) {
        TextView h = Ui.medium(this, title, 28, Tokens.NAVY);
        content.addView(h);
        TextView s = Ui.sans(this, subtitle, 14, Tokens.GRAY);
        Ui.pad(s, this, 0, 5, 0, 14);
        content.addView(s);
    }

    private void section(String text) {
        TextView label = Ui.label(this, text);
        Ui.pad(label, this, 0, 15, 0, 8);
        content.addView(label);
    }

    private TextView button(String text, boolean primary, Runnable action) {
        TextView view = Ui.medium(this, text, 14, primary ? (Tokens.dark ? 0xFF0E1A24 : 0xFFFFFFFF) : Tokens.NAVY);
        view.setGravity(Gravity.CENTER);
        view.setBackground(Ui.bg(this, primary ? Tokens.NAVY : Tokens.WHITE, primary ? 0 : Tokens.HAIRLINE_DARK, 14));
        view.setMinHeight(Ui.dp(this, 48));
        Ui.pad(view, this, 12, 10, 12, 10);
        view.setOnClickListener(v -> action.run());
        view.setFocusable(true);
        return view;
    }

    private void action(String text, boolean primary, Runnable run) {
        content.addView(Ui.vspace(this, 8));
        content.addView(button(text, primary, run), Ui.lp(-1, -2));
    }

    private void note(String text, int color, int background) {
        TextView view = Ui.sans(this, text, 13, color);
        Ui.pad(view, this, 13, 12, 13, 12);
        view.setBackground(Ui.bg(this, background, 0, 12));
        content.addView(view, Ui.lp(-1, -2));
        content.addView(Ui.vspace(this, 8));
    }

    private void newOrder(String alert) {
        scaffold("order");
        int count = store.formats().size();
        heading("From message to order", "Turn customer messages into an order book, delivery reminder and ready-to-send reply.");
        note(count == 0 ? "Your first order teaches a reusable format. Every matching order after that runs without the AI model."
                : count + (count == 1 ? " approved format" : " approved formats") + " · Matching messages replay with 0 model calls.",
                Tokens.NAVY, Tokens.ICE);
        if (!alert.isEmpty()) note(alert, Tokens.RED, Tokens.DANGER_TINT);
        section("Customer message");
        messageInput = new EditText(this);
        messageInput.setTextSize(16);
        messageInput.setGravity(Gravity.TOP | Gravity.START);
        messageInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        messageInput.setHint("Paste or share an order from a messaging app…");
        messageInput.setTextColor(Tokens.SLATE);
        messageInput.setHintTextColor(Tokens.GRAY);
        messageInput.setBackground(Ui.bg(this, Tokens.WHITE, Tokens.HAIRLINE_DARK, 14));
        Ui.pad(messageInput, this, 14, 13, 14, 13);
        messageInput.setMinLines(4);
        messageInput.setMaxLines(7);
        messageInput.setText(message);
        content.addView(messageInput, Ui.lp(-1, -2));
        action("Process order  →", true, this::process);
        action("Paste from clipboard", false, () -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = clipboard.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) messageInput.setText(clip.getItemAt(0).coerceToText(this));
        });
        section("Try with fictional orders");
        LinearLayout first = Ui.row(this);
        addSample(first, "Meera", 0);
        addSample(first, "Arjun", 1);
        content.addView(first);
        LinearLayout second = Ui.row(this);
        addSample(second, "Sana · new format", 2);
        addSample(second, "Dev", 3);
        content.addView(second);
        TextView privacy = Ui.sans(this, "Also available from Android’s Share menu. Review each order before saving.", 12, Tokens.GRAY);
        Ui.pad(privacy, this, 0, 12, 0, 0);
        content.addView(privacy);
    }

    private void addSample(LinearLayout row, String label, int index) {
        TextView sample = button(label, false, () -> messageInput.setText(SAMPLES[index]));
        LinearLayout.LayoutParams lp = Ui.weightLp(0, Ui.dp(this, 46), 1);
        lp.setMargins(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        row.addView(sample, lp);
    }

    private void process() {
        message = OrderRoutine.normalize(messageInput.getText().toString());
        hideKeyboard();
        if (message.isEmpty() || message.length() > OrderRoutine.MAX_MESSAGE) {
            newOrder("Enter an order message of up to 1,200 characters.");
            return;
        }
        started = SystemClock.elapsedRealtime();
        OrderStore.Format matched = null;
        OrderRoutine.Fields fields = null;
        List<OrderStore.Format> formats = store.formats();
        for (OrderStore.Format format : formats) {
            OrderRoutine.Fields candidate = format.template.match(message);
            if (candidate == null) continue;
            if (fields != null && !candidate.json().equals(fields.json())) {
                unmatched("Two formats interpret this message differently. Review the fields before saving.");
                return;
            }
            fields = candidate;
            matched = format;
        }
        if (matched != null) {
            review(fields, "replay", SystemClock.elapsedRealtime() - started, matched.version, "");
        } else if (formats.isEmpty()) {
            learn();
        } else {
            unmatched("The message has a different structure. Teach this format once and Hunar will remember it.");
        }
    }

    private void unmatched(String explanation) {
        scaffold("order");
        heading("A new order format", "Hunar paused before saving. Your existing skills are still available.");
        note(message, Tokens.SLATE, Tokens.ICE);
        note(explanation, Tokens.ORANGE_DARK, Tokens.SAND);
        action("Read with local AI", true, this::learn);
        action("Show Hunar the fields", false, () -> review(new OrderRoutine.Fields(null), "manual", 0, 0, "Copy the five values from the message. The corrected format will be reusable."));
        action("Edit message", false, () -> newOrder(""));
    }

    private void learn() {
        learning = true;
        scaffold("order");
        heading("Learning this order", "The local model is identifying the variable fields in your message.");
        note(message, Tokens.SLATE, Tokens.ICE);
        ProgressBar progress = new ProgressBar(this);
        LinearLayout.LayoutParams lp = Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.setMargins(0, Ui.dp(this, 28), 0, Ui.dp(this, 16));
        content.addView(progress, lp);
        TextView time = Ui.medium(this, "Loading Qwen on this phone…", 15, Tokens.NAVY);
        time.setGravity(Gravity.CENTER);
        content.addView(time);
        long begin = SystemClock.elapsedRealtime();
        timer.post(new Runnable() {
            @Override public void run() {
                if (!learning || isFinishing() || isDestroyed()) return;
                time.setText("Local AI · " + (SystemClock.elapsedRealtime() - begin) / 1000 + "s elapsed");
                timer.postDelayed(this, 1000);
            }
        });
        agent.draftOrder(message, (fields, elapsedMs, error) -> {
            learning = false;
            timer.removeCallbacksAndMessages(null);
            if (isFinishing() || isDestroyed()) return;
            String explanation = !error.isEmpty() ? error : "Review the extracted values. Approving teaches the format to Hunar.";
            review(fields == null ? new OrderRoutine.Fields(null) : fields,
                    fields == null ? "manual" : "ai", elapsedMs, 0, explanation);
        });
    }

    private void review(OrderRoutine.Fields fields, String path, long elapsedMs, long version, String explanation) {
        scaffold("order");
        boolean replay = path.equals("replay");
        heading(replay ? "Ready in the fast path" : "Review and teach",
                replay ? "Format v" + version + " matched. The model stayed unloaded." : "Approve the fields and Hunar can remember the message format.");
        note(replay ? "0 model calls · " + duration(elapsedMs) + " · 5 fields bound"
                : path.equals("ai") ? "Local AI · " + duration(elapsedMs) + " · model unloaded" : "User-guided extraction · no automated write",
                replay ? Tokens.GREEN : Tokens.NAVY, Tokens.ICE);
        if (!explanation.isEmpty()) note(explanation, Tokens.GRAY, Tokens.ICE);
        TextView source = Ui.sans(this, message, 12.5f, Tokens.GRAY);
        Ui.pad(source, this, 0, 0, 0, 10);
        content.addView(source);
        field(content, "customer", "Customer", fields.get("customer"), InputType.TYPE_CLASS_TEXT);
        field(content, "item", "Product", fields.get("item"), InputType.TYPE_CLASS_TEXT);
        LinearLayout numbers = Ui.row(this);
        field(numbers, "quantity", "Quantity", fields.get("quantity"), InputType.TYPE_CLASS_NUMBER);
        field(numbers, "amount", "Total (INR)", fields.get("amount"), InputType.TYPE_CLASS_TEXT);
        content.addView(numbers);
        field(content, "due", "Delivery date", fields.get("due"), InputType.TYPE_CLASS_TEXT);
        CheckBox remember = new CheckBox(this);
        remember.setText("Remember this format for next time");
        remember.setTextColor(Tokens.SLATE);
        remember.setChecked(!replay);
        if (!replay) content.addView(remember);
        TextView error = Ui.sans(this, "", 12, Tokens.RED);
        content.addView(error);
        action("Approve & save order", true, () -> {
            Map<String, Object> values = new LinkedHashMap<>();
            for (Map.Entry<String, EditText> field : inputs.entrySet()) values.put(field.getKey(), field.getValue().getText().toString());
            OrderRoutine.Fields reviewed = new OrderRoutine.Fields(values);
            String problem = reviewed.problem();
            if (!problem.isEmpty()) { error.setText(problem); return; }
            OrderRoutine.Template learned = remember.isChecked() ? OrderRoutine.teach(message, reviewed) : null;
            if (remember.isChecked() && learned == null) {
                error.setText("I could not identify each value uniquely in the message. Copy the exact words, or uncheck Remember to save just this order.");
                return;
            }
            hideKeyboard();
            boolean unchanged = fields.json().equals(reviewed.json());
            String actualPath = replay && !unchanged ? "reviewed" : path;
            try {
                OrderStore.Entry saved = store.save(message, reviewed, learned, unchanged ? version : 0, actualPath, elapsedMs);
                receipt(saved);
            } catch (RuntimeException ex) {
                error.setText("The order could not be saved. Try again.");
            }
        });
        action("Change message", false, () -> newOrder(""));
    }

    private void field(LinearLayout parent, String key, String label, String value, int inputType) {
        LinearLayout group = Ui.column(this);
        TextView caption = Ui.label(this, label);
        Ui.pad(caption, this, 0, 4, 0, 5);
        group.addView(caption);
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(15);
        field.setTextColor(Tokens.SLATE);
        field.setHintTextColor(Tokens.GRAY);
        field.setInputType(inputType);
        field.setText(value);
        field.setHint(label);
        field.setBackground(Ui.bg(this, Tokens.WHITE, Tokens.HAIRLINE_DARK, 10));
        Ui.pad(field, this, 12, 7, 12, 7);
        group.addView(field, Ui.lp(-1, Ui.dp(this, 45)));
        inputs.put(key, field);
        LinearLayout.LayoutParams lp = parent.getOrientation() == LinearLayout.HORIZONTAL ? Ui.weightLp(0, -2, 1) : Ui.lp(-1, -2);
        lp.setMargins(0, 0, parent.getOrientation() == LinearLayout.HORIZONTAL ? Ui.dp(this, 5) : 0, Ui.dp(this, 6));
        parent.addView(group, lp);
    }

    private void receipt(OrderStore.Entry entry) {
        scaffold("order");
        OrderRoutine.Fields f = entry.fields;
        heading(entry.alreadySaved ? "Order already saved" : "Order captured", "Order #" + entry.id + " · stored on this phone");
        note(entry.path.equals("replay") ? "FAST PATH · 0 model calls · " + duration(entry.elapsedMs)
                : (entry.path.equals("ai") ? "LOCAL AI · " + duration(entry.elapsedMs) : "USER REVIEW")
                + (entry.version > 0 ? " · format v" + entry.version : ""), Tokens.GREEN, Tokens.ICE);
        LinearLayout card = Ui.column(this);
        Ui.pad(card, this, 14, 13, 14, 13);
        card.setBackground(Ui.bg(this, Tokens.SAND, 0, 16));
        card.addView(Ui.medium(this, f.get("customer"), 20, Tokens.NAVY));
        card.addView(Ui.vspace(this, 4));
        card.addView(Ui.sans(this, f.get("quantity") + " × " + f.get("item"), 15, Tokens.SLATE));
        card.addView(Ui.vspace(this, 12));
        LinearLayout row = Ui.row(this);
        row.addView(Ui.medium(this, f.totalLabel(), 25, Tokens.NAVY), Ui.weightLp(0, -2, 1));
        row.addView(Ui.sans(this, "Due " + f.dueLabel(), 13, Tokens.GRAY));
        card.addView(row);
        content.addView(card, Ui.lp(-1, -2));
        action("Open delivery reminder in Calendar", true, () -> openCalendar(f));
        section("Customer reply · draft");
        note(f.reply(), Tokens.NAVY, Tokens.ICE);
        LinearLayout share = Ui.row(this);
        share.addView(button("Copy reply", false, () -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("Order reply", f.reply()));
            Toast.makeText(this, "Reply copied", Toast.LENGTH_SHORT).show();
        }), Ui.weightLp(0, -2, 1));
        share.addView(Ui.vspace(this, 0), Ui.lp(Ui.dp(this, 8), 1));
        share.addView(button("Share reply", false, () -> startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, f.reply()), "Share order reply"))), Ui.weightLp(0, -2, 1));
        content.addView(share);
        action("Process another order", false, () -> { message = ""; newOrder(""); });
        action("View order book", false, this::orderBook);
    }

    private void orderBook() {
        scaffold("book");
        List<OrderStore.Entry> entries = store.entries();
        List<OrderStore.Format> formats = store.formats();
        BigDecimal total = BigDecimal.ZERO;
        int replays = 0;
        for (OrderStore.Entry entry : entries) {
            total = total.add(entry.fields.amount());
            if (entry.path.equals("replay")) replays++;
        }
        heading("Your order book", "A local record of every reviewed order and learned format.");
        note(entries.size() + " orders saved  ·  \u20b9" + total.stripTrailingZeros().toPlainString() + " total\n"
                + replays + " model-free replays  ·  " + formats.size() + " learned formats", Tokens.NAVY, Tokens.ICE);
        section("Orders");
        if (entries.isEmpty()) note("Your first reviewed order will appear here.", Tokens.GRAY, Tokens.ICE);
        for (OrderStore.Entry entry : entries) {
            OrderRoutine.Fields f = entry.fields;
            LinearLayout row = Ui.row(this);
            LinearLayout labels = Ui.column(this);
            labels.addView(Ui.medium(this, f.get("customer"), 16, Tokens.NAVY));
            labels.addView(Ui.sans(this, f.get("quantity") + " × " + f.get("item") + " · " + f.dueLabel(), 12, Tokens.GRAY));
            row.addView(labels, Ui.weightLp(0, -2, 1));
            row.addView(Ui.medium(this, f.totalLabel(), 16, Tokens.NAVY));
            Ui.pad(row, this, 0, 10, 0, 10);
            row.setOnClickListener(v -> receipt(entry));
            content.addView(row);
            content.addView(Ui.hairline(this));
        }
        section("Learned message formats");
        for (OrderStore.Format format : formats) {
            note("v" + format.version + "  ·  " + format.template.preview(), Tokens.NAVY, Tokens.ICE);
        }
        action("Process new order", true, () -> { message = ""; newOrder(""); });
    }

    private void openCalendar(OrderRoutine.Fields f) {
        long begin = f.due().atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Intent intent = new Intent(Intent.ACTION_INSERT).setType("vnd.android.cursor.dir/event")
                .putExtra(CalendarContract.Events.TITLE, "Deliver order · " + f.get("customer"))
                .putExtra(CalendarContract.Events.DESCRIPTION, f.get("quantity") + " × " + f.get("item") + " · " + f.totalLabel())
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 3600000L);
        try { startActivity(intent); }
        catch (android.content.ActivityNotFoundException unavailable) {
            Toast.makeText(this, "No calendar app is available. The delivery date is saved in your order book.", Toast.LENGTH_LONG).show();
        }
    }

    private void hideKeyboard() {
        View current = getCurrentFocus();
        if (current == null) return;
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(current.getWindowToken(), 0);
        current.clearFocus();
    }

    private String duration(long ms) {
        if (ms < 1000) return ms + " ms";
        return String.format(Locale.US, "%.1f s", ms / 1000.0);
    }
}
