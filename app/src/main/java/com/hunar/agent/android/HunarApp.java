package com.hunar.agent.android;

import android.app.Application;
import android.util.Log;

public final class HunarApp extends Application {
    private static final String TAG = "HunarApp";

    @Override
    public void onCreate() {
        super.onCreate();
        Tokens.applyFor(this);
        Agent a = Agent.get(this);
        autoWireModel(a);
    }

    /** A model pushed into files/models/model.gguf is picked up on launch, with llama-bro as engine. */
    private void autoWireModel(Agent a) {
        try {
            ModelStore ms = new ModelStore(this);
            if (!ms.autoAdopt()) return;
            boolean noEngine = a.engine.kind().isEmpty() || EngineManager.K_STUB.equals(a.engine.kind());
            String path = a.engine.modelPath();
            boolean noPath = path == null || path.trim().isEmpty() || !new java.io.File(path).isFile();
            if (noEngine || noPath) {
                a.engine.setModelPath(ms.modelPath());
                a.engine.setKind(EngineManager.K_LLAMABRO);
                Log.i(TAG, "auto-adopted model " + ms.arch() + " " + ms.quant() + " backend " + ms.backend());
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "auto-adopt skipped: " + e.getMessage());
        }
    }
}
