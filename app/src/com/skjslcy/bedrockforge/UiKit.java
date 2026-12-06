package com.skjslcy.bedrockforge;

import android.content.Context;
import android.view.View;
import android.widget.Toast;

/**
 * 极小的界面工具：Toast 与 dp。
 *
 * <p>原来 10 个 View 类各写了一份 ``toast()``、15 个类各写了一份 ``dp()``，这里收成一处，
 * 以后统一改间距/提示时长只动这里。
 */
final class UiKit {

    private UiKit() {
    }

    /** 短提示（统一 LENGTH_SHORT）。 */
    static void toast(Context c, String msg) {
        if (c == null || msg == null) return;
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    /** 长提示（错误/警告用）。 */
    static void toastLong(Context c, String msg) {
        if (c == null || msg == null) return;
        Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
    }

    /** dp → px（四舍五入），与 MinecraftUi.dp 一致。 */
    static int dp(Context c, float v) {
        return MinecraftUi.dp(c, v);
    }

    /** 供匿名内部类用：把一个 View 切成指定高度，方便批量改。 */
    static int heightOf(View v) {
        return v == null ? 0 : v.getHeight();
    }
}
