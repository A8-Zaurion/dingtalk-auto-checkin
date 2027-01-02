package cn.local.ninebell;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;

/** 透明短时唤醒桥接页：无自定义界面，仅负责亮屏、拉起系统解锁或直接跳转钉钉。 */
public class Open extends Activity {
    boolean done = false;
    boolean dismissRequested = false;
    boolean isDry;
    boolean manual;
    Handler h = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        isDry = getIntent().getBooleanExtra("dry", false);
        manual = getIntent().getBooleanExtra("manual", false);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        h.postDelayed(() -> {
            if (!done) {
                Timer.status(this, "手机已锁定，等待解锁", !isDry && !manual);
                finish();
            }
        }, 12000L);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused || done) return;
        KeyguardManager k = getSystemService(KeyguardManager.class);
        if (!k.isKeyguardLocked()) { launch(); return; }
        if (!dismissRequested) {
            dismissRequested = true;
            k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { launch(); }
                @Override public void onDismissCancelled() {
                    Timer.status(Open.this, "手机已锁定，等待解锁", !isDry && !manual);
                    finish();
                }
                @Override public void onDismissError() {
                    if (!k.isKeyguardLocked()) launch();
                }
            });
        }
    }

    void launch() {
        if (done || isFinishing() || isDestroyed()) return;
        done = true;
        Timer.stopRetry(this);
        Intent d = getPackageManager().getLaunchIntentForPackage(Timer.PKG);
        try {
            if (d == null) throw new ActivityNotFoundException();
            if (!manual) {
                Timer.boostVolume(this, 48000L);
            }
            startActivity(d.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            Timer.status(this, "已请求打开钉钉", !isDry && !manual);
            boolean wasScreenOff = getIntent().getBooleanExtra("screenOff", false);
            if (manual) {
                getSystemService(NotificationManager.class).cancel(21);
            } else if (!AttendanceService.begin(this, isDry, wasScreenOff)) {
                Context app = getApplicationContext();
                if (isDry) {
                    Timer.status(app, "测试已发送打开请求，无障碍未开启", false);
                    Timer.AUDIO_HANDLER.postDelayed(() -> {
                        try {
                            app.startActivity(new Intent(Intent.ACTION_MAIN)
                                    .addCategory(Intent.CATEGORY_HOME)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        } catch (RuntimeException ignored) { }
                        Timer.resultNotice(app, true, "测试已发送打开请求",
                                "无障碍未开启，请查看钉钉是否打开。");
                        Timer.scheduleRestoreVolume(app, 1000L);
                    }, 3500L);
                } else {
                    Timer.status(app, "已请求打开钉钉，无障碍未开启，结果未核验", true);
                    Timer.AUDIO_HANDLER.postDelayed(() -> {
                        String warn = "已请求打开钉钉。请在钉钉确认结果，并重新开启「你的商大」的无障碍服务。";
                        Timer.resultNotice(app, false, "你的商大 · 打卡结果未核验", warn);
                        Timer.scheduleRestoreVolume(app, 4000L);
                    }, 10000L);
                }
            }
        } catch (RuntimeException ex) {
            Timer.status(this, "未能启动，请检查钉钉", !isDry && !manual);
            Timer.notice(this, "未能启动，请检查手机是否安装了钉钉。");
        }
        finish();
    }

    @Override public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
