package com.hunar.agent.android;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.Rect;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.hunar.agent.core.Condition;
import com.hunar.agent.core.Conditions;
import com.hunar.agent.core.Node;
import com.hunar.agent.core.PruneResult;
import com.hunar.agent.core.PrunedNode;
import com.hunar.agent.core.UiTreePruner;

import java.util.List;

/** Zero-root hands: reads the real view tree, dispatches taps and text, watches for the keyboard. */
public final class HunarAccessibilityService extends AccessibilityService {
    private static final String TAG = "HunarA11y";
    /** How long the window has to stay silent before we call the screen settled. */
    public static final long QUIET_MS = 120;
    private static HunarAccessibilityService instance;
    private final Object lock = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    private OverlayController overlay;
    private String lastPackage = "";
    private volatile long lastEventAt = SystemClock.uptimeMillis();

    public static HunarAccessibilityService get() { return instance; }

    public static boolean connected() { return instance != null; }

    @Override
    protected void onServiceConnected() {
        instance = this;
        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            info.eventTypes = AccessibilityEvent.TYPES_ALL_MASK;
            info.notificationTimeout = 60;
            setServiceInfo(info);
        }
        overlay = new OverlayController(this);
        overlay.showPill();
        Agent.get(this).notifyObservers();
        Log.i(TAG, "connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        lastEventAt = SystemClock.uptimeMillis();
        CharSequence p = event.getPackageName();
        if (p != null) lastPackage = p.toString();
        if (overlay != null) overlay.onForegroundPackage(lastPackage);
        synchronized (lock) {
            lock.notifyAll();
        }
    }

    @Override
    public void onInterrupt() {
        Log.i(TAG, "interrupted");
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        if (overlay != null) overlay.hideAll();
        Agent.get(this).notifyObservers();
        return super.onUnbind(intent);
    }

    public OverlayController overlay() { return overlay; }

    /** The package of the active window, not merely the last event (which may be the IME or shade). */
    public String foregroundPackage() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null && root.getPackageName() != null) return root.getPackageName().toString();
        } catch (RuntimeException ignored) {
            // fall back to the last event's package
        }
        return lastPackage;
    }

    /** One screen read: IME window geometry, active window tree, optional dialog windows. */
    public PruneResult snapshot() {
        long t0 = SystemClock.uptimeMillis();
        int imeTop = 0;
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo w : windows) {
                    if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                        Rect r = new Rect();
                        w.getBoundsInScreen(r);
                        if (r.top > 0 && (imeTop == 0 || r.top < imeTop)) imeTop = r.top;
                    }
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "window read failed: " + e.getMessage());
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        String pkg = "";
        if (root != null && root.getPackageName() != null) pkg = root.getPackageName().toString();
        int[] count = new int[]{0};
        Node tree = NodeAdapter.read(root, false, count);
        PruneResult pr = new UiTreePruner().prune(tree, pkg, imeTop, count[0], SystemClock.uptimeMillis() - t0);

        // dialogs that live in their own window are appended, marked as dialogs
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo w : windows) {
                    int type = w.getType();
                    if (type != AccessibilityWindowInfo.TYPE_SYSTEM) continue;
                    // Status and navigation bars are TYPE_SYSTEM too. Their labels ("SIM 1HD call",
                    // clock, battery) are not dialogs, so only windows with real dialog-sized bounds
                    // are merged into the tree as [DIALOG].
                    Rect wb = new Rect();
                    w.getBoundsInScreen(wb);
                    if (wb.height() < getResources().getDisplayMetrics().heightPixels / 5) continue;
                    AccessibilityNodeInfo wr = w.getRoot();
                    if (wr == null) continue;
                    int[] c2 = new int[]{0};
                    Node dtree = NodeAdapter.read(wr, true, c2);
                    PruneResult sub = new UiTreePruner().prune(dtree, pkg, imeTop, c2[0], 0);
                    for (PrunedNode p : sub.nodes) {
                        p.idx = pr.nodes.size() + 1;
                        p.dialog = true;
                        pr.nodes.add(p);
                    }
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "dialog read failed: " + e.getMessage());
        }
        // The settle condition is answered here, not by a sleep: how long has the window been silent.
        long quiet = SystemClock.uptimeMillis() - lastEventAt;
        pr.quietMs = quiet;
        pr.settled = quiet >= QUIET_MS;
        Log.i(TAG, "snapshot raw=" + pr.rawNodeCount + " pruned=" + pr.prunedCount() + " ms=" + pr.tookMs
                + " chars=" + pr.promptChars() + " settled=" + pr.settled);
        return pr;
    }

    public boolean tapNode(PrunedNode n) {
        if (n == null) return false;
        Object tag = n.tag;
        if (tag instanceof AccessibilityNodeInfo) {
            AccessibilityNodeInfo real = (AccessibilityNodeInfo) tag;
            try {
                if (real.isClickable() && real.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                AccessibilityNodeInfo p = real.getParent();
                int guard = 0;
                while (p != null && guard++ < 4) {
                    if (p.isClickable() && p.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                    p = p.getParent();
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "performAction failed: " + e.getMessage());
            }
        }
        return gestureTap(n.cx(), n.cy());
    }

    public boolean gestureTap(int x, int y) {
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(x, y);
        android.accessibilityservice.GestureDescription.Builder b = new android.accessibilityservice.GestureDescription.Builder();
        b.addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 60));
        return dispatchGesture(b.build(), null, null);
    }

    /** Wait for a gesture to finish before issuing another one. Used for bounded travel scrolling. */
    boolean gestureSwipe(int x,int fromY,int toY) {
        android.graphics.Path path=new android.graphics.Path();path.moveTo(x,fromY);path.lineTo(x,toY);
        android.accessibilityservice.GestureDescription gesture=new android.accessibilityservice.GestureDescription.Builder()
                .addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path,0,420)).build();
        java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
        final boolean[] success={false};
        if(!dispatchGesture(gesture,new GestureResultCallback(){
            @Override public void onCompleted(android.accessibilityservice.GestureDescription ignored){success[0]=true;done.countDown();}
            @Override public void onCancelled(android.accessibilityservice.GestureDescription ignored){done.countDown();}
        },main))return false;
        try { return done.await(1500,java.util.concurrent.TimeUnit.MILLISECONDS)&&success[0]; }
        catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
    }

    /** An in-memory screenshot, used only for a verified seat-map screen. No frame is stored. */
    Bitmap captureScreen() {
        java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Bitmap> result=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicBoolean expired=new java.util.concurrent.atomic.AtomicBoolean();
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
                @Override public void onSuccess(ScreenshotResult shot){
                    try(HardwareBuffer buffer=shot.getHardwareBuffer()){
                        Bitmap wrapped=Bitmap.wrapHardwareBuffer(buffer,shot.getColorSpace());
                        if(wrapped!=null){
                            Bitmap copy=wrapped.copy(Bitmap.Config.ARGB_8888,false);wrapped.recycle();
                            if(expired.get()) copy.recycle();else result.set(copy);
                        }
                    } catch(RuntimeException ignored){} finally {done.countDown();}
                }
                @Override public void onFailure(int code){Log.w(TAG,"Seat-map screenshot unavailable: "+code);done.countDown();}
            });
            if(done.await(2500,java.util.concurrent.TimeUnit.MILLISECONDS))return result.get();
        } catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(RuntimeException e){Log.w(TAG,"Screenshot unavailable");}
        expired.set(true); Bitmap late=result.getAndSet(null);if(late!=null)late.recycle();return null;
    }

    void awaitScreenEvent(long ms) {
        synchronized(lock){try{lock.wait(ms);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
    }

    public boolean setText(PrunedNode n, String text) {
        if (n == null) return false;
        Object tag = n.tag;
        if (!(tag instanceof AccessibilityNodeInfo)) return false;
        AccessibilityNodeInfo real = (AccessibilityNodeInfo) tag;
        try {
            android.os.Bundle args = new android.os.Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
            if (real.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return true;
            real.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            return real.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        } catch (RuntimeException e) {
            Log.w(TAG, "setText failed: " + e.getMessage());
            return false;
        }
    }

    /** Hides the soft keyboard. The public API has no dismiss call, so: BACK while an IME window is up. */
    public boolean hideKeyboard() {
        for (int i = 0; i < 3; i++) {
            if (!imeVisible()) return true;
            performGlobalAction(GLOBAL_ACTION_BACK);
            waitQuiet(250);
        }
        return !imeVisible();
    }

    public boolean imeVisible() {
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows == null) return false;
            for (AccessibilityWindowInfo w : windows) {
                if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return true;
            }
        } catch (RuntimeException ignored) {
            // treat as hidden
        }
        return false;
    }

    public boolean back() {
        return performGlobalAction(GLOBAL_ACTION_BACK);
    }

    public boolean home() {
        return performGlobalAction(GLOBAL_ACTION_HOME);
    }

    public boolean scroll(PrunedNode n, boolean forward) {
        if (n == null) return false;
        Object tag = n.tag;
        if (tag instanceof AccessibilityNodeInfo) {
            AccessibilityNodeInfo real = (AccessibilityNodeInfo) tag;
            try {
                return real.performAction(forward
                        ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                        : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
            } catch (RuntimeException ignored) {
                return false;
            }
        }
        return false;
    }

    public boolean launchPackage(String pkg) {
        try {
            android.content.Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "launch failed: " + e.getMessage());
            return false;
        }
    }

    /** Event-driven wait: re-reads the tree on every window event, and at 150 ms as a backstop. */
    public boolean waitFor(Condition c, int timeoutMs) {
        long deadline = SystemClock.uptimeMillis() + Math.max(200, timeoutMs);
        while (SystemClock.uptimeMillis() < deadline) {
            if (Conditions.eval(c, snapshot())) return true;
            synchronized (lock) {
                try {
                    lock.wait(150);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
        return Conditions.eval(c, snapshot());
    }

    public void waitQuiet(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void toastOnMain(final String msg) {
        main.post(new Runnable() {
            public void run() {
                android.widget.Toast.makeText(HunarAccessibilityService.this, msg, android.widget.Toast.LENGTH_SHORT).show();
            }
        });
    }
}
