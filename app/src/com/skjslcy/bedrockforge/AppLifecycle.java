package com.skjslcy.bedrockforge;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import java.io.File;
import android.os.Build;

/**
 * Activity 生命周期与权限回调的处理体。
 *
 * <p>从 MainActivity 整块搬出来的（只搬不改）；Activity 里保留一行 override 委托。
 */
final class AppLifecycle {

    private final MainActivity a;

    AppLifecycle(MainActivity a) {
        this.a = a;
    }

    void onDestroy() {
        a.handler.removeCallbacksAndMessages(null);
        a.io.shutdownNow();
        // 用户真正退出应用：优雅停服，避免世界数据未落盘
        if (a.isFinishing() && ServerManager.get().isRunning()) {
            final boolean wasRunning = ServerManager.get().isRunning();
            new Thread(new Runnable() {
                @Override public void run() {
                    ServerManager.get().stopAndWait(120);
                }
            }, "bds-exit-stop").start();
            a.toast(I18n.t("正在保存并停止服务端…"));
        }
        a.superOnDestroy();
    }

    void onResume() {
        a.superOnResume();
        if (a.activePermissionView != null) a.activePermissionView.refresh();
        ScreenOnManager.apply(a);
        a.handler.removeCallbacks(a.poll);
        a.handler.post(a.poll);
    }

    void onPause() {
        a.superOnPause();
        a.handler.removeCallbacks(a.poll);
    }

    void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        a.superOnRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 992) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                a.toast(I18n.t("通知权限已允许"));
            } else {
                a.toast(I18n.t("通知未授权，正在打开系统设置"));
                if (!PermissionView.showNotificationSettings(a)) {
                    a.toast(I18n.t("无法打开通知设置，请手动进入系统设置"));
                }
            }
        }
        if (a.activePermissionView != null) a.activePermissionView.refresh();
    }

    void onActivityResult(int requestCode, int resultCode, Intent data) {
        a.superOnActivityResult(requestCode, resultCode, data);
        if (requestCode == a.REQ_WALLPAPER) {
            if (resultCode == a.RESULT_OK && data != null && data.getData() != null) {
                try {
                    a.getContentResolver().takePersistableUriPermission(data.getData(),
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Throwable ignored) {
                }
                a.pendingWallpaperUri = data.getData().toString();
                if (a.themeWallpaperStatus != null) {
                    a.themeWallpaperStatus.setText(I18n.t("待应用：已选择新壁纸（点击应用主题后重启生效）"));
                }
                a.wallpaperForApply = false;
                a.confirmWallpaperSwitch();
            }
            return;
        }
        if (requestCode == AiAssistantView.REQ_IMAGE || requestCode == AiAssistantView.REQ_FILE) {
            if (a.aiAssistantView != null) {
                a.aiAssistantView.onActivityResult(requestCode, resultCode, data);
            }
            return;
        }
        if (requestCode != a.REQ_PICK_FILE) return;
        final DeploySectionView.PickCallback cb = a.pendingPick;
        final int pickType = a.pendingPickType;
        a.pendingPick = null;
        if (resultCode != a.RESULT_OK || data == null || data.getData() == null) {
            if (cb != null) cb.onCancel();
            return;
        }
        final Uri uri = data.getData();
        // 不再把文件先拷进 App 缓存：直接把内容流交给各导入流程，一次 I/O 到位。
        String pickedName = a.displayName(uri);
        long pickedSize = -1;
        try {
            android.database.Cursor cur = a.getContentResolver()
                    .query(uri, new String[]{android.provider.OpenableColumns.SIZE}, null, null, null);
            if (cur != null) {
                if (cur.moveToFirst()) pickedSize = cur.getLong(0);
                cur.close();
            }
        } catch (Throwable ignored) {
        }
        a.lastPickedName = pickedName;
        final ImportSource src = ImportSource.ofUri(a.getContentResolver(), uri, pickedName, pickedSize);
        if (cb != null) {
            cb.onPicked(src);
        } else {
            a.io.execute(new Runnable() {
                @Override public void run() {
                    try {
                        final File file = src.materialize(a);
                        a.runOnUiThread(new Runnable() {
                            @Override public void run() { a.orphanImport(file, pickType); }
                        });
                    } catch (final Throwable e) {
                        a.runOnUiThread(new Runnable() {
                            @Override public void run() {
                                a.toast(I18n.t("导入文件失败：") + e.getMessage());
                            }
                        });
                    }
                }
            });
        }
    }

    void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 10);
        }
    }

    void maybeShowAgreement() {
        if (a.agreementFlowStarted) return;
        a.agreementFlowStarted = true;
        if (AgreementDialog.accepted(a)) {
            a.maybeOnboard();
            return;
        }
        AgreementDialog.show(a, true, new Runnable() {
            @Override public void run() {
                a.maybeOnboard();
            }
        });
    }
}
