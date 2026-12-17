package com.hunar.agent.core;

/** One tool the all-in-one harness can call, with the exact network policy it carries. */
public final class ToolSpec {
    public static final String NET_NONE = "none";
    public static final String NET_FETCH = "fetch";

    public final String name;
    public final String description;
    /** "none" (stays on the phone) or "fetch" (reads from the network). */
    public final String net;
    /** One line showing the JSON args the model should send. */
    public final String args;

    public ToolSpec(String name, String description, String net, String args) {
        this.name = name;
        this.description = description;
        this.net = net == null ? NET_NONE : net;
        this.args = args == null ? "{}" : args;
    }

    public boolean fetches() {
        return NET_FETCH.equals(net);
    }

    public String badge() {
        return fetches() ? "NET: FETCH" : "NET: NONE";
    }
}
