package com.skjslcy.bedrockforge;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * 封禁时长与解封时间的纯计算（不依赖 Android，可主机单测）。
 *
 * <p>解封时间存绝对时间戳（epoch ms），所以服务端 / 应用关闭（包括后台被杀）后
 * 再次打开时仍然能按真实时间判断是否已过期，不依赖进程一直在跑。
 */
final class BanTime {

    private BanTime() {
    }

    /**
     * 按设备本地日历把「年 / 月 / 日 / 小时 / 分钟 / 秒」累加到基准时间上。
     * 年和月按日历进位（1 月 31 日 + 1 个月 → 2 月最后一天），不是固定 30 天。
     */
    static long unbanAt(long baseMillis, int years, int months, int days,
                        int hours, int minutes, int seconds) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(baseMillis);
        cal.set(Calendar.MILLISECOND, 0);
        cal.add(Calendar.YEAR, years);
        cal.add(Calendar.MONTH, months);
        cal.add(Calendar.DAY_OF_MONTH, days);
        cal.add(Calendar.HOUR_OF_DAY, hours);
        cal.add(Calendar.MINUTE, minutes);
        cal.add(Calendar.SECOND, seconds);
        return cal.getTimeInMillis();
    }

    static boolean expired(long unbanAt, long now) {
        return unbanAt > 0L && now >= unbanAt;
    }

    static String formatTime(long ts) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                .format(new Date(ts));
    }
}
