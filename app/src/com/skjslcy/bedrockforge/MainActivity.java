package com.skjslcy.bedrockforge;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity implements DeploySectionView.Host {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private static final int REQ_PICK_FILE = 200;
    private DeploySectionView.PickCallback pendingPick;
    private int pendingPickType = -1;
    private PermissionView activePermissionView;

    private FrameLayout content;
    private Runnable splashFinish;
    private boolean agreementFlowStarted;
    private long splashStart;
    private final View[] pages = new View[4];
    private final LinearLayout[] navSlots = new LinearLayout[4];
    private final MinecraftUi.PixelIconView[] navIcons = new MinecraftUi.PixelIconView[4];
    private final TextView[] navLabels = new TextView[4];

    private View managePage;
    private FrameLayout manageHost;
    private View settingsPage;
    private FrameLayout settingsHost;
    private TextView settingsTitle;
    private LinearLayout homeCol;
    private LinearLayout homeDeployGuide;
    private TextView homeGuideText;
    private Button homeGuideRuntimeBtn;
    private Button homeGuideServerBtn;
    private int lastDeployVersion = 0;    private View manageList;
    private TextView manageTitle;
    private boolean manageSectionOpen = false;
    private final Button[] manageButtons = new Button[9];
    private volatile boolean canRuntime = false;
    private volatile boolean canServer = false;

    private volatile boolean gatingLoaded = false;

    private static final String[] MANAGE_LABELS = {
            "服务端", "运行环境", "服务器设置", "addons管理",
            "存档管理", "玩家管理", "备份"
    };
    private static final String[] MANAGE_DESCS = {
            "查看服务端运行状态、版本与进程",
            "查看 Box64、rootfs、BDS 与 Shizuku 环境状态",
            "汉化修改 server.properties 配置",
            "管理行为包与资源包",
            "导入、导出和切换世界存档",
            "玩家列表、白名单与权限",
            "一键备份与恢复世界"
    };

    private View lampDot;
    private TextView oreTitle;
    private TextView oreBack;
    /** 直接切到「玩家管理」分区（守护系统返回用，绕过准入判定）。 */
    private void backToPlayerSection() {
        subPageBack = null;
        if (settingsPage != null) settingsPage.setVisibility(View.GONE);
        for (View pg : pages) if (pg != null) pg.setVisibility(View.GONE);
        if (managePage != null) managePage.setVisibility(View.VISIBLE);
        manageSectionOpen = true;
        if (manageTitle != null) manageTitle.setText(I18n.t("玩家管理"));
        if (oreBack != null) oreBack.setVisibility(View.VISIBLE);
        if (manageHost != null) {
            manageHost.removeAllViews();
            manageHost.addView(new PlayerSectionView(this), new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        setHotbarActive(0);
    }

    /** 设置类子页的返回目标；null 表示回设置首页。 */
    private Runnable subPageBack;
    private static final int REQ_WALLPAPER = 993;
    private String pendingStyle;
    private String pendingMode;
    private String pendingWallpaperUri;
    private boolean wallpaperForApply;
    private TextView themeWallpaperStatus;
    private TextView lampText;
    private TextView runStateValue;
    private TextView playersValue;
    private TextView serverTypeValue;
    private TextView serverVersionValue;
    private TextView gameVersionValue;
    private TextView ipValue;
    private TextView worldValue;
    private TextView onlineModeValue;
    private TextView uptimeValue;
    private String liveLevel = "";
    private String liveGameVersion = "";
    private int liveProtocol = 0;
    private TextView cpuValue;
    private TextView memValue;
    private TextView netValue;
    private TextView tpsValue;
    private MinecraftUi.SegmentBar cpuBar;
    private MinecraftUi.SegmentBar memBar;
    private MinecraftUi.SegmentBar tpsBar;
    private Button startBtn;
    private Button stopBtn;
    private Button restartBtn;
    private TextView shizukuNote;

    /** 经典主题的像素化切换覆盖层（只盖内容区）。 */
    private PixelSwap pixelSwap;
    /** 简约主题的圆形揭示覆盖层。 */
    private CircleReveal circleReveal;
    /** 简约主题底部栏的拉伸胶囊。 */
    private HotbarPillBar hotbarBar;
    /** 上一次显示的底栏页号，用来判断入场方向；-1 表示还没显示过。 */
    private int lastShownPage = -1;
    /** 苔石主题的覆盖擦拭覆盖层。 */
    private WipeSwap wipeSwap;
    /** 最近一次按下位置（窗口坐标），圆形揭示从点击处开始。 */
    private float lastDownX = -1f;
    private float lastDownY = -1f;
    private long lastDownAt = 0;

    private TextView consoleText;
    private EditText consoleInput;
    private ScrollView consoleScroll;
    private int lastLogCount = -1;
    /** 控制台用户滚动位置，用于 setText 后恢复（setText 会把 scrollY 归零）。 */
    private int consoleUserScrollY = 0;
    private boolean consoleRestoring = false;
    private String lastLogTail = "";
    private long lastLogUpdateMs = 0L;

    private LinearLayout chatMessages;
    private ScrollView chatScroll;
    private EditText aiInput;
    private final LinearLayout[] aiTabs = new LinearLayout[2];

    private TextView settingsShizuku;
    private TextView settingsEnv;
    private TextView settingsIp;

    private int currentPage = 0;
    private int port = 19134;
    private String worldName = "Nether62";
    private volatile boolean onlineMode = true;
    private boolean shizukuPermissionRequested;
    private volatile String lanIp = null;
    private volatile boolean serverReady = false;
    private long lastLogTailAt;
    private long lastListAt;
    private volatile boolean logTailBusy;
    private boolean lastServerRunning;
    private long lastFetch = 0L;
    private long nextTpsQuery = 0L;
    private long pendingTpsAt = 0L;
    private long lastGametimeTicks = -1L;
    private long lastGametimeAt = 0L;
    private int tps = 0;

    private long lastDeviceSampleAt = 0;
    private long lastPlayersProbeAt = 0;
    private long lastWhitelistSweepAt = 0;
    /** 守护系统专用执行器：保证踢人指令不被读档/网络任务阻塞。 */
    private final java.util.concurrent.ExecutorService guardExec =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    /** 已判定违规、等待玩家真正进入世界后再踢的名字。 */
    private final java.util.Set<String> pendingKick =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<String, Boolean>());

    /** 守护系统页内控件引用（用于原地刷新，避免整页重建）。 */
    private Button[] guardModeButtons;
    private LinearLayout guardListBox;
    private TextView guardListTitle;

    /** 控制台已渲染到的日志下标（增量追加用）。 */
    private int consoleRenderedCount = 0;
    /** 上次读到的 online-mode，供属性缓存命中时复用。 */
    private boolean lastCfgOnline = false;
    private long lastExternalCheckAt = 0;
    /** 本次启动时日志文件的字节位置：只解析这之后的行，避免读到上一轮的在线人数。 */
    private volatile long logStartOffset = -1;
    private long lastPropsAt = 0;

    private long fbAt = 0;
    private boolean fbReady = false;
    /** 上一次写进「玩家在线」的文本，值没变就不动 UI，避免闪烁。 */
    private String lastPlayersText = "";

    /**
     * 服务端就绪兜底：/v1/join 不可用（返回空体）时，用日志与运行时长判断，
     * 并从 "There are X/Y players online" 行解析在线人数。结果缓存 3 秒。
     */
    private boolean readyFallback(ServerManager m) {
        long now = System.currentTimeMillis();
        if (now - fbAt < 3000) return fbReady;
        fbAt = now;
        fbReady = false;
        // 外部遗留进程：应用重启后拿不到它的 stdout，直接按“运行中”处理
        if (m.isExternal()) {
            fbReady = true;
            return true;
        }
        String[] logs = m.getLogs();
        int from = Math.max(0, logs.length - 300);
        java.util.regex.Pattern p = java.util.regex.Pattern
                .compile("THERE ARE (\\d+)/(\\d+) PLAYERS ONLINE");
        for (int i = logs.length - 1; i >= from; i--) {
            String u = logs[i] == null ? "" : logs[i].toUpperCase(java.util.Locale.US);
            if (u.contains("SERVER STARTED")) fbReady = true;
            java.util.regex.Matcher mt = p.matcher(u);
            if (mt.find()) {
                fbReady = true;
                try {
                    m.seedCount(Integer.parseInt(mt.group(1)), Integer.parseInt(mt.group(2)));
                } catch (Throwable ignored) {
                }
                break;
            }
        }
        if (!fbReady) {
            long start = m.getStartTime();
            fbReady = start > 0 && now - start > 60000;
        }
        return fbReady;
    }

    /** /v1/join 失效时的在线人数兜底：每 5 秒读一次实例日志尾部。 */
    private void probePlayers(boolean running) {
        long now = System.currentTimeMillis();
        if (!running || now - lastPlayersProbeAt < 3000) return;
        lastPlayersProbeAt = now;
        io.execute(new Runnable() {
            @Override public void run() {
                String out;
                try {
                    String path = DeployManager.SERVER_DIR + "/Dedicated_Server.txt";
                    String range = logStartOffset > 0
                            ? ("tail -c +" + (logStartOffset + 1) + " | tail -c 262144") : "tail -n 300";
                    out = ShizukuShell.sh(range + " '" + path + "' 2>/dev/null");
                } catch (Throwable t) {
                    return;
                }
                if (out == null) return;
                java.util.regex.Matcher mt = java.util.regex.Pattern
                        .compile("There are (\\d+)/(\\d+) players online").matcher(out);
                int pl = -1, mx = -1;
                while (mt.find()) {
                    try {
                        pl = Integer.parseInt(mt.group(1));
                        mx = Integer.parseInt(mt.group(2));
                    } catch (Throwable ignored) {
                    }
                }
                if (pl < 0) return;
                ServerManager.get().seedCount(pl, mx);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        renderPlayers();
                    }
                });
            }
        });
    }

    private void markLogStart() {
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    String out = ShizukuShell.sh("stat -c %s '"
                            + DeployManager.SERVER_DIR + "/Dedicated_Server.txt' 2>/dev/null || echo 0");
                    logStartOffset = Long.parseLong(out.trim());
                } catch (Throwable t) {
                    logStartOffset = -1;
                }
            }
        });
    }

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            // 设备指标：IO 线程采样，2 秒一次，避免主线程每秒读 /proc
            if (now - lastDeviceSampleAt >= 1000) {
                lastDeviceSampleAt = now;
                io.execute(new Runnable() {
                    @Override public void run() {
                        DeviceMonitor.get().sample(MainActivity.this);
                    }
                });
            }
            sampleTps(now);
            updateState();
            probePlayers(ServerManager.get().isRunning());
            if (now - lastWhitelistSweepAt > 2000) {
                lastWhitelistSweepAt = now;
                if (AppWhitelist.mode(MainActivity.this) != AppWhitelist.OFF) sweepWhitelist();
            }
            if (now - lastExternalCheckAt > 5000) {
                lastExternalCheckAt = now;
                io.execute(new Runnable() {
                    @Override public void run() {
                        ServerManager.get().detectExternal();
                    }
                });
            }
            updateLogs();
            int deployVersion = DeployState.completionVersion();
            if (deployVersion != lastDeployVersion) {
                lastDeployVersion = deployVersion;
                refreshHomeDeployState();
                refreshManageGating();
            }
            if (now - lastFetch > 3000) {
                lastFetch = now;
                fetchStatus();
            }
            boolean nowRunning = ServerManager.get().isRunning();
            if (nowRunning != lastServerRunning) {
                ScreenOnManager.apply(MainActivity.this);
            }
            if (nowRunning && !lastServerRunning) {
                markLogStart();
                io.execute(new Runnable() {
                    @Override public void run() {
                        PlayerMapping.refreshBaseline(MainActivity.this);
                    }
                });
            }
            if (lastServerRunning && !nowRunning) {
                io.execute(new Runnable() {
                    @Override public void run() {
                        try {
                            ServerLogTail.tail(MainActivity.this);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
            lastServerRunning = nowRunning;
            final String bindName = PlayerTracker.pollPendingBind();
            if (bindName != null) {
                io.execute(new Runnable() {
                    @Override public void run() {
                        PlayerMapping.learn(MainActivity.this, bindName);
                    }
                });
            }
            if (now - lastListAt > 15000) {
                lastListAt = now;
                if (ServerManager.get().isRunning()) {
                    ServerManager.get().send("list");
                }
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.AppTheme);
        super.onCreate(savedInstanceState);
        I18n.init(this);
        ThemeManager.apply(this);
        if (!MinecraftUi.MINIMAL && !MinecraftUi.ORE && !MinecraftUi.LIQUID) {
            getWindow().setStatusBarColor(0xFF1A120B);
            getWindow().setNavigationBarColor(0xFF1A120B);
        }
        buildUi();
        if (savedInstanceState == null) showSplash();
        AppLog.add(I18n.t("App 启动"));
        ServerManager.get().setPlayerWatch(new ServerManager.PlayerWatch() {
            @Override public void onJoin(final String name) {
                // 只登记，不立刻踢：此时玩家还没进入世界，kick 会被服务端忽略
                if (!plausibleName(name)) return;
                if (AppWhitelist.mode(MainActivity.this) == AppWhitelist.OFF) return;
                if (AppWhitelist.isAllowed(MainActivity.this, name)) return;
                pendingKick.add(name);
                // 兜底：万一没收到 Spawned，隔几秒再试
                for (int delay : new int[]{2500, 5000}) {
                    handler.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (!pendingKick.contains(name)) return;
                            ServerManager.get().kick(name,
                                    AppWhitelist.kickReason(MainActivity.this, name));
                        }
                    }, delay);
                }
            }
            @Override public void onSpawn(final String name) {
                // 玩家已进入世界：这一刻踢出才真正生效
                if (!plausibleName(name)) return;
                if (AppWhitelist.mode(MainActivity.this) == AppWhitelist.OFF) return;
                if (AppWhitelist.isAllowed(MainActivity.this, name)) return;
                long t0 = System.currentTimeMillis();
                ServerManager.get().kick(name, AppWhitelist.kickReason(MainActivity.this, name));
                android.util.Log.i("BFJOIN", "spawn-kick " + name + " in "
                        + (System.currentTimeMillis() - t0) + "ms");
                pendingKick.remove(name);
                io.execute(new Runnable() {
                    @Override public void run() {
                        AppWhitelist.logKick(MainActivity.this, name);
                        AppLog.add(I18n.t("[白名单] 已拦截 ") + name);
                    }
                });
            }
            @Override public void onLeave(String name) { pendingKick.remove(name); }
        });
        loadConfig();
        requestNotificationPermission();
        showPage(0);
        handler.post(poll);
        if (savedInstanceState != null) {
            handler.postDelayed(new Runnable() {
                @Override public void run() { maybeShowAgreement(); }
            }, 400);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        io.shutdownNow();
        // 用户真正退出应用：优雅停服，避免世界数据未落盘
        if (isFinishing() && ServerManager.get().isRunning()) {
            final boolean wasRunning = ServerManager.get().isRunning();
            new Thread(new Runnable() {
                @Override public void run() {
                    ServerManager.get().stopAndWait(120);
                }
            }, "bds-exit-stop").start();
            toast(I18n.t("正在保存并停止服务端…"));
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (activePermissionView != null) activePermissionView.refresh();
        ScreenOnManager.apply(this);
        handler.removeCallbacks(poll);
        handler.post(poll);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(poll);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 992) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                toast(I18n.t("通知权限已允许"));
            } else {
                toast(I18n.t("通知未授权，正在打开系统设置"));
                if (!PermissionView.showNotificationSettings(this)) {
                    toast(I18n.t("无法打开通知设置，请手动进入系统设置"));
                }
            }
        }
        if (activePermissionView != null) activePermissionView.refresh();
    }

    @Override
    public void pickFile(final DeploySectionView.PickCallback callback) {
        pendingPick = callback;
        try {
            String title = manageTitle == null ? "" : manageTitle.getText().toString();
            pendingPickType = I18n.t("服务端").equals(title) ? DeployManager.TYPE_SERVER
                    : (I18n.t("运行环境").equals(title) ? DeployManager.TYPE_RUNTIME : -1);
        } catch (Throwable ignored) {
            pendingPickType = -1;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_PICK_FILE);
        } catch (Throwable t) {
            pendingPick = null;
            toast(I18n.t("无法打开文件选择器：") + t.getMessage());
            callback.onCancel();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_WALLPAPER) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                try {
                    getContentResolver().takePersistableUriPermission(data.getData(),
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Throwable ignored) {
                }
                pendingWallpaperUri = data.getData().toString();
                if (themeWallpaperStatus != null) {
                    themeWallpaperStatus.setText(I18n.t("待应用：已选择新壁纸（点击应用主题后重启生效）"));
                }
                wallpaperForApply = false;
                confirmWallpaperSwitch();
            }
            return;
        }
        if (requestCode == AiAssistantView.REQ_IMAGE || requestCode == AiAssistantView.REQ_FILE) {
            if (aiAssistantView != null) {
                aiAssistantView.onActivityResult(requestCode, resultCode, data);
            }
            return;
        }
        if (requestCode != REQ_PICK_FILE) return;
        final DeploySectionView.PickCallback cb = pendingPick;
        final int pickType = pendingPickType;
        pendingPick = null;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            if (cb != null) cb.onCancel();
            return;
        }
        final Uri uri = data.getData();
        // 不再把文件先拷进 App 缓存：直接把内容流交给各导入流程，一次 I/O 到位。
        String pickedName = displayName(uri);
        long pickedSize = -1;
        try {
            android.database.Cursor cur = getContentResolver()
                    .query(uri, new String[]{android.provider.OpenableColumns.SIZE}, null, null, null);
            if (cur != null) {
                if (cur.moveToFirst()) pickedSize = cur.getLong(0);
                cur.close();
            }
        } catch (Throwable ignored) {
        }
        lastPickedName = pickedName;
        final ImportSource src = ImportSource.ofUri(getContentResolver(), uri, pickedName, pickedSize);
        if (cb != null) {
            cb.onPicked(src);
        } else {
            io.execute(new Runnable() {
                @Override public void run() {
                    try {
                        final File file = src.materialize(MainActivity.this);
                        runOnUiThread(new Runnable() {
                            @Override public void run() { orphanImport(file, pickType); }
                        });
                    } catch (final Throwable e) {
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                toast(I18n.t("导入文件失败：") + e.getMessage());
                            }
                        });
                    }
                }
            });
        }
    }

    static volatile String lastPickedName = "";

    private void orphanImport(final File file, int type) {
        if (type != DeployManager.TYPE_SERVER) {
            toast(I18n.t("文件已复制，但页面状态丢失，请重新进入对应页面导入"));
            return;
        }
        String name = file.getName();
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d+\\.\\d+\\.\\d+(?:\\.\\d+)?)").matcher(name);
        if (m.find()) {
            startOrphanServerImport(file, m.group(1));
            return;
        }
        final android.widget.EditText input = new android.widget.EditText(this);
        MinecraftUi.styleInput(input);
        input.setHint("1.26.63.1");
        new android.app.AlertDialog.Builder(this)
                .setTitle(I18n.t("导入服务端版本"))
                .setMessage(I18n.t("文件名没有版本号，请输入完整版本号，例如 1.26.63.1"))
                .setView(input)
                .setPositiveButton(I18n.t("导入"), (d, w) -> {
                    String v = input.getText().toString().trim();
                    if (!v.matches("\\d+\\.\\d+\\.\\d+(\\.\\d+)?")) {
                        toast(I18n.t("版本号格式不正确"));
                        return;
                    }
                    startOrphanServerImport(file, v);
                })
                .setNegativeButton(I18n.t("取消"), null)
                .show();
    }

    private void startOrphanServerImport(final File file, final String version) {
        toast(I18n.t("开始导入服务端 ") + version);
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    DeployManager.installServer(MainActivity.this, file, I18n.t("设备导入"), version,
                            new DeployManager.Progress() {
                                @Override public void update(int percent, String message) {
                                }
                            });
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            toast(I18n.t("导入完成：") + version);
                            showManagePage();
                            openManageSection(0);
                        }
                    });
                } catch (final Throwable e) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            toast(I18n.t("导入失败：") + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private String displayName(Uri uri) {
        String name = null;
        try {
            Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                    null, null, null);
            if (c != null) {
                if (c.moveToFirst()) name = c.getString(0);
                c.close();
            }
        } catch (Throwable ignored) {
        }
        if (name == null || name.isEmpty()) name = "import.bin";
        return name;
    }

    @Override
    public void onBackPressed() {
        if (subPageBack != null) {
            Runnable r = subPageBack;
            subPageBack = null;
            r.run();
            return;
        }
        if (currentPage == 4) {
            if (manageSectionOpen) {
                switchPageBack(null, new Runnable() { @Override public void run() { showManageList(); } });
            } else {
                switchPageBack(null, new Runnable() { @Override public void run() { showPage(0); } });
            }
        } else if (currentPage != 0) {
            showPage(0);
        } else {
            super.onBackPressed();
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 10);
        }
    }

    private void maybeShowAgreement() {
        if (agreementFlowStarted) return;
        agreementFlowStarted = true;
        if (AgreementDialog.accepted(this)) {
            maybeOnboard();
            return;
        }
        AgreementDialog.show(this, true, new Runnable() {
            @Override public void run() {
                maybeOnboard();
            }
        });
    }

    private void maybeOnboard() {
        if (getSharedPreferences("app", MODE_PRIVATE).getBoolean("onboarded", false)) return;
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(this, "欢迎使用 基岩工坊");
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView text = MinecraftUi.text(this,
                I18n.t("运行 x86_64 服务端需要 Shizuku 以 shell 身份启动 Box64。\n\n")
                        + I18n.t("1. 安装 Shizuku\n")
                        + I18n.t("2. 开发者选项 → 无线调试 → 配对并启动 Shizuku\n")
                        + I18n.t("3. 回到本应用授予 Shizuku 权限\n\n")
                        + I18n.t("通知权限用于部署进度与前台保活。"),
                10, MinecraftUi.PANEL_TEXT, false);
        text.setPadding(0, dp(2), 0, dp(8));
        panel.addView(text);

        Button guide = new MinecraftUi.McButton(this, "查看 Shizuku 启动指引");
        panel.addView(guide, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        guide.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { PermissionView.showShizukuGuide(MainActivity.this); }
        });

        Button perm = new MinecraftUi.McButton(this, "打开权限管理");
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        plp.topMargin = dp(5);
        panel.addView(perm, plp);
        perm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog.dismiss();
                showPermissionsDialog();
            }
        });

        Button done = new MinecraftUi.McButton(this, "开始使用");
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        dlp.topMargin = dp(6);
        panel.addView(done, dlp);
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                getSharedPreferences("app", MODE_PRIVATE).edit().putBoolean("onboarded", true).apply();
                dialog.dismiss();
            }
        });

        dialog.setContentView(wrap);
        dialog.setCancelable(false);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void loadConfig() {
        try {
            Map<String, String> p = EnvManager.readProperties(this);
            String ps = p.get("server-port");
            if (ps != null) port = Integer.parseInt(ps.trim());
            String ln = p.get("level-name");
            if (ln != null && !ln.isEmpty()) worldName = ln;
        } catch (Throwable ignored) {
        }
        ServerManager.get().setPort(port);
    }

    // ---------------------------------------------------------------- UI

    private void showSplash() {
        splashStart = System.currentTimeMillis();
        final FrameLayout splash = new FrameLayout(this);
        splash.setBackground(new MinecraftUi.DirtDrawable(this));
        splash.setClickable(true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER_HORIZONTAL);

        PixelLogoView logo = new PixelLogoView(this);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.bottomMargin = dp(6);
        box.addView(logo, llp);

        TextView tag = MinecraftUi.text(this, "BEDROCK FORGE", 8, 0xFFD8C7AE, true);
        tag.setLetterSpacing(0.28f);
        tag.setShadowLayer(dp(1.5f), dp(1.5f), 0, 0xFF1A1A1A);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = dp(26);
        box.addView(tag, tlp);

        final MinecraftUi.SegmentBar bar = new MinecraftUi.SegmentBar(this);
        bar.set(10, 0);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(180), dp(10));
        box.addView(bar, blp);

        final TextView status = MinecraftUi.text(this, "正在准备运行环境…", 9,
                0xFFD8C7AE, false);
        status.setPadding(0, dp(10), 0, 0);
        box.addView(status);

        String[] tips = {
                "提示：运行服务端需要 Shizuku",
                "提示：备份可在“备份”页面回滚",
                "提示：AI 功能需要联网与 API Key",
                "提示：首次部署需要编译 Box64"
        };
        TextView tip = MinecraftUi.text(this,
                tips[(int) (Math.random() * tips.length)], 8.5f,
                MinecraftUi.PANEL_MUTED, false);
        tip.setPadding(0, dp(4), 0, 0);
        box.addView(tip);

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.gravity = android.view.Gravity.CENTER;
        splash.addView(box, flp);
        addContentView(splash, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final android.animation.ValueAnimator anim =
                android.animation.ValueAnimator.ofInt(0, 10);
        anim.setDuration(2200);
        anim.addUpdateListener(a -> {
            int v = (Integer) a.getAnimatedValue();
            bar.set(10, v);
            if (v >= 8) status.setText(I18n.t("准备界面…"));
            else if (v >= 6) status.setText(I18n.t("读取服务端配置…"));
            else if (v >= 3) status.setText(I18n.t("检查运行环境…"));
            else status.setText(I18n.t("正在准备运行环境…"));
        });
        anim.start();
        splashFinish = () -> {
            status.setText(I18n.t("就绪"));
            splash.animate().alpha(0f).setDuration(240).withEndAction(() -> {
                ViewGroup parent = (ViewGroup) splash.getParent();
                if (parent != null) parent.removeView(splash);
                maybeShowAgreement();
            }).start();
        };
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        if (MinecraftUi.LIQUID) {
            root.setBackgroundColor(0x00000000);
            LiquidWallpaper.View wv = new LiquidWallpaper.View(this);
            wv.setBitmap(LiquidWallpaper.loadBlurred(this));
            root.addView(wv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            root.setBackground(new MinecraftUi.DirtDrawable(this));
        }

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        if (MinecraftUi.ORE) {
            shell.setPadding(0, 0, 0, 0);
        } else {
            shell.setPadding(dp(12), dp(10), dp(12), dp(8));
        }
        root.addView(shell, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        shell.addView(buildHeader(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content = new FrameLayout(this);
        if (MinecraftUi.ORE) {
            content.setPadding(dp(12), dp(14), dp(12), 0);
        }
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        cp.topMargin = MinecraftUi.ORE ? 0 : dp(10);
        shell.addView(content, cp);

        LinearLayout.LayoutParams hotLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hotLp.topMargin = dp(8);
        shell.addView(buildHotbar(), hotLp);

        setContentView(root);
        // 先把启动画面画出来，再构建各页面，避免冷启动时空白泥土停留过久。
        content.post(new Runnable() {
            @Override public void run() { buildPagesOnce(); }
        });
    }

    private void buildPagesOnce() {
        if (pages[0] != null) return;
        pages[0] = buildHome();
        pages[1] = buildConsole();
        pages[2] = buildAi();
        pages[3] = buildSettings();
        for (View p : pages) {
            p.setVisibility(View.GONE);
            content.addView(p, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        managePage = buildManagePage();
        managePage.setVisibility(View.GONE);
        content.addView(managePage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        settingsPage = buildSettingsPage();
        settingsPage.setVisibility(View.GONE);
        content.addView(settingsPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 像素化过渡覆盖层：放在 content 最上面，只盖内容区（页面名称与底部按钮仍在外面）
        pixelSwap = new PixelSwap(this);
        content.addView(pixelSwap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        circleReveal = new CircleReveal(this);
        content.addView(circleReveal, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wipeSwap = new WipeSwap(this);
        content.addView(wipeSwap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        showPage(0);
        long elapsed = System.currentTimeMillis() - splashStart;
        long wait = Math.max(120, 700 - elapsed);
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (splashFinish != null) {
                    splashFinish.run();
                    splashFinish = null;
                }
            }
        }, wait);
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.BOTTOM);

        if (MinecraftUi.LIQUID) {
            LinearLayout wrap = new LinearLayout(this);
            wrap.setOrientation(LinearLayout.VERTICAL);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(22), dp(14), dp(22), dp(14));
            android.graphics.drawable.GradientDrawable g =
                    new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{0x33FFFFFF, 0x14FFFFFF});
            g.setCornerRadius(dp(28));
            g.setStroke(dp(1), 0x66FFFFFF);
            row.setBackground(g);
            TextView brand = new TextView(this);
            brand.setText(I18n.t("基岩工坊"));
            brand.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 24);
            brand.setTextColor(0xFFFFFFFF);
            brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            row.addView(brand, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView status = new TextView(this);
            status.setText(I18n.t("● 已停止"));
            status.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
            status.setTextColor(0xFFFFB4AA);
            row.addView(status);
            wrap.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return wrap;
        }

        if (MinecraftUi.ORE) {
            LinearLayout oreBar = new LinearLayout(this);
            oreBar.setOrientation(LinearLayout.VERTICAL);
            android.widget.FrameLayout row = new android.widget.FrameLayout(this);
            android.graphics.drawable.GradientDrawable bodyBg =
                    new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{0xFFF2F2F2, 0xFFE5E5E5});
            row.setBackground(bodyBg);
            row.setPadding(dp(20), dp(2), dp(20), dp(2));

            TextView brand = new TextView(this);
            brand.setText(I18n.t("基岩工坊"));
            brand.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
            brand.setTextColor(0xFF1B1B1B);
            brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            android.widget.FrameLayout.LayoutParams brandLp =
                    new android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            brandLp.gravity = Gravity.CENTER;
            row.addView(brand, brandLp);

            TextView back = new TextView(this);
            back.setText("‹");
            back.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22);
            back.setTextColor(0xFF1B1B1B);
            back.setGravity(Gravity.CENTER);
            back.setPadding(dp(8), 0, dp(14), 0);
            android.widget.FrameLayout.LayoutParams backLp =
                    new android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
            backLp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            row.addView(back, backLp);
            back.setVisibility(View.GONE);
            back.setOnClickListener(v -> {
                if (subPageBack != null) {
                    Runnable r = subPageBack;
                    subPageBack = null;
                    r.run();
                    return;
                }
                if (settingsPage != null && settingsPage.getVisibility() == View.VISIBLE) {
                    switchPageBack(v, new Runnable() { @Override public void run() { showPage(3); } });
                } else if (managePage != null && managePage.getVisibility() == View.VISIBLE) {
                    // 苔石主题的返回走顶栏箭头，这里也必须经过 switchPageBack 才有过渡
                    if (manageSectionOpen) {
                        switchPageBack(v, new Runnable() { @Override public void run() { showManageList(); } });
                    } else {
                        switchPageBack(v, new Runnable() { @Override public void run() { showPage(0); } });
                    }
                }
            });
            oreBack = back;

            oreBar.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(36)));
            View lipTop = new View(this);
            lipTop.setBackgroundColor(0xFFDEDEDE);
            oreBar.addView(lipTop, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            View lip = new View(this);
            lip.setBackgroundColor(0xFFC6C6C6);
            oreBar.addView(lip, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
            View lipBottom = new View(this);
            lipBottom.setBackgroundColor(0xFF9E9E9E);
            oreBar.addView(lipBottom, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            return oreBar;
        }

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        header.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (MinecraftUi.MINIMAL) {
            TextView title = new TextView(this);
            title.setText(I18n.t("基岩工坊"));
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 30);
            title.setTextColor(MinecraftUi.PANEL_TEXT);
            title.setTypeface(android.graphics.Typeface.create("serif",
                    android.graphics.Typeface.BOLD));
            title.setLetterSpacing(0.08f);
            title.setIncludeFontPadding(false);
            left.addView(title);
            TextView mtag = MinecraftUi.text(this, "BEDROCK FORGE", 8,
                    MinecraftUi.PANEL_MUTED, true);
            mtag.setLetterSpacing(0.28f);
            mtag.setPadding(0, dp(4), 0, 0);
            left.addView(mtag);

            LinearLayout mlamp = new LinearLayout(this);
            mlamp.setOrientation(LinearLayout.HORIZONTAL);
            mlamp.setGravity(Gravity.CENTER_VERTICAL);
            mlamp.setPadding(dp(12), dp(7), dp(14), dp(7));
            android.graphics.drawable.GradientDrawable g =
                    new android.graphics.drawable.GradientDrawable();
            g.setColor(MinecraftUi.PANEL);
            g.setCornerRadius(dp(999));
            g.setStroke(dp(1), MinecraftUi.BORDER);
            mlamp.setBackground(g);
            lampDot = new View(this);
            lampDot.setBackgroundColor(MinecraftUi.RED);
            LinearLayout.LayoutParams mdot = new LinearLayout.LayoutParams(dp(9), dp(9));
            mdot.rightMargin = dp(7);
            mlamp.addView(lampDot, mdot);
            lampText = MinecraftUi.text(this, "已停止", 11, MinecraftUi.RED, true);
            mlamp.addView(lampText);
            header.addView(mlamp, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return header;
        }

        PixelLogoView logo = new PixelLogoView(this);
        logo.setPadding(0, 0, 0, dp(2));
        left.addView(logo);

        TextView tag = MinecraftUi.text(this, "BEDROCK FORGE", 8, 0xFFD8C7AE, true);
        tag.setLetterSpacing(0.28f);
        tag.setShadowLayer(dp(1.5f), dp(1.5f), 0, 0xFF1A1A1A);
        tag.setPadding(0, dp(4), 0, 0);
        left.addView(tag);

        LinearLayout lamp = new LinearLayout(this);
        lamp.setOrientation(LinearLayout.HORIZONTAL);
        lamp.setGravity(Gravity.CENTER_VERTICAL);
        lamp.setPadding(dp(9), dp(6), dp(10), dp(6));
        lamp.setBackground(new MinecraftUi.BevelDrawable(0xFF2A1D13, 0xFF120D08,
                0xFF4C3827, 0xFF0B0805, dp(2), dp(2)));

        lampDot = new View(this);
        lampDot.setBackgroundColor(MinecraftUi.RED);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(9), dp(9));
        dotLp.rightMargin = dp(6);
        lamp.addView(lampDot, dotLp);

        lampText = MinecraftUi.text(this, "已停止", 11, MinecraftUi.RED, true);
        lampText.setShadowLayer(dp(1.5f), dp(1.5f), 0, 0xFF000000);
        lamp.addView(lampText);

        header.addView(lamp, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return header;
    }

    private View buildHome() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, 0, dp(6));
        homeCol = col;
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 服务器信息
        LinearLayout info = MinecraftUi.panel(this, "服务器信息");
        addPanel(col, info);

        serverTypeValue = addInfoRow(info, I18n.t("服务器类型"), "Minecraft BDS");
        serverVersionValue = addInfoRow(info, I18n.t("服务端版本"), "--");
        gameVersionValue = addInfoRow(info, I18n.t("游戏版本"), "--");
        ipValue = addInfoRow(info, I18n.t("IP 地址"), "--");
        worldValue = addInfoRow(info, I18n.t("端口 / 世界"), port + " · " + worldName);
        onlineModeValue = addInfoRow(info, I18n.t("在线模式"), "--");
        uptimeValue = addInfoRow(info, I18n.t("运行时长"), I18n.t("未运行"));

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = dp(7);
        info.addView(statusRow, srLp);

        LinearLayout stateBox = MinecraftUi.slot(this);
        stateBox.setPadding(dp(10), dp(8), dp(10), dp(10));
        TextView stateLabel = MinecraftUi.text(this, "运行状态", 10, MinecraftUi.PANEL_MUTED, true);
        stateBox.addView(stateLabel);
        runStateValue = MinecraftUi.text(this, "关闭", 23, MinecraftUi.RED, true);
        stateBox.addView(runStateValue);
        statusRow.addView(stateBox, weightParams(1, 0, 0, 4));

        LinearLayout playerBox = MinecraftUi.slot(this);
        playerBox.setPadding(dp(10), dp(8), dp(10), dp(10));
        TextView playerLabel = MinecraftUi.text(this, "玩家在线", 10, MinecraftUi.PANEL_MUTED, true);
        playerBox.addView(playerLabel);
        playersValue = MinecraftUi.text(this, "--/--", 23, MinecraftUi.GREEN, true);
        playerBox.addView(playersValue);
        statusRow.addView(playerBox, weightParams(1, 4, 0, 0));

        // 服务器负荷
        LinearLayout load = MinecraftUi.panel(this, "服务器负荷");
        addPanel(col, load);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r1lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1lp.topMargin = dp(2);
        load.addView(row1, r1lp);

        LinearLayout cpuCell = metricCell(MinecraftUi.PixelIconView.CPU, I18n.t("设备 CPU"));
        cpuValue = (TextView) cpuCell.getTag();
        cpuBar = new MinecraftUi.SegmentBar(this);
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(9));
        cblp.topMargin = dp(7);
        cpuCell.addView(cpuBar, cblp);
        row1.addView(cpuCell, metricParams(1, 0, 0, 4));

        LinearLayout memCell = metricCell(MinecraftUi.PixelIconView.MEM, I18n.t("设备内存"));
        memValue = (TextView) memCell.getTag();
        memBar = new MinecraftUi.SegmentBar(this);
        LinearLayout.LayoutParams mblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(9));
        mblp.topMargin = dp(7);
        memCell.addView(memBar, mblp);
        row1.addView(memCell, metricParams(1, 4, 0, 0));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2lp.topMargin = dp(7);
        load.addView(row2, r2lp);

        LinearLayout netCell = metricCell(MinecraftUi.PixelIconView.NET, I18n.t("网络吞吐"));
        netValue = (TextView) netCell.getTag();
        netValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        netValue.setSingleLine(true);
        netValue.setEllipsize(TextUtils.TruncateAt.END);
        row2.addView(netCell, metricParams(1, 0, 0, 4));

        LinearLayout tpsCell = metricCell(MinecraftUi.PixelIconView.TPS, I18n.t("服务器 TPS"));
        tpsValue = (TextView) tpsCell.getTag();
        tpsBar = new MinecraftUi.SegmentBar(this);
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(9));
        tblp.topMargin = dp(7);
        tpsCell.addView(tpsBar, tblp);
        row2.addView(tpsCell, metricParams(1, 4, 0, 0));

        // 启动 / 停止 / 重启
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(10);
        col.addView(buttons, blp);

        startBtn = new MinecraftUi.McButton(this, "启动");
        stopBtn = new MinecraftUi.McButton(this, "停止");
        restartBtn = new MinecraftUi.McButton(this, "重启");
        if (MinecraftUi.MINIMAL) {
            ((MinecraftUi.McButton) startBtn).setPrimaryStyle();
            stopBtn.setTextColor(MinecraftUi.PANEL_TEXT);
            restartBtn.setTextColor(MinecraftUi.PANEL_TEXT);
        } else if (MinecraftUi.ORE) {
            ((MinecraftUi.McButton) startBtn).setPrimaryStyle();
        } else {
            startBtn.setTextColor(0xFFE8FFE0);
            stopBtn.setTextColor(0xFFFFE0E0);
            restartBtn.setTextColor(Color.WHITE);
        }

        buttons.addView(startBtn, buttonParams(0, 4));
        buttons.addView(stopBtn, buttonParams(4, 4));
        buttons.addView(restartBtn, buttonParams(4, 0));

        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startServer(); }
        });
        stopBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stopServer(); }
        });
        restartBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { restartServer(); }
        });

        Button manageBtn = new MinecraftUi.McButton(this, "服务器管理");
        LinearLayout.LayoutParams manageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        manageLp.topMargin = dp(8);
        col.addView(manageBtn, manageLp);
        manageBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                switchPage(v, new Runnable() {
                    @Override public void run() { showManagePage(); }
                });
            }
        });

        shizukuNote = MinecraftUi.text(this, "Shizuku 检查中…", 9, 0xFFD8C7AE, false);
        shizukuNote.setPadding(0, dp(7), 0, 0);
        col.addView(shizukuNote);

        homeDeployGuide = MinecraftUi.panel(this, "开始部署");
        homeGuideText = MinecraftUi.text(this,
                I18n.t("还没有部署服务器。\n\n")
                        + I18n.t("1. 先部署运行环境（Box64 + Ubuntu）\n")
                        + I18n.t("2. 再部署服务端（BDS）\n")
                        + I18n.t("3. 回到首页启动服务器\n\n")
                        + I18n.t("运行服务端需要 Shizuku；首次使用请看权限管理里的启动指引。"),
                10, MinecraftUi.PANEL_TEXT, false);
        homeDeployGuide.addView(homeGuideText);

        homeGuideRuntimeBtn = new MinecraftUi.McButton(this, "去部署运行环境");
        LinearLayout.LayoutParams grlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        grlp.topMargin = dp(8);
        homeDeployGuide.addView(homeGuideRuntimeBtn, grlp);
        homeGuideRuntimeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showManagePage();
                openManageSection(1);
            }
        });

        homeGuideServerBtn = new MinecraftUi.McButton(this, "去部署服务端");
        LinearLayout.LayoutParams gslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        gslp.topMargin = dp(5);
        homeDeployGuide.addView(homeGuideServerBtn, gslp);
        homeGuideServerBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!canRuntime || !homeGuideServerBtn.isEnabled()) {
                    toast(I18n.t("请先部署运行环境"));
                    return;
                }
                showManagePage();
                openManageSection(0);
            }
        });

        col.addView(homeDeployGuide, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        for (int i = 0; i < col.getChildCount() - 1; i++) {
            col.getChildAt(i).setVisibility(View.GONE);
        }
        refreshHomeDeployState();

        return scroll;
    }

    private LinearLayout metricCell(int icon, String label) {
        LinearLayout cell = MinecraftUi.slot(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cell.setLayoutParams(lp);
        cell.setPadding(dp(9), dp(8), dp(9), dp(9));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        MinecraftUi.PixelIconView ic = new MinecraftUi.PixelIconView(this);
        ic.set(icon, MinecraftUi.MINIMAL ? MinecraftUi.PANEL_MUTED : 0xFF2F4F1F);
        LinearLayout.LayoutParams iclp = new LinearLayout.LayoutParams(dp(13), dp(13));
        iclp.rightMargin = dp(6);
        head.addView(ic, iclp);
        TextView lab = MinecraftUi.text(this, label, 10, MinecraftUi.PANEL_MUTED, true);
        head.addView(lab);
        cell.addView(head);

        TextView val = MinecraftUi.text(this, "--", 21, 0xFF111111, true);
        val.setPadding(0, dp(4), 0, 0);
        cell.addView(val);
        cell.setTag(val);
        return cell;
    }

    private TextView addInfoRow(LinearLayout panel, String label, String value) {
        TextView v = MinecraftUi.valueText(this, value);
        LinearLayout row = MinecraftUi.infoRow(this, label, v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(5);
        panel.addView(row, lp);
        return v;
    }

    private void addPanel(LinearLayout col, LinearLayout panel) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        col.addView(panel, lp);
    }

    private LinearLayout.LayoutParams metricParams(float weight, int left, int top, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(86), weight);
        lp.setMargins(dp(left), dp(top), dp(right), 0);
        return lp;
    }

    private LinearLayout.LayoutParams weightParams(float weight, int left, int top, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        lp.setMargins(dp(left), dp(top), dp(right), 0);
        return lp;
    }

    private LinearLayout.LayoutParams buttonParams(int left, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        lp.setMargins(dp(left), 0, dp(right), 0);
        return lp;
    }

    private View buildConsole() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = MinecraftUi.text(this, "控制台", 18, Color.WHITE, true);
        title.setShadowLayer(dp(2), dp(2), 0, 0xFF1A1A1A);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button termBtn = new MinecraftUi.McButton(this, "终端");
        LinearLayout.LayoutParams termLp = new LinearLayout.LayoutParams(dp(78), dp(40));
        termLp.rightMargin = dp(5);
        header.addView(termBtn, termLp);
        termBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTerminalDialog(); }
        });

        Button logBtn = new MinecraftUi.McButton(this, "日志");
        header.addView(logBtn, new LinearLayout.LayoutParams(dp(78), dp(40)));
        logBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showLogDialog(); }
        });
        page.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout frame = MinecraftUi.panel(this, null);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        flp.topMargin = dp(8);
        page.addView(frame, flp);

        LinearLayout terminal = new LinearLayout(this);
        terminal.setOrientation(LinearLayout.VERTICAL);
        terminal.setBackground(MinecraftUi.terminalDrawable(this));
        terminal.setPadding(dp(8), dp(6), dp(8), dp(8));
        frame.addView(terminal, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout legend = new LinearLayout(this);
        legend.setOrientation(LinearLayout.HORIZONTAL);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        addLegend(legend, "INFO", MinecraftUi.MINIMAL ? MinecraftUi.GREEN : 0xFF7EE787);
        addLegend(legend, "WARN", MinecraftUi.MINIMAL ? MinecraftUi.AMBER : 0xFFFFD166);
        addLegend(legend, "ERROR", MinecraftUi.MINIMAL ? MinecraftUi.RED : 0xFFFF6B6B);
        addLegend(legend, "DEBUG", MinecraftUi.MINIMAL ? MinecraftUi.ACCENT : 0xFF79C0FF);
        terminal.addView(legend, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        consoleScroll = new ScrollView(this);
        consoleScroll.setFillViewport(true);
        consoleScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int sx, int sy, int ox, int oy) {
                if (!consoleRestoring) consoleUserScrollY = sy;
            }
        });

        consoleText = MinecraftUi.text(this, "等待服务端日志…", 9.5f, 0xFFD0D0D0, false);
        consoleText.setTypeface(Typeface.MONOSPACE);
        consoleText.setTextIsSelectable(true);
        consoleText.setLineSpacing(dp(2), 1f);
        consoleScroll.addView(consoleText, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        terminal.addView(consoleScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView symbolLabel = MinecraftUi.text(this, "快捷符号", 10, Color.WHITE, true);
        symbolLabel.setShadowLayer(dp(1.5f), dp(1.5f), 0, 0xFF1A1A1A);
        symbolLabel.setPadding(0, dp(8), 0, dp(4));
        page.addView(symbolLabel);

        LinearLayout symbolFrame = MinecraftUi.panel(this, null);
        symbolFrame.setPadding(dp(6), dp(5), dp(6), dp(5));
        page.addView(symbolFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        HorizontalScrollView symbolScroll = new HorizontalScrollView(this);
        symbolScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout symbolRow = new LinearLayout(this);
        symbolRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] symbols = {"/", "~", "^", "@", ":", "\"", "[", "]", "{", "}", "<", ">", "!", "?", "=", ",", "."};
        for (final String symbol : symbols) {
            Button b = new MinecraftUi.McButton(this, symbol);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(42), dp(40));
            blp.setMargins(dp(2), 0, dp(2), 0);
            symbolRow.addView(b, blp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { insertSymbol(symbol); }
            });
        }
        symbolScroll.addView(symbolRow, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        symbolFrame.addView(symbolScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams irlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        irlp.topMargin = dp(6);
        page.addView(inputRow, irlp);

        consoleInput = new EditText(this);
        consoleInput.setSingleLine(true);
        consoleInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        consoleInput.setTextColor(MinecraftUi.MINIMAL ? MinecraftUi.PANEL_TEXT : 0xFFB8FFB0);
        consoleInput.setHintTextColor(MinecraftUi.MINIMAL ? MinecraftUi.PANEL_MUTED : 0xFF6A8A6A);
        consoleInput.setHint(I18n.t("输入命令，如 list"));
        consoleInput.setTypeface(Typeface.MONOSPACE);
        consoleInput.setBackground(MinecraftUi.terminalDrawable(this));
        consoleInput.setPadding(dp(9), dp(8), dp(9), dp(8));
        consoleInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        inputRow.addView(consoleInput, new LinearLayout.LayoutParams(0, dp(42), 1f));

        Button send = new MinecraftUi.McButton(this, "发送");
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(70), dp(42));
        slp.leftMargin = dp(7);
        inputRow.addView(send, slp);
        send.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sendCommand(); }
        });
        consoleInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendCommand();
                    return true;
                }
                return false;
            }
        });

        return page;
    }

    private void addLegend(LinearLayout row, String label, int color) {
        TextView t = MinecraftUi.text(this, label, 8, color, true);
        t.setPadding(0, 0, dp(10), 0);
        row.addView(t);
    }

    private void insertSymbol(String symbol) {
        if (consoleInput == null) return;
        int start = consoleInput.getSelectionStart();
        if (start < 0) start = consoleInput.getText().length();
        String text = consoleInput.getText().toString();
        String newText = text.substring(0, start) + symbol + text.substring(start);
        consoleInput.setText(newText);
        consoleInput.setSelection(start + symbol.length());
        consoleInput.requestFocus();
    }

    private void showTerminalDialog() {
        if (ServerManager.get().isRunning()) {
            toast(I18n.t("请先停止服务端"));
            return;
        }
        if (!ShizukuGate.ensure(this, I18n.t("Ubuntu 终端"))) return;
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout panel = MinecraftUi.panel(this, "终端 · Ubuntu");
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TerminalTabsView terminal = new TerminalTabsView(this);
        panel.addView(terminal, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button close = new MinecraftUi.McButton(this, "关闭");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        clp.topMargin = dp(6);
        wrap.addView(close, clp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        dialog.setContentView(wrap);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.95f);
            int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.82f);
            w.setLayout(width, height);
        }
    }

    private void showLogDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));

        LinearLayout panel = MinecraftUi.panel(this, "日志");
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button jump = new MinecraftUi.McButton(this, "跳到最新");
        panel.addView(jump, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        jump.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (consoleScroll != null) consoleScroll.fullScroll(View.FOCUS_DOWN);
                dialog.dismiss();
            }
        });

        Button copy = new MinecraftUi.McButton(this, "复制全部");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        clp.topMargin = dp(5);
        panel.addView(copy, clp);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String[] logs = ServerManager.get().getLogs();
                if (logs.length == 0) {
                    toast(I18n.t("暂无日志"));
                } else {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText(I18n.t("BDS 日志"), TextUtils.join("\n", logs)));
                    toast(I18n.t("已复制 ") + logs.length + I18n.t(" 行"));
                }
                dialog.dismiss();
            }
        });

        Button appLog = new MinecraftUi.McButton(this, "App 操作日志");
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        alp.topMargin = dp(5);
        panel.addView(appLog, alp);
        appLog.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Dialog d = new Dialog(MainActivity.this);
                d.requestWindowFeature(Window.FEATURE_NO_TITLE);
                d.setContentView(new AppLogView(MainActivity.this));
                Window dw = d.getWindow();
                if (dw != null) {
                    dw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                    dw.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94f),
                            (int) (getResources().getDisplayMetrics().heightPixels * 0.7f));
                }
                d.show();
            }
        });

        Button close = new MinecraftUi.McButton(this, "关闭");
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        closeLp.topMargin = dp(5);
        panel.addView(close, closeLp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        dialog.setContentView(wrap);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static int logColor(String line) {
        return ThemeManager.mapTextColor(rawLogColor(line));
    }

    private static int rawLogColor(String line) {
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

    private AiAssistantView aiAssistantView;

    private View buildAi() {
        aiAssistantView = new AiAssistantView(this);
        return aiAssistantView;
    }

    private void selectAiTab(int index) {
        for (int i = 0; i < aiTabs.length; i++) {
            LinearLayout tab = aiTabs[i];
            if (tab == null) continue;
            boolean active = i == index;
            tab.setBackground(new MinecraftUi.BevelDrawable(
                    active ? 0xFFC6C6C6 : 0xFFA8A8A8,
                    active ? MinecraftUi.GREEN_BRIGHT : 0xFF151515,
                    active ? 0xFFFFFFFF : 0xFFE0E0E0,
                    active ? 0xFF5A5A5A : 0xFF777777,
                    dp(2), dp(2)));
            TextView label = (TextView) tab.getChildAt(0);
            label.setTextColor(active ? 0xFF1B1B1B : 0xFF4A4A4A);
        }
    }

    private void addChatMessage(String who, String text, boolean right) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setGravity(right ? Gravity.END : Gravity.START);

        LinearLayout.LayoutParams blockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blockLp.gravity = right ? Gravity.END : Gravity.START;
        blockLp.topMargin = dp(7);
        chatMessages.addView(block, blockLp);

        TextView label = MinecraftUi.text(this, who, 9,
                right ? 0xFFD8C7AE : 0xFFB8FFB0, true);
        label.setGravity(right ? Gravity.END : Gravity.START);
        block.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout bubble = new LinearLayout(this);
        bubble.setBackground(new MinecraftUi.BevelDrawable(
                right ? 0xFF8FBF6A : 0xFFC6C6C6,
                0xFF151515,
                right ? 0xFFCBE8B0 : 0xFFFFFFFF,
                right ? 0xFF5A7F3A : 0xFF5A5A5A,
                dp(2), dp(2)));
        bubble.setPadding(dp(10), dp(8), dp(10), dp(8));

        TextView msg = MinecraftUi.text(this, text, 12, 0xFF1B1B1B, false);
        msg.setMaxWidth(dp(270));
        msg.setLineSpacing(dp(1), 1f);
        bubble.addView(msg);

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(3);
        block.addView(bubble, blp);
    }

    private void sendAiMessage() {
        if (aiInput == null) return;
        String text = aiInput.getText().toString().trim();
        if (text.isEmpty()) return;
        toast(I18n.t("AI 功能暂未实装"));
    }

    private View buildSettings() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout panel = MinecraftUi.panel(this, "设置");
        addPanel(col, panel);

        String[] items = {"主题", "语言", "屏幕常亮", "权限管理", "AI 智能体", "关于", "清除所有数据"};
        for (int i = 0; i < items.length; i++) {
            final String title = items[i];
            Button item = new MinecraftUi.McButton(this, title);
            if ("清除所有数据".equals(title)) {
                ((MinecraftUi.McButton) item).setBrightDangerStyle();
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
            lp.topMargin = i == 0 ? 0 : dp(6);
            panel.addView(item, lp);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if ("主题".equals(title)) {
                        showSettingsSubPage(I18n.t("主题"), buildThemePage());
                    } else if ("语言".equals(title)) {
                        showSettingsSubPage(I18n.t("语言"), buildLanguagePage());
                    } else if ("屏幕常亮".equals(title)) {
                        showSettingsSubPage(I18n.t("屏幕常亮"), buildScreenOnPage());
                    } else if ("权限管理".equals(title)) {
                        showSettingsSubPage(I18n.t("权限管理"),
                                scrollWrap(new PermissionView(MainActivity.this)));
                    } else if ("AI 智能体".equals(title)) {
                        showSettingsSubPage(I18n.t("AI 智能体"),
                                scrollWrap(new AiSettingsView(MainActivity.this)));
                    } else if ("清除所有数据".equals(title)) {
                        showWipeFirst();
                    } else if ("关于".equals(title)) {
                        showSettingsSubPage(I18n.t("关于"), buildAboutPage());
                    }
                }
            });
        }

        return scroll;
    }

    private void showAgreementDialog() {
        String text = I18n.readAsset(I18n.asset("legal/user_agreement.txt"));
        if (text == null) text = I18n.readAsset("legal/user_agreement.txt");
        if (text == null) text = I18n.t("用户协议读取失败：") + I18n.asset("legal/user_agreement.txt");

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(12), dp(12), dp(8));
        LinearLayout panel = MinecraftUi.panel(this, "用户协议");
        TextView body = MinecraftUi.text(this, text, 8.8f, MinecraftUi.PANEL_TEXT, false);
        body.setTextIsSelectable(true);
        body.setLineSpacing(dp(2), 1f);
        body.setPadding(dp(2), dp(2), dp(2), dp(2));
        ScrollView sv = new ScrollView(this);
        sv.addView(body);
        panel.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        Button close = new MinecraftUi.McButton(this, "关闭");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        clp.topMargin = dp(6);
        wrap.addView(close, clp);
        close.setOnClickListener(v -> d.dismiss());
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94f),
                    (int) (getResources().getDisplayMetrics().heightPixels * 0.85f));
        }
    }

    private void showWipeFirst() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout panel = MinecraftUi.panel(this, "清除所有数据");
        panel.addView(MinecraftUi.text(this,
                I18n.t("将删除本应用产生的全部数据：\n")
                        + I18n.t("· /data/local/tmp/mcbds 下的服务端实例、世界、备份、运行环境\n")
                        + I18n.t("· 应用设置、AI 配置与 API Key、对话记录、日志与缓存\n\n")
                        + I18n.t("服务端会先被停止；清理后需要重新部署运行环境。\n")
                        + I18n.t("此操作不可恢复，请确认已自行保留需要的数据。"),
                9f, MinecraftUi.PANEL_TEXT, false));
        Button next = new MinecraftUi.McButton(this, "继续");
        if (next instanceof MinecraftUi.McButton) ((MinecraftUi.McButton) next).setDangerStyle();
        next.setTextColor(0xFFFFF2F2);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        nlp.topMargin = dp(10);
        panel.addView(next, nlp);
        next.setOnClickListener(v -> {
            d.dismiss();
            showWipeSecond();
        });
        Button cancel = new MinecraftUi.McButton(this, "取消");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        clp.topMargin = dp(5);
        panel.addView(cancel, clp);
        cancel.setOnClickListener(v -> d.dismiss());
        wrap.addView(panel);
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92f),
                    (int) (ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void showWipeSecond() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout panel = MinecraftUi.panel(this, "二次确认");
        panel.addView(MinecraftUi.text(this,
                I18n.f("请输入“%s”以确认。", I18n.t("清除")),
                9f, MinecraftUi.PANEL_TEXT, false));
        final EditText input = MinecraftUi.terminalInput(this, I18n.t("清除"));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        ilp.topMargin = dp(6);
        panel.addView(input, ilp);
        Button ok = new MinecraftUi.McButton(this, "确认清除");
        if (ok instanceof MinecraftUi.McButton) ((MinecraftUi.McButton) ok).setDangerStyle();
        ok.setTextColor(0xFFFFF2F2);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        olp.topMargin = dp(8);
        panel.addView(ok, olp);
        ok.setOnClickListener(v -> {
            if (!I18n.t("清除").equalsIgnoreCase(input.getText().toString().trim())) {
                toast(I18n.f("请输入“%s”后重试", I18n.t("清除")));
                return;
            }
            d.dismiss();
            performWipe();
        });
        Button cancel = new MinecraftUi.McButton(this, "取消");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        clp.topMargin = dp(5);
        panel.addView(cancel, clp);
        cancel.setOnClickListener(v -> d.dismiss());
        wrap.addView(panel);
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    (int) (ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void performWipe() {
        new Thread(() -> {
            try {
                if (ServerManager.get().isRunning()) {
                    runOnUiThread(this::stopServer);
                    for (int i = 0; i < 60 && ServerManager.get().isRunning(); i++) {
                        Thread.sleep(500);
                    }
                }
                if (Shizuku.pingBinder()) {
                    ShizukuShell.sh("rm -rf /data/local/tmp/mcbds " + DeployManager.BOX64_BASE);
                }
                File prefs = new File(getApplicationInfo().dataDir, "shared_prefs");
                deleteTree(prefs);
                deleteTree(getCacheDir());
                deleteTree(getFilesDir());
                runOnUiThread(() -> {
                    toast(I18n.t("已清除全部数据，请重新打开应用"));
                    finishAffinity();
                });
            } catch (Throwable e) {
                runOnUiThread(() -> toast(I18n.t("清除失败：") + e.getMessage()));
            }
        }, "wipe-data").start();
    }

    private void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }

    private void showAiAgentDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        ScrollView sv = new ScrollView(this);
        sv.addView(new AiSettingsView(this));
        wrap.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        Button close = new MinecraftUi.McButton(this, "关闭");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        clp.topMargin = dp(6);
        wrap.addView(close, clp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        dialog.setContentView(wrap);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94f),
                    (int) (getResources().getDisplayMetrics().heightPixels * 0.85f));
        }
    }

    private void showPermissionsDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));

        PermissionView view = new PermissionView(this);
        activePermissionView = view;
        wrap.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button close = new MinecraftUi.McButton(this, "关闭");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        clp.topMargin = dp(6);
        wrap.addView(close, clp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        dialog.setContentView(wrap);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { activePermissionView = null; }
        });
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showThemeDialog() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(this, "主题");
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final String oldStyle = ThemeManager.style(this);
        final String oldMode = ThemeManager.mode(this);
        final String[] sel = {oldStyle, oldMode};

        TextView styleLabel = MinecraftUi.text(this, "风格", 9, MinecraftUi.PANEL_MUTED, true);
        styleLabel.setPadding(0, dp(2), 0, dp(4));
        panel.addView(styleLabel);
        Button classic = new MinecraftUi.McButton(this, "经典风格");
        panel.addView(classic, dialogBtnLp(0));
        Button minimal = new MinecraftUi.McButton(this, "简约风格");
        panel.addView(minimal, dialogBtnLp(6));
        Button ore = new MinecraftUi.McButton(this, "苔石风格");
        panel.addView(ore, dialogBtnLp(6));
        Button liquid = new MinecraftUi.McButton(this, "液态玻璃");
        panel.addView(liquid, dialogBtnLp(6));

        TextView modeLabel = MinecraftUi.text(this, "简约风格明暗", 9,
                MinecraftUi.PANEL_MUTED, true);
        modeLabel.setPadding(0, dp(12), 0, dp(4));
        panel.addView(modeLabel);
        Button light = new MinecraftUi.McButton(this, "浅色模式");
        panel.addView(light, dialogBtnLp(0));
        Button dark = new MinecraftUi.McButton(this, "深色模式");
        panel.addView(dark, dialogBtnLp(6));

        final TextView summary = MinecraftUi.text(this, "", 8.5f,
                MinecraftUi.PANEL_MUTED, false);
        summary.setPadding(0, dp(10), 0, 0);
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

        Button apply = new MinecraftUi.McButton(this, "应用主题");
        panel.addView(apply, dialogBtnLp(12));
        apply.setOnClickListener(v -> {
            if (sel[0].equals(oldStyle) && sel[1].equals(oldMode)) {
                toast(I18n.t("当前已是该主题"));
                return;
            }
            d.dismiss();
            showRestartPrompt(sel[0], sel[1]);
        });

        Button close = new MinecraftUi.McButton(this, "关闭");
        wrap.addView(close, dialogBtnLp(8));
        close.setOnClickListener(v -> d.dismiss());

        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void confirmWallpaperSwitch() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(this, "切换壁纸");
        TextView msg = MinecraftUi.text(this,
                "确定切换壁纸吗？\n\n切换将会重启应用。", 9.5f,
                MinecraftUi.PANEL_TEXT, false);
        msg.setPadding(0, dp(2), 0, dp(10));
        panel.addView(msg);

        Button ok = new MinecraftUi.McButton(this, "确定切换");
        if (MinecraftUi.LIQUID || MinecraftUi.MINIMAL || MinecraftUi.ORE) {
            ((MinecraftUi.McButton) ok).setPrimaryStyle();
        }
        panel.addView(ok, dialogBtnLp(0));
        Button cancel = new MinecraftUi.McButton(this, "取消");
        panel.addView(cancel, dialogBtnLp(6));

        ok.setOnClickListener(v -> {
            d.dismiss();
            if (pendingWallpaperUri != null) {
                LiquidWallpaper.set(MainActivity.this, pendingWallpaperUri);
            }
            ThemeManager.setStyle(MainActivity.this,
                    pendingStyle == null ? ThemeManager.LIQUID : pendingStyle);
            ThemeManager.setMode(MainActivity.this,
                    pendingMode == null ? ThemeManager.mode(MainActivity.this) : pendingMode);
            restartApp();
        });
        cancel.setOnClickListener(v -> {
            pendingWallpaperUri = null;
            if (themeWallpaperStatus != null) {
                themeWallpaperStatus.setText(LiquidWallpaper.has(MainActivity.this)
                        ? I18n.t("当前壁纸已导入") : I18n.t("未导入壁纸，应用液态玻璃前必须导入"));
            }
            d.dismiss();
        });

        wrap.addView(panel);
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void restartApp() {
        android.content.Intent i = new android.content.Intent(this, SplashActivity.class);
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        overridePendingTransition(0, 0);
        finishAffinity();
    }

    private void pickWallpaper() {
        try {
            android.content.Intent i = new android.content.Intent(
                    android.content.Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            startActivityForResult(i, REQ_WALLPAPER);
        } catch (Throwable t) {
            toast(I18n.t("无法打开图片选择器"));
        }
    }

    private LinearLayout.LayoutParams dialogBtnLp(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        lp.topMargin = dp(topDp);
        return lp;
    }

    private void showRestartPrompt(final String style, final String mode) {
        showRestartPrompt(style, mode, null);
    }

    private void showRestartPrompt(final String style, final String mode, final Runnable onCancel) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(this, "重启应用");
        TextView msg = MinecraftUi.text(this,
                I18n.t("主题已更改，需要重启应用后生效。\n\n")
                        + I18n.t("点击“立即重启”保存并重启；点击“取消”放弃本次更改。"),
                9.5f, MinecraftUi.PANEL_TEXT, false);
        msg.setPadding(0, dp(2), 0, dp(10));
        panel.addView(msg);

        Button restart = new MinecraftUi.McButton(this, "立即重启");
        panel.addView(restart, dialogBtnLp(0));
        restart.setOnClickListener(v -> {
            if (ThemeManager.LIQUID.equals(style) && pendingWallpaperUri != null) {
                LiquidWallpaper.set(MainActivity.this, pendingWallpaperUri);
            }
            ThemeManager.setStyle(MainActivity.this, style);
            ThemeManager.setMode(MainActivity.this, mode);
            d.dismiss();
            android.content.Intent i = new android.content.Intent(
                    MainActivity.this, SplashActivity.class);
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                    | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
            overridePendingTransition(0, 0);
            finishAffinity();
        });

        Button cancel = new MinecraftUi.McButton(this, "取消");
        panel.addView(cancel, dialogBtnLp(6));
        cancel.setOnClickListener(v -> {
            d.dismiss();
            if (onCancel != null) onCancel.run();
        });

        wrap.addView(panel);
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void showSettingsPlaceholder(String title) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));

        LinearLayout panel = MinecraftUi.panel(this, title);
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView desc = MinecraftUi.text(this, "界面占位 · 功能暂未实装", 14,
                MinecraftUi.PANEL_TEXT, true);
        desc.setPadding(0, dp(6), 0, dp(10));
        panel.addView(desc);

        Button close = new MinecraftUi.McButton(this, "关闭");
        panel.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        dialog.setContentView(wrap);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.88f);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private View buildHotbar() {
        LinearLayout bar;
        if (MinecraftUi.MINIMAL) {
            // 简约主题：选中态是一颗会拉伸的胶囊，格子本身不再上色
            HotbarPillBar pill = new HotbarPillBar(this, MinecraftUi.ACCENT, dp(18));
            hotbarBar = pill;
            bar = pill;
        } else {
            bar = new LinearLayout(this);
        }
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(MinecraftUi.hotbarDrawable(this));
        bar.setPadding(dp(5), dp(5), dp(5), dp(5));

        String[] labels = {"首页", "控制台", "AI", "设置"};
        int[] icons = {MinecraftUi.PixelIconView.HOME, MinecraftUi.PixelIconView.CONSOLE,
                MinecraftUi.PixelIconView.AI, MinecraftUi.PixelIconView.SETTINGS};

        for (int i = 0; i < 4; i++) {
            final int index = i;
            LinearLayout slot = new LinearLayout(this);
            slot.setOrientation(LinearLayout.VERTICAL);
            slot.setGravity(Gravity.CENTER);
            slot.setPadding(dp(3), dp(6), dp(3), dp(5));
            slot.setBackground(MinecraftUi.hotbarSlotDrawable(this,
                    MinecraftUi.MINIMAL ? false : i == 0));

            MinecraftUi.PixelIconView icon = new MinecraftUi.PixelIconView(this);
            if (MinecraftUi.MINIMAL || MinecraftUi.ORE || MinecraftUi.LIQUID) {
                icon.set(icons[i], i == 0 ? 0xFFFFFFFF : MinecraftUi.MUTED);
            } else {
                icon.set(icons[i], i == 0 ? MinecraftUi.GREEN_BRIGHT : 0xFFCBBBA4);
            }
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(23), dp(23));
            slot.addView(icon, ilp);

            TextView label = MinecraftUi.text(this, labels[i], 9,
                    i == 0 ? ((MinecraftUi.MINIMAL || MinecraftUi.ORE || MinecraftUi.LIQUID) ? 0xFFFFFFFF : 0xFFEAFFDF)
                            : ((MinecraftUi.MINIMAL || MinecraftUi.ORE || MinecraftUi.LIQUID) ? MinecraftUi.MUTED : 0xFFCBBBA4), true);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, dp(4), 0, 0);
            slot.addView(label);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            bar.addView(slot, lp);

            navSlots[i] = slot;
            navIcons[i] = icon;
            navLabels[i] = label;

            slot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showPage(index); }
            });
        }
        return bar;
    }

    private View scrollWrap(View content) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(false);
        sv.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    private View buildLanguagePage() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(2), 0, dp(2), 0);
        LinearLayout panel = MinecraftUi.panel(this, null);
        col.addView(panel);
        panel.addView(MinecraftUi.text(this,
                I18n.t("选择界面语言，切换后立即生效。"), 9,
                MinecraftUi.PANEL_MUTED, false));

        final String cur = I18n.lang(this);
        // 保持原有纵向布局，只把“当前语言”换成苔石选中态（绿色 + 下划线）
        for (String[] l : I18n.LANGUAGES) {
            boolean active = l[0].equals(cur);
            Button b = new MinecraftUi.McButton(this, l[1]);
            b.setText(l[1]);          // 语言名按本语言书写，不参与翻译
            b.setSelected(active);
            panel.addView(b, dialogBtnLp(6));
            b.setOnClickListener(v -> {
                if (!l[0].equals(I18n.lang(this))) confirmLanguage(l[0], l[1]);
            });
        }
        panel.addView(MinecraftUi.text(this,
                I18n.t("界面语言只影响应用内文字，服务端日志与控制台输出保持原样。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        sv.addView(col);
        return sv;
    }

    private void confirmLanguage(final String code, final String name) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(this, "切换语言");
        panel.addView(MinecraftUi.text(this,
                I18n.f("切换为 %s？\n\n切换后界面立即刷新，正在运行的部署任务不会中断。", name),
                9.5f, MinecraftUi.PANEL_TEXT, false));
        Button ok = new MinecraftUi.McButton(this, "确定切换");
        panel.addView(ok, dialogBtnLp(8));
        Button cancel = new MinecraftUi.McButton(this, "取消");
        panel.addView(cancel, dialogBtnLp(6));
        ok.setOnClickListener(v -> {
            d.dismiss();
            I18n.setLang(this, code);
            applyLanguage();
        });
        cancel.setOnClickListener(v -> d.dismiss());
        wrap.addView(panel);
        d.setContentView(wrap);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /** 语言切换后重建界面；失败时退回重启应用。 */
    private void applyLanguage() {
        try {
            handler.post(() -> recreate());
        } catch (Throwable t) {
            restartApp();
        }
    }

    private View buildThemePage() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(2), 0, dp(2), 0);
        LinearLayout panel = MinecraftUi.panel(this, null);
        col.addView(panel);

        final String oldStyle = ThemeManager.style(this);
        final String oldMode = ThemeManager.mode(this);
        final String[] sel = {oldStyle, oldMode};

        panel.addView(MinecraftUi.text(this, I18n.t("风格"), 9, MinecraftUi.PANEL_MUTED, true));
        final Button classic = new MinecraftUi.McButton(this, "经典风格");
        panel.addView(classic, dialogBtnLp(0));
        final Button minimal = new MinecraftUi.McButton(this, "简约风格");
        panel.addView(minimal, dialogBtnLp(6));
        final Button ore = new MinecraftUi.McButton(this, "苔石风格");
        panel.addView(ore, dialogBtnLp(6));
        final Button liquid = new MinecraftUi.McButton(this, "液态玻璃");
        panel.addView(liquid, dialogBtnLp(6));

        final TextView modeLabel = MinecraftUi.text(this, "简约风格明暗", 9,
                MinecraftUi.PANEL_MUTED, true);
        panel.addView(modeLabel);
        final Button light = new MinecraftUi.McButton(this, "浅色模式");
        panel.addView(light, dialogBtnLp(0));
        final Button dark = new MinecraftUi.McButton(this, "深色模式");
        panel.addView(dark, dialogBtnLp(6));

        final LinearLayout wallBox = new LinearLayout(this);
        wallBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(12);
        panel.addView(wallBox, wlp);
        wallBox.addView(MinecraftUi.text(this, I18n.t("液态玻璃壁纸"), 9,
                MinecraftUi.PANEL_MUTED, true));
        final TextView wallStatus = MinecraftUi.text(this, "", 8.5f,
                MinecraftUi.PANEL_TEXT, false);
        wallStatus.setPadding(0, dp(4), 0, dp(6));
        wallBox.addView(wallStatus);
        Button changeWall = new MinecraftUi.McButton(this, "导入 / 更换壁纸");
        wallBox.addView(changeWall, dialogBtnLp(0));
        changeWall.setOnClickListener(v -> {
            wallpaperForApply = false;
            pendingStyle = sel[0];
            pendingMode = sel[1];
            pickWallpaper();
        });
        themeWallpaperStatus = wallStatus;

        final Runnable refreshWall = () -> {
            boolean liq = ThemeManager.LIQUID.equals(sel[0]);
            wallBox.setVisibility(liq ? View.VISIBLE : View.GONE);
            int mv = ThemeManager.MINIMAL.equals(sel[0]) ? View.VISIBLE : View.GONE;
            modeLabel.setVisibility(mv);
            light.setVisibility(mv);
            dark.setVisibility(mv);
            wallStatus.setText(pendingWallpaperUri != null
                    ? I18n.t("待应用：已选择新壁纸（点击应用主题后重启生效）")
                    : (LiquidWallpaper.has(MainActivity.this)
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

        Button apply = new MinecraftUi.McButton(this, "应用主题");
        panel.addView(apply, dialogBtnLp(12));
        apply.setOnClickListener(v -> {
            boolean same = sel[0].equals(oldStyle) && sel[1].equals(oldMode)
                    && pendingWallpaperUri == null;
            if (same) {
                toast(I18n.t("当前已是该主题"));
                return;
            }
            if (ThemeManager.LIQUID.equals(sel[0])
                    && pendingWallpaperUri == null
                    && !LiquidWallpaper.has(MainActivity.this)) {
                wallpaperForApply = true;
                pendingStyle = sel[0];
                pendingMode = sel[1];
                pickWallpaper();
                return;
            }
            if (!ThemeManager.LIQUID.equals(sel[0])) pendingWallpaperUri = null;
            showRestartPrompt(sel[0], sel[1], () -> {
                sel[0] = oldStyle;
                sel[1] = oldMode;
                pendingWallpaperUri = null;
                refresh.run();
            });
        });

        sv.addView(col);
        return sv;
    }

    private View buildAboutPage() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(2), 0, dp(2), 0);

        LinearLayout head = MinecraftUi.panel(this, null);
        head.addView(MinecraftUi.text(this, I18n.t("基岩工坊"), 24, MinecraftUi.PANEL_TEXT, true));
        head.addView(MinecraftUi.text(this, "BEDROCK FORGE", 9,
                MinecraftUi.PANEL_MUTED, true));
        String ver = "0.1";
        String code = "1";
        String updated = "--";
        try {
            android.content.pm.PackageInfo pi = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            ver = pi.versionName == null ? "0.1" : pi.versionName;
            code = String.valueOf(pi.versionCode);
            updated = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",
                    java.util.Locale.CHINA).format(new java.util.Date(pi.lastUpdateTime));
        } catch (Throwable ignored) {
        }
        final String fVer = ver;
        final String fCode = code;
        head.addView(MinecraftUi.text(this,
                I18n.t("手机上的 Minecraft 基岩版服务端管理工具。\n")
                        + I18n.t("支持运行环境、服务端、世界与玩家数据、备份、addons 与 AI 助手。\n")
                        + I18n.t("软件完全免费。"), 9, MinecraftUi.PANEL_TEXT, false));
        col.addView(head);

        LinearLayout version = MinecraftUi.panel(this, "版本信息");
        addAboutRow(version, I18n.t("应用版本"), ver + I18n.t("（") + code + I18n.t("）"));
        addAboutRow(version, I18n.t("安装/更新时间"), updated);
        addAboutRow(version, I18n.t("包名"), getPackageName());
        col.addView(version);

        LinearLayout links = MinecraftUi.panel(this, "快捷入口");
        Button ua = new MinecraftUi.McButton(this, "用户协议");
        links.addView(ua, dialogBtnLp(0));
        ua.setOnClickListener(v -> AgreementDialog.show(this, false, null));
        Button license = new MinecraftUi.McButton(this, "开源许可证");
        links.addView(license, dialogBtnLp(6));
        license.setOnClickListener(v -> AboutDialog.showLicense(this));
        addLink(links, I18n.t("项目仓库"), "https://github.com/SKJSLCY/bedrock-forge");
        addLink(links, I18n.t("反馈问题"), "https://github.com/SKJSLCY/bedrock-forge/issues");
        addLink(links, I18n.t("QQ 交流群"), "https://qun.qq.com/universal-share/share?ac=1&authKey=aXbbDrFrIwkpxJWFhcclaTZyZFjQDRq%2FQDR0P3gUHSRNAbsG3aD9lb1CbRCc9yGq&busi_data=eyJncm91cENvZGUiOiIxMTI4OTM1NzE5IiwidG9rZW4iOiIveC9SQ3dvNXV1ZUFMNE5wbVFDYnJYSTkxenNoWjk0cy9VNGtxRUdhb3pFU2VZUEptRzJYWHZ3UGZPbGR1TWUvIiwidWluIjoiMTc5NDE5NjkxMCJ9&data=yGAGNaWN2jy6ZnJloDPda8gfQmSA1EsYMxjwmfDp3-KHEv5LlI0GSpgBilPvAARl0bzOz30CQcG-4XWs6yapRw&svctype=4&tempid=h5_group_info");
        addLink(links, I18n.t("赞助作者"), "https://afdian.com/a/SKJSLCY");
        col.addView(links);

        final LinearLayout env = MinecraftUi.panel(this, "环境信息");
        String shz;
        try {
            shz = !ShizukuGate.isRunning() ? I18n.t("未运行")
                    : (ShizukuGate.isAuthorized() ? I18n.t("已授权") : I18n.t("待授权"));
        } catch (Throwable t2) {
            shz = I18n.t("未知");
        }
        final String fShz = shz;
        addAboutRow(env, "Android", Build.VERSION.RELEASE + I18n.t("（API ")
                + Build.VERSION.SDK_INT + I18n.t("）"));
        addAboutRow(env, I18n.t("设备"), (Build.MANUFACTURER + " " + Build.MODEL).trim());
        addAboutRow(env, "Shizuku", shz);
        addAboutRow(env, I18n.t("界面语言"), I18n.label());
        final TextView boxV = addAboutRow(env, "Box64", I18n.t("读取中…"));
        final TextView ubV = addAboutRow(env, "Ubuntu", I18n.t("读取中…"));
        final TextView bdsV = addAboutRow(env, I18n.t("服务端"), I18n.t("读取中…"));
        final TextView worldV = addAboutRow(env, I18n.t("世界"), I18n.t("读取中…"));
        Button copy = new MinecraftUi.McButton(this, "复制诊断信息");
        env.addView(copy, dialogBtnLp(8));
        copy.setOnClickListener(v -> {
            String text = I18n.t("基岩工坊 ") + fVer + I18n.t("（") + fCode + "）\n"
                    + I18n.t("包名：") + getPackageName() + "\n"
                    + I18n.t("Android：") + Build.VERSION.RELEASE + I18n.t("（API ")
                    + Build.VERSION.SDK_INT + I18n.t("）") + "\n"
                    + I18n.t("设备：") + (Build.MANUFACTURER + " " + Build.MODEL).trim() + "\n"
                    + "Shizuku：" + fShz + "\n"
                    + "Box64：" + boxV.getText() + "\n"
                    + "Ubuntu：" + ubV.getText() + "\n"
                    + I18n.t("服务端：") + bdsV.getText() + "\n"
                    + I18n.t("世界：") + worldV.getText();
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText(I18n.t("诊断信息"), text));
                toast(I18n.t("诊断信息已复制"));
            }
        });
        col.addView(env);

        new Thread(() -> {
            String box = I18n.t("未部署"), ubuntu = I18n.t("未部署"), bds = I18n.t("未部署"), world = I18n.t("未知");
            try {
                DeployManager.Status rt = DeployManager.detect(this, DeployManager.TYPE_RUNTIME);
                if (rt.installed) {
                    box = rt.box64 ? (rt.box64Version == null || rt.box64Version.isEmpty()
                            ? I18n.t("已编译") : rt.box64Version) : I18n.t("未编译");
                    ubuntu = rt.version == null || rt.version.isEmpty() ? I18n.t("未知") : rt.version;
                }
            } catch (Throwable ignored) {
            }
            try {
                DeployManager.Status srv = DeployManager.detect(this, DeployManager.TYPE_SERVER);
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
            runOnUiThread(() -> {
                boxV.setText(fb);
                ubV.setText(fu);
                bdsV.setText(fs);
                worldV.setText(fw);
            });
        }, "about-env").start();

        LinearLayout help = MinecraftUi.panel(this, "帮助");
        Button faq = new MinecraftUi.McButton(this, "常见问题");
        help.addView(faq, dialogBtnLp(0));
        faq.setOnClickListener(v -> AboutDialog.showFaq(this));
        Button changelog = new MinecraftUi.McButton(this, "更新日志");
        help.addView(changelog, dialogBtnLp(6));
        changelog.setOnClickListener(v -> AboutDialog.showChangelog(this));
        col.addView(help);

        LinearLayout compat = MinecraftUi.panel(this, "兼容性说明");
        compat.addView(MinecraftUi.text(this,
                I18n.t("· Android 8.0（API 26）及以上\n")
                        + I18n.t("· arm64 设备（不支持 32 位 / x86 模拟器）\n")
                        + I18n.t("· 需要 Shizuku（shell 权限）\n")
                        + I18n.t("· 至少 4 GB 可用存储，建议 6 GB 以上内存\n")
                        + I18n.t("· 玩家数据编辑依赖 LevelDB 格式\n")
                        + I18n.t("· 不提供公网中继、账号系统或服务器托管\n")
                        + I18n.t("· 修改数据、回滚备份前必须停止服务端"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        col.addView(compat);

        LinearLayout credits = MinecraftUi.panel(this, "贡献者名单");
        credits.addView(MinecraftUi.text(this,
                I18n.t("开发者：SKJSLCY\n")
                        + I18n.t("制作方式：由 AI 制作\n")
                        + I18n.t("数据与接口：MCAPKS、Mojang 官方 BDS 下载\n")
                        + I18n.t("开源组件：Box64、proot、Ubuntu Base、Shizuku、AOSP\n")
                        + I18n.t("界面素材：自制像素纹理与图标\n")
                        + I18n.t("测试与反馈：SKJSLCY"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        col.addView(credits);

        LinearLayout thanks = MinecraftUi.panel(this, "致谢");
        thanks.addView(MinecraftUi.text(this,
                I18n.t("感谢 Box64、proot、Ubuntu Base、Termux、Shizuku、AOSP，\n")
                        + I18n.t("MCAPKS 提供历史版本列表接口，\n")
                        + I18n.t("清华大学 TUNA 镜像提供 rootfs 下载，\n")
                        + I18n.t("以及所有提交反馈与测试的用户。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        col.addView(thanks);

        LinearLayout notice = MinecraftUi.panel(this, "非官方声明");
        notice.addView(MinecraftUi.text(this,
                I18n.t("本软件由 AI 制作。\n")
                        + I18n.t("本软件为非官方工具，与 Mojang Studios、Microsoft 及其关联公司无隶属、授权或合作关系。\n")
                        + I18n.t("Minecraft、Minecraft Bedrock Edition 及相关商标归其权利人所有。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        col.addView(notice);

        sv.addView(col);
        return sv;
    }

    private TextView addAboutRow(LinearLayout panel, String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(MinecraftUi.slotDrawable(this));
        row.setPadding(dp(8), dp(6), dp(8), dp(6));
        TextView k = MinecraftUi.text(this, label, 8.5f, MinecraftUi.PANEL_MUTED, false);
        row.addView(k, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0.36f));
        TextView v = MinecraftUi.text(this, value, 9f, MinecraftUi.PANEL_TEXT, false);
        row.addView(v, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0.64f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        panel.addView(row, lp);
        return v;
    }

    private void addLink(LinearLayout panel, String label, final String url) {
        Button b = new MinecraftUi.McButton(this, label);
        panel.addView(b, dialogBtnLp(5));
        b.setOnClickListener(v -> {
            try {
                startActivity(new android.content.Intent(
                        android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)));
            } catch (Throwable t) {
                toast(I18n.t("无法打开链接"));
            }
        });
    }

    /** 设置 → 屏幕常亮：二级页面，直接点选三种策略。 */
    private View buildScreenOnPage() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(2), 0, dp(2), 0);
        LinearLayout panel = MinecraftUi.panel(this, null);
        col.addView(panel);
        panel.addView(MinecraftUi.text(this,
                I18n.t("保持屏幕不熄灭，避免部署或开服时锁屏中断。"), 9,
                MinecraftUi.PANEL_MUTED, false));
        panel.addView(MinecraftUi.text(this, I18n.t("风险提示"), 10,
                MinecraftUi.RED, true));
        LinearLayout warn = MinecraftUi.slot(this);
        warn.addView(MinecraftUi.text(this,
                I18n.t("· OLED 屏幕长时间停留在一个画面中屏幕可能会出现烧屏现象。\n")
                        + I18n.t("· 屏幕长时间开启可能会对屏幕造成不可逆的损伤和老化。"),
                8.5f, MinecraftUi.PANEL_TEXT, false));
        panel.addView(warn, dialogBtnLp(4));
        final int cur = ScreenOnManager.mode(this);
        int[] modes = {ScreenOnManager.OFF, ScreenOnManager.WHILE_SERVER, ScreenOnManager.ALWAYS};
        for (int m : modes) {
            Button b = new MinecraftUi.McButton(this, ScreenOnManager.label(m));
            b.setSelected(m == cur);
            panel.addView(b, dialogBtnLp(6));
            b.setOnClickListener(v -> {
                ScreenOnManager.setMode(MainActivity.this, m);
                ScreenOnManager.apply(MainActivity.this);
                showSettingsSubPage(I18n.t("屏幕常亮"), buildScreenOnPage());
            });
        }
        sv.addView(col);
        return sv;
    }

    // ---------------------------------------------------------------- 白名单（按玩家名）

    /** 玩家名合法性：排除命令回显、日志行、带引号/空格的伪名字。 */
    private static boolean plausibleName(String n) {
        if (n == null) return false;
        String t = n.trim();
        if (t.isEmpty() || t.length() > 32) return false;
        if (t.startsWith(">") || t.startsWith("[") || t.startsWith("#")) return false;
        if (t.contains("\"") || t.contains("'") || t.contains(" ")) return false;
        // 只允许字母、数字、下划线、连字符与中日韩字符
        return t.matches("[A-Za-z0-9_\\-\\u4e00-\\u9fff]+");
    }

    private void sweepWhitelist() {
        final java.util.Set<String> online =
                new java.util.LinkedHashSet<>(ServerManager.get().getOnlineNames());
        String[] logs = ServerManager.get().getLogs();
        java.util.regex.Pattern pOnline = java.util.regex.Pattern
                .compile("There are (\\d+)/(\\d+) players online");
        // 找到最后一条 "There are N/M players online"，名字在其**后面**若干行
        int lastCount = -1, need = 0;
        for (int i = logs.length - 1; i >= 0; i--) {
            String l = logs[i] == null ? "" : logs[i];
            java.util.regex.Matcher m = pOnline.matcher(l);
            if (m.find()) {
                lastCount = i;
                try { need = Integer.parseInt(m.group(1)); } catch (Throwable ignored) { }
                break;
            }
        }
        if (lastCount >= 0 && need > 0) {
            for (int i = lastCount + 1; i < logs.length && need > 0; i++) {
                String t = logs[i] == null ? "" : logs[i].trim();
                if (t.isEmpty()) continue;
                if (!plausibleName(t)) continue;
                online.add(t);
                need--;
            }
        }
        android.util.Log.i("BFGUARD", "sweep mode=" + AppWhitelist.mode(this)
                + " online=" + online);
        if (online.isEmpty()) return;
        guardExec.execute(new Runnable() {
            @Override public void run() {
                for (String n : online) {
                    if (!plausibleName(n)) continue;      // 再挡一层，绝不踢回显/命令行
                    if (AppWhitelist.isAllowed(MainActivity.this, n)) continue;
                    ServerManager.get().kick(n, AppWhitelist.kickReason(MainActivity.this, n));
                    AppWhitelist.logKick(MainActivity.this, n);
                }
            }
        });
    }

    /**
     * 守护系统操作后立即执行：先扫一次本地已知名单，再强制发 list 刷新，
     * 并在 400ms / 1200ms 各补扫一次（覆盖 list 回包与 Spawned 的延迟）。
     */
    private void triggerGuardNow() {
        lastWhitelistSweepAt = 0;
        if (AppWhitelist.mode(this) == AppWhitelist.OFF) return;
        sweepWhitelist();
        if (!ServerManager.get().isRunning()) return;
        ServerManager.get().send("list");
        handler.postDelayed(new Runnable() {
            @Override public void run() { sweepWhitelist(); }
        }, 400);
        handler.postDelayed(new Runnable() {
            @Override public void run() { sweepWhitelist(); }
        }, 1200);
    }

    /** 玩家管理页的「守护系统」入口。 */
    public void openGuardPage() {
        showSettingsSubPage(I18n.t("守护系统"), buildGuardPage(), new Runnable() {
            @Override public void run() {
                switchPageBack(null, new Runnable() { @Override public void run() { backToPlayerSection(); } });
            }
        });
    }

    private java.util.List<String> vanillaAllowNames() {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            String raw = ShizukuShell.read(DeployManager.SERVER_DIR + "/allowlist.json");
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String n = o.optString("name", "").trim();
                if (!n.isEmpty()) out.add(n);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private boolean vanillaAllowEnabled() {
        try {
            String props = ShizukuShell.read(DeployManager.SERVER_DIR + "/server.properties");
            for (String line : props.split("\n")) {
                String t = line.trim();
                if (t.startsWith("allow-list=")) {
                    return "true".equalsIgnoreCase(t.substring("allow-list=".length()).trim());
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void promptAddVanilla() {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(this, I18n.t("添加原版白名单"));
        panel.addView(MinecraftUi.text(this, I18n.t("按名字添加到服务端 allowlist.json（需在线模式生效）："),
                9, MinecraftUi.PANEL_MUTED, false));
        final EditText input = MinecraftUi.terminalInput(this, I18n.t("玩家名"));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        ilp.topMargin = dp(6);
        panel.addView(input, ilp);
        Button ok = new MinecraftUi.McButton(this, I18n.t("添加"));
        panel.addView(ok, dialogBtnLp(8));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) {
                    toast(I18n.t("请输入玩家名"));
                    return;
                }
                ServerManager.get().send("allowlist add \"" + name + "\"");
                toast(I18n.t("已发送原版添加：") + name);
                d.dismiss();
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        openGuardPage();
                    }
                }, 600);
            }
        });
        Button cancel = new MinecraftUi.McButton(this, I18n.t("取消"));
        panel.addView(cancel, dialogBtnLp(5));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        wrap.addView(panel);
        d.setContentView(wrap);
        android.view.Window _w = d.getWindow();
        if (_w != null) _w.setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        d.show();
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /** 只重建名单区域，不动整页（添加/删除后立即生效）。 */
    private void renderGuardList() {
        if (guardListBox == null) return;
        guardListBox.removeAllViews();
        java.util.List<String> names = AppWhitelist.names(this);
        if (names.isEmpty()) {
            guardListBox.addView(MinecraftUi.text(this, I18n.t("暂无名单"), 9,
                    MinecraftUi.PANEL_MUTED, false));
            return;
        }
        for (final String n : names) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView tv = MinecraftUi.text(this, n, 10, MinecraftUi.PANEL_TEXT, false);
            row.addView(tv, new LinearLayout.LayoutParams(0, dp(40), 1f));
            Button del = new MinecraftUi.McButton(this, I18n.t("移除"));
            del.setTextSize(11);
            row.addView(del, new LinearLayout.LayoutParams(dp(84), dp(40)));
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    AppWhitelist.remove(MainActivity.this, n);
                    renderGuardList();
                    triggerGuardNow();
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(5);
            guardListBox.addView(row, rlp);
        }
    }

    /** 拦截记录独立页：搜索（名字 / 时间 / 模式）+ 导入导出。 */
    private String guardLogQuery = "";
    private int guardLogMode = -1;   // -1 全部，1 白名单，2 黑名单
    private LinearLayout guardLogBox;

    private View buildGuardLogsPage() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(2), 0, dp(2), 0);

        LinearLayout panel = MinecraftUi.panel(this, null);
        addPanel(col, panel);
        panel.addView(MinecraftUi.text(this,
                I18n.t("按玩家名、时间（年-月-日 时:分:秒）或理由搜索。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        final EditText search = MinecraftUi.terminalInput(this, I18n.t("搜索"));
        search.setText(guardLogQuery);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        slp.topMargin = dp(6);
        panel.addView(search, slp);

        final String[] labels = {I18n.t("全部"), I18n.t("白名单"), I18n.t("黑名单")};
        final int[] values = {-1, 1, 2};
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        final Button[] mbtns = new Button[3];
        for (int i = 0; i < 3; i++) {
            final Button b = new MinecraftUi.McButton(this, labels[i]);
            b.setTextSize(11);
            b.setSelected(values[i] == guardLogMode);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            if (i > 0) lp.leftMargin = dp(4);
            modeRow.addView(b, lp);
            mbtns[i] = b;
            final int v = values[i];
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    guardLogMode = v;
                    for (int k = 0; k < mbtns.length; k++) mbtns[k].setSelected(values[k] == v);
                    renderGuardLogs();
                }
            });
        }
        LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mrLp.topMargin = dp(6);
        panel.addView(modeRow, mrLp);

        Button apply = new MinecraftUi.McButton(this, I18n.t("搜索"));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        alp.topMargin = dp(6);
        col.addView(apply, alp);
        apply.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                guardLogQuery = search.getText().toString().trim();
                renderGuardLogs();
            }
        });

        Button export = new MinecraftUi.McButton(this, I18n.t("导出记录"));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        elp.topMargin = dp(6);
        col.addView(export, elp);
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportGuardLogs(); }
        });

        Button importBtn = new MinecraftUi.McButton(this, I18n.t("导入记录"));
        LinearLayout.LayoutParams ilp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        ilp2.topMargin = dp(6);
        col.addView(importBtn, ilp2);
        importBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { importGuardLogs(); }
        });

        Button clear = new MinecraftUi.McButton(this, I18n.t("清空记录"));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        clp.topMargin = dp(6);
        col.addView(clear, clp);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AppWhitelist.clearLogs(MainActivity.this);
                renderGuardLogs();
                toast(I18n.t("已清空拦截记录"));
            }
        });

        LinearLayout listPanel = MinecraftUi.panel(this, I18n.t("记录"));
        addPanel(col, listPanel);
        guardLogBox = new LinearLayout(this);
        guardLogBox.setOrientation(LinearLayout.VERTICAL);
        listPanel.addView(guardLogBox);

        sv.addView(col);
        renderGuardLogs();
        return sv;
    }

    private void renderGuardLogs() {
        if (guardLogBox == null) return;
        guardLogBox.removeAllViews();
        java.util.List<String[]> logs = AppWhitelist.logs(this);
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault());
        String q = guardLogQuery == null ? "" : guardLogQuery.toLowerCase(java.util.Locale.ROOT);
        int shown = 0;
        for (String[] e : logs) {
            if (guardLogMode == 1 && !"1".equals(e[3])) continue;
            if (guardLogMode == 2 && !"2".equals(e[3])) continue;
            long ts = 0;
            try { ts = Long.parseLong(e[1]); } catch (Throwable ignored) { }
            String time = fmt.format(new java.util.Date(ts));
            String modeName = "2".equals(e[3]) ? I18n.t("黑名单") : I18n.t("白名单");
            if (!q.isEmpty()) {
                String hay = (e[0] + " " + time + " " + modeName + " " + e[2])
                        .toLowerCase(java.util.Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            LinearLayout row = MinecraftUi.slot(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(9), dp(7), dp(9), dp(7));
            row.addView(MinecraftUi.text(this, e[0] + "   ·   " + modeName,
                    10, MinecraftUi.RED, true));
            row.addView(MinecraftUi.text(this, time, 8.5f, MinecraftUi.PANEL_MUTED, false));
            if (!e[2].isEmpty()) {
                row.addView(MinecraftUi.text(this, e[2], 8.5f, MinecraftUi.PANEL_MUTED, false));
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(5);
            guardLogBox.addView(row, rlp);
            if (++shown >= 200) break;
        }
        if (shown == 0) {
            guardLogBox.addView(MinecraftUi.text(this, I18n.t("暂无记录"), 9,
                    MinecraftUi.PANEL_MUTED, false));
        }
    }

    private java.io.File guardLogFile() {
        java.io.File dir = getExternalFilesDir(null);
        if (dir == null) dir = getFilesDir();
        return new java.io.File(dir, "guard_logs.json");
    }

    private void exportGuardLogs() {
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String[] e : AppWhitelist.logs(this)) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("n", e[0]);
                o.put("t", Long.parseLong(e[1].isEmpty() ? "0" : e[1]));
                o.put("r", e[2]);
                o.put("m", Integer.parseInt(e[3].isEmpty() ? "0" : e[3]));
                arr.put(o);
            }
            java.io.File f = guardLogFile();
            java.io.FileWriter w = new java.io.FileWriter(f, false);
            w.write(arr.toString());
            w.close();
            toast(I18n.t("已导出到：") + f.getAbsolutePath());
        } catch (Throwable t) {
            toast(I18n.t("导出失败：") + t.getMessage());
        }
    }

    private void importGuardLogs() {
        try {
            java.io.File f = guardLogFile();
            if (!f.exists()) {
                toast(I18n.t("未找到导出文件：") + f.getAbsolutePath());
                return;
            }
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            r.close();
            org.json.JSONArray arr = new org.json.JSONArray(sb.toString());
            int n = 0;
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                AppWhitelist.importLog(this, o.optString("n", ""), o.optLong("t", 0),
                        o.optString("r", ""), o.optInt("m", 0));
                n++;
            }
            renderGuardLogs();
            toast(I18n.t("已导入 ") + n + I18n.t(" 条记录"));
        } catch (Throwable t) {
            toast(I18n.t("导入失败：") + t.getMessage());
        }
    }

    /** 编辑白/黑名单的踢出提示语，支持 § 颜色符号。 */
    private void promptEditMessage(final int mode) {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(this,
                mode == AppWhitelist.BLACKLIST ? I18n.t("黑名单提示语") : I18n.t("白名单提示语"));
        panel.addView(MinecraftUi.text(this,
                I18n.t("玩家被拦截时看到的文字。"),
                9, MinecraftUi.PANEL_MUTED, false));
        final EditText input = MinecraftUi.terminalInput(this, I18n.t("提示语"));
        input.setText(AppWhitelist.message(this, mode));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        ilp.topMargin = dp(6);
        panel.addView(input, ilp);

        Button ok = new MinecraftUi.McButton(this, I18n.t("保存"));
        panel.addView(ok, dialogBtnLp(8));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AppWhitelist.setMessage(MainActivity.this, mode,
                        input.getText().toString().trim());
                d.dismiss();
                toast(I18n.t("已保存提示语"));
                openGuardPage();
            }
        });
        Button reset = new MinecraftUi.McButton(this, I18n.t("恢复默认"));
        panel.addView(reset, dialogBtnLp(5));
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AppWhitelist.setMessage(MainActivity.this, mode, "");
                d.dismiss();
                openGuardPage();
            }
        });
        Button cancel = new MinecraftUi.McButton(this, I18n.t("取消"));
        panel.addView(cancel, dialogBtnLp(5));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        wrap.addView(panel);
        d.setContentView(wrap);
        android.view.Window _w = d.getWindow();
        if (_w != null) _w.setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        d.show();
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void promptAddWhitelist() {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout panel = MinecraftUi.panel(this, I18n.t("添加玩家"));
        panel.addView(MinecraftUi.text(this, I18n.t("输入玩家名（不区分大小写）："), 9,
                MinecraftUi.PANEL_MUTED, false));
        final EditText input = MinecraftUi.terminalInput(this, I18n.t("玩家名"));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        ilp.topMargin = dp(6);
        panel.addView(input, ilp);
        Button ok = new MinecraftUi.McButton(this, I18n.t("添加"));
        panel.addView(ok, dialogBtnLp(8));
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) {
                    toast(I18n.t("请输入玩家名"));
                    return;
                }
                boolean added = AppWhitelist.add(MainActivity.this, name);
                if (!added) toast(I18n.t("该玩家已在名单中"));
                else toast(I18n.t("已加入名单"));
                d.dismiss();
                renderGuardList();
                triggerGuardNow();
            }
        });
        Button cancel = new MinecraftUi.McButton(this, I18n.t("取消"));
        panel.addView(cancel, dialogBtnLp(5));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        wrap.addView(panel);
        d.setContentView(wrap);
        android.view.Window _w = d.getWindow();
        if (_w != null) _w.setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        d.show();
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /** 设置 → 白名单：模式切换 + 名单管理 + 拦截记录。 */
    private View buildGuardPage() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(2), 0, dp(2), 0);

        LinearLayout modePanel = MinecraftUi.panel(this, null);
        addPanel(col, modePanel);
        modePanel.addView(MinecraftUi.text(this,
                I18n.t("按玩家名匹配（不区分大小写）。离线模式无法验证身份，改名可绕过，仅用于防误入。"),
                9, MinecraftUi.PANEL_MUTED, false));
        final int cur = AppWhitelist.mode(this);
        final int[] modes = {AppWhitelist.OFF, AppWhitelist.WHITELIST, AppWhitelist.BLACKLIST};
        final String[] labels = {
                I18n.t("关闭"),
                I18n.t("白名单（仅名单内可进）"),
                I18n.t("黑名单（名单内禁止进入）")
        };
        guardModeButtons = new Button[modes.length];
        for (int i = 0; i < modes.length; i++) {
            final Button b = new MinecraftUi.McButton(this, labels[i]);
            b.setSelected(modes[i] == cur);
            modePanel.addView(b, dialogBtnLp(6));
            guardModeButtons[i] = b;
            final int m = modes[i];
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    // 原地切换，不重建页面（原来重建会触发 Shizuku 读配置，感觉很慢）
                    AppWhitelist.setMode(MainActivity.this, m);
                    if (guardModeButtons != null) {
                        for (int k = 0; k < modes.length; k++) {
                            guardModeButtons[k].setSelected(modes[k] == m);
                        }
                    }
                    if (guardListTitle != null) {
                        guardListTitle.setText(m == AppWhitelist.BLACKLIST
                                ? I18n.t("黑名单名单") : I18n.t("白名单名单"));
                    }
                    renderGuardList();
                    triggerGuardNow();
                }
            });
        }

        final LinearLayout vanillaPanel = MinecraftUi.panel(this, I18n.t("原版白名单（服务端）"));
        addPanel(col, vanillaPanel);
        final LinearLayout vanillaBox = new LinearLayout(this);
        vanillaBox.setOrientation(LinearLayout.VERTICAL);
        vanillaPanel.addView(vanillaBox);
        io.execute(new Runnable() {
            @Override public void run() {
                final boolean on = vanillaAllowEnabled();
                final java.util.List<String> list = vanillaAllowNames();
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        vanillaBox.removeAllViews();
                        vanillaPanel.setVisibility(on ? View.VISIBLE : View.GONE);
                        if (!on) return;
                        if (list.isEmpty()) {
                            vanillaBox.addView(MinecraftUi.text(MainActivity.this,
                                    I18n.t("原版名单为空"), 9, MinecraftUi.PANEL_MUTED, false));
                        } else {
                            for (final String n : list) {
                                LinearLayout row = new LinearLayout(MainActivity.this);
                                row.setOrientation(LinearLayout.HORIZONTAL);
                                TextView tv = MinecraftUi.text(MainActivity.this, n, 10,
                                        MinecraftUi.PANEL_TEXT, false);
                                row.addView(tv, new LinearLayout.LayoutParams(0, dp(40), 1f));
                                Button rev = new MinecraftUi.McButton(MainActivity.this, I18n.t("撤销"));
                                rev.setTextSize(11);
                                row.addView(rev, new LinearLayout.LayoutParams(dp(84), dp(40)));
                                rev.setOnClickListener(new View.OnClickListener() {
                                    @Override public void onClick(View v) {
                                        ServerManager.get().send("allowlist remove \"" + n + "\"");
                                        toast(I18n.t("已发送撤销：") + n);
                                        handler.postDelayed(new Runnable() {
                                            @Override public void run() { openGuardPage(); }
                                        }, 600);
                                    }
                                });
                                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT);
                                rlp.topMargin = dp(5);
                                vanillaBox.addView(row, rlp);
                            }
                        }
                        Button addVanilla = new MinecraftUi.McButton(MainActivity.this,
                                I18n.t("添加原版白名单"));
                        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
                        alp.topMargin = dp(6);
                        vanillaBox.addView(addVanilla, alp);
                        addVanilla.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) { promptAddVanilla(); }
                        });
                    }
                });
            }
        });

        Button logsBtn = new MinecraftUi.McButton(this, I18n.t("拦截记录"));
        LinearLayout.LayoutParams logLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        logLp.topMargin = dp(8);
        col.addView(logsBtn, logLp);
        logsBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showSettingsSubPage(I18n.t("拦截记录"), buildGuardLogsPage(), new Runnable() {
                    @Override public void run() { openGuardPage(); }
                });
            }
        });

        Button msgWhite = new MinecraftUi.McButton(this, I18n.t("白名单提示语"));
        LinearLayout.LayoutParams mwLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        mwLp.topMargin = dp(6);
        col.addView(msgWhite, mwLp);
        msgWhite.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptEditMessage(AppWhitelist.WHITELIST);
            }
        });

        Button msgBlack = new MinecraftUi.McButton(this, I18n.t("黑名单提示语"));
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        mbLp.topMargin = dp(6);
        col.addView(msgBlack, mbLp);
        msgBlack.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                promptEditMessage(AppWhitelist.BLACKLIST);
            }
        });

        Button add = new MinecraftUi.McButton(this, I18n.t("添加玩家"));
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        addLp.topMargin = dp(8);
        col.addView(add, addLp);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { promptAddWhitelist(); }
        });

        if (ServerManager.get().isRunning() && !ServerManager.get().getOnlineNames().isEmpty()) {
            Button fromOnline = new MinecraftUi.McButton(this, I18n.t("从在线玩家添加"));
            LinearLayout.LayoutParams fromLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
            fromLp.topMargin = dp(6);
            col.addView(fromOnline, fromLp);
            fromOnline.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    for (String n : ServerManager.get().getOnlineNames()) {
                        AppWhitelist.add(MainActivity.this, n);
                    }
                    toast(I18n.t("已同步在线玩家"));
                    renderGuardList();
                    triggerGuardNow();
                }
            });
        }

        LinearLayout listPanel = MinecraftUi.panel(this,
                AppWhitelist.mode(this) == AppWhitelist.BLACKLIST
                        ? I18n.t("黑名单名单") : I18n.t("白名单名单"));
        addPanel(col, listPanel);
        listPanel.addView(MinecraftUi.text(this, I18n.t("白名单与黑名单各自独立，互不同步。"),
                8.5f, MinecraftUi.PANEL_MUTED, false));
        if (listPanel.getChildAt(0) instanceof TextView) {
            guardListTitle = (TextView) listPanel.getChildAt(0);
        }
        guardListBox = new LinearLayout(this);
        guardListBox.setOrientation(LinearLayout.VERTICAL);
        listPanel.addView(guardListBox);
        renderGuardList();

        sv.addView(col);
        return sv;
    }

    private View buildSettingsPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button back = new MinecraftUi.McButton(this, "← 返回");
        if (MinecraftUi.ORE) back.setVisibility(View.GONE);
        header.addView(back, new LinearLayout.LayoutParams(dp(84), dp(40)));
        back.setOnClickListener(v -> {
            if (subPageBack != null) {
                Runnable r = subPageBack;
                subPageBack = null;
                r.run();
                return;
            }
            switchPageBack(v, new Runnable() { @Override public void run() { showPage(3); } });
        });

        settingsTitle = MinecraftUi.text(this, "设置", 18, Color.WHITE, true);
        if (!MinecraftUi.MINIMAL) settingsTitle.setShadowLayer(dp(2), dp(2), 0, 0xFF1A1A1A);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(12);
        header.addView(settingsTitle, tlp);
        if (MinecraftUi.ORE) {
            header.setVisibility(View.GONE);
        }
        page.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        settingsHost = new FrameLayout(this);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        hlp.topMargin = MinecraftUi.ORE ? 0 : dp(8);
        page.addView(settingsHost, hlp);
        return page;
    }

    private void showSettingsSubPage(String title, View content) {
        showSettingsSubPage(title, content, null);
    }

    private void showSettingsSubPage(final String title, final View content, final Runnable back) {
        switchPage(null, new Runnable() {
            @Override public void run() {
                showSettingsSubPageNow(title, content, back);
            }
        });
    }

    private void showSettingsSubPageNow(String title, View content, Runnable back) {
        subPageBack = back;
        if (settingsPage == null) return;
        settingsTitle.setText(I18n.t(title));
        settingsHost.removeAllViews();
        settingsHost.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (managePage != null) managePage.setVisibility(View.GONE);
        for (View p : pages) if (p != null) p.setVisibility(View.GONE);
        settingsPage.setVisibility(View.VISIBLE);
        if (oreBack != null) oreBack.setVisibility(View.VISIBLE);
    }

    private View buildManagePage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button back = new MinecraftUi.McButton(this, "← 返回");
        if (MinecraftUi.ORE) back.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(84), dp(40));
        header.addView(back, blp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (subPageBack != null) {
                    Runnable r = subPageBack;
                    subPageBack = null;
                    r.run();
                    return;
                }
                if (manageSectionOpen) {
                    switchPageBack(v, new Runnable() { @Override public void run() { showManageList(); } });
                } else {
                    switchPageBack(v, new Runnable() { @Override public void run() { showPage(0); } });
                }
            }
        });

        manageTitle = MinecraftUi.text(this, "服务器管理", 18, Color.WHITE, true);
        if (!MinecraftUi.MINIMAL) manageTitle.setShadowLayer(dp(2), dp(2), 0, 0xFF1A1A1A);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(12);
        header.addView(manageTitle, tlp);
        page.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        manageHost = new FrameLayout(this);
        manageList = buildManageList();
        manageHost.addView(manageList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        hlp.topMargin = dp(8);
        page.addView(manageHost, hlp);
        return page;
    }

    private View buildManageList() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, 0, dp(6));
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout panel = MinecraftUi.panel(this, "管理选项");
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.bottomMargin = dp(8);
        col.addView(panel, plp);

        for (int i = 0; i < MANAGE_LABELS.length; i++) {
            final int index = i;
            Button item = new MinecraftUi.McButton(this, MANAGE_LABELS[i]);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
            ilp.topMargin = i == 0 ? 0 : dp(5);
            panel.addView(item, ilp);
            manageButtons[i] = item;
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    switchPage(v, new Runnable() {
                        @Override public void run() { openManageSection(index); }
                    });
                }
            });
        }
        return scroll;
    }

    /**
     * 页面切换：经典主题走像素化过渡，其它主题直接切；
     * 系统关闭动画（减缓动作）时退化为短淡出；过渡进行中再触发则立即执行，避免套娃。
     */
    private void switchPage(final View anchor, final Runnable change) {
        switchPage(1, anchor, change);
    }

    private void switchPageBack(final View anchor, final Runnable change) {
        switchPage(-1, anchor, change);
    }

    /** @param dir +1 前进（面板从左往右扫），-1 返回（从右往左扫） */
    private void switchPage(int dir, final View anchor, final Runnable change) {
        if (MinecraftUi.ORE && wipeSwap != null && !wipeSwap.busy()) {
            WipeSwap.Swap wipe = new WipeSwap.Swap() {
                @Override public void apply() { change.run(); }
            };
            if (animationsDisabled()) {
                wipeSwap.playFade(wipe);
            } else {
                wipeSwap.play(dir, wipe);
            }
            return;
        }
        if (MinecraftUi.MINIMAL && circleReveal != null) {
            final int[] pt = anchorPoint(anchor);
            CircleReveal.Swap swap = new CircleReveal.Swap() {
                @Override public void apply() { change.run(); }
            };
            if (animationsDisabled()) {
                circleReveal.playFade(swap);
            } else {
                circleReveal.play(pt[0], pt[1], swap);
            }
            return;
        }
        if (pixelSwap == null || !isClassicTheme() || pixelSwap.busy()) {
            change.run();
            return;
        }
        PixelSwap.Swap swap = new PixelSwap.Swap() {
            @Override public void apply() { change.run(); }
        };
        if (animationsDisabled()) {
            pixelSwap.playFade(swap);
        } else {
            pixelSwap.play(swap);
        }
    }

    /** 圆形揭示的起点：优先用最近的点击位置，键盘触发时用按钮中心，再兜底内容中心。 */
    private int[] anchorPoint(View anchor) {
        int w = content == null ? 1 : Math.max(1, content.getWidth());
        int h = content == null ? 1 : Math.max(1, content.getHeight());
        int[] cl = new int[2];
        if (content != null) content.getLocationInWindow(cl);
        if (lastDownAt > 0 && android.os.SystemClock.uptimeMillis() - lastDownAt < 1500) {
            return new int[]{clampInt((int) (lastDownX - cl[0]), 0, w),
                    clampInt((int) (lastDownY - cl[1]), 0, h)};
        }
        if (anchor != null && anchor.getWidth() > 0 && anchor.getHeight() > 0) {
            int[] al = new int[2];
            anchor.getLocationInWindow(al);
            return new int[]{clampInt(al[0] - cl[0] + anchor.getWidth() / 2, 0, w),
                    clampInt(al[1] - cl[1] + anchor.getHeight() / 2, 0, h)};
        }
        return new int[]{w / 2, h / 2};
    }

    private static int clampInt(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    /** 记录按下位置：圆形揭示『从点击处开始』。 */
    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            lastDownX = ev.getX();
            lastDownY = ev.getY();
            lastDownAt = android.os.SystemClock.uptimeMillis();
        }
        return super.dispatchTouchEvent(ev);
    }

    /** 经典主题 = 非简约、非苔石、非玻璃。 */
    private boolean isClassicTheme() {
        return !MinecraftUi.MINIMAL && !MinecraftUi.ORE && !MinecraftUi.LIQUID;
    }

    /** 系统「减弱动画 / 减缓动作」：动画时长为 0 时按关闭处理。 */
    private boolean animationsDisabled() {
        try {
            if (android.provider.Settings.Global.getFloat(getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return true;
            if (android.provider.Settings.Global.getFloat(getContentResolver(),
                    android.provider.Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void showManagePage() {
        if (oreBack != null) oreBack.setVisibility(View.VISIBLE);
        if (oreTitle != null) oreTitle.setText(I18n.t("服务器管理"));
        for (View p : pages) p.setVisibility(View.GONE);
        managePage.setVisibility(View.VISIBLE);
        currentPage = 4;
        manageTitle.setText(I18n.t("服务器管理"));
        showManageList();
    }

    private boolean manageAllowed(int index) {
        if (index == 1) return true;
        if (index == 6) return true;   // 备份：没有服务端时也要能回滚恢复
        if (index == 0) return canRuntime;
        if (index == 2) return canRuntime && canServer;
        return canRuntime && canServer;
    }

    private String manageDeniedReason(int index) {
        if (index == 0) return I18n.t("请先部署运行环境");
        if (index == 2) return I18n.t("请先部署服务端");
        return I18n.t("请先完成运行环境和服务端部署");
    }

    private void applyManageGating() {
        for (int i = 0; i < manageButtons.length; i++) {
            if (manageButtons[i] == null) continue;
            boolean a = manageAllowed(i);
            manageButtons[i].setEnabled(a);
            manageButtons[i].setAlpha(a ? 1f : 0.45f);
        }
    }

    private void refreshManageGating() {
        if (!gatingLoaded) {
            for (int i = 0; i < manageButtons.length; i++) {
                if (manageButtons[i] == null) continue;
                boolean a = i == 1 || i == 8;
                manageButtons[i].setEnabled(a);
                manageButtons[i].setAlpha(a ? 1f : 0.45f);
            }
        } else {
            applyManageGating();
        }
        io.execute(new Runnable() {
            @Override
            public void run() {
                boolean rt = false, srv = false, ld = false;
                try {
                    rt = DeployManager.detect(MainActivity.this, DeployManager.TYPE_RUNTIME).installed;
                } catch (Throwable ignored) {
                }
                try {
                    srv = DeployManager.detect(MainActivity.this, DeployManager.TYPE_SERVER).installed;
                } catch (Throwable ignored) {
                }
                canRuntime = rt;
                canServer = srv;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        gatingLoaded = true;
                        applyManageGating();
                    }
                });
            }
        });
    }

    private void showManageList() {
        manageSectionOpen = false;
        if (manageTitle != null) manageTitle.setText(I18n.t("服务器管理"));
        if (manageList.getParent() != null) {
            ((ViewGroup) manageList.getParent()).removeView(manageList);
        }
        manageHost.removeAllViews();
        manageHost.addView(manageList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setHotbarActive(0);
        refreshManageGating();
    }

    private void openManageSection(int index) {
        if (!ShizukuGate.ensure(this, I18n.t("服务器管理"))) return;
        if (!manageAllowed(index)) {
            toast(manageDeniedReason(index));
            return;
        }
        manageSectionOpen = true;
        if (manageTitle != null) manageTitle.setText(I18n.t(MANAGE_LABELS[index]));
        manageHost.removeAllViews();
        String label = MANAGE_LABELS[index];
        View section = null;
        if ("服务端".equals(label)) {
            section = new DeploySectionView(this, DeployManager.TYPE_SERVER, this);
        } else if ("运行环境".equals(label)) {
            section = new DeploySectionView(this, DeployManager.TYPE_RUNTIME, this);
        } else if ("addons管理".equals(label)) {
            section = new AddonsSectionView(this, this);
        } else if ("服务器设置".equals(label)) {
            ServerSettingsView view = new ServerSettingsView(this, new Runnable() {
                @Override public void run() {
                    switchPageBack(null, new Runnable() { @Override public void run() { showManageList(); } });
                }
            }, new ServerSettingsView.OnSaved() {
                @Override public void onSaved(Map<String, String> values) {
                    try {
                        if (values.containsKey("server-port")) {
                            port = Integer.parseInt(values.get("server-port").trim());
                        }
                        if (values.containsKey("level-name")) {
                            String ln = values.get("level-name").trim();
                            if (!ln.isEmpty()) worldName = ln;
                        }
                        ServerManager.get().setPort(port);
                    } catch (Throwable ignored) {
                    }
                }
            });
            section = view;
        } else if ("备份".equals(label)) {
            section = new BackupSectionView(this, this);
        } else if ("存档管理".equals(label)) {
            section = new WorldSectionView(this, this);
        } else if ("玩家管理".equals(label)) {
            section = new PlayerSectionView(this);
        }
        if (section != null) {
            manageHost.addView(section, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            manageHost.addView(buildPlaceholder(index), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        setHotbarActive(0);
    }

    private View buildPlaceholder(int index) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout panel = MinecraftUi.panel(this, MANAGE_LABELS[index]);
        TextView desc = MinecraftUi.text(this, MANAGE_DESCS[index], 11, MinecraftUi.PANEL_MUTED, false);
        panel.addView(desc);

        TextView status = MinecraftUi.text(this, "界面占位 · 暂未实装", 15, MinecraftUi.PANEL_TEXT, true);
        status.setPadding(0, dp(14), 0, dp(10));
        panel.addView(status);

        Button back = new MinecraftUi.McButton(this, "← 返回列表");
        panel.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                switchPageBack(v, new Runnable() { @Override public void run() { showManageList(); } });
            }
        });

        col.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private void setHotbarActive(int index) {
        if (hotbarBar != null && navSlots != null && index >= 0 && index < navSlots.length) {
            if (hotbarBar.getWidth() == 0) {
                hotbarBar.jumpTo(navSlots[index]);
            } else {
                hotbarBar.animateTo(navSlots[index], animationsDisabled());
            }
        }
        for (int i = 0; i < navSlots.length; i++) {
            boolean active = i == index;
            navSlots[i].setBackground(MinecraftUi.hotbarSlotDrawable(this,
                    MinecraftUi.MINIMAL ? false : active));
            navIcons[i].set(i == 0 ? MinecraftUi.PixelIconView.HOME :
                    i == 1 ? MinecraftUi.PixelIconView.CONSOLE :
                    i == 2 ? MinecraftUi.PixelIconView.AI : MinecraftUi.PixelIconView.SETTINGS,
                    (MinecraftUi.MINIMAL || MinecraftUi.ORE)
                            ? (active ? 0xFFFFFFFF : MinecraftUi.MUTED)
                            : (active ? MinecraftUi.GREEN_BRIGHT : 0xFFCBBBA4));
            navLabels[i].setTextColor((MinecraftUi.MINIMAL || MinecraftUi.ORE || MinecraftUi.LIQUID)
                    ? (active ? 0xFFFFFFFF : MinecraftUi.MUTED)
                    : (active ? 0xFFEAFFDF : 0xFFCBBBA4));
        }
    }

    private String baseGameVersion(String version) {
        if (version == null || version.isEmpty() || "--".equals(version)) return "--";
        String[] p = version.split("\\.");
        if (p.length == 4) return p[0] + "." + p[1] + "." + p[2];
        return version;
    }

    private void refreshHomeDeployState() {
        if (homeCol == null || homeDeployGuide == null) return;
        io.execute(new Runnable() {
            @Override
            public void run() {
                boolean rt = false, srv = false, ld = false;
                DeployManager.Status serverStatus = null;
                try {
                    rt = DeployManager.detect(MainActivity.this, DeployManager.TYPE_RUNTIME).installed;
                } catch (Throwable ignored) {
                }
                try {
                    serverStatus = DeployManager.detect(MainActivity.this, DeployManager.TYPE_SERVER);
                    srv = serverStatus.installed;
                } catch (Throwable ignored) {
                }
                final boolean hasRuntime = rt;
                final boolean hasServer = srv;
                final DeployManager.Status st = serverStatus;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        canRuntime = hasRuntime;
                        canServer = hasServer;
                        gatingLoaded = true;
                        applyManageGating();
                        int count = homeCol.getChildCount();
                        for (int i = 0; i < count; i++) {
                            View v = homeCol.getChildAt(i);
                            if (v == homeDeployGuide) {
                                v.setVisibility(hasServer ? View.GONE : View.VISIBLE);
                            } else {
                                v.setVisibility(hasServer ? View.VISIBLE : View.GONE);
                            }
                        }
                        if (hasServer) {
                            if (st != null) {
                                if (serverTypeValue != null) serverTypeValue.setText("Minecraft BDS");
                                if (serverVersionValue != null) serverVersionValue.setText(st.version);
                                if (gameVersionValue != null
                                        && (!serverReady || liveGameVersion.isEmpty())) {
                                    gameVersionValue.setText(baseGameVersion(st.version));
                                }
                            }
                            return;
                        }
                        if (serverVersionValue != null) serverVersionValue.setText("--");
                        if (gameVersionValue != null) gameVersionValue.setText("--");
                        if (!ShizukuGate.isRunning()) {
                            homeGuideText.setText(I18n.t("还没有检测到 Shizuku，无法检测本地部署。\n\n")
                                    + I18n.t("启动 Shizuku 后，这里会显示运行环境和部署指引。"));
                            homeGuideRuntimeBtn.setText(I18n.t("去部署运行环境"));
                            homeGuideRuntimeBtn.setEnabled(true);
                            homeGuideServerBtn.setEnabled(false);
                            return;
                        }
                        if (hasRuntime) {
                            homeGuideText.setText(I18n.t("运行环境已部署完成。\n\n")
                                    + I18n.t("下一步：部署服务端（BDS）\n")
                                    + I18n.t("部署完成后回到首页启动服务器。"));
                            homeGuideRuntimeBtn.setText(I18n.t("运行环境已部署 ✓"));
                            homeGuideRuntimeBtn.setEnabled(false);
                            homeGuideRuntimeBtn.setAlpha(0.6f);
                            homeGuideServerBtn.setText(I18n.t("去部署服务端"));
                            homeGuideServerBtn.setEnabled(true);
                            homeGuideServerBtn.setAlpha(1f);
                        } else {
                            homeGuideText.setText(I18n.t("还没有部署运行环境。\n\n")
                                    + I18n.t("1. 先部署运行环境（Box64 + Ubuntu）\n")
                                    + I18n.t("2. 再部署服务端（BDS）\n")
                                    + I18n.t("3. 回到首页启动服务器\n\n")
                                    + I18n.t("运行服务端需要 Shizuku；首次使用请看权限管理里的启动指引。"));
                            homeGuideRuntimeBtn.setText(I18n.t("去部署运行环境"));
                            homeGuideRuntimeBtn.setEnabled(true);
                            homeGuideRuntimeBtn.setAlpha(1f);
                            homeGuideServerBtn.setText(I18n.t("请先部署运行环境"));
                            homeGuideServerBtn.setEnabled(false);
                            homeGuideServerBtn.setAlpha(0.5f);
                        }
                    }
                });
            }
        });
    }

    private void showPage(int index) {
        if (index < 0 || index >= pages.length || pages[index] == null) return;
        if (index == 2 && aiAssistantView != null) {
            aiAssistantView.refreshStatus();
        }
        currentPage = index;
        if (oreBack != null) oreBack.setVisibility(View.GONE);
        if (oreTitle != null) {
            String[] names = {"首页", "控制台", "AI", "设置"};
            if (index >= 0 && index < names.length) oreTitle.setText(names[index]);
        }
        if (managePage != null) managePage.setVisibility(View.GONE);
        if (settingsPage != null) settingsPage.setVisibility(View.GONE);
        for (int i = 0; i < pages.length; i++) {
            pages[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        setHotbarActive(index);
        if (MinecraftUi.MINIMAL && lastShownPage >= 0 && lastShownPage != index) {
            int dir = index > lastShownPage ? 1 : -1;
            PageEntrance.run(pages[index], dir, animationsDisabled());
        }
        lastShownPage = index;
        if (index == 0) refreshHomeDeployState();
        if (index == 1) {
            consoleScroll.post(new Runnable() {
                @Override public void run() { consoleScroll.fullScroll(View.FOCUS_DOWN); }
            });
        }
    }

    // ---------------------------------------------------------------- actions

    private void showManageDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(14), dp(14), dp(14), dp(14));

        LinearLayout panel = MinecraftUi.panel(this, "服务器管理");
        wrap.addView(panel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean running = ServerManager.get().isRunning();
        String state = running ? (serverReady ? I18n.t("运行中") : I18n.t("启动中")) : I18n.t("已停止");
        TextView status = MinecraftUi.text(this, I18n.t("状态：") + state, 13, MinecraftUi.PANEL_TEXT, true);
        panel.addView(status);

        String addr = (lanIp == null ? "--" : lanIp) + ":" + port;
        TextView address = MinecraftUi.text(this, I18n.t("地址：") + addr, 12, MinecraftUi.PANEL_MUTED, true);
        address.setPadding(0, dp(5), 0, dp(8));
        panel.addView(address);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button start = new MinecraftUi.McButton(this, "启动");
        Button stop = new MinecraftUi.McButton(this, "停止");
        Button restart = new MinecraftUi.McButton(this, "重启");
        if (MinecraftUi.MINIMAL) {
            ((MinecraftUi.McButton) start).setPrimaryStyle();
            stop.setTextColor(MinecraftUi.PANEL_TEXT);
            restart.setTextColor(MinecraftUi.PANEL_TEXT);
        } else if (MinecraftUi.ORE) {
            ((MinecraftUi.McButton) start).setPrimaryStyle();
        } else {
            start.setTextColor(0xFFE8FFE0);
            stop.setTextColor(0xFFFFE0E0);
            restart.setTextColor(Color.WHITE);
        }
        start.setEnabled(!running);
        stop.setEnabled(running);
        restart.setEnabled(running);
        start.setAlpha(start.isEnabled() ? 1f : 0.5f);
        stop.setAlpha(stop.isEnabled() ? 1f : 0.5f);
        restart.setAlpha(restart.isEnabled() ? 1f : 0.5f);
        row.addView(start, buttonParams(0, 4));
        row.addView(stop, buttonParams(4, 4));
        row.addView(restart, buttonParams(4, 0));
        panel.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        start.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); startServer(); }
        });
        stop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); stopServer(); }
        });
        restart.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); restartServer(); }
        });

        Button close = new MinecraftUi.McButton(this, "关闭");
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        closeLp.topMargin = dp(8);
        panel.addView(close, closeLp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });

        TextView note = MinecraftUi.text(this, "更多管理功能待接入", 9, MinecraftUi.PANEL_MUTED, false);
        note.setPadding(0, dp(8), 0, 0);
        panel.addView(note);

        dialog.setContentView(wrap);
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    void aiStartServer() {
        startServer();
    }

    void aiStopServer() {
        stopServer();
    }

    private void startServer() {
        if (!ShizukuGate.ensure(this, I18n.t("启动服务端"))) return;
        boolean ping;
        try {
            ping = Shizuku.pingBinder();
        } catch (Throwable t) {
            toast(I18n.t("Shizuku 不可用：") + t.getMessage());
            return;
        }
        if (!ping) {
            toast(I18n.t("Shizuku 未运行：请先启动 Shizuku 服务"));
            return;
        }
        try {
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(0);
                toast(I18n.t("请在 Shizuku 弹窗中允许本应用"));
                return;
            }
        } catch (Throwable t) {
            toast(I18n.t("Shizuku 权限检查失败：") + t.getMessage());
            return;
        }
        Intent i = new Intent(this, ServerService.class).setAction(ServerService.ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        serverReady = false;
        toast(I18n.t("正在启动服务端…"));
    }

    private void stopServer() {
        Intent i = new Intent(this, ServerService.class).setAction(ServerService.ACTION_STOP);
        startService(i);
        serverReady = false;
        toast(I18n.t("正在停止…"));
    }

    private void restartServer() {
        if (!ServerManager.get().isRunning()) {
            startServer();
            return;
        }
        stopServer();
        toast(I18n.t("已停止，75 秒后自动重启（释放端口）"));
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!ServerManager.get().isRunning()) {
                    startServer();
                }
            }
        }, 75000);
    }

    private void sendCommand() {
        if (consoleInput == null) return;
        String cmd = consoleInput.getText().toString().trim();
        if (cmd.isEmpty()) return;
        boolean ok = ServerManager.get().send(cmd);
        if (!ok) toast(I18n.t("服务端未运行"));
        consoleInput.setText("");
    }

    // ---------------------------------------------------------------- polling

    private void sampleTps(long now) {
        ServerManager m = ServerManager.get();
        if (!m.isRunning() || !(serverReady || readyFallback(m))) {
            tps = 0;
            lastGametimeTicks = -1;
            lastGametimeAt = 0;
            pendingTpsAt = 0;
            nextTpsQuery = 0;
            return;
        }
        if (now >= nextTpsQuery) {
            m.send("time query gametime");
            nextTpsQuery = now + 3000;
            pendingTpsAt = now;
        }
        if (pendingTpsAt == 0) return;
        String[] logs = m.getLogs();
        for (int i = logs.length - 1; i >= 0 && i >= logs.length - 20; i--) {
            String line = logs[i];
            int idx = line.indexOf("Gametime is ");
            if (idx < 0) continue;
            long ticks;
            try {
                ticks = Long.parseLong(line.substring(idx + "Gametime is ".length()).trim());
            } catch (Throwable t) {
                continue;
            }
            if (ticks == lastGametimeTicks) break;
            if (lastGametimeTicks >= 0 && lastGametimeAt > 0) {
                double sec = (now - lastGametimeAt) / 1000.0;
                if (sec >= 2.5 && sec <= 20) {   // 查询周期已降到 3s
                    int v = (int) Math.round((ticks - lastGametimeTicks) / sec);
                    tps = Math.max(0, Math.min(20, v));
                }
            }
            lastGametimeTicks = ticks;
            lastGametimeAt = now;
            pendingTpsAt = 0;
            break;
        }
    }

    private String formatDuration(long ms) {
        if (ms < 0) ms = 0;
        long totalSec = ms / 1000;
        long days = totalSec / 86400;
        long hours = (totalSec % 86400) / 3600;
        long minutes = (totalSec % 3600) / 60;
        long seconds = totalSec % 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append(I18n.t("天"));
        if (hours > 0 || days > 0) sb.append(hours).append(I18n.t("小时"));
        if (minutes > 0 || hours > 0 || days > 0) sb.append(minutes).append(I18n.t("分钟"));
        sb.append(seconds).append(I18n.t("秒"));
        return sb.toString();
    }

    private void updateState() {
        ServerManager m = ServerManager.get();
        boolean running = m.isRunning();
        boolean stopping = m.isStopping();
        boolean ready = serverReady || (running && readyFallback(m));
        if (uptimeValue != null) {
            if (running && m.getStartTime() > 0) {
                uptimeValue.setText(formatDuration(System.currentTimeMillis() - m.getStartTime()));
            } else {
                uptimeValue.setText(I18n.t("未运行"));
            }
        }

        String state;
        int color;
        if (running && stopping) {
            state = I18n.t("停止中");
            color = MinecraftUi.AMBER;
        } else if (running && !ready) {
            state = I18n.t("启动中");
            color = MinecraftUi.AMBER;
        } else if (running) {
            state = I18n.t("运行中");
            color = MinecraftUi.GREEN;
        } else {
            state = I18n.t("已停止");
            color = MinecraftUi.RED;
        }

        if (lampText != null) {
            lampText.setText(state);
            lampText.setTextColor(color);
        }
        if (lampDot != null) {
            lampDot.setBackgroundColor(color);
        }
        if (runStateValue != null) {
            runStateValue.setText(running ? state : I18n.t("已关闭"));
            runStateValue.setTextColor(color);
        }
        if (startBtn != null) startBtn.setEnabled(!running);
        if (stopBtn != null) stopBtn.setEnabled(running);
        if (restartBtn != null) restartBtn.setEnabled(running);
        if (startBtn != null) startBtn.setAlpha(startBtn.isEnabled() ? 1f : 0.5f);
        if (stopBtn != null) stopBtn.setAlpha(stopBtn.isEnabled() ? 1f : 0.5f);
        if (restartBtn != null) restartBtn.setAlpha(restartBtn.isEnabled() ? 1f : 0.5f);

        if (!running) serverReady = false;
        renderPlayers();

        boolean shizuku;
        boolean granted = false;
        try {
            IBinder binder = Shizuku.getBinder();
            shizuku = binder != null && binder.isBinderAlive() && Shizuku.pingBinder();
            if (shizuku) {
                granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
            }
        } catch (Throwable t) {
            shizuku = false;
        }
        if (shizuku && !granted && !shizukuPermissionRequested) {
            shizukuPermissionRequested = true;
            try {
                Shizuku.requestPermission(0);
                toast(I18n.t("检测到 Shizuku，正在请求授权"));
            } catch (Throwable ignored) {
            }
        }
        String s;
        int sc;
        if (!shizuku) {
            s = I18n.t("Shizuku 未运行 · 请先启动 Shizuku");
            sc = 0xFFFFB4AB;
        } else if (!granted) {
            s = I18n.t("Shizuku 已连接 · 待授权");
            sc = 0xFFFFD180;
        } else {
            s = I18n.t("Shizuku 已连接");
            sc = 0xFFB8FFB0;
        }
        if (shizukuNote != null) {
            shizukuNote.setText(s);
            shizukuNote.setTextColor(sc);
        }
        if (settingsShizuku != null) {
            settingsShizuku.setText(!shizuku ? I18n.t("未运行") : granted ? I18n.t("已连接") : I18n.t("待授权"));
        }
        if (settingsEnv != null) {
            settingsEnv.setText(EnvManager.isInstalled(this) ? I18n.t("已安装") : I18n.t("未安装"));
        }
        if (settingsIp != null) {
            settingsIp.setText(lanIp == null ? "--" : lanIp + ":" + port);
        }

        if (ipValue != null) ipValue.setText(lanIp == null ? I18n.t("获取中…") : lanIp);
        if (worldValue != null) {
            String level = (serverReady && !liveLevel.isEmpty()) ? liveLevel : worldName;
            worldValue.setText(port + " · " + level);
        }

        // 设备 CPU/内存/网络只依赖“是否运行”，不再被服务端就绪判定连坐
        boolean showMetrics = running;
        boolean tpsReady = running && ready && tps > 0;
        DeviceMonitor dm = DeviceMonitor.get();
        if (cpuValue != null) cpuValue.setText(showMetrics ? dm.cpuPercent + "%" : "--");
        if (memValue != null) {
            memValue.setText(showMetrics && dm.memoryTotal > 0
                    ? String.format(Locale.US, "%.1fGB", dm.memoryUsed / 1000000000.0) : "--");
        }
        if (netValue != null) {
            netValue.setText(showMetrics
                    ? String.format(Locale.US, "↑%.1f ↓%.1f", dm.txMbps, dm.rxMbps)
                    : "↑--  ↓--");
        }
        if (tpsValue != null) tpsValue.setText(tpsReady ? String.valueOf(tps) : "--");
        if (cpuBar != null) cpuBar.set(10, showMetrics ? Math.min(10, dm.cpuPercent / 10) : 0);
        if (memBar != null) {
            int memSeg = showMetrics && dm.memoryTotal > 0
                    ? (int) Math.min(10, dm.memoryUsed * 10 / dm.memoryTotal) : 0;
            memBar.set(10, memSeg);
        }
        if (tpsBar != null) {
            int tpsColor = !tpsReady ? 0xFF7B7B7B
                    : (tps >= 15 ? MinecraftUi.GREEN_BRIGHT : (tps >= 8 ? MinecraftUi.AMBER : MinecraftUi.RED));
            tpsBar.set(10, tpsReady ? Math.min(10, tps / 2) : 0);
            tpsBar.setColor(tpsColor);
            if (tpsValue != null) tpsValue.setTextColor(MinecraftUi.MINIMAL ? MinecraftUi.PANEL_TEXT : 0xFF111111);
        }
    }

    /** 自动化命令的回显与服务端拒绝回复：只在控制台隐藏，不影响功能。 */
    private boolean isAutomationNoise(String line) {
        String t = line == null ? "" : line.trim();
        if (t.startsWith("> kick ") || t.equals("> list")
                || t.startsWith("> time query gametime")) return true;
        if (t.contains("No targets matched selector")) return true;
        if (t.startsWith("Could not find player")) return true;
        return false;
    }

    private boolean isGametimeNoise(String line) {
        String t = line == null ? "" : line;
        return t.contains("time query gametime") || t.contains("Gametime is")
                || t.contains("players online:") || t.trim().equals("> list");
    }

    private void updateLogs() {
        if (consoleText == null) return;
        String[] logs = ServerManager.get().getLogs();
        long now = System.currentTimeMillis();
        if (now - lastLogUpdateMs < 200) return;

        // 日志被裁剪/重启：整段重建一次
        if (logs.length < consoleRenderedCount) {
            lastLogUpdateMs = now;
            consoleRenderedCount = 0;
            consoleText.setText(I18n.t("等待服务端日志…"));
        }
        if (logs.length <= consoleRenderedCount) return;

        lastLogUpdateMs = now;
        boolean stick = isConsoleNearBottom();
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int[] listRemain = {-1};
        for (int i = consoleRenderedCount; i < logs.length; i++) {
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
        consoleRenderedCount = logs.length;
        if (sb.length() == 0) return;
        // 追加而不是整体 setText：追加不会重置 ScrollView 的滚动位置，
        // 彻底消除“回弹顶部 / 抽搐”的观感。
        consoleText.append(sb);
        if (stick && consoleScroll != null) {
            consoleScroll.post(new Runnable() {
                @Override public void run() {
                    consoleScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    /** 控制台是否已贴近底部；只有贴近时才自动跟随新日志。 */
    private boolean isConsoleNearBottom() {
        if (consoleScroll == null) return true;
        View child = consoleScroll.getChildAt(0);
        if (child == null) return true;
        int diff = child.getBottom() - (consoleScroll.getHeight() + consoleScroll.getScrollY());
        return diff <= dp(48);
    }

    private void fetchStatus() {
        final boolean running = ServerManager.get().isRunning();
        io.execute(new Runnable() {
            @Override
            public void run() {
                final String ip = EnvManager.getLanIp(MainActivity.this);
                lanIp = ip;
                int cfgPort = port;
                String cfgWorld = worldName;
                boolean cfgOnline = lastCfgOnline;   // 缓存命中时沿用上次读到的值，不能默认 true
                long nowMs = System.currentTimeMillis();
                boolean needProps = nowMs - lastPropsAt > 2000 || !running;
                if (ShizukuGate.isRunning() && needProps) {
                    lastPropsAt = nowMs;
                    try {
                        String props = ShizukuShell.read(ShizukuShell.PROPERTIES);
                        for (String line : props.split("\n")) {
                            String t = line.trim();
                            if (t.startsWith("server-port=")) {
                                try {
                                    cfgPort = Integer.parseInt(t.substring("server-port=".length()).trim());
                                } catch (Throwable ignored) {
                                }
                            } else if (t.startsWith("level-name=")) {
                                String v = t.substring("level-name=".length()).trim();
                                if (!v.isEmpty()) cfgWorld = v;
                            } else if (t.startsWith("online-mode=")) {
                                cfgOnline = "true".equalsIgnoreCase(t.substring("online-mode=".length()).trim());
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                final int finalPort = cfgPort;
                final String finalWorld = cfgWorld;
                lastCfgOnline = cfgOnline;
                final boolean finalOnline = cfgOnline;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        port = finalPort;
                        worldName = finalWorld;
                        onlineMode = finalOnline;
                        if (onlineModeValue != null) {
                            onlineModeValue.setText(finalOnline ? I18n.t("开启") : I18n.t("已关闭"));
                            onlineModeValue.setTextColor(finalOnline ? MinecraftUi.GREEN : MinecraftUi.AMBER);
                        }
                        ServerManager.get().setPort(port);
                    }
                });
                if (!running) return;
                // /v1/join 实测恒返回 200 + 空体，且每次 1.4s 超时会拖慢采样，已停用。
                // 这里以前每个采样周期都写一次「连接中…」，导致首页人数每 3 秒闪回连接中，
                // 玩家进出时尤其明显。现在在线人数只由 renderPlayers() 一个入口渲染。
            }
        });
    }

    /**
     * 在线人数：唯一写入口，值没变就不动 UI。
     * 数据来源是 ServerManager 的权威计数（list 输出 / 进服离服事件 / 日志探针）。
     */
    private void renderPlayers() {
        if (playersValue == null) return;
        ServerManager m = ServerManager.get();
        String text;
        int color;
        if (!m.isRunning()) {
            text = "--/--";
            color = MinecraftUi.MINIMAL ? MinecraftUi.PANEL_MUTED : 0xFF4A4A4A;
        } else {
            int n = -1;
            if (m.getPlayers() >= 0
                    && System.currentTimeMillis() - m.getPlayersAt() < 600000) {
                n = m.getPlayers();
            }
            int mx = m.getMaxPlayers();
            if (mx <= 0) mx = 10;
            boolean ready = serverReady || readyFallback(m);
            if (n >= 0) {
                text = n + "/" + mx;
                color = MinecraftUi.GREEN;
            } else if (!ready) {
                text = I18n.t("连接中…");
                color = MinecraftUi.AMBER;
            } else {
                text = "--/--";
                color = MinecraftUi.MINIMAL ? MinecraftUi.PANEL_MUTED : 0xFF4A4A4A;
            }
        }
        if (!text.equals(lastPlayersText)) {
            lastPlayersText = text;
            playersValue.setText(text);
        }
        playersValue.setTextColor(color);
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
