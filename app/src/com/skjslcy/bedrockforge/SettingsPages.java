package com.skjslcy.bedrockforge;

import android.os.Build;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.Window;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 设置 → 关于 / 屏幕常亮 / 语言 / 主题（含主题选择对话框）。
 *
 * <p>从 MainActivity 整块搬出来的（只搬不改）。
 */
final class SettingsPages {

    private final MainActivity a;

    SettingsPages(MainActivity a) {
        this.a = a;
    }

    View buildAboutPage() {
        ScrollView sv = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(a.dp(2), 0, a.dp(2), 0);

        LinearLayout head = MinecraftUi.panel(a, null);
        head.addView(MinecraftUi.text(a, I18n.t("基岩工坊"), 24, MinecraftUi.PANEL_TEXT, true));
        head.addView(MinecraftUi.text(a, "BEDROCK FORGE", 9,
                MinecraftUi.PANEL_MUTED, true));
        String ver = "0.1";
        String code = "1";
        String updated = "--";
        try {
            android.content.pm.PackageInfo pi = a.getPackageManager()
                    .getPackageInfo(a.getPackageName(), 0);
            ver = pi.versionName == null ? "0.1" : pi.versionName;
            code = String.valueOf(pi.versionCode);
            updated = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",
                    java.util.Locale.CHINA).format(new java.util.Date(pi.lastUpdateTime));
        } catch (Throwable ignored) {
        }
        final String fVer = ver;
        final String fCode = code;
        head.addView(MinecraftUi.text(a,
                I18n.t("手机上的 Minecraft 基岩版服务端管理工具。\n")
                        + I18n.t("支持运行环境、服务端、世界与玩家数据、备份、addons 与 AI 助手。\n")
                        + I18n.t("软件完全免费。"), 9, MinecraftUi.PANEL_TEXT, false));
        col.addView(head);

        LinearLayout version = MinecraftUi.panel(a, "版本信息");
        a.addAboutRow(version, I18n.t("应用版本"), ver + I18n.t("（") + code + I18n.t("）"));
        a.addAboutRow(version, I18n.t("安装/更新时间"), updated);
        a.addAboutRow(version, I18n.t("包名"), a.getPackageName());
        col.addView(version);

        LinearLayout links = MinecraftUi.panel(a, "快捷入口");
        Button ua = new MinecraftUi.McButton(a, "用户协议");
        links.addView(ua, a.dialogBtnLp(0));
        ua.setOnClickListener(v -> AgreementDialog.show(a, false, null));
        Button license = new MinecraftUi.McButton(a, "开源许可证");
        links.addView(license, a.dialogBtnLp(6));
        license.setOnClickListener(v -> AboutDialog.showLicense(a));
        addLink(links, I18n.t("项目仓库"), "https://github.com/SKJSLCY/bedrock-forge");
        addLink(links, I18n.t("反馈问题"), "https://github.com/SKJSLCY/bedrock-forge/issues");
        addLink(links, I18n.t("QQ 交流群"), "https://qun.qq.com/universal-share/share?ac=1&authKey=aXbbDrFrIwkpxJWFhcclaTZyZFjQDRq%2FQDR0P3gUHSRNAbsG3aD9lb1CbRCc9yGq&busi_data=eyJncm91cENvZGUiOiIxMTI4OTM1NzE5IiwidG9rZW4iOiIveC9SQ3dvNXV1ZUFMNE5wbVFDYnJYSTkxenNoWjk0cy9VNGtxRUdhb3pFU2VZUEptRzJYWHZ3UGZPbGR1TWUvIiwidWluIjoiMTc5NDE5NjkxMCJ9&data=yGAGNaWN2jy6ZnJloDPda8gfQmSA1EsYMxjwmfDp3-KHEv5LlI0GSpgBilPvAARl0bzOz30CQcG-4XWs6yapRw&svctype=4&tempid=h5_group_info");
        addLink(links, I18n.t("赞助作者"), "https://afdian.com/a/SKJSLCY");
        col.addView(links);

        final LinearLayout env = MinecraftUi.panel(a, "环境信息");
        String shz;
        try {
            shz = !ShizukuGate.isRunning() ? I18n.t("未运行")
                    : (ShizukuGate.isAuthorized() ? I18n.t("已授权") : I18n.t("待授权"));
        } catch (Throwable t2) {
            shz = I18n.t("未知");
        }
        final String fShz = shz;
        a.addAboutRow(env, "Android", Build.VERSION.RELEASE + I18n.t("（API ")
                + Build.VERSION.SDK_INT + I18n.t("）"));
        a.addAboutRow(env, I18n.t("设备"), (Build.MANUFACTURER + " " + Build.MODEL).trim());
        a.addAboutRow(env, "Shizuku", shz);
        a.addAboutRow(env, I18n.t("界面语言"), I18n.label());
        final TextView boxV = a.addAboutRow(env, "Box64", I18n.t("读取中…"));
        final TextView ubV = a.addAboutRow(env, "Ubuntu", I18n.t("读取中…"));
        final TextView bdsV = a.addAboutRow(env, I18n.t("服务端"), I18n.t("读取中…"));
        final TextView worldV = a.addAboutRow(env, I18n.t("世界"), I18n.t("读取中…"));
        Button copy = new MinecraftUi.McButton(a, "复制诊断信息");
        env.addView(copy, a.dialogBtnLp(8));
        copy.setOnClickListener(v -> {
            String text = I18n.t("基岩工坊 ") + fVer + I18n.t("（") + fCode + "）\n"
                    + I18n.t("包名：") + a.getPackageName() + "\n"
                    + I18n.t("Android：") + Build.VERSION.RELEASE + I18n.t("（API ")
                    + Build.VERSION.SDK_INT + I18n.t("）") + "\n"
                    + I18n.t("设备：") + (Build.MANUFACTURER + " " + Build.MODEL).trim() + "\n"
                    + "Shizuku：" + fShz + "\n"
                    + "Box64：" + boxV.getText() + "\n"
                    + "Ubuntu：" + ubV.getText() + "\n"
                    + I18n.t("服务端：") + bdsV.getText() + "\n"
                    + I18n.t("世界：") + worldV.getText();
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    a.getSystemService(a.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText(I18n.t("诊断信息"), text));
                a.toast(I18n.t("诊断信息已复制"));
            }
        });
        col.addView(env);

        new Thread(() -> {
            String box = I18n.t("未部署"), ubuntu = I18n.t("未部署"), bds = I18n.t("未部署"), world = I18n.t("未知");
            try {
                DeployManager.Status rt = DeployManager.detect(a, DeployManager.TYPE_RUNTIME);
                if (rt.installed) {
                    box = rt.box64 ? (rt.box64Version == null || rt.box64Version.isEmpty()
                            ? I18n.t("已编译") : rt.box64Version) : I18n.t("未编译");
                    ubuntu = rt.version == null || rt.version.isEmpty() ? I18n.t("未知") : rt.version;
                }
            } catch (Throwable ignored) {
            }
            try {
                DeployManager.Status srv = DeployManager.detect(a, DeployManager.TYPE_SERVER);
                if (srv.installed) bds = srv.version == null || srv.version.isEmpty() ? I18n.t("未知") : srv.version;
            } catch (Throwable ignored) {
            }
            try {
                String props = ShizukuShell.read(DeployManager.SERVER_DIR + "/server.properties");
                for (String line : props.split("\n")) {
                    if (line.startsWith("level-name=")) {
                        String w = line.substring("level-name=".length()).trim();
                        if (!w.isEmpty()) world = w;
                    }
                }
            } catch (Throwable ignored) {
            }
            final String fb = box, fu = ubuntu, fs = bds, fw = world;
            a.runOnUiThread(() -> {
                boxV.setText(fb);
                ubV.setText(fu);
                bdsV.setText(fs);
                worldV.setText(fw);
            });
        }, "about-env").start();

        LinearLayout help = MinecraftUi.panel(a, "帮助");
        Button faq = new MinecraftUi.McButton(a, "常见问题");
        help.addView(faq, a.dialogBtnLp(0));
        faq.setOnClickListener(v -> AboutDialog.showFaq(a));
        Button changelog = new MinecraftUi.McButton(a, "更新日志");
        help.addView(changelog, a.dialogBtnLp(6));
        changelog.setOnClickListener(v -> AboutDialog.showChangelog(a));
        col.addView(help);

        LinearLayout compat = MinecraftUi.panel(a, "兼容性说明");
        compat.addView(MinecraftUi.text(a,
                I18n.t("· Android 8.0（API 26）及以上\n")
                        + I18n.t("· arm64 设备（不支持 32 位 / x86 模拟器）\n")
                        + I18n.t("· 需要 Shizuku（shell 权限）\n")
                        + I18n.t("· 至少 4 GB 可用存储，建议 6 GB 以上内存\n")
                        + I18n.t("· 玩家数据编辑依赖 LevelDB 格式\n")
                        + I18n.t("· 不提供公网中继、账号系统或服务器托管\n")
                        + I18n.t("· 修改数据、回滚备份前必须停止服务端"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        col.addView(compat);

        LinearLayout credits = MinecraftUi.panel(a, "贡献者名单");
        credits.addView(MinecraftUi.text(a,
                I18n.t("开发者：SKJSLCY\n")
                        + I18n.t("制作方式：由 AI 制作\n")
                        + I18n.t("数据与接口：MCAPKS、Mojang 官方 BDS 下载\n")
                        + I18n.t("开源组件：Box64、proot、Ubuntu Base、Shizuku、AOSP\n")
                        + I18n.t("界面素材：自制像素纹理与图标\n")
                        + I18n.t("测试与反馈：SKJSLCY"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        col.addView(credits);

        LinearLayout thanks = MinecraftUi.panel(a, "致谢");
        thanks.addView(MinecraftUi.text(a,
                I18n.t("感谢 Box64、proot、Ubuntu Base、Termux、Shizuku、AOSP，\n")
                        + I18n.t("MCAPKS 提供历史版本列表接口，\n")
                        + I18n.t("清华大学 TUNA 镜像提供 rootfs 下载，\n")
                        + I18n.t("以及所有提交反馈与测试的用户。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        col.addView(thanks);

        LinearLayout notice = MinecraftUi.panel(a, "非官方声明");
        notice.addView(MinecraftUi.text(a,
                I18n.t("本软件由 AI 制作。\n")
                        + I18n.t("本软件为非官方工具，与 Mojang Studios、Microsoft 及其关联公司无隶属、授权或合作关系。\n")
                        + I18n.t("Minecraft、Minecraft Bedrock Edition 及相关商标归其权利人所有。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        col.addView(notice);

        sv.addView(col);
        return sv;
    }

    void addLink(LinearLayout panel, String label, final String url) {
        Button b = new MinecraftUi.McButton(a, label);
        panel.addView(b, a.dialogBtnLp(5));
        b.setOnClickListener(v -> {
            try {
                a.startActivity(new android.content.Intent(
                        android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)));
            } catch (Throwable t) {
                a.toast(I18n.t("无法打开链接"));
            }
        });
    }

    View buildScreenOnPage() {
        ScrollView sv = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(a.dp(2), 0, a.dp(2), 0);
        LinearLayout panel = MinecraftUi.panel(a, null);
        col.addView(panel);
        panel.addView(MinecraftUi.text(a,
                I18n.t("保持屏幕不熄灭，避免部署或开服时锁屏中断。"), 9,
                MinecraftUi.PANEL_MUTED, false));
        panel.addView(MinecraftUi.text(a, I18n.t("风险提示"), 10,
                MinecraftUi.RED, true));
        LinearLayout warn = MinecraftUi.slot(a);
        warn.addView(MinecraftUi.text(a,
                I18n.t("· OLED 屏幕长时间停留在一个画面中屏幕可能会出现烧屏现象。\n")
                        + I18n.t("· 屏幕长时间开启可能会对屏幕造成不可逆的损伤和老化。"),
                8.5f, MinecraftUi.PANEL_TEXT, false));
        panel.addView(warn, a.dialogBtnLp(4));
        final int cur = ScreenOnManager.mode(a);
        int[] modes = {ScreenOnManager.OFF, ScreenOnManager.WHILE_SERVER, ScreenOnManager.ALWAYS};
        for (int m : modes) {
            Button b = new MinecraftUi.McButton(a, ScreenOnManager.label(m));
            b.setSelected(m == cur);
            panel.addView(b, a.dialogBtnLp(6));
            b.setOnClickListener(v -> {
                ScreenOnManager.setMode(a, m);
                ScreenOnManager.apply(a);
                a.showSettingsSubPage(I18n.t("屏幕常亮"), a.buildScreenOnPage());
            });
        }
        sv.addView(col);
        return sv;
    }

    View buildLanguagePage() {
        ScrollView sv = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(a.dp(2), 0, a.dp(2), 0);
        LinearLayout panel = MinecraftUi.panel(a, null);
        col.addView(panel);
        panel.addView(MinecraftUi.text(a,
                I18n.t("选择界面语言，切换后立即生效。"), 9,
                MinecraftUi.PANEL_MUTED, false));

        final String cur = I18n.lang(a);
        // 保持原有纵向布局，只把“当前语言”换成苔石选中态（绿色 + 下划线）
        for (String[] l : I18n.LANGUAGES) {
            boolean active = l[0].equals(cur);
            Button b = new MinecraftUi.McButton(a, l[1]);
            b.setText(l[1]);          // 语言名按本语言书写，不参与翻译
            b.setSelected(active);
            panel.addView(b, a.dialogBtnLp(6));
            b.setOnClickListener(v -> {
                if (!l[0].equals(I18n.lang(a))) a.confirmLanguage(l[0], l[1]);
            });
        }
        panel.addView(MinecraftUi.text(a,
                I18n.t("界面语言只影响应用内文字，服务端日志与控制台输出保持原样。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        sv.addView(col);
        return sv;
    }

    View buildThemePage() {
        ScrollView sv = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(a.dp(2), 0, a.dp(2), 0);
        LinearLayout panel = MinecraftUi.panel(a, null);
        col.addView(panel);

        final String oldStyle = ThemeManager.style(a);
        final String oldMode = ThemeManager.mode(a);
        final String[] sel = {oldStyle, oldMode};

        panel.addView(MinecraftUi.text(a, I18n.t("风格"), 9, MinecraftUi.PANEL_MUTED, true));
        final Button classic = new MinecraftUi.McButton(a, "经典风格");
        panel.addView(classic, a.dialogBtnLp(0));
        final Button minimal = new MinecraftUi.McButton(a, "简约风格");
        panel.addView(minimal, a.dialogBtnLp(6));
        final Button ore = new MinecraftUi.McButton(a, "苔石风格");
        panel.addView(ore, a.dialogBtnLp(6));
        final Button liquid = new MinecraftUi.McButton(a, "液态玻璃");
        panel.addView(liquid, a.dialogBtnLp(6));

        final TextView modeLabel = MinecraftUi.text(a, "简约风格明暗", 9,
                MinecraftUi.PANEL_MUTED, true);
        panel.addView(modeLabel);
        final Button light = new MinecraftUi.McButton(a, "浅色模式");
        panel.addView(light, a.dialogBtnLp(0));
        final Button dark = new MinecraftUi.McButton(a, "深色模式");
        panel.addView(dark, a.dialogBtnLp(6));

        final LinearLayout wallBox = new LinearLayout(a);
        wallBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = a.dp(12);
        panel.addView(wallBox, wlp);
        wallBox.addView(MinecraftUi.text(a, I18n.t("液态玻璃壁纸"), 9,
                MinecraftUi.PANEL_MUTED, true));
        final TextView wallStatus = MinecraftUi.text(a, "", 8.5f,
                MinecraftUi.PANEL_TEXT, false);
        wallStatus.setPadding(0, a.dp(4), 0, a.dp(6));
        wallBox.addView(wallStatus);
        Button changeWall = new MinecraftUi.McButton(a, "导入 / 更换壁纸");
        wallBox.addView(changeWall, a.dialogBtnLp(0));
        changeWall.setOnClickListener(v -> {
            a.wallpaperForApply = false;
            a.pendingStyle = sel[0];
            a.pendingMode = sel[1];
            a.pickWallpaper();
        });
        a.themeWallpaperStatus = wallStatus;

        final Runnable refreshWall = () -> {
            boolean liq = ThemeManager.LIQUID.equals(sel[0]);
            wallBox.setVisibility(liq ? View.VISIBLE : View.GONE);
            int mv = ThemeManager.MINIMAL.equals(sel[0]) ? View.VISIBLE : View.GONE;
            modeLabel.setVisibility(mv);
            light.setVisibility(mv);
            dark.setVisibility(mv);
            wallStatus.setText(a.pendingWallpaperUri != null
                    ? I18n.t("待应用：已选择新壁纸（点击应用主题后重启生效）")
                    : (LiquidWallpaper.has(a)
                    ? I18n.t("当前壁纸已导入") : I18n.t("未导入壁纸，应用液态玻璃前必须导入")));
        };

        final Runnable refresh = () -> {
            // 三态：未选中 = 浅灰；选中 = 绿色 + 白色下划线；按下 = 凹陷
            classic.setText(I18n.t("经典风格"));
            minimal.setText(I18n.t("简约风格"));
            ore.setText(I18n.t("苔石风格"));
            liquid.setText(I18n.t("玻璃风格"));
            light.setText(I18n.t("浅色模式"));
            dark.setText(I18n.t("深色模式"));
            classic.setSelected(ThemeManager.CLASSIC.equals(sel[0]));
            minimal.setSelected(ThemeManager.MINIMAL.equals(sel[0]));
            ore.setSelected(ThemeManager.ORE.equals(sel[0]));
            liquid.setSelected(ThemeManager.LIQUID.equals(sel[0]));
            light.setSelected(ThemeManager.MODE_LIGHT.equals(sel[1]));
            dark.setSelected(ThemeManager.MODE_DARK.equals(sel[1]));
            refreshWall.run();
        };
        refresh.run();
        classic.setOnClickListener(v -> { sel[0] = ThemeManager.CLASSIC; refresh.run(); });
        minimal.setOnClickListener(v -> { sel[0] = ThemeManager.MINIMAL; refresh.run(); });
        ore.setOnClickListener(v -> { sel[0] = ThemeManager.ORE; refresh.run(); });
        liquid.setOnClickListener(v -> { sel[0] = ThemeManager.LIQUID; refresh.run(); });
        light.setOnClickListener(v -> { sel[1] = ThemeManager.MODE_LIGHT; refresh.run(); });
        dark.setOnClickListener(v -> { sel[1] = ThemeManager.MODE_DARK; refresh.run(); });

        Button apply = new MinecraftUi.McButton(a, "应用主题");
        panel.addView(apply, a.dialogBtnLp(12));
        apply.setOnClickListener(v -> {
            boolean same = sel[0].equals(oldStyle) && sel[1].equals(oldMode)
                    && a.pendingWallpaperUri == null;
            if (same) {
                a.toast(I18n.t("当前已是该主题"));
                return;
            }
            if (ThemeManager.LIQUID.equals(sel[0])
                    && a.pendingWallpaperUri == null
                    && !LiquidWallpaper.has(a)) {
                a.wallpaperForApply = true;
                a.pendingStyle = sel[0];
                a.pendingMode = sel[1];
                a.pickWallpaper();
                return;
            }
            if (!ThemeManager.LIQUID.equals(sel[0])) a.pendingWallpaperUri = null;
            a.showRestartPrompt(sel[0], sel[1], () -> {
                sel[0] = oldStyle;
                sel[1] = oldMode;
                a.pendingWallpaperUri = null;
                refresh.run();
            });
        });

        sv.addView(col);
        return sv;
    }

    void showThemeDialog() {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14));
        LinearLayout panel = MinecraftUi.panel(a, "主题");
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final String oldStyle = ThemeManager.style(a);
        final String oldMode = ThemeManager.mode(a);
        final String[] sel = {oldStyle, oldMode};

        TextView styleLabel = MinecraftUi.text(a, "风格", 9, MinecraftUi.PANEL_MUTED, true);
        styleLabel.setPadding(0, a.dp(2), 0, a.dp(4));
        panel.addView(styleLabel);
        Button classic = new MinecraftUi.McButton(a, "经典风格");
        panel.addView(classic, a.dialogBtnLp(0));
        Button minimal = new MinecraftUi.McButton(a, "简约风格");
        panel.addView(minimal, a.dialogBtnLp(6));
        Button ore = new MinecraftUi.McButton(a, "苔石风格");
        panel.addView(ore, a.dialogBtnLp(6));
        Button liquid = new MinecraftUi.McButton(a, "液态玻璃");
        panel.addView(liquid, a.dialogBtnLp(6));

        TextView modeLabel = MinecraftUi.text(a, "简约风格明暗", 9,
                MinecraftUi.PANEL_MUTED, true);
        modeLabel.setPadding(0, a.dp(12), 0, a.dp(4));
        panel.addView(modeLabel);
        Button light = new MinecraftUi.McButton(a, "浅色模式");
        panel.addView(light, a.dialogBtnLp(0));
        Button dark = new MinecraftUi.McButton(a, "深色模式");
        panel.addView(dark, a.dialogBtnLp(6));

        final TextView summary = MinecraftUi.text(a, "", 8.5f,
                MinecraftUi.PANEL_MUTED, false);
        summary.setPadding(0, a.dp(10), 0, 0);
        panel.addView(summary);

        final Runnable refresh = () -> {
            // 三态：未选中 = 浅灰；选中 = 绿色 + 白色下划线；按下 = 凹陷
            classic.setText(I18n.t("经典风格"));
            minimal.setText(I18n.t("简约风格"));
            ore.setText(I18n.t("苔石风格"));
            liquid.setText(I18n.t("玻璃风格"));
            light.setText(I18n.t("浅色模式"));
            dark.setText(I18n.t("深色模式"));
            classic.setSelected(ThemeManager.CLASSIC.equals(sel[0]));
            minimal.setSelected(ThemeManager.MINIMAL.equals(sel[0]));
            ore.setSelected(ThemeManager.ORE.equals(sel[0]));
            liquid.setSelected(ThemeManager.LIQUID.equals(sel[0]));
            light.setSelected(ThemeManager.MODE_LIGHT.equals(sel[1]));
            dark.setSelected(ThemeManager.MODE_DARK.equals(sel[1]));
            boolean minimalSel = ThemeManager.MINIMAL.equals(sel[0]);
            boolean lightDarkApplies = minimalSel;
            light.setEnabled(lightDarkApplies);
            dark.setEnabled(lightDarkApplies);
            light.setAlpha(lightDarkApplies ? 1f : 0.5f);
            dark.setAlpha(lightDarkApplies ? 1f : 0.5f);
            String modeText = ThemeManager.MODE_DARK.equals(sel[1]) ? I18n.t("深色模式") : I18n.t("浅色模式");
            if (ThemeManager.LIQUID.equals(sel[0])) {
                summary.setText(I18n.t("重启后使用：玻璃风格 · 需先导入壁纸"));
            } else if (ThemeManager.ORE.equals(sel[0])) {
                summary.setText(I18n.t("重启后使用：苔石风格 · 标准外观（不支持明暗模式）"));
            } else if (minimalSel) {
                summary.setText(I18n.t("重启后使用：简约风格 · ") + modeText);
            } else {
                summary.setText(I18n.t("重启后使用：经典风格"));
            }
        };
        refresh.run();

        classic.setOnClickListener(v -> { sel[0] = ThemeManager.CLASSIC; refresh.run(); });
        minimal.setOnClickListener(v -> { sel[0] = ThemeManager.MINIMAL; refresh.run(); });
        ore.setOnClickListener(v -> { sel[0] = ThemeManager.ORE; refresh.run(); });
        liquid.setOnClickListener(v -> { sel[0] = ThemeManager.LIQUID; refresh.run(); });
        light.setOnClickListener(v -> { sel[1] = ThemeManager.MODE_LIGHT; refresh.run(); });
        dark.setOnClickListener(v -> { sel[1] = ThemeManager.MODE_DARK; refresh.run(); });

        Button apply = new MinecraftUi.McButton(a, "应用主题");
        panel.addView(apply, a.dialogBtnLp(12));
        apply.setOnClickListener(v -> {
            if (sel[0].equals(oldStyle) && sel[1].equals(oldMode)) {
                a.toast(I18n.t("当前已是该主题"));
                return;
            }
            d.dismiss();
            a.showRestartPrompt(sel[0], sel[1]);
        });

        Button close = new MinecraftUi.McButton(a, "关闭");
        wrap.addView(close, a.dialogBtnLp(8));
        close.setOnClickListener(v -> d.dismiss());

        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
