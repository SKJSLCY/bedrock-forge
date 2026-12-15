package com.skjslcy.bedrockforge;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 守护系统：按玩家名的定时封禁（应用侧，独立于白名单 / 黑名单模式）。
 *
 * <p>每条封禁保存：玩家名、封禁原因、封禁时刻、解封时刻（绝对 epoch ms）。
 * 不保存「剩余秒数」——服务端或应用关闭（包括所有后台被杀）后再次启动时，
 * 仍用当前时间与解封时刻比较，到期即自动失效。
 */
final class AppBans {

    static final int LOG_MODE_BAN = 3;

    static final class Ban {
        final String name;
        final String reason;
        final long bannedAt;
        final long unbanAt;

        Ban(String name, String reason, long bannedAt, long unbanAt) {
            this.name = name == null ? "" : name;
            this.reason = reason == null ? "" : reason;
            this.bannedAt = bannedAt;
            this.unbanAt = unbanAt;
        }
    }

    private static final String PREFS = "app_bans";
    private static final String K_BANS = "bans";

    private AppBans() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static List<Ban> read(Context c) {
        List<Ban> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(K_BANS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String n = o.optString("n", "").trim();
                long u = o.optLong("u", 0L);
                if (n.isEmpty() || u <= 0L) continue;
                out.add(new Ban(n, o.optString("r", ""), o.optLong("t", 0L), u));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void write(Context c, List<Ban> bans) {
        JSONArray arr = new JSONArray();
        for (Ban b : bans) {
            try {
                JSONObject o = new JSONObject();
                o.put("n", b.name);
                o.put("r", b.reason);
                o.put("t", b.bannedAt);
                o.put("u", b.unbanAt);
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        // commit：封禁是安全相关状态，写入后即使进程立刻被杀也不能丢。
        prefs(c).edit().putString(K_BANS, arr.toString()).commit();
    }

    /** 当前仍生效的封禁；顺手清掉已经到期的条目。 */
    static synchronized List<Ban> active(Context c) {
        long now = System.currentTimeMillis();
        List<Ban> all = read(c);
        List<Ban> out = new ArrayList<>();
        boolean changed = false;
        for (Ban b : all) {
            if (BanTime.expired(b.unbanAt, now)) {
                changed = true;
                continue;
            }
            out.add(b);
        }
        if (changed) write(c, out);
        return out;
    }

    /** 移除已过期条目并返回被移除的玩家名，供 AppLog 记录自动解封。 */
    static synchronized List<String> pruneExpired(Context c) {
        long now = System.currentTimeMillis();
        List<Ban> all = read(c);
        List<Ban> keep = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        for (Ban b : all) {
            if (BanTime.expired(b.unbanAt, now)) removed.add(b.name);
            else keep.add(b);
        }
        if (!removed.isEmpty()) write(c, keep);
        return removed;
    }

    /** 按玩家名查找仍生效的封禁（忽略大小写）。 */
    static synchronized Ban findActive(Context c, String name) {
        if (name == null) return null;
        String n = name.trim();
        if (n.isEmpty()) return null;
        for (Ban b : active(c)) {
            if (b.name.equalsIgnoreCase(n)) return b;
        }
        return null;
    }

    /** 新增或覆盖封禁（同名不区分大小写）：新时长从当前时刻重新计算。 */
    static synchronized Ban ban(Context c, String name, String reason, long unbanAt) {
        String n = name == null ? "" : name.trim();
        String r = reason == null ? "" : reason.trim();
        long now = System.currentTimeMillis();
        List<Ban> keep = new ArrayList<>();
        for (Ban b : read(c)) {
            if (BanTime.expired(b.unbanAt, now)) continue;
            if (b.name.equalsIgnoreCase(n)) continue;
            keep.add(b);
        }
        Ban nb = new Ban(n, r, now, unbanAt);
        keep.add(nb);
        write(c, keep);
        return nb;
    }

    /** 手动提前解封；返回是否确实移除了记录。 */
    static synchronized boolean unban(Context c, String name) {
        if (name == null) return false;
        String n = name.trim();
        List<Ban> all = read(c);
        List<Ban> keep = new ArrayList<>();
        boolean removed = false;
        for (Ban b : all) {
            if (b.name.equalsIgnoreCase(n)) {
                removed = true;
                continue;
            }
            keep.add(b);
        }
        if (removed) write(c, keep);
        return removed;
    }

    /** 被拦截时玩家看到的文字：自定义原因 + 解封时间。 */
    static String kickReason(Ban b) {
        String r = b.reason == null ? "" : b.reason.replace('\r', ' ').replace('\n', ' ').trim();
        String time = BanTime.formatTime(b.unbanAt);
        if (r.isEmpty()) return I18n.f("您已被封禁！（解封时间：%s）", time);
        return I18n.f("您已被封禁！原因：%s（解封时间：%s）", r, time);
    }
}
