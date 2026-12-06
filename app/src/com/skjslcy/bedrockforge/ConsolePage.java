package com.skjslcy.bedrockforge;

import android.graphics.Color;
import android.view.inputmethod.EditorInfo;
import android.widget.HorizontalScrollView;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 控制台页：终端视图 + 日志增量渲染 + 命令输入条。
 *
 * <p>从 MainActivity 整块搬出来的（只搬不改）。
 */
final class ConsolePage {

    static int logColor(String line) {
        return ThemeManager.mapTextColor(rawLogColor(line));
    }

    static int rawLogColor(String line) {
        String u = line.toUpperCase();
        if (u.contains("WARN]") || u.contains("WARNING")) return 0xFFFFD166;
        if (u.contains("ERROR]") || u.contains("FATAL]") || u.contains("SEVERE]")) return 0xFFFF6B6B;
        if (u.contains("DEBUG]")) return 0xFF79C0FF;
        if (u.contains("INFO]")) return 0xFF7EE787;
        if (line.startsWith("at ") || line.startsWith("\tat ") || u.contains("CAUSED BY:")) return 0xFF9A9A9A;
        if (line.startsWith("#")) return 0xFF5BC236;
        if (u.contains("LOADING")) return 0xFF79C0FF;
        if (u.contains("SERVER STARTED")) return 0xFF7EE787;
        if (u.contains("ERROR") || u.contains("EXCEPTION") || u.contains("FAILED")) return 0xFFFF6B6B;
        return 0xFFD0D0D0;
    }

    private final MainActivity a;

    ConsolePage(MainActivity a) {
        this.a = a;
    }

    View buildConsole() {
        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(a);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = MinecraftUi.text(a, "控制台", 18, Color.WHITE, true);
        title.setShadowLayer(a.dp(2), a.dp(2), 0, 0xFF1A1A1A);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button termBtn = new MinecraftUi.McButton(a, "终端");
        LinearLayout.LayoutParams termLp = new LinearLayout.LayoutParams(a.dp(78), a.dp(40));
        termLp.rightMargin = a.dp(5);
        header.addView(termBtn, termLp);
        termBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.showTerminalDialog(); }
        });

        Button logBtn = new MinecraftUi.McButton(a, "日志");
        header.addView(logBtn, new LinearLayout.LayoutParams(a.dp(78), a.dp(40)));
        logBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.showLogDialog(); }
        });
        page.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout frame = MinecraftUi.panel(a, null);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        flp.topMargin = a.dp(8);
        page.addView(frame, flp);

        LinearLayout terminal = new LinearLayout(a);
        terminal.setOrientation(LinearLayout.VERTICAL);
        terminal.setBackground(MinecraftUi.terminalDrawable(a));
        terminal.setPadding(a.dp(8), a.dp(6), a.dp(8), a.dp(8));
        frame.addView(terminal, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout legend = new LinearLayout(a);
        legend.setOrientation(LinearLayout.HORIZONTAL);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        a.addLegend(legend, "INFO", MinecraftUi.MINIMAL ? MinecraftUi.GREEN : 0xFF7EE787);
        a.addLegend(legend, "WARN", MinecraftUi.MINIMAL ? MinecraftUi.AMBER : 0xFFFFD166);
        a.addLegend(legend, "ERROR", MinecraftUi.MINIMAL ? MinecraftUi.RED : 0xFFFF6B6B);
        a.addLegend(legend, "DEBUG", MinecraftUi.MINIMAL ? MinecraftUi.ACCENT : 0xFF79C0FF);
        terminal.addView(legend, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        a.consoleScroll = new ScrollView(a);
        a.consoleScroll.setFillViewport(true);
        a.consoleScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int sx, int sy, int ox, int oy) {
                if (!a.consoleRestoring) a.consoleUserScrollY = sy;
            }
        });

        a.consoleText = MinecraftUi.text(a, "等待服务端日志…", 9.5f, 0xFFD0D0D0, false);
        a.consoleText.setTypeface(Typeface.MONOSPACE);
        a.consoleText.setTextIsSelectable(true);
        a.consoleText.setLineSpacing(a.dp(2), 1f);
        a.consoleScroll.addView(a.consoleText, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        terminal.addView(a.consoleScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView symbolLabel = MinecraftUi.text(a, "快捷符号", 10, Color.WHITE, true);
        symbolLabel.setShadowLayer(a.dp(1.5f), a.dp(1.5f), 0, 0xFF1A1A1A);
        symbolLabel.setPadding(0, a.dp(8), 0, a.dp(4));
        page.addView(symbolLabel);

        LinearLayout symbolFrame = MinecraftUi.panel(a, null);
        symbolFrame.setPadding(a.dp(6), a.dp(5), a.dp(6), a.dp(5));
        page.addView(symbolFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        HorizontalScrollView symbolScroll = new HorizontalScrollView(a);
        symbolScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout symbolRow = new LinearLayout(a);
        symbolRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] symbols = {"/", "~", "^", "@", ":", "\"", "[", "]", "{", "}", "<", ">", "!", "?", "=", ",", "."};
        for (final String symbol : symbols) {
            Button b = new MinecraftUi.McButton(a, symbol);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(a.dp(42), a.dp(40));
            blp.setMargins(a.dp(2), 0, a.dp(2), 0);
            symbolRow.addView(b, blp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { a.insertSymbol(symbol); }
            });
        }
        symbolScroll.addView(symbolRow, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        symbolFrame.addView(symbolScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout inputRow = new LinearLayout(a);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams irlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        irlp.topMargin = a.dp(6);
        page.addView(inputRow, irlp);

        a.consoleInput = new EditText(a);
        a.consoleInput.setSingleLine(true);
        a.consoleInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        a.consoleInput.setTextColor(MinecraftUi.MINIMAL ? MinecraftUi.PANEL_TEXT : 0xFFB8FFB0);
        a.consoleInput.setHintTextColor(MinecraftUi.MINIMAL ? MinecraftUi.PANEL_MUTED : 0xFF6A8A6A);
        a.consoleInput.setHint(I18n.t("输入命令，如 list"));
        a.consoleInput.setTypeface(Typeface.MONOSPACE);
        a.consoleInput.setBackground(MinecraftUi.terminalDrawable(a));
        a.consoleInput.setPadding(a.dp(9), a.dp(8), a.dp(9), a.dp(8));
        a.consoleInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        inputRow.addView(a.consoleInput, new LinearLayout.LayoutParams(0, a.dp(42), 1f));

        Button send = new MinecraftUi.McButton(a, "发送");
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(a.dp(70), a.dp(42));
        slp.leftMargin = a.dp(7);
        inputRow.addView(send, slp);
        send.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.sendCommand(); }
        });
        a.consoleInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    a.sendCommand();
                    return true;
                }
                return false;
            }
        });

        return page;
    }

    void updateLogs() {
        if (a.consoleText == null) return;
        String[] logs = ServerManager.get().getLogs();
        long now = System.currentTimeMillis();
        if (now - a.lastLogUpdateMs < 200) return;

        // 日志被裁剪/重启：整段重建一次
        if (logs.length < a.consoleRenderedCount) {
            a.lastLogUpdateMs = now;
            a.consoleRenderedCount = 0;
            a.consoleText.setText(I18n.t("等待服务端日志…"));
        }
        if (logs.length <= a.consoleRenderedCount) return;

        a.lastLogUpdateMs = now;
        boolean stick = isConsoleNearBottom();
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int[] listRemain = {-1};
        for (int i = a.consoleRenderedCount; i < logs.length; i++) {
            String line = logs[i];
            int onlineCnt = ListOutput.parseOnlineCount(line);
            if (onlineCnt >= 0) {
                listRemain[0] = onlineCnt;
                continue;
            }
            if (ListOutput.isNameLine(line, listRemain)) continue;
            if (isGametimeNoise(line) && logColor(line) != MinecraftUi.RED) continue;
            if (isAutomationNoise(line)) continue;
            int st = sb.length();
            sb.append(line).append('\n');
            sb.setSpan(new ForegroundColorSpan(
                    ThemeManager.mapTextColor(logColor(line))), st, sb.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        a.consoleRenderedCount = logs.length;
        if (sb.length() == 0) return;
        // 追加而不是整体 setText：追加不会重置 ScrollView 的滚动位置，
        // 彻底消除“回弹顶部 / 抽搐”的观感。
        a.consoleText.append(sb);
        if (stick && a.consoleScroll != null) {
            a.consoleScroll.post(new Runnable() {
                @Override public void run() {
                    a.consoleScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    private boolean isConsoleNearBottom() {
        if (a.consoleScroll == null) return true;
        View child = a.consoleScroll.getChildAt(0);
        if (child == null) return true;
        int diff = child.getBottom() - (a.consoleScroll.getHeight() + a.consoleScroll.getScrollY());
        return diff <= a.dp(48);
    }

    private boolean isGametimeNoise(String line) {
        String t = line == null ? "" : line;
        return t.contains("time query gametime") || t.contains("Gametime is")
                || t.contains("players online:") || t.trim().equals("> list");
    }

    private boolean isAutomationNoise(String line) {
        String t = line == null ? "" : line.trim();
        if (t.startsWith("> kick ") || t.equals("> list")
                || t.startsWith("> time query gametime")) return true;
        if (t.contains("No targets matched selector")) return true;
        if (t.startsWith("Could not find player")) return true;
        return false;
    }
}
