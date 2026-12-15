package com.hunar.agent.android;

import android.app.Application;

public final class HunarApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Tokens.applyFor(this);
        Agent.get(this);
    }
}
