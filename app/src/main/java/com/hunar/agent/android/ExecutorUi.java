package com.hunar.agent.android;

import android.view.accessibility.AccessibilityNodeInfo;

import com.hunar.agent.core.Condition;
import com.hunar.agent.core.Interpreter;
import com.hunar.agent.core.PruneResult;
import com.hunar.agent.core.PrunedNode;

/** Bridges the pure runner to the live phone. */
public final class ExecutorUi implements Interpreter.Ui {
    private final HunarAccessibilityService svc;

    public ExecutorUi(HunarAccessibilityService svc) {
        this.svc = svc;
    }

    @Override
    public PruneResult snapshot() {
        return svc.snapshot();
    }

    @Override
    public boolean launchApp(String pkg) {
        return svc.launchPackage(pkg);
    }

    @Override
    public boolean tap(PrunedNode node) {
        return svc.tapNode(node);
    }

    @Override
    public boolean tapText(String text) {
        PruneResult t = svc.snapshot();
        for (PrunedNode n : t.find(text, false)) {
            if (n.enabled && !n.occluded && svc.tapNode(n)) return true;
        }
        for (PrunedNode n : t.find(text, true)) {
            if (n.enabled && !n.occluded && svc.tapNode(n)) return true;
        }
        return false;
    }

    @Override
    public boolean setText(PrunedNode node, String text) {
        return svc.setText(node, text);
    }

    @Override
    public boolean hideKeyboard() {
        return svc.hideKeyboard();
    }

    @Override
    public boolean back() {
        return svc.back();
    }

    @Override
    public boolean scroll(PrunedNode node, boolean forward) {
        return svc.scroll(node, forward);
    }

    @Override
    public boolean waitFor(Condition condition, int timeoutMs) {
        return svc.waitFor(condition, timeoutMs);
    }

    /** Kept for callers that need the raw platform node. */
    public static AccessibilityNodeInfo raw(PrunedNode n) {
        return n != null && n.tag instanceof AccessibilityNodeInfo ? (AccessibilityNodeInfo) n.tag : null;
    }
}
