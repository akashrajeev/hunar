package com.hunar.agent.android;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import com.hunar.agent.core.SkillDoc;

/**
 * Notification triggers from the skill's triggers.notification_pkg.
 *
 * It arms the job and tells the person it is ready. It never runs one: a tap sequence that starts
 * itself from a notification is exactly the pattern the safety rules forbid, and the person has to
 * be the one who starts a job that ends in a booking or a payment.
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
            String wanted = skill.notificationPkg();
            if (wanted == null || wanted.trim().isEmpty() || !pkg.equals(wanted)) continue;
            Log.i(TAG, "trigger armed for " + id + " from " + pkg);
            HunarAccessibilityService svc = HunarAccessibilityService.get();
            if (svc != null && svc.overlay() != null) {
                svc.overlay().showBanner(skill.title() + " is ready. Open Hunar to run it.", true);
                svc.overlay().setPill("Hunar - a job is ready");
            }
            agent.statusDetail = skill.title() + " is ready to run.";
            agent.notifyObservers();
        }
    }
}
