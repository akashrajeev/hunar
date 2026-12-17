package com.hunar.agent.core;

/**
 * One action the slow path took on a screen it had never seen, kept in the shape a skill needs.
 *
 * The label comes first on purpose. A resource id belongs to one build of one app, so it is only
 * recorded when the node had no words on it at all. That keeps a learned step readable and gives it
 * the best chance of binding on a different build of the same app.
 */
public final class RecordedStep {
    public String action = "";
    /** Visible words on the thing that was used, when it had any. */
    public String text;
    /** Content description, when that was all the node offered. */
    public String desc;
    /** Resource id, recorded only when there was no text and no description. */
    public String viewId;
    /** What was typed, if anything. */
    public String value;
    /** The words a field shows before typing, which is often its only label. */
    public String hint;
    /** The words on the field that was typed into, used to name the slot. */
    public String fieldLabel;
    /** For a cross-app job: the package (or app name) a launch_app step opens. */
    public String pkg;
    /** For a read/extract step: the slot the row's words are saved into. */
    public String slot;

    public RecordedStep() {}

    public static RecordedStep of(String action) {
        RecordedStep r = new RecordedStep();
        r.action = action == null ? "" : action;
        return r;
    }

    public boolean usable() {
        if (action == null || action.isEmpty()) return false;
        if (ActionSpec.LAUNCH_APP.equals(action)) return pkg != null && !pkg.trim().isEmpty();
        if (ActionSpec.OPEN_URL.equals(action)) return value != null && !value.trim().isEmpty();
        if (ActionSpec.TYPE.equals(action)) return text != null || desc != null || hint != null || viewId != null;
        if (ActionSpec.SCROLL.equals(action) || ActionSpec.BACK.equals(action) || ActionSpec.HOME.equals(action)
                || ActionSpec.HIDE_KEYBOARD.equals(action)) return true;
        return text != null || desc != null || hint != null || viewId != null;
    }

    /**
     * How this step names its target, in the order the binder will try it. The words come first
     * and the resource id is kept as a disambiguator when one was recorded: the binder tries the
     * id first and falls back to the words on another build, so a label that appears twice on
     * screen (a calculator's display and its key) still binds to the right control.
     */
    public Selector selector() {
        Selector s = new Selector();
        if (text != null && !text.trim().isEmpty()) {
            s.text = text.trim();
        } else if (desc != null && !desc.trim().isEmpty()) {
            s.desc = desc.trim();
        } else if (hint != null && !hint.trim().isEmpty()) {
            s.hint = hint.trim();
        }
        if (viewId != null && !viewId.trim().isEmpty()) s.viewId = viewId.trim();
        return s;
    }

    public String describe() {
        StringBuilder sb = new StringBuilder(action);
        Selector s = selector();
        if (!s.isEmpty()) sb.append(' ').append(s.describe());
        if (value != null) sb.append(" \"").append(value).append('"');
        return sb.toString();
    }
}
