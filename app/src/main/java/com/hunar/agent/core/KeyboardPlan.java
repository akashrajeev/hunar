package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Four ways to get a keyboard off a field, tried in order, each verified before the next.
 * Never one assumed trick.
 */
public final class KeyboardPlan {
    public static final String BACK = "back";
    public static final String SCROLL_CLEAR = "scroll_clear";
    public static final String TAP_OUTSIDE = "tap_outside";
    public static final String GIVE_UP = "give_up";

    public static final class Step {
        public final String strategy;
        public final String say;

        Step(String strategy, String say) {
            this.strategy = strategy;
            this.say = say;
        }
    }

    private KeyboardPlan() {}

    public static List<Step> steps() {
        List<Step> out = new ArrayList<Step>();
        out.add(new Step(BACK, "I pressed back to close the keyboard."));
        out.add(new Step(SCROLL_CLEAR, "Back did not close it, so I scrolled the field clear of the keyboard."));
        out.add(new Step(TAP_OUTSIDE, "That did not work either, so I tapped outside the field."));
        out.add(new Step(GIVE_UP, "The keyboard will not move out of the way, so I stopped there."));
        return out;
    }

    /** The condition that proves one attempt worked, before trying the next. */
    public static Condition verify(String strategy, Selector target) {
        Condition c = new Condition();
        if (TAP_OUTSIDE.equals(strategy) || SCROLL_CLEAR.equals(strategy)) {
            c.name = Conditions.NODE_VISIBLE_ABOVE_IME;
            c.selector = target == null ? new Selector() : target;
        } else {
            c.name = Conditions.KEYBOARD_HIDDEN;
        }
        c.timeoutMs = 1500;
        return c;
    }
}
