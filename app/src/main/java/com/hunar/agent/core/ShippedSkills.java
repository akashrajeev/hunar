package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The skills that ship with the app.
 *
 * These are written by hand, not learned. They live in the same file format as a learned skill and go
 * through the same interpreter with no special casing, so the only thing that separates them is the
 * origin tag and the fact that a learned skill carries the failure that produced it.
 *
 * Every selector here is text, resolved at runtime, because a resource id belongs to one build of one
 * app and would be a guess. None of these has been run on a device yet: they are real replayable
 * sequences, not stubs, and the README says which parts are unverified.
 */
public final class ShippedSkills {

    public static final String ORIGIN = "shipped";

    private ShippedSkills() {}

    /** id, title, app label, package, the text that proves the skill finished, and the steps. */
    private static Map<String, Object> skill(String id, String title, String app, String pkg,
                                             String done, List<Object> steps) {
        return Y.map(
                "skill_id", id,
                "title", title,
                "origin", ORIGIN,
                "app_label", app,
                "version", Integer.valueOf(1),
                "target_app", Y.map("package", pkg, "tested_version_code", Long.valueOf(0)),
                "triggers", Y.map("voice_phrases", Y.list(title.toLowerCase()), "notification_pkg", ""),
                "slots", Y.map(),
                "steps", steps,
                "guards", Y.list(),
                "completion_check", Y.list(Y.map("condition", "text_present", "value", done,
                        "timeout_ms", Integer.valueOf(4000))),
                "on_fail", Y.map("action", "halt_notify_and_rollback", "fallback_version", Integer.valueOf(0)));
    }

    private static Map<String, Object> launch(String id, String pkg, String waitText) {
        return Y.map("id", id, "action", "launch_app", "package", pkg, "net", "none",
                "wait_for", Y.map("condition", "text_present", "value", waitText, "timeout_ms", Integer.valueOf(6000)));
    }

    private static Map<String, Object> tap(String id, String text) {
        return Y.map("id", id, "action", "tap", "net", "none",
                "selector", Y.map("text", text),
                "wait_for", Y.map("condition", "idle", "timeout_ms", Integer.valueOf(1500)));
    }

    private static Map<String, Object> scroll(String id) {
        return Y.map("id", id, "action", "scroll", "direction", "down", "net", "none");
    }

    private static List<Object> steps(Object... s) {
        List<Object> l = new ArrayList<Object>();
        for (Object o : s) l.add(o);
        return l;
    }

    private static final String SETTINGS = "com.android.settings";
    private static final String CLOCK = "com.google.android.deskclock";
    private static final String DIALER = "com.google.android.dialer";
    private static final String KEEP = "com.google.android.keep";
    private static final String CHROME = "com.android.chrome";
    private static final String GMAIL = "com.google.android.gm";
    private static final String MAPS = "com.google.android.apps.maps";
    private static final String CALENDAR = "com.google.android.calendar";
    private static final String CAMERA = "com.google.android.GoogleCamera";
    private static final String FILES = "com.google.android.documentsui";
    private static final String CALC = "com.google.android.calculator";

    /** Twenty-four skills across eleven apps. */
    public static List<Map<String, Object>> all() {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();

        out.add(skill("open_battery_saver", "Open battery saver", "Settings", SETTINGS, "Battery Saver",
                steps(launch("s1", SETTINGS, "Battery"), tap("s2", "Battery"), tap("s3", "Battery Saver"))));

        out.add(skill("open_wifi_settings", "Open Wi-Fi settings", "Settings", SETTINGS, "Wi-Fi",
                steps(launch("s1", SETTINGS, "Wi-Fi"), tap("s2", "Wi-Fi"))));

        out.add(skill("open_display_brightness", "Open display brightness", "Settings", SETTINGS, "Brightness level",
                steps(launch("s1", SETTINGS, "Display"), tap("s2", "Display"), tap("s3", "Brightness level"))));

        out.add(skill("open_storage_settings", "Open storage", "Settings", SETTINGS, "Storage",
                steps(launch("s1", SETTINGS, "Storage"), tap("s2", "Storage"))));

        out.add(skill("open_accessibility_settings", "Open accessibility", "Settings", SETTINGS, "Accessibility",
                steps(launch("s1", SETTINGS, "Accessibility"), tap("s2", "Accessibility"))));

        out.add(skill("open_app_info", "Open app info", "Settings", SETTINGS, "App info",
                steps(launch("s1", SETTINGS, "Apps"), tap("s2", "Apps"), tap("s3", "See all apps"),
                        tap("s4", "App info"))));

        out.add(skill("check_sound_volume", "Check sound and volume", "Settings", SETTINGS, "Media volume",
                steps(launch("s1", SETTINGS, "Sound"), tap("s2", "Sound & vibration"), tap("s3", "Media volume"))));

        out.add(skill("set_alarm_seven", "Set a 7 am alarm", "Clock", CLOCK, "Alarm",
                steps(launch("s1", CLOCK, "Alarm"), tap("s2", "Alarm"), tap("s3", "Add alarm"),
                        tap("s4", "7"), tap("s5", "OK"))));

        out.add(skill("start_timer_five", "Start a five minute timer", "Clock", CLOCK, "Start",
                steps(launch("s1", CLOCK, "Timer"), tap("s2", "Timer"), tap("s3", "5"),
                        tap("s4", "00"), tap("s5", "Start"))));

        out.add(skill("open_stopwatch", "Open the stopwatch", "Clock", CLOCK, "Start",
                steps(launch("s1", CLOCK, "Stopwatch"), tap("s2", "Stopwatch"))));

        out.add(skill("open_recent_calls", "Open recent calls", "Phone", DIALER, "Recents",
                steps(launch("s1", DIALER, "Recents"), tap("s2", "Recents"))));

        out.add(skill("open_dialer", "Open the keypad", "Phone", DIALER, "Dial",
                steps(launch("s1", DIALER, "Dial"), tap("s2", "Keypad"))));

        out.add(skill("new_keep_note", "Start a new note", "Keep", KEEP, "Take a note",
                steps(launch("s1", KEEP, "Take a note"), tap("s2", "Take a note"))));

        out.add(skill("open_keep_reminders", "Open Keep reminders", "Keep", KEEP, "Reminders",
                steps(launch("s1", KEEP, "Keep"), tap("s2", "Reminders"))));

        out.add(skill("open_keep_archive", "Open the Keep archive", "Keep", KEEP, "Archive",
                steps(launch("s1", KEEP, "Keep"), tap("s2", "Archive"))));

        out.add(skill("new_chrome_tab", "Open a new browser tab", "Chrome", CHROME, "Search or type URL",
                steps(launch("s1", CHROME, "Search"), tap("s2", "New tab"))));

        out.add(skill("open_chrome_history", "Open browser history", "Chrome", CHROME, "History",
                steps(launch("s1", CHROME, "Search"), tap("s2", "More options"), tap("s3", "History"))));

        out.add(skill("gmail_search_inbox", "Search the inbox", "Gmail", GMAIL, "Search in mail",
                steps(launch("s1", GMAIL, "Inbox"), tap("s2", "Search in mail"))));

        out.add(skill("gmail_open_drafts", "Open Gmail drafts", "Gmail", GMAIL, "Drafts",
                steps(launch("s1", GMAIL, "Inbox"), tap("s2", "Drafts"))));

        out.add(skill("maps_search_place", "Search a place in Maps", "Maps", MAPS, "Search here",
                steps(launch("s1", MAPS, "Search here"), tap("s2", "Search here"))));

        out.add(skill("calendar_today", "Open today in the calendar", "Calendar", CALENDAR, "Today",
                steps(launch("s1", CALENDAR, "Schedule"), tap("s2", "Today"))));

        out.add(skill("camera_video_mode", "Switch the camera to video", "Camera", CAMERA, "Video",
                steps(launch("s1", CAMERA, "Camera"), tap("s2", "Video"))));

        out.add(skill("open_downloads", "Open Downloads", "Files", FILES, "Downloads",
                steps(launch("s1", FILES, "Downloads"), tap("s2", "Downloads"), scroll("s3"))));

        out.add(skill("open_calculator", "Open the calculator", "Calculator", CALC, "Calculator",
                steps(launch("s1", CALC, "Calculator"))));

        return out;
    }
}
