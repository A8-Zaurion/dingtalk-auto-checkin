package cn.local.ninebell;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;

public class Open extends Activity {
    boolean done = false;
    boolean dismissRequested = false;
    Handler h = new Handler(Looper.getMainLooper());

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        boolean unlockPrompt = getIntent().getBooleanExtra("unlockPrompt", false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28), dp(28), dp(28), dp(28));
        root.setBackgroundColor(0xFFF3F4F6);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(24), dp(26), dp(24), dp(24));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(Color.WHITE);
        card.setBackground(bg);

        TextView title = new TextView(this);
        title.setText(unlockPrompt ? "21:00 打卡时间已到" : "正在打开钉钉…");
        title.setTextSize(20);
        title.setTextColor(0xFF111827);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        card.addView(title);

        if (unlockPrompt) {
            TextView sub = new TextView(this);
            sub.setText("请解锁手机，解锁后将自动跳转钉钉完成打卡（1 小时内解锁均有效）");
            sub.setTextSize(13.5f);
            sub.setTextColor(0xFF6B7280);
            sub.setGravity(Gravity.CENTER);
            sub.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
            slp.topMargin = dp(10);
            card.addView(sub, slp);

            TextView btn = new TextView(this);
            btn.setText("立即解锁并打开钉钉");
            btn.setTextSize(15);
            btn.setTextColor(Color.WHITE);
            btn.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(dp(20), dp(13), dp(20), dp(13));
            GradientDrawable bbg = new GradientDrawable();
            bbg.setCornerRadius(dp(12));
            bbg.setColor(0xFF111827);
            btn.setBackground(bbg);
            btn.setOnClickListener(v -> triggerDismissKeyguard());
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
            blp.topMargin = dp(18);
            card.addView(btn, blp);
        }

        root.addView(card, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);

        // 带密码锁弹窗给 15 秒等待输入密码/指纹，未操作则退出省电，后续 1 小时内解锁仍会自动跳转
        long timeoutMs = unlockPrompt ? 15000L : 6000L;
        h.postDelayed(() -> {
            if (!done) {
                Timer.status(this, unlockPrompt ? "等待解锁（1 小时内解锁即自动打卡）" : "请解锁并点通知打开");
                finish();
            }
        }, timeoutMs);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused || done) return;
        KeyguardManager k = getSystemService(KeyguardManager.class);
        if (!k.isKeyguardLocked()) { launch(); return; }
        if (!dismissRequested) {
            dismissRequested = true;
            triggerDismissKeyguard();
        }
    }

    private void triggerDismissKeyguard() {
        KeyguardManager k = getSystemService(KeyguardManager.class);
        if (!k.isKeyguardLocked()) { launch(); return; }
        // 无论是无密码锁还是有密码/指纹锁，均拉起系统解锁框；解锁成功立刻自动跳转钉钉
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

    void launch() {
        if (done || isFinishing() || isDestroyed()) return;
        done = true;
        Timer.stopRetry(this);
        Intent d = getPackageManager().getLaunchIntentForPackage(Timer.PKG);
        try {
            if (d == null) throw new ActivityNotFoundException();
            // 按用户设定临时调高媒体音量，确保听得清钉钉自带「极速打卡成功」语音与结果提示音（最多 48 秒自动恢复）
            if (!getIntent().getBooleanExtra("manual", false)) {
                Timer.boostVolume(this, 48000L);
            }
            startActivity(d.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            Timer.status(this, "已请求打开钉钉");
            if (getIntent().getBooleanExtra("manual", false)) {
                getSystemService(NotificationManager.class).cancel(21);
            } else if (!AttendanceService.begin(this,
                    getIntent().getBooleanExtra("dry", false),
                    getIntent().getBooleanExtra("screenOff", false))) {
                String warn = "钉钉已打开，但无障碍被系统关闭，请重新开启并锁定后台";
                Timer.status(this, warn);
                Timer.resultNotice(this, false, "你的商大 · 无障碍已关闭", warn);
                Timer.playChime(this, false);
                Timer.scheduleRestoreVolume(this, 12000L);
                AttendanceService.showOverlayAlert(getApplicationContext(), false, "无障碍已被系统关闭", "钉钉已打开，请重开无障碍并后台加锁", 5000L);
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
