package com.hunar.agent.android;

import android.util.Log;

import com.hunar.agent.core.GgufHeader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * The alternative to attaching a file: fetch the model once, resumably, then prove it with a hash
 * before it is ever loaded. Plain sentences out, never an exception.
 */
public final class ModelDownloader {
    private static final int HEAD_BYTES = ModelStore.HEAD_BYTES;

    private static final String TAG = "HunarDownload";

    public interface Progress {
        void onProgress(long doneBytes, long totalBytes);

        void onDone(String say);

        void onFailed(String say);
    }

    private volatile boolean cancelled;

    public void cancel() { cancelled = true; }

    public void download(final String url, final File target, final String expectedSha, final Progress cb) {
        download(url, target, expectedSha, 0, cb);
    }

    /**
     * @param expectedBytes the pinned size, or 0 when unknown. A file that arrives at any other size
     *                      is deleted, because a wrong or partial file must never reach the loader.
     */
    public void download(final String url, final File target, final String expectedSha, final long expectedBytes,
                         final Progress cb) {
        new Thread(new Runnable() {
            public void run() {
                if (expectedSha == null || expectedSha.trim().isEmpty()) {
                    cb.onFailed("I will not download a file I cannot check, so nothing was saved.");
                    return;
                }
                try {
                    long have = target.exists() ? target.length() : 0;
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    if (have > 0) c.setRequestProperty("Range", "bytes=" + have + "-");
                    int code = c.getResponseCode();
                    if (code == 416) {
                        cb.onDone(verify(target, expectedSha));
                        return;
                    }
                    if (code >= 400) {
                        cb.onFailed("The download server answered with an error, so nothing was saved.");
                        return;
                    }
                    if (have > 0 && code == HttpURLConnection.HTTP_OK) {
                        // The server ignored the Range header and is sending the whole file. Start
                        // from zero instead of appending a full copy onto the partial one.
                        have = 0;
                    }
                    long total = have + c.getContentLength();
                    InputStream in = c.getInputStream();
                    FileOutputStream out = new FileOutputStream(target, have > 0);
                    byte[] buf = new byte[1 << 16];
                    int n;
                    long done = have;
                    long lastTick = 0;
                    while ((n = in.read(buf)) > 0) {
                        if (cancelled) {
                            out.close();
                            in.close();
                            cb.onFailed("The download was stopped. It will pick up where it left off.");
                            return;
                        }
                        out.write(buf, 0, n);
                        done += n;
                        long now = System.currentTimeMillis();
                        if (now - lastTick > 400) {
                            lastTick = now;
                            cb.onProgress(done, total);
                        }
                    }
                    out.close();
                    in.close();
                    if (total > 0 && done < total) {
                        cb.onFailed("The download stopped early. Run it again and it will continue.");
                        return;
                    }
                    if (expectedBytes > 0 && target.length() != expectedBytes) {
                        long got = target.length();
                        target.delete();
                        cb.onFailed("The file came down at " + got + " bytes instead of " + expectedBytes
                                + ", so I deleted it rather than run it.");
                        return;
                    }
                    cb.onDone(verify(target, expectedSha));
                } catch (Exception e) {
                    Log.w(TAG, "download failed: " + e.getMessage());
                    cb.onFailed("I could not reach the download. Check the connection and try again; it resumes where it stopped.");
                }
            }
        }).start();
    }

    /** Hash first, header second: a file that does not parse is deleted rather than left to fail at load. */
    static String verify(File f, String expectedSha) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            RandomAccessFile in = new RandomAccessFile(f, "r");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            in.close();
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b & 0xff));
            String sha = sb.toString();
            if (expectedSha != null && !expectedSha.isEmpty() && !expectedSha.equalsIgnoreCase(sha)) {
                f.delete();
                return "The file did not match its expected checksum, so I deleted it rather than run it.";
            }
            byte[] head = ModelStore.head(f, HEAD_BYTES);
            GgufHeader h = GgufHeader.parse(head);
            if (!h.ok) {
                f.delete();
                return h.say;
            }
            return "Downloaded and checked. " + h.say + " sha256 " + sha.substring(0, 12) + ".";
        } catch (Exception e) {
            return "The file could not be checked, so I left it alone.";
        }
    }
}
