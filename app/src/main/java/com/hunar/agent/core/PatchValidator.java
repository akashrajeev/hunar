package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A patch that does not validate never reaches the approval card. */
public final class PatchValidator {
    private PatchValidator() {}

    public static List<String> problems(GuardPatch p, SkillDoc skill) {
        List<String> out = new ArrayList<String>();
        if (p == null) { out.add("empty patch"); return out; }
        if (p.targetStepId == null || p.targetStepId.isEmpty()) out.add("no target step");
        else if (skill != null && skill.stepById(p.targetStepId) == null) out.add("target step " + p.targetStepId + " not in skill");
        if (!"pre".equals(p.phase) && !"post".equals(p.phase)) out.add("phase must be pre or post");
        if (!Conditions.known(p.whenCondition)) out.add("unknown when condition: " + p.whenCondition);
        if (p.fixActions.isEmpty()) out.add("no fix actions");
        for (Map<String, Object> a : p.fixActions) {
            String act = Y.str(a, "action", "");
            if (!ActionSpec.known(act)) out.add("unknown action: " + act);
        }
        if (p.verifyCondition != null && !p.verifyCondition.isEmpty() && !Conditions.known(p.verifyCondition)) {
            out.add("unknown verify condition: " + p.verifyCondition);
        }
        boolean retry = false;
        for (Map<String, Object> a : p.fixActions) if (ActionSpec.RETRY_STEP.equals(Y.str(a, "action", ""))) retry = true;
        if (!retry) out.add("patch has no retry_step, so the step would not be re-attempted");
        if (p.whySummary == null || p.whySummary.trim().isEmpty()) out.add("no why recorded");
        return out;
    }

    public static boolean ok(GuardPatch p, SkillDoc skill) {
        return problems(p, skill).isEmpty();
    }
}
