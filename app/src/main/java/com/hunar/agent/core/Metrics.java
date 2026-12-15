package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The three published numbers, computed from the run log and the guard ledger. */
public final class Metrics {
    public int runs;
    public int okRuns;
    public int fastRuns;
    public int slowRuns;
    public int guardHits;
    public int recurringFailures;
    public int guardsCommitted;
    public long avgLatencyMs;

    public static Metrics compute(List<Map<String, Object>> runs, List<Map<String, Object>> ledger) {
        Metrics m = new Metrics();
        Map<String, Set<String>> guardedKinds = new HashMap<String, Set<String>>();
        List<Object[]> commits = new ArrayList<Object[]>();
        if (ledger != null) {
            for (Map<String, Object> e : ledger) {
                String type = Y.str(e, "type", "guard");
                if (!"guard".equals(type)) continue;
                m.guardsCommitted++;
                String skill = Y.str(e, "skill_id", "");
                String kind = Y.str(e, "failure_kind", "");
                if (kind.isEmpty()) continue;
                commits.add(new Object[]{Long.valueOf(Json.l(e, "ts", 0L)), skill, kind});
            }
        }
        long total = 0;
        if (runs != null) {
            for (Map<String, Object> r : runs) {
                RunRecord rec = RunRecord.fromMap(r);
                m.runs++;
                if (rec.ok) m.okRuns++;
                if ("slow".equals(rec.path)) m.slowRuns++;
                else m.fastRuns++;
                m.guardHits += rec.guardsFired.size();
                total += rec.latencyMs;
                if (rec.failureKind != null) {
                    for (Object[] c : commits) {
                        long commitTs = ((Long) c[0]).longValue();
                        if (commitTs <= rec.ts && c[1].equals(rec.skillId) && c[2].equals(rec.failureKind)) {
                            m.recurringFailures++;
                            break;
                        }
                    }
                }
            }
        }
        m.avgLatencyMs = m.runs == 0 ? 0 : total / m.runs;
        return m;
    }

    public double coldSuccessRate() {
        return runs == 0 ? 0 : (100.0 * okRuns / runs);
    }

    public String oneLine() {
        return runs + " runs - " + okRuns + " passed - " + guardHits + " guard hits - " + recurringFailures + " repeats";
    }
}
