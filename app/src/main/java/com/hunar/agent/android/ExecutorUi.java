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

    @Override
    public boolean openUrl(String url) {
        try {
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url));
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            svc.startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public boolean home() {
        return svc.home();
    }

    /** Resolves a human app name ("Calculator", "Chrome", "Settings") to an installed launcher package. */
    @Override
    public String resolveApp(String nameOrPkg) {
        if (nameOrPkg == null) return null;
        String q = nameOrPkg.trim();
        if (q.isEmpty()) return q;
        try {
            android.content.pm.PackageManager pm = svc.getPackageManager();
            if (q.contains(".") && pm.getLaunchIntentForPackage(q) != null) return q;
            android.content.Intent main = new android.content.Intent(android.content.Intent.ACTION_MAIN);
            main.addCategory(android.content.Intent.CATEGORY_LAUNCHER);
            java.util.List<android.content.pm.ResolveInfo> acts = pm.queryIntentActivities(main, 0);
            String exact = null;
            String starts = null;
            String contains = null;
            String needle = q.toLowerCase(java.util.Locale.US);
            for (android.content.pm.ResolveInfo ri : acts) {
                String pkg = ri.activityInfo == null ? "" : ri.activityInfo.packageName;
                if (pkg.isEmpty() || pkg.equals(svc.getPackageName())) continue;
                CharSequence lab = ri.loadLabel(pm);
                String label = lab == null ? "" : lab.toString().trim().toLowerCase(java.util.Locale.US);
                if (label.equals(needle)) { exact = pkg; break; }
                if (starts == null && label.startsWith(needle)) starts = pkg;
                if (contains == null && label.contains(needle)) contains = pkg;
            }
            if (exact != null) return exact;
            if (starts != null) return starts;
            if (contains != null) return contains;
        } catch (RuntimeException ignored) {
            // fall through: leave the name as given so the caller reports a plain failure
        }
        return q;
    }

    /** Kept for callers that need the raw platform node. */
    public static AccessibilityNodeInfo raw(PrunedNode n) {
        return n != null && n.tag instanceof AccessibilityNodeInfo ? (AccessibilityNodeInfo) n.tag : null;
    }
}
