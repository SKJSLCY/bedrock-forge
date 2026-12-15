package com.skjslcy.bedrockforge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 实例升级时的 server.properties 合并：
 * 新版本文件提供注释、新增键和默认值；旧实例里写过的每一项按原行覆盖回去。
 */
final class ServerPropertiesMerge {

    private ServerPropertiesMerge() {
    }

    /**
     * @param oldText 旧实例的 server.properties（优先）
     * @param newText 新安装包里的 server.properties（提供新增键与新默认值）
     * @return 合并后的文本：已有键用旧行替换，新文件独有的键保留，旧文件独有的键追加到末尾
     */
    static String merge(String oldText, String newText) {
        Map<String, String> oldLines = new LinkedHashMap<>();
        if (oldText != null) {
            for (String raw : oldText.split("\n", -1)) {
                String line = stripCr(raw);
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                int eq = t.indexOf('=');
                if (eq <= 0) continue;
                String key = t.substring(0, eq).trim();
                if (!key.isEmpty()) oldLines.put(key, line);
            }
        }

        boolean trailingNl = newText != null && newText.endsWith("\n");
        String[] lines = (newText == null ? "" : newText).split("\n", -1);
        int limit = lines.length;
        if (trailingNl && limit > 0 && stripCr(lines[limit - 1]).isEmpty()) limit--;

        Set<String> used = new HashSet<>();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            String line = stripCr(lines[i]);
            String t = line.trim();
            if (!t.isEmpty() && !t.startsWith("#")) {
                int eq = t.indexOf('=');
                if (eq > 0) {
                    String key = t.substring(0, eq).trim();
                    String old = oldLines.get(key);
                    if (old != null) {
                        if (used.add(key)) out.add(old);
                        continue;
                    }
                }
            }
            out.add(line);
        }
        for (Map.Entry<String, String> e : oldLines.entrySet()) {
            if (used.add(e.getKey())) out.add(e.getValue());
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(out.get(i));
        }
        if (trailingNl) sb.append('\n');
        return sb.toString();
    }

    private static String stripCr(String s) {
        return s.endsWith("\r") ? s.substring(0, s.length() - 1) : s;
    }
}
