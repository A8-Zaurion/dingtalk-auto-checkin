package cn.local.ninebell;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;

/** 透明短时唤醒桥接页：无自定义界面，仅负责亮屏、拉起系统解锁或直接跳转钉钉。 */
public class Open extends Activity {
    boolean done = false;
    boolean dismissRequested = false;
    Handler h = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        h.postDelayed(() -> {
            if (!done) {
                Timer.status(this, "等待解锁（1 小时内解锁即自动打卡）");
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
                    Timer.status(Open.this, "等待解锁（1 小时内解锁即自动打卡）");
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
            if (!getIntent().getBooleanExtra("manual", false)) {
                Timer.boostVolume(this, 48000L);
            }
            startActivity(d.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            Timer.status(this, "已请求打开钉钉");
            boolean isDry = getIntent().getBooleanExtra("dry", false);
            boolean wasScreenOff = getIntent().getBooleanExtra("screenOff", false);
            if (getIntent().getBooleanExtra("manual", false)) {
                getSystemService(NotificationManager.class).cancel(21);
            } else if (!AttendanceService.begin(this, isDry, wasScreenOff)) {
                Context app = getApplicationContext();
                if (isDry) {
                    Timer.status(app, "测试已打开钉钉（无障碍被系统关闭，使用兼容模式）");
                    Timer.AUDIO_HANDLER.postDelayed(() -> {
                        try {
                            app.startActivity(new Intent(Intent.ACTION_MAIN)
                                    .addCategory(Intent.CATEGORY_HOME)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        } catch (RuntimeException ignored) { }
                        Timer.resultNotice(app, true, "打卡成功（测试 · 无障碍已关）",
                                "关后台仍可自动打开钉钉；因系统关闭了无障碍，无法自动核验与关屏。");
                        Timer.playChime(app, false);
                        Timer.scheduleRestoreVolume(app, 3000L);
                    }, 3500L);
                } else {
                    Timer.status(app, "已打开钉钉（无障碍被系统关闭，请听钉钉语音确认）");
                    Timer.AUDIO_HANDLER.postDelayed(() -> {
                        String warn = "钉钉已自动打开并触发极速打卡，但无障碍被系统关闭无法自动核验与关屏，请查看钉钉确认。";
                        Timer.resultNotice(app, true, "你的商大 · 已打开钉钉", warn);
                        Timer.playChime(app, false);
                        Timer.scheduleRestoreVolume(app, 3000L);
                    }, 10000L);
                }
            }
        } catch (RuntimeException ex) {
            Timer.status(this, "未能启动，请检查钉钉");
            Timer.notice(this, "未能启动，请检查手机是否安装了钉钉。");
        }
        finish();
    }

    @Override public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
