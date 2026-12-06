package com.skjslcy.bedrockforge;

/**
 * 版本号处理：比较、取段、归一化。
 *
 * <p>原来 `DeployManager.compareVersion / parseIntSafe / normalizeVersion` 与
 * `DeploySectionView.compareBds / parseIntPart` 是两套等价实现，容易各自漂移，
 * 这里合并成唯一一份。
 */
final class Versions {

    private Versions() {
    }

    /** 取某一段并转成数字（非数字返回 0）。 */
    static int part(String s) {
        if (s == null) return 0;
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 按点分段的数值比较：a<b 返回负数，相等 0，a>b 正数。 */
    static int compare(String a, String b) {
        String[] x = (a == null ? "" : a).split("\\.");
        String[] y = (b == null ? "" : b).split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int xi = i < x.length ? part(x[i]) : 0;
            int yi = i < y.length ? part(y[i]) : 0;
            if (xi != yi) return xi < yi ? -1 : 1;
        }
        return 0;
    }

    /** 归一化成四段版本号：26.62.1 → 1.26.62.1；非法返回空串。 */
    static String normalize(String raw) {
        if (raw == null) return "";
        String v = raw.trim();
        if (v.startsWith("26.")) v = "1." + v;
        String[] p = v.split("\\.");
        if (p.length == 3) v = v + ".0";
        else if (p.length == 2) v = v + ".0.0";
        return v.matches("\\d+\\.\\d+\\.\\d+\\.\\d+") ? v : "";
    }
}
