package com.hunar.agent.core;

import java.util.LinkedHashMap;
import java.util.Map;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** YAML in and out. The skill file is the product's public artifact, so it must round-trip cleanly. */
public final class SkillYaml {
    private SkillYaml() {}

    public static Map<String, Object> load(String text) {
        if (text == null || text.trim().isEmpty()) return new LinkedHashMap<String, Object>();
        LoaderOptions lo = new LoaderOptions();
        lo.setAllowDuplicateKeys(false);
        lo.setMaxAliasesForCollections(20);
        lo.setCodePointLimit(1 << 20);
        Yaml yaml = new Yaml(new SafeConstructor(lo));
        Object v = yaml.load(text);
        return Json.asMap(v);
    }

    public static String dump(Map<String, Object> root) {
        DumperOptions d = new DumperOptions();
        d.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        d.setIndent(2);
        d.setIndicatorIndent(0);
        d.setPrettyFlow(true);
        d.setWidth(110);
        d.setSplitLines(false);
        return new Yaml(d).dump(root);
    }
}
