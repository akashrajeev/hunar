package com.hunar.agent.core;

/**
 * A skill records the target app version it was proven on. If the installed app has moved, say so in
 * plain words before running, and refuse when the app is older than the version that was tested.
 */
public final class Staleness {
    public final boolean block;
    public final boolean warn;
    public final String say;

    private Staleness(boolean block, boolean warn, String say) {
        this.block = block;
        this.warn = warn;
        this.say = say;
    }

    public static Staleness check(String pkg, long testedVersionCode, long installedVersionCode) {
        String app = shortName(pkg);
        if (testedVersionCode <= 0) {
            return new Staleness(false, true, "I did not record which version of " + app + " I learned this on, so I will watch closely the first time.");
        }
        if (installedVersionCode <= 0) {
            return new Staleness(false, true, "I cannot see which version of " + app + " is installed, so I will watch closely.");
        }
        if (installedVersionCode < testedVersionCode) {
            return new Staleness(true, true, app + " is older than the version I learned this on, so I will not run it until you update the app.");
        }
        if (installedVersionCode > testedVersionCode) {
            return new Staleness(false, true, app + " has been updated since I learned this. I will go carefully and stop if something looks different.");
        }
        return new Staleness(false, false, "This is the version of " + app + " I learned this on.");
    }

    static String shortName(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "the app";
        int dot = pkg.lastIndexOf('.');
        return dot >= 0 && dot + 1 < pkg.length() ? pkg.substring(dot + 1) : pkg;
    }
}
