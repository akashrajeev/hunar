package com.hunar.agent.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import com.hunar.agent.core.EngineStatus;
import com.hunar.agent.core.FitEstimate;
import com.hunar.agent.core.GgufHeader;
import com.hunar.agent.core.Hashing;
import com.hunar.agent.core.ModelSpec;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;

/**
 * The model on disk, in app-private storage so it survives restarts, plus the settings that go with
 * it. Every failure comes back as a plain sentence, never an exception.
 */
public final class ModelStore {
    /** 16 MB: Qwen 3.5 4B keeps its file_type after a large tokenizer array, past the first 1 MB. */
    static final int HEAD_BYTES = 16 << 20;

    private final Context ctx;
    private final SharedPreferences prefs;
    private final File dir;

    public ModelStore(Context c) {
        ctx = c.getApplicationContext();
        prefs = ctx.getSharedPreferences("hunar", Context.MODE_PRIVATE);
        dir = new File(ctx.getFilesDir(), "models");
        dir.mkdirs();
    }

    public File dir() { return dir; }

    public String modelPath() { return prefs.getString("model_path", ""); }

    public String mmprojPath() { return prefs.getString("mmproj_path", ""); }

    public boolean hasModel() { return new File(modelPath()).exists() && !modelPath().isEmpty(); }

    public boolean hasMmproj() { return !mmprojPath().isEmpty() && new File(mmprojPath()).exists(); }

    public boolean visionReady() { return hasModel() && hasMmproj(); }

    public String backend() { return prefs.getString("model_backend", "CPU"); }

    public void setBackend(String b) { prefs.edit().putString("model_backend", b).apply(); }

    public int context() { return prefs.getInt("model_context", 4096); }

    public void setContext(int c) { prefs.edit().putInt("model_context", c).apply(); }

    public int threads() { return prefs.getInt("model_threads", 6); }

    public void setThreads(int t) { prefs.edit().putInt("model_threads", t).apply(); }

    /** Result of an attach: what the header said, or a plain reason it was refused. */
    public static final class Attach {
        public boolean ok;
        public String say = "";
        public GgufHeader header;
        public long sizeBytes;
    }

    public Attach attach(Uri uri, boolean asMmproj) {
        Attach r = new Attach();
        try {
            String name = asMmproj ? "mmproj.gguf" : "model.gguf";
            File out = new File(dir, name);
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) {
                r.say = "I could not open that file.";
                return r;
            }
            FileOutputStream fos = new FileOutputStream(out);
            byte[] buf = new byte[1 << 16];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                total += n;
            }
            fos.close();
            in.close();
            r.sizeBytes = total;

            if (!asMmproj) {
                byte[] head = head(out, HEAD_BYTES);
                GgufHeader h = GgufHeader.parse(head);
                r.header = h;
                if (!h.ok) {
                    out.delete();
                    r.say = h.say;
                    return r;
                }
                prefs.edit().putString("model_path", out.getAbsolutePath())
                        .putString("model_arch", h.architecture)
                        .putString("model_quant", h.quant)
                        .putBoolean("model_verified", false).apply();
                r.ok = true;
                r.say = "Attached. " + h.say + " It is not verified yet.";
                return r;
            }
            prefs.edit().putString("mmproj_path", out.getAbsolutePath()).apply();
            r.ok = true;
            r.say = "Vision encoder attached. Images can be read once the model is verified.";
            return r;
        } catch (Exception e) {
            r.ok = false;
            r.say = "I could not copy that file. It may be unreadable or the storage may be full.";
            return r;
        }
    }

    /**
     * Startup adoption: if a model was pushed into app-private storage as files/models/model.gguf
     * (adb run-as, or a previous install), register it without the person attaching it by hand.
     * An mmproj.gguf sitting next to it is registered too. Verified stays false until Verify is run
     * or the downloader checked the hash, so the status line never claims more than it knows.
     */
    public boolean autoAdopt() {
        try {
            File f = new File(dir, "model.gguf");
            if (!f.isFile() || f.length() < 1024) return false;
            GgufHeader h = GgufHeader.parse(head(f, HEAD_BYTES));
            if (!h.ok) return false;
            boolean missing = modelPath().isEmpty() || !new File(modelPath()).isFile();
            android.content.SharedPreferences.Editor ed = prefs.edit();
            if (missing) {
                ed.putString("model_path", f.getAbsolutePath())
                        .putString("model_arch", h.architecture)
                        .putString("model_quant", h.quant);
            }
            if (!hasMmproj()) {
                File mm = new File(dir, "mmproj.gguf");
                if (mm.isFile() && mm.length() > 1024) ed.putString("mmproj_path", mm.getAbsolutePath());
            }
            if (!prefs.contains("model_backend")) ed.putString("model_backend", "GPU");
            ed.apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Registers a file the downloader already checked. */
    public void adoptDownloaded(File f) {
        try {
            GgufHeader h = GgufHeader.parse(head(f, HEAD_BYTES));
            if (!h.ok) return;
            prefs.edit().putString("model_path", f.getAbsolutePath())
                    .putString("model_arch", h.architecture)
                    .putString("model_quant", h.quant)
                    .putBoolean("model_verified", true).apply();
        } catch (Exception ignored) {
            // leave the previous model in place
        }
    }

    public void removeModel() {
        new File(modelPath()).delete();
        prefs.edit().remove("model_path").putBoolean("model_verified", false).apply();
    }

    public void removeMmproj() {
        new File(mmprojPath()).delete();
        prefs.edit().remove("mmproj_path").apply();
    }

    /** Streams the file once: proves it is complete and records its hash. */
    public String verify() {
        try {
            if (!hasModel()) return EngineStatus.line(EngineStatus.NOT_ATTACHED, null);
            File f = new File(modelPath());
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            in.close();
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b & 0xff));
            String sha = sb.toString();
            String arch = prefs.getString("model_arch", "unknown");
            String quant = prefs.getString("model_quant", "unknown");
            prefs.edit().putBoolean("model_verified", true).putString("model_sha", sha).apply();
            return EngineStatus.line(EngineStatus.VERIFIED, arch + " " + quant + ", " + Preflight_gb(f.length()) + " GB, sha256 " + sha.substring(0, 12));
        } catch (Exception e) {
            prefs.edit().putBoolean("model_verified", false).apply();
            return EngineStatus.line(EngineStatus.FAILED, "the file could not be read to the end.");
        }
    }

    public boolean verified() { return prefs.getBoolean("model_verified", false); }

    public String sha() { return prefs.getString("model_sha", ""); }

    public String arch() { return prefs.getString("model_arch", ""); }

    public String quant() { return prefs.getString("model_quant", ""); }

    public String statusLine() {
        if (!hasModel()) return EngineStatus.line(EngineStatus.NOT_ATTACHED, null);
        if (!verified()) {
            return EngineStatus.line(EngineStatus.ATTACHED, arch() + " " + quant() + ", " + Preflight_gb(new File(modelPath()).length()) + " GB");
        }
        return EngineStatus.line(EngineStatus.VERIFIED, arch() + " " + quant() + ", sha256 " + (sha().length() > 12 ? sha().substring(0, 12) : sha()));
    }

    public String fitLine(long freeRamMb) {
        ModelSpec mm = ModelSpec.visionEncoder();
        long modelMb = hasModel() ? new File(modelPath()).length() / (1024 * 1024) : 0;
        long mmMb = hasMmproj() ? new File(mmprojPath()).length() / (1024 * 1024) : 0;
        if (modelMb == 0) return "Attach a model to see whether it fits.";
        FitEstimate fit = FitEstimate.compute(modelMb, mmMb, context(), ModelSpec.KV_MB_PER_1K, freeRamMb, 700);
        String note = ModelSpec.backendNote(quant(), backend());
        return fit.say + (note.isEmpty() ? "" : " " + note);
    }

    static byte[] head(File f, int max) throws Exception {
        FileInputStream in = new FileInputStream(f);
        byte[] buf = new byte[(int) Math.min(max, f.length())];
        int read = 0;
        while (read < buf.length) {
            int n = in.read(buf, read, buf.length - read);
            if (n <= 0) break;
            read += n;
        }
        in.close();
        byte[] out = new byte[read];
        System.arraycopy(buf, 0, out, 0, read);
        return out;
    }

    static String Preflight_gb(long bytes) {
        return String.format(java.util.Locale.US, "%.1f", bytes / (1024.0 * 1024 * 1024));
    }
}
