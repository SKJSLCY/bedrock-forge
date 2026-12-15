package com.skjslcy.bedrockforge;

import static com.skjslcy.bedrockforge.ShizukuShell.q;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * addons 管理：按「一个 addon（整套包）」聚合展示，支持详情 / 一键启停 / 备份 / 删除。
 *
 * <p>分组信息存在实例目录的 .bf_addons.json；每次进入页面只做**一次** shell 扫描 + 读该文件，
 * 所以退出再进来不会丢（历史上逐包多次 shell，慢且容易被半途失败打断，表现为“列表空了”）。
 */
public class AddonsSectionView extends ScrollView {

    private static final String[] BEHAVIOR_DIRS = {"behavior_packs", "development_behavior_packs"};
    private static final String[] RESOURCE_DIRS = {"resource_packs", "development_resource_packs"};
    private static final String GROUP_FILE = "/.bf_addons.json";

    private final Activity activity;
    private final DeploySectionView.Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinearLayout col;
    private final TextView status;
    private boolean busy;
    /** 诊断用：连 BDS 自带包一起列出来（排查“导入的包看不见”）。 */
    private boolean showBuiltin;

    /** 单个包（行为包 / 资源包 / 脚本包）。 */
    private static final class Pack {
        String dir;
        String rel;
        String name;
        String uuid = "";
        String version = "";
        boolean script;
        boolean enabled;
        boolean resource;
        String description = "";
    }

    /** 一个 addon：导入时的一整套包。 */
    private static final class Addon {
        String id = "";
        String name = "";
        long time = 0L;
        final List<Pack> packs = new ArrayList<>();

        boolean anyEnabled() {
            for (Pack p : packs) if (p.enabled) return true;
            return false;
        }

        boolean allEnabled() {
            if (packs.isEmpty()) return false;
            for (Pack p : packs) if (!p.enabled) return false;
            return true;
        }

        int count(boolean resource) {
            int n = 0;
            for (Pack p : packs) if (p.resource == resource) n++;
            return n;
        }

        int scripts() {
            int n = 0;
            for (Pack p : packs) if (p.script) n++;
            return n;
        }
    }

    public AddonsSectionView(Activity activity, DeploySectionView.Host host) {
        super(activity);
        this.activity = activity;
        this.host = host;
        setFillViewport(false);
        col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, 0, dp(8));
        addView(col, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout head = MinecraftUi.panel(activity, "addons 管理");
        head.addView(MinecraftUi.text(activity,
                I18n.t("按 addon 分组显示；点「详情」可看它包含的行为包 / 资源包 / 脚本包。\n")
                        + I18n.t("启用/禁用会写入当前世界的 world_behavior_packs.json / world_resource_packs.json。"),
                9, MinecraftUi.PANEL_MUTED, false));
        status = MinecraftUi.text(activity, "正在读取…", 8.5f, MinecraftUi.PANEL_MUTED, false);
        status.setPadding(0, dp(6), 0, 0);
        head.addView(status);
        Button imp = new MinecraftUi.McButton(activity, "导入 addon");
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        ilp.topMargin = dp(6);
        head.addView(imp, ilp);
        imp.setOnClickListener(v -> importAddon());
        Button refresh = new MinecraftUi.McButton(activity, "刷新列表");
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        rlp.topMargin = dp(5);
        head.addView(refresh, rlp);
        refresh.setOnClickListener(v -> refresh());
        final Button sys = new MinecraftUi.McButton(activity, "显示系统包（诊断）");
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        slp.topMargin = dp(5);
        head.addView(sys, slp);
        sys.setOnClickListener(v -> {
            showBuiltin = !showBuiltin;
            sys.setText(showBuiltin ? "隐藏系统包" : "显示系统包（诊断）");
            refresh();
        });
        col.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        refresh();
    }

    // ---------------------------------------------------------------- 读取

    private String levelName() {
        try {
            String props = ShizukuShell.read(DeployManager.SERVER_DIR + "/server.properties");
            for (String line : props.split("\n")) {
                String t = line.trim();
                if (t.startsWith("level-name=")) {
                    String v = t.substring("level-name=".length()).trim();
                    if (!v.isEmpty()) return v;
                }
            }
        } catch (Throwable ignored) {
        }
        return "Bedrock level";
    }

    private void refresh() {
        if (busy) return;
        busy = true;
        status.setText(I18n.t("正在读取 addons…"));
        new Thread(() -> {
            try {
                String world = levelName();
                List<Addon> addons = group(scanPacks(world));
                Log.i("bf-addons", "refresh: world=" + world + " groups=" + addons.size());
                handler.post(() -> {
                    busy = false;
                    render(world, addons);
                });
            } catch (Throwable e) {
                Log.i("bf-addons", "refresh failed: " + e);
                AppLog.add(I18n.f("[addons] 读取失败：%s", String.valueOf(e.getMessage())));
                handler.post(() -> {
                    busy = false;
                    status.setText(I18n.t("读取失败：") + e.getMessage());
                });
            }
        }, "addons-scan").start();
    }

    /**
     * 一次 shell 扫完所有包目录，并把每个 manifest 一起带回来。
     *
     * <p>**不要求 manifest 就在包目录根上**：.mcaddon 里常见 `包里再套一层 pack 目录` 的结构，
     * 老逻辑（只认 <dir>/manifest.json）会把这类包整条漏掉 —— 表现就是“导入成功了但列表里没有”。
     * 现在每个目录会往下找一层，找不到 manifest 的目录也会照样列出来（名字用目录名）。
     */
    private List<Pack> scanPacks(String world) {
        Map<String, Boolean> onBp = enabledMap(world, "world_behavior_packs.json");
        Map<String, Boolean> onRp = enabledMap(world, "world_resource_packs.json");
        StringBuilder cmd = new StringBuilder();
        for (String base : BEHAVIOR_DIRS) {
            cmd.append(scanScript(base, "@@BP"));
        }
        for (String base : RESOURCE_DIRS) {
            cmd.append(scanScript(base, "@@RP"));
        }
        cmd.append("true");
        String out = "";
        try {
            out = ShizukuShell.sh(cmd.toString());
        } catch (Throwable ignored) {
        }
        List<Pack> list = new ArrayList<>();
        Pack cur = null;
        StringBuilder json = new StringBuilder();
        for (String line : out.split("\n")) {
            if (line.startsWith("@@BP ") || line.startsWith("@@RP ")) {
                if (cur != null) finishPack(cur, json.toString(), onBp, onRp, list);
                cur = new Pack();
                cur.resource = line.startsWith("@@RP ");
                String rest = line.substring(5).trim();
                int bar = rest.indexOf('|');
                cur.dir = bar >= 0 ? rest.substring(0, bar) : rest;
                String prefix = DeployManager.SERVER_DIR + "/";
                cur.rel = cur.dir.startsWith(prefix) ? cur.dir.substring(prefix.length()) : cur.dir;
                cur.name = cur.rel.substring(cur.rel.lastIndexOf('/') + 1);
                json.setLength(0);
            } else if (cur != null) {
                json.append(line).append('\n');
            }
        }
        if (cur != null) finishPack(cur, json.toString(), onBp, onRp, list);
        Log.i("bf-addons", "scan: raw=" + out.length() + " packs=" + list.size()
                + " bp_on=" + onBp.size() + " rp_on=" + onRp.size());
        AppLog.add(I18n.f("[addons] 扫描到 %d 个包", list.size()));
        return list;
    }

    /** 每个 base 目录下的扫描脚本：目录 →(最多两层) manifest。 */
    private static String scanScript(String base, String tag) {
        String root = q(DeployManager.SERVER_DIR + "/" + base);
        return "for d in " + root + "/*; do [ -d \"$d\" ] || continue; "
                + "m=\"$d/manifest.json\"; [ -f \"$m\" ] || m=$(find \"$d\" -maxdepth 2 -name manifest.json 2>/dev/null | head -n 1); "
                + "echo \"" + tag + " $d\"; "
                + "[ -n \"$m\" ] && { cat \"$m\"; echo; }; "
                + "done; ";
    }

    private void finishPack(Pack p, String manifest, Map<String, Boolean> onBp,
                            Map<String, Boolean> onRp, List<Pack> out) {
        if (manifest.trim().isEmpty()) {
            // 没有 manifest 的目录也列出来，避免“导入了但看不见”
            Log.i("bf-addons", "no manifest: " + p.rel);
        }
        try {
            JSONObject m = new JSONObject(manifest);
            JSONObject header = m.optJSONObject("header");
            JSONArray modules = m.optJSONArray("modules");
            if (header != null) {
                String hn = header.optString("name", "");
                // 本地化键（pack.name 之类）不要当名字用，退回目录名
                if (!hn.isEmpty() && !isLangKey(hn)) p.name = hn;
                p.uuid = header.optString("uuid", "");
                p.description = header.optString("description", "");
                p.version = versionString(header);
                if (p.version.isEmpty() && modules != null && modules.length() > 0) {
                    p.version = versionString(modules.optJSONObject(0));
                }
            }
            if (modules != null) {
                for (int i = 0; i < modules.length(); i++) {
                    JSONObject mod = modules.optJSONObject(i);
                    if (mod == null) continue;
                    String type = mod.optString("type", "");
                    if ("script".equalsIgnoreCase(type) || "javascript".equalsIgnoreCase(type)
                            || "client_data".equalsIgnoreCase(type)) {
                        p.script = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (!showBuiltin && isBuiltinPack(p.rel)) return;
        Boolean on = (p.resource ? onRp : onBp).get(p.uuid.toLowerCase());
        p.enabled = on != null && on;
        out.add(p);
    }

    private static boolean isBuiltinPack(String rel) {
        String n = rel.substring(rel.lastIndexOf('/') + 1).toLowerCase();
        if (n.equals("vanilla") || n.startsWith("vanilla_")) return true;
        if (n.equals("chemistry") || n.startsWith("chemistry_")) return true;
        if (n.equals("editor") || n.startsWith("editor_")) return true;
        if (n.startsWith("experimental_")) return true;
        if (n.startsWith("server_") || n.endsWith("_library")) return true;
        if (n.equals("persona") || n.startsWith("persona_")) return true;
        return false;
    }

    /** 版本既可能是 [1,1,0]，也可能是 "1.1.0"（format_version 3 的包用字符串）。 */
    private static String versionString(JSONObject owner) {
        if (owner == null) return "";
        Object raw = owner.opt("version");
        if (raw instanceof JSONArray) {
            JSONArray arr = (JSONArray) raw;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                if (i > 0) sb.append('.');
                sb.append(arr.optInt(i));
            }
            return sb.toString();
        }
        if (raw instanceof String) {
            String s = ((String) raw).trim();
            return s;
        }
        return "";
    }

    private Map<String, Boolean> enabledMap(String world, String file) {
        Map<String, Boolean> map = new LinkedHashMap<>();
        String path = DeployManager.SERVER_DIR + "/worlds/" + world + "/" + file;
        try {
            String raw = ShizukuShell.read(path);
            if (raw == null || raw.trim().isEmpty()) return map;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("pack_id", "");
                if (!id.isEmpty()) map.put(id.toLowerCase(), true);
            }
        } catch (Throwable ignored) {
        }
        return map;
    }

    // ---------------------------------------------------------------- 分组

    /** 先按 .bf_addons.json 分组，再把没登记过的包各自成组（兼容手动放进来的包）。 */
    private List<Addon> group(List<Pack> packs) {
        List<Addon> out = new ArrayList<>();
        Map<String, Pack> byRel = new LinkedHashMap<>();
        for (Pack p : packs) byRel.put(p.rel, p);

        JSONArray arr = readGroups().optJSONArray("addons");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Addon a = new Addon();
                a.id = o.optString("id", "");
                a.name = o.optString("name", "");
                a.time = o.optLong("time", 0L);
                JSONArray ps = o.optJSONArray("packs");
                if (ps != null) {
                    for (int k = 0; k < ps.length(); k++) {
                        Pack p = byRel.remove(ps.optString(k, ""));
                        if (p != null) a.packs.add(p);
                    }
                }
                if (!a.packs.isEmpty()) {
                    if (a.name.isEmpty()) a.name = a.packs.get(0).name;
                    out.add(a);
                }
            }
        }
        for (Pack p : byRel.values()) {
            Addon a = new Addon();
            a.id = "single:" + p.rel;
            a.name = p.name;
            a.packs.add(p);
            out.add(a);
        }
        // 合并：同名的多条（重复导入留下的）并成一条；同一个包只归属一条
        Map<String, Addon> byName = new LinkedHashMap<>();
        List<Addon> merged = new ArrayList<>();
        for (Addon a : out) {
            String key = a.name == null ? "" : a.name.trim();
            Addon exist = byName.get(key);
            if (exist == null) {
                byName.put(key, a);
                merged.add(a);
            } else {
                for (Pack p : a.packs) {
                    boolean dup = false;
                    for (Pack q : exist.packs) if (q.rel.equals(p.rel)) dup = true;
                    if (!dup) exist.packs.add(p);
                }
                if (a.id.startsWith("g") && exist.id.startsWith("single:")) exist.id = a.id;
            }
        }
        List<Addon> dedup = merged;
        // 合并结果写回 .bf_addons.json，让文件自我修复（否则每次进来都要再合一次）
        try {
            JSONObject root2 = readGroups();
            JSONArray arr2 = root2.optJSONArray("addons");
            if (arr2 != null && arr2.length() != dedup.size()) {
                JSONArray fixed = new JSONArray();
                for (Addon a : dedup) {
                    JSONObject o = new JSONObject();
                    o.put("id", a.id);
                    o.put("name", a.name);
                    o.put("time", a.time);
                    JSONArray ps = new JSONArray();
                    for (Pack p : a.packs) ps.put(p.rel);
                    o.put("packs", ps);
                    fixed.put(o);
                }
                root2.put("addons", fixed);
                writeGroups(root2);
            }
        } catch (Throwable ignored) {
        }
        return dedup;
    }

    private JSONObject readGroups() {
        try {
            String raw = ShizukuShell.read(DeployManager.SERVER_DIR + GROUP_FILE);
            if (raw != null && !raw.trim().isEmpty()) return new JSONObject(raw);
        } catch (Throwable ignored) {
        }
        return new JSONObject();
    }

    private void writeGroups(JSONObject root) {
        try {
            ShizukuShell.write(DeployManager.SERVER_DIR + GROUP_FILE, root.toString(2));
        } catch (Throwable ignored) {
        }
    }

    private void registerGroup(String name, List<String> relDirs) {
        try {
            JSONObject root = readGroups();
            JSONArray arr = root.optJSONArray("addons");
            JSONArray kept = new JSONArray();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    JSONArray ps = o.optJSONArray("packs");
                    boolean overlap = false;
                    if (ps != null) {
                        for (int k = 0; k < ps.length() && !overlap; k++) {
                            if (relDirs.contains(ps.optString(k, ""))) overlap = true;
                        }
                    }
                    if (!overlap) kept.put(o);
                }
            }
            arr = kept;
            JSONObject o = new JSONObject();
            o.put("id", "g" + System.currentTimeMillis());
            o.put("name", name);
            o.put("time", System.currentTimeMillis());
            JSONArray ps = new JSONArray();
            for (String rel : relDirs) ps.put(rel);
            o.put("packs", ps);
            arr.put(o);
            root.put("addons", arr);
            writeGroups(root);
        } catch (Throwable ignored) {
        }
    }

    private void removeGroup(Addon a) {
        try {
            JSONObject root = readGroups();
            JSONArray arr = root.optJSONArray("addons");
            if (arr == null) return;
            JSONArray next = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                if (a.id.equals(o.optString("id", ""))) continue;
                next.put(o);
            }
            root.put("addons", next);
            writeGroups(root);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- 渲染

    private void render(String world, List<Addon> addons) {
        col.removeViews(1, Math.max(0, col.getChildCount() - 1));
        int packCount = 0;
        for (Addon a : addons) packCount += a.packs.size();
        status.setText(I18n.t("世界：") + world + I18n.t("　共 ") + addons.size()
                + I18n.t(" 个 addon（") + packCount + I18n.t(" 个包）"));
        if (addons.isEmpty()) {
            LinearLayout panel = MinecraftUi.panel(activity, "addon 列表");
            panel.addView(MinecraftUi.text(activity,
                    I18n.t("还没有导入任何 addon。\n点上方按钮选择 .mcpack / .mcaddon / .zip 文件。"),
                    9, MinecraftUi.PANEL_MUTED, false));
            col.addView(panel);
            return;
        }
        LinearLayout panel = MinecraftUi.panel(activity, "addon 列表");
        for (Addon a : addons) {
            LinearLayout box = new LinearLayout(activity);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(MinecraftUi.slotDrawable(activity));
            box.setPadding(dp(9), dp(7), dp(9), dp(7));

            box.addView(MinecraftUi.text(activity, a.name, 11, MinecraftUi.PANEL_TEXT, true));
            String comp = I18n.t("包含 ") + a.packs.size() + I18n.t(" 个包：")
                    + I18n.t("行为 ") + a.count(false) + I18n.t(" · 资源 ") + a.count(true)
                    + (a.scripts() > 0 ? I18n.t(" · 脚本 ") + a.scripts() : "");
            String state = a.allEnabled() ? I18n.t("已全部启用")
                    : (a.anyEnabled() ? I18n.t("部分启用") : I18n.t("未启用"));
            box.addView(MinecraftUi.text(activity, comp + "\n" + I18n.t("状态：") + state,
                    8.5f, a.allEnabled() ? 0xFFB8FFB0 : MinecraftUi.PANEL_MUTED, false));

            LinearLayout row1 = new LinearLayout(activity);
            row1.setOrientation(LinearLayout.HORIZONTAL);
            Button detail = new MinecraftUi.McButton(activity, "详情");
            detail.setTextSize(10);
            row1.addView(detail, new LinearLayout.LayoutParams(0, dp(38), 1f));
            detail.setOnClickListener(v -> showDetails(a));
            Button toggle = new MinecraftUi.McButton(activity, a.allEnabled() ? "全部关闭" : "全部启用");
            toggle.setTextSize(10);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            tlp.leftMargin = dp(4);
            row1.addView(toggle, tlp);
            toggle.setOnClickListener(v -> toggleAddon(a));
            box.addView(row1, marginTop(5));

            LinearLayout row2 = new LinearLayout(activity);
            row2.setOrientation(LinearLayout.HORIZONTAL);
            Button backup = new MinecraftUi.McButton(activity, "备份");
            backup.setTextSize(10);
            row2.addView(backup, new LinearLayout.LayoutParams(0, dp(38), 1f));
            backup.setOnClickListener(v -> backupAddon(a));
            Button del = new MinecraftUi.McButton(activity, "删除");
            if (del instanceof MinecraftUi.McButton) ((MinecraftUi.McButton) del).setDangerStyle();
            del.setTextSize(10);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, dp(38), 1f);
            dlp.leftMargin = dp(4);
            row2.addView(del, dlp);
            del.setOnClickListener(v -> confirmDelete(a));
            box.addView(row2, marginTop(5));

            panel.addView(box, marginTop(6));
        }
        col.addView(panel);
    }

    private LinearLayout.LayoutParams marginTop(int v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(v);
        return p;
    }

    // ---------------------------------------------------------------- 详情

    private void showDetails(final Addon a) {
        Dialog d = new Dialog(activity);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(activity, "addon 详情");
        panel.addView(MinecraftUi.text(activity, a.name + I18n.t("\n共 ")
                + a.packs.size() + I18n.t(" 个包"), 10, MinecraftUi.PANEL_TEXT, true));
        for (Pack p : a.packs) {
            String type = p.script ? I18n.t("脚本包")
                    : (p.resource ? I18n.t("资源包") : I18n.t("行为包"));
            String line = "\n" + type + "：" + p.name
                    + "\n  " + I18n.t("版本 ") + (p.version.isEmpty() ? I18n.t("未知") : p.version)
                    + "　" + (p.enabled ? I18n.t("已启用") : I18n.t("未启用"))
                    + "\n  UUID：" + (p.uuid.isEmpty() ? I18n.t("未知") : p.uuid)
                    + "\n  " + p.rel;
            panel.addView(MinecraftUi.text(activity, line, 8.5f,
                    p.enabled ? 0xFFB8FFB0 : MinecraftUi.PANEL_MUTED, false));
        }
        Button close = new MinecraftUi.McButton(activity, "关闭");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        clp.topMargin = dp(8);
        panel.addView(close, clp);
        close.setOnClickListener(v -> d.dismiss());
        wrap.addView(panel);
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout((int) (activity.getResources().getDisplayMetrics().widthPixels * 0.92f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    // ---------------------------------------------------------------- 启停 / 备份 / 删除

    private void toggleAddon(final Addon a) {
        if (busy) return;
        if (ServerManager.get().isRunning()) {
            toast(I18n.t("请先停止服务端再修改 addons"));
            return;
        }
        final boolean enable = !a.allEnabled();
        // 先校验全部包再写入：manifest 解析失败时 uuid/version 为空，老逻辑会静默跳过，
        // 结果 BP 写入了、RP 没写入，弹窗还报“已启用”。这里干脆整组报错、一项都不写。
        List<String> invalid = new ArrayList<>();
        for (Pack p : a.packs) {
            if (p.uuid.isEmpty() || p.version.isEmpty()) invalid.add(p.name);
        }
        if (!invalid.isEmpty()) {
            String msg = I18n.t("写入失败：") + I18n.t("清单无效：缺少 UUID 或版本")
                    + " · " + String.join(" / ", invalid);
            status.setText(msg);
            AppLog.add(msg);
            toast(msg);
            return;
        }
        busy = true;
        status.setText(I18n.t("正在写入世界配置…"));
        new Thread(() -> {
            try {
                String world = levelName();
                for (Pack p : a.packs) {
                    String file = p.resource ? "world_resource_packs.json"
                            : "world_behavior_packs.json";
                    writeWorldJson(world, file, p, enable);
                }
                AppLog.add(I18n.t("[addons] 已写入 ") + a.name + " · "
                        + (enable ? I18n.t("已启用 ") : I18n.t("已关闭 "))
                        + a.packs.size() + I18n.t(" 个包"));
                handler.post(() -> {
                    busy = false;
                    toast((enable ? I18n.t("已启用 ") : I18n.t("已关闭 ")) + a.name);
                    refresh();
                });
            } catch (Throwable e) {
                AppLog.add(I18n.t("写入失败：") + a.name + " · " + e.getMessage());
                handler.post(() -> {
                    busy = false;
                    status.setText(I18n.t("写入失败：") + e.getMessage());
                });
            }
        }, "addons-toggle").start();
    }

    /** 往世界的 pack 列表里加/删一项。 */
    private void writeWorldJson(String world, String file, Pack p, boolean enable) throws Exception {
        String path = DeployManager.SERVER_DIR + "/worlds/" + world + "/" + file;
        JSONArray arr = new JSONArray();
        try {
            String raw = ShizukuShell.read(path);
            if (raw != null && !raw.trim().isEmpty()) arr = new JSONArray(raw);
        } catch (Throwable ignored) {
        }
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (o.optString("pack_id", "").equalsIgnoreCase(p.uuid)) continue;
            next.put(o);
        }
        if (enable) {
            JSONObject o = new JSONObject();
            o.put("pack_id", p.uuid);
            JSONArray ver = new JSONArray();
            for (String s : p.version.split("\\.")) {
                try {
                    ver.put(Integer.parseInt(s.trim()));
                } catch (Throwable ignored) {
                }
            }
            if (ver.length() == 0) {
                ver.put(1);
                ver.put(0);
                ver.put(0);
            }
            o.put("version", ver);
            next.put(o);
        }
        ShizukuShell.write(path, next.toString(2));
    }

    private void backupAddon(final Addon a) {
        if (busy) return;
        busy = true;
        status.setText(I18n.t("正在备份 addon…"));
        new Thread(() -> {
            final String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",
                    java.util.Locale.US).format(new java.util.Date());
            String safe = a.name.replaceAll("[\\\\/:*?\"<>| ]", "_");
            String out = "/sdcard/Download/MCBDS/addons-" + safe + "-" + stamp + ".tar.gz";
            StringBuilder rel = new StringBuilder();
            for (Pack p : a.packs) rel.append(' ').append(q(p.rel));
            try {
                ShizukuShell.sh("mkdir -p /sdcard/Download/MCBDS; cd "
                        + q(DeployManager.SERVER_DIR) + " && tar czf " + q(out) + rel
                        + " 2>&1 || true");
                AppLog.add(I18n.t("[addons] 备份 ") + a.name + " -> " + out);
                handler.post(() -> {
                    busy = false;
                    toast(I18n.t("已备份到 ") + "\n" + out);
                    status.setText(I18n.t("已备份：") + out);
                });
            } catch (Throwable e) {
                handler.post(() -> {
                    busy = false;
                    status.setText(I18n.t("备份失败：") + e.getMessage());
                });
            }
        }, "addons-backup").start();
    }

    private void confirmDelete(final Addon a) {
        final Dialog d = new Dialog(activity);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(activity, "删除 addon");
        panel.addView(MinecraftUi.text(activity,
                I18n.t("删除 ") + a.name + I18n.t("（共 ") + a.packs.size()
                        + I18n.t(" 个包）？\n会从实例目录移除这些包并从世界配置里取消启用，不影响世界存档。"),
                9.5f, MinecraftUi.PANEL_TEXT, false));
        Button ok = new MinecraftUi.McButton(activity, "删除");
        if (ok instanceof MinecraftUi.McButton) ((MinecraftUi.McButton) ok).setDangerStyle();
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        olp.topMargin = dp(8);
        panel.addView(ok, olp);
        ok.setOnClickListener(v -> {
            d.dismiss();
            doDelete(a);
        });
        Button cancel = new MinecraftUi.McButton(activity, "取消");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        clp.topMargin = dp(5);
        panel.addView(cancel, clp);
        cancel.setOnClickListener(v -> d.dismiss());
        wrap.addView(panel);
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout((int) (activity.getResources().getDisplayMetrics().widthPixels * 0.92f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void doDelete(final Addon a) {
        if (busy) return;
        busy = true;
        status.setText(I18n.t("正在删除 addon…"));
        new Thread(() -> {
            try {
                String world = levelName();
                for (Pack p : a.packs) {
                    if (!p.uuid.isEmpty()) {
                        writeWorldJson(world, "world_behavior_packs.json", p, false);
                        writeWorldJson(world, "world_resource_packs.json", p, false);
                    }
                    ShizukuShell.sh("rm -rf " + q(p.dir));
                }
                removeGroup(a);
                AppLog.add(I18n.t("[addons] 删除 ") + a.name + "（" + a.packs.size() + " 个包）");
                handler.post(() -> {
                    busy = false;
                    toast(I18n.t("已删除 ") + a.name);
                    refresh();
                });
            } catch (Throwable e) {
                handler.post(() -> {
                    busy = false;
                    status.setText(I18n.t("删除失败：") + e.getMessage());
                });
            }
        }, "addons-delete").start();
    }

    // ---------------------------------------------------------------- 导入

    private void importAddon() {
        if (busy) return;
        if (ServerManager.get().isRunning()) {
            toast(I18n.t("请先停止服务端再导入 addons"));
            return;
        }
        host.pickFile(new DeploySectionView.PickCallback() {
            @Override public void onPicked(ImportSource src) {
                doImport(src);
            }

            @Override public void onCancel() {
            }
        });
    }

    private void doImport(final ImportSource src) {
        if (busy) return;
        busy = true;
        status.setText(I18n.t("正在导入 ") + src.name + " …");
        new Thread(() -> {
            try {
                String remote = "/data/local/tmp/mcbds/addon-import.zip";
                final ProgressDialog.Holder pd = ProgressDialog.show(activity,
                        I18n.t("导入 addon"));
                final String stage = DeployManager.BASE + "/tmp/addon-stage";
                try {
                    src.copyTo(remote, new ShizukuShell.CopyProgress() {
                        @Override public void onProgress(long copied, long total) {
                            pd.set(copied, total > 0 ? total : copied, I18n.t("正在复制 addon"));
                        }
                    });
                    pd.set(55, 100, I18n.t("正在解压 addon…"));
                    final int[] lastPct = {-1};
                    ShizukuShell.sh("rm -rf " + q(stage) + "; mkdir -p " + q(stage));
                    int total = ShizukuShell.countEntries(remote);
                    final int[] done = {0};
                    ShizukuShell.runLines("unzip -o " + q(remote) + " -d " + q(stage),
                            line -> {
                                String t = line == null ? "" : line.trim();
                                if (!(t.startsWith("inflating:") || t.startsWith("extracting:")
                                        || t.startsWith("creating:"))) return;
                                done[0]++;
                                int pct = 55 + (total > 0
                                        ? (int) Math.min(45, done[0] * 45L / total) : 45);
                                if (pct != lastPct[0]) {
                                    lastPct[0] = pct;
                                    pd.set(pct, 100, I18n.t("正在解压 addon…") + " "
                                            + done[0] + "/" + (total > 0 ? total : done[0]));
                                }
                            });
                } finally {
                    pd.dismiss();
                }
                List<String> packs = collectPackManifests(stage);
                AppLog.add(I18n.f("[addons] %s：解压后找到 %d 个 manifest", src.name, packs.size()));
                if (packs.isEmpty()) {
                    String listing = ShizukuShell.sh("find " + q(stage) + " -maxdepth 2 | head -n 12");
                    AppLog.add(I18n.f("[addons] 压缩包结构：%s", listing.replace('\n', ' ').trim()));
                    throw new Exception(I18n.t("压缩包里没有 manifest.json"));
                }
                int behavior = 0, resourceCnt = 0, scripts = 0;
                List<String> relDirs = new ArrayList<>();
                List<String> fails = new ArrayList<>();
                final String addonName = src.name.replaceAll("\\.[^.]+$", "");
                for (String manifestPath : packs) {
                    String rel = importOnePack(manifestPath, addonName);
                    if (rel == null) {
                        fails.add(manifestPath.substring(0, Math.max(0, manifestPath.lastIndexOf('/'))));
                        continue;
                    }
                    relDirs.add(rel);
                    if (rel.startsWith("resource_packs") || rel.startsWith("development_resource_packs")) {
                        resourceCnt++;
                    } else {
                        behavior++;
                    }
                }
                AppLog.add(I18n.f("[addons] %s：成功 %d / 失败 %d", src.name,
                        relDirs.size(), fails.size()));
                ShizukuShell.sh("rm -f " + q(remote) + "; rm -rf " + q(stage) + " 2>/dev/null || true");
                if (relDirs.isEmpty()) throw new Exception(I18n.t("没有可导入的包"));
                registerGroup(addonName, relDirs);
                final int fb = behavior, fr = resourceCnt;
                final String msg = I18n.f("已导入 %d 个包（行为 %d / 资源 %d）",
                        fb + fr, fb, fr);
                AppLog.add(I18n.f("[addons] 导入 %s：%d 个包（行为 %d / 资源 %d）",
                        addonName, fb + fr, fb, fr));
                final String detail = fails.isEmpty() ? "" : I18n.t("\n失败：") + String.join("\n", fails);
                handler.post(() -> {
                    busy = false;
                    toast(msg);
                    showResultDialog(msg + detail);
                    refresh();
                });
            } catch (Throwable e) {
                handler.post(() -> {
                    busy = false;
                    status.setText(I18n.t("导入失败：") + e.getMessage());
                });
            }
        }, "addons-import").start();
    }

    /** 解压目录里所有 manifest.json（.mcaddon 可能有多套包）；顺手展开嵌套的 .mcpack。 */
    private List<String> collectPackManifests(String stage) {
        List<String> list = new ArrayList<>();
        try {
            String nested = ShizukuShell.sh("find " + q(stage)
                    + " -maxdepth 3 -name '*.mcpack' | head -n 20").trim();
            if (!nested.isEmpty()) {
                int idx = 0;
                for (String p : nested.split("\n")) {
                    if (p.trim().isEmpty()) continue;
                    String sub = stage + "/__mcpack_" + (idx++);
                    ShizukuShell.sh("mkdir -p " + q(sub) + "; unzip -o " + q(p.trim()) + " -d " + q(sub)
                            + " >/dev/null 2>&1; rm -f " + q(p.trim()));
                }
            }
            String out = ShizukuShell.sh("find " + q(stage) + " -maxdepth 4 -name manifest.json").trim();
            if (out.isEmpty()) return list;
            for (String line : out.split("\n")) {
                String p = line.trim();
                if (!p.isEmpty()) list.add(p);
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    /**
     * 导入单个包，返回相对实例目录的路径；失败返回 null。
     *
     * <p>两点很关键：
     * <ul>
     *   <li>很多 addon 的 ``header.name`` 是本地化键（``pack.name``），直接拿来当目录名会得到一堆
     *       ``pack.name`` 目录 —— 这时用压缩包名 + 类型兜底；</li>
     *   <li>去重只认 ``header.uuid`` 字段：以前 ``grep`` 整个 manifest，资源包依赖列表里写着行为包的
     *       uuid 就会被误判成“同 UUID 旧包”而删掉刚导入的行为包（用户看到的就是“只有资源包”）。</li>
     * </ul>
     */
    private String importOnePack(String manifestPath, String groupName) {
        try {
            JSONObject m = new JSONObject(ShizukuShell.read(manifestPath));
            JSONObject header = m.optJSONObject("header");
            String uuid = header == null ? "" : header.optString("uuid", "");
            String packName = header == null ? "" : header.optString("name", "");
            JSONArray modules = m.optJSONArray("modules");
            boolean resource = false;
            if (modules != null) {
                for (int i = 0; i < modules.length(); i++) {
                    JSONObject mod = modules.optJSONObject(i);
                    if (mod != null && "resources".equalsIgnoreCase(mod.optString("type", ""))) {
                        resource = true;
                    }
                }
            }
            String targetBase = resource ? "resource_packs" : "behavior_packs";
            if (isLangKey(packName)) {
                // 本地化键兜底：用 addon 名 + 类型做目录名
                packName = (groupName == null || groupName.trim().isEmpty()
                        ? "addon-" + System.currentTimeMillis() : groupName.trim())
                        + (resource ? " RP" : " BP");
            }
            String safe = packName.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
            if (safe.isEmpty()) safe = "addon-" + System.currentTimeMillis();
            String root = manifestPath.substring(0, manifestPath.lastIndexOf('/'));
            String dest = DeployManager.SERVER_DIR + "/" + targetBase + "/" + safe;
            // 同 header.uuid 的旧目录先清掉（按字段比对，不用 grep 全文）
            if (!uuid.isEmpty()) {
                for (String dir : dirsWithHeaderUuid(uuid)) {
                    if (dir.equals(dest)) continue;
                    ShizukuShell.sh("rm -rf " + q(dir));
                    AppLog.add(I18n.f("[addons] 移除同 UUID 旧包：%s", dir));
                }
            }
            ShizukuShell.sh("rm -rf " + q(dest) + "; mkdir -p "
                    + q(DeployManager.SERVER_DIR + "/" + targetBase)
                    + "; mv " + q(root) + " " + q(dest) + " || { mkdir -p " + q(dest)
                    + "; cp -a " + q(root) + "/. " + q(dest) + "/; }");
            AppLog.add(I18n.f("[addons] 导入 %s -> %s", safe, targetBase));
            return targetBase + "/" + safe;
        } catch (Throwable t) {
            AppLog.add(I18n.f("[addons] 导入失败 %s：%s", manifestPath, String.valueOf(t.getMessage())));
            return null;
        }
    }

    /** 名字是不是本地化键（``pack.name`` / ``pack.description`` 这种）。 */
    private static boolean isLangKey(String name) {
        if (name == null) return true;
        String n = name.trim();
        if (n.isEmpty()) return true;
        // 形如 x.y 的纯 ASCII 标识、且没有中文/空格 → 当成本地化键
        return n.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");
    }

    /**
     * 找出 behavior_packs / resource_packs 里 **header.uuid** 等于给定值的目录。
     *
     * <p>不能 grep 整个 manifest：资源包的 dependencies 里会写着行为包的 uuid，
     * grep 会把「被依赖的另一个包」当成重复项删掉 —— 这正是“只导入了一个包”的根因。
     * 所以这里把 manifest 取回来用 JSON 解析，只比 header.uuid。
     */
    private List<String> dirsWithHeaderUuid(String uuid) {
        List<String> out = new ArrayList<>();
        StringBuilder cmd = new StringBuilder();
        for (String base : BEHAVIOR_DIRS) {
            cmd.append(scanScript(base, "@@BP"));
        }
        for (String base : RESOURCE_DIRS) {
            cmd.append(scanScript(base, "@@RP"));
        }
        cmd.append("true");
        String raw = "";
        try {
            raw = ShizukuShell.sh(cmd.toString());
        } catch (Throwable ignored) {
        }
        String dir = null;
        StringBuilder json = new StringBuilder();
        for (String line : raw.split("\n")) {
            if (line.startsWith("@@BP ") || line.startsWith("@@RP ")) {
                if (dir != null && headerUuidEquals(json.toString(), uuid)) out.add(dir);
                dir = line.substring(5).trim();
                int bar = dir.indexOf('|');
                if (bar >= 0) dir = dir.substring(0, bar);
                json.setLength(0);
            } else if (dir != null) {
                json.append(line).append('\n');
            }
        }
        if (dir != null && headerUuidEquals(json.toString(), uuid)) out.add(dir);
        return out;
    }

    private static boolean headerUuidEquals(String manifest, String uuid) {
        try {
            JSONObject m = new JSONObject(manifest);
            JSONObject header = m.optJSONObject("header");
            return header != null && uuid.equalsIgnoreCase(header.optString("uuid", ""));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 导入结果弹窗：成功几个、失败几个，失败的是哪个目录。 */
    private void showResultDialog(String text) {
        try {
            Dialog d = new Dialog(activity);
            d.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout wrap = new LinearLayout(activity);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
            LinearLayout panel = MinecraftUi.panel(activity, "导入结果");
            panel.addView(MinecraftUi.text(activity, text, 9.5f, MinecraftUi.PANEL_TEXT, false));
            Button ok = new MinecraftUi.McButton(activity, "好");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
            lp.topMargin = dp(8);
            panel.addView(ok, lp);
            ok.setOnClickListener(v -> d.dismiss());
            wrap.addView(panel);
            d.setContentView(wrap);
            d.show();
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(0x00000000));
                w.setLayout((int) (activity.getResources().getDisplayMetrics().widthPixels * 0.92f),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- 杂项

    private String sh(String cmd) {
        try {
            return ShizukuShell.sh(cmd);
        } catch (Throwable t) {
            return "";
        }
    }

    private void toast(String s) {
        UiKit.toast(activity, s);
    }

    private int dp(int v) {
        return UiKit.dp(activity, v);
    }
}
