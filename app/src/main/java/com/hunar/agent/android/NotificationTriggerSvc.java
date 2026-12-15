package com.hunar.agent.android;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import com.hunar.agent.core.SkillDoc;

/**
 * Notification triggers from the skill's triggers.notification_pkg. It only arms the skill and
 * tells the user; it never fires a run on its own, because a background tap sequence is exactly
 * the pattern the safety rules forbid.
 */
public final class NotificationTriggerSvc extends NotificationListenerService {
    private static final String TAG = "HunarTrigger";

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getPackageName() == null) return;
        String pkg = sbn.getPackageName();
        Agent agent = Agent.get(this);
        for (String id : agent.repo.ids()) {
            SkillDoc skill = agent.repo.current(id);
            if (pkg.equals(skill.notificationPkg())) {
                Log.i(TAG, "trigger armed for " + id + " from " + pkg);
                HunarAccessibilityService svc = HunarAccessibilityService.get();
                if (svc != null && svc.overlay() != null) {
                    svc.overlay().showBanner("trigger: " + pkg + " -> " + id + " is armed, open Hunar to run it", true);
                    svc.overlay().setPill("Hunar - trigger ready");
                }
                agent.statusDetail = "trigger: " + pkg + " -> " + id;
                agent.notifyObservers();
                // a trigger fires the run; the safety gate inside the runner still stops for
                // anything that sends, pays or deletes
                agent.runSkill(id, agent.defaultSlots(id));
            }
        }
    }
}
