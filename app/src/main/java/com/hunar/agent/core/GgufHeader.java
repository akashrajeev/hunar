package com.hunar.agent.core;

import java.nio.charset.Charset;

/**
 * Reads the real facts out of a GGUF file header: architecture, quantisation and tensor count.
 * The filename is never trusted. A file that does not parse is rejected with a plain sentence.
 */
public final class GgufHeader {
    public static final int MAGIC = 0x46554747; // "GGUF" little endian

    public boolean ok;
    public String architecture = "";
    public String quant = "";
    public int quantFtype = -1;
    public long tensorCount;
    public String say = "";

    private GgufHeader() {}

    public static GgufHeader parse(byte[] head) {
        GgufHeader g = new GgufHeader();
        try {
            Cursor c = new Cursor(head);
            long magic = c.u32();
            if (magic != MAGIC) {
                g.say = "That file is not a GGUF model, so I cannot use it.";
                return g;
            }
            long version = c.u32();
            if (version < 2 || version > 4) {
                g.say = "That model uses an old GGUF format (version " + version + ") that this engine cannot load.";
                return g;
            }
            g.tensorCount = c.u64();
            long kvCount = c.u64();
            for (long i = 0; i < kvCount && i < 512; i++) {
                String key = c.str();
                int type = (int) c.u32();
                if ("general.architecture".equals(key)) {
                    g.architecture = c.value(type);
                } else if ("general.file_type".equals(key)) {
                    g.quantFtype = (int) c.number(type);
                    g.quant = quantName(g.quantFtype);
                } else {
                    c.skipValue(type);
                }
                if (!g.architecture.isEmpty() && g.quantFtype >= 0) break;
            }
            g.ok = true;
            if (g.architecture.isEmpty()) g.architecture = "unknown";
            if (g.quant.isEmpty()) g.quant = "unknown";
            g.say = "This is a " + g.architecture + " model in " + g.quant + ".";
            return g;
        } catch (RuntimeException e) {
            g.ok = false;
            g.say = "I could not read that model's header, so it may be truncated or not a GGUF file.";
            return g;
        }
    }

    static String quantName(int ftype) {
        switch (ftype) {
            case 0: return "F32";
            case 1: return "F16";
            case 2: return "Q4_0";
            case 3: return "Q4_1";
            case 7: return "Q8_0";
            case 8: return "Q5_0";
            case 9: return "Q5_1";
            case 10: return "Q2_K";
            case 11: return "Q3_K_S";
            case 12: return "Q3_K_M";
            case 13: return "Q3_K_L";
            case 14: return "Q4_K_S";
            case 15: return "Q4_K_M";
            case 16: return "Q5_K_S";
            case 17: return "Q5_K_M";
            case 18: return "Q6_K";
            default: return "ftype " + ftype;
        }
    }

    /** True when the quant has a native Hexagon kernel, which matters on a Snapdragon NPU. */
    public boolean nativeNpu() {
        return "Q4_0".equals(quant) || "Q4_1".equals(quant) || "Q8_0".equals(quant);
    }

    private static final class Cursor {
        private final byte[] b;
        private int i;
        private static final Charset UTF8 = Charset.forName("UTF-8");

        Cursor(byte[] b) { this.b = b; }

        long u8() {
            need(1);
            long v = b[i] & 0xffL;
            i += 1;
            return v;
        }

        long u16() {
            need(2);
            long v = (b[i] & 0xffL) | ((b[i + 1] & 0xffL) << 8);
            i += 2;
            return v;
        }

        /** Reads a scalar KV value of the declared type, so a uint32 is not consumed as a uint64. */
        long number(int type) {
            switch (type) {
                case 0:
                case 1:
                case 7: return u8();
                case 2:
                case 3: return u16();
                case 4:
                case 5:
                case 6: return u32();
                case 10:
                case 11:
                case 12: return u64();
                default:
                    skipValue(type);
                    return -1;
            }
        }

        long u32() {
            need(4);
            long v = (b[i] & 0xffL) | ((b[i + 1] & 0xffL) << 8) | ((b[i + 2] & 0xffL) << 16) | ((b[i + 3] & 0xffL) << 24);
            i += 4;
            return v;
        }

        long u64() {
            long lo = u32();
            long hi = u32();
            return lo | (hi << 32);
        }

        void need(int n) {
            if (i + n > b.length) throw new IllegalStateException("truncated");
        }

        String str() {
            long len = u64();
            if (len < 0 || len > 1 << 20) throw new IllegalStateException("bad string length");
            need((int) len);
            String s = new String(b, i, (int) len, UTF8);
            i += (int) len;
            return s;
        }

        String value(int type) {
            if (type == 8) return str();
            skipValue(type);
            return "";
        }

        void skipValue(int type) {
            switch (type) {
                case 0: case 1: case 7: need(1); i += 1; break;
                case 2: case 3: need(2); i += 2; break;
                case 4: case 5: case 6: need(4); i += 4; break;
                case 10: case 11: case 12: need(8); i += 8; break;
                case 8: str(); break;
                case 9: {
                    int inner = (int) u32();
                    long n = u64();
                    if (n < 0 || n > 1 << 20) throw new IllegalStateException("bad array length");
                    for (long k = 0; k < n; k++) skipValue(inner);
                    break;
                }
                default: throw new IllegalStateException("unknown gguf type " + type);
            }
        }
    }
}
