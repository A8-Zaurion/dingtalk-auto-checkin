package cn.local.ninebell;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class Main extends Activity {
    private static final String GITHUB_URL = "https://github.com/A8-Zaurion/dingtalk-auto-checkin";
    private static final String GITHUB_SHORT = "github.com/A8-Zaurion/dingtalk-auto-checkin";
    private static boolean splashShown = false;

    private final Handler ticker = new Handler(Looper.getMainLooper());
    private TextView countdownView;
    private boolean dark;
    private int cBg, cCard, cDiv, cInk, cSub, cMuted, cAccent, cOk, cBtnBg, cBtnFg;

    private final Runnable tickTask = new Runnable() {
        @Override public void run() {
            if (countdownView != null && Timer.enabled(Main.this)) {
                countdownView.setText(formatCountdown());
            }
            ticker.postDelayed(this, 10000);
        }
    };

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private void initPalette() {
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        dark = (uiMode == Configuration.UI_MODE_NIGHT_YES);
        if (dark) {
            cBg = 0xFF000000;
            cCard = 0xFF1C1C1E;
            cDiv = 0xFF2C2C2E;
            cInk = 0xFFF5F5F7;
            cSub = 0xFF98989D;
            cMuted = 0xFF636366;
            cAccent = 0xFF0A84FF;
            cOk = 0xFF30D158;
            cBtnBg = 0xFFF5F5F7;
            cBtnFg = 0xFF000000;
        } else {
            cBg = 0xFFF3F4F6;
            cCard = 0xFFFFFFFF;
            cDiv = 0xFFF0F1F4;
            cInk = 0xFF111827;
            cSub = 0xFF6B7280;
            cMuted = 0xFF9CA3AF;
            cAccent = 0xFF1677FF;
            cOk = 0xFF16A34A;
            cBtnBg = 0xFF111827;
            cBtnFg = 0xFFFFFFFF;
        }
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radiusDp));
        d.setColor(color);
        return d;
    }

    private LinearLayout card(LinearLayout parent, int padH, int padV, int topGap) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(padH), dp(padV), dp(padH), dp(padV));
        l.setBackground(round(cCard, 20));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(topGap);
        parent.addView(l, p);
        return l;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(cDiv);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        return v;
    }

    private void addRow(LinearLayout container, boolean first, String title, String sub,
                        String rightText, int rightColor, View.OnClickListener click) {
        if (!first) container.addView(divider());
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(13), 0, dp(13));
        if (click != null) {
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x22FFFFFF : 0x12000000), null, null));
            row.setOnClickListener(click);
        }

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(text(title, 15, cInk, false));
        TextView subTv = text(sub, 12, cSub, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(2);
        left.addView(subTv, sp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.rightMargin = dp(10);
        row.addView(left, lp);

        TextView rTv = text(rightText, 13, rightColor, true);
        row.addView(rTv);
        container.addView(row);
    }

    private void settings(String action) {
        try { startActivity(new Intent(action, Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
    }

    private void openUrl(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception ignored) { }
    }

    private String formatCountdown() {
        long next = Timer.prefs(this).getLong("next", 0);
        if (next <= System.currentTimeMillis()) return "即将执行";
        long mins = (next - System.currentTimeMillis() + 59999L) / 60000L;
        long h = mins / 60, m = mins % 60;
        if (h > 0) return h + " 小时 " + m + " 分后";
        return m + " 分钟后";
    }

    @Override protected void onResume() {
        super.onResume();
        Timer.daily(this);
        draw();
        ticker.removeCallbacks(tickTask);
        ticker.postDelayed(tickTask, 10000);
    }

    @Override protected void onPause() {
        ticker.removeCallbacks(tickTask);
        super.onPause();
    }

    private void draw() {
        initPalette();
        getWindow().setStatusBarColor(cBg);
        getWindow().setNavigationBarColor(cBg);
        getWindow().getDecorView().setSystemUiVisibility(
                dark ? 0 : (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(cBg);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(cBg);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setOnApplyWindowInsetsListener((v, i) -> {
            if (Build.VERSION.SDK_INT >= 35) v.setPadding(0, i.getSystemWindowInsetTop(), 0, i.getSystemWindowInsetBottom());
            return i;
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(28));
        scroll.addView(root);

        // 1. Clean Top Header: Title + 「仅限尊贵的安卓用户」 + GitHub Link right beneath
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.BOTTOM);
        TextView titleTv = text("自动打卡", 28, cInk, true);
        headerRow.addView(titleTv, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView androidOnly = text("仅限尊贵的安卓用户", 12, cSub, false);
        androidOnly.setPadding(0, 0, 0, dp(3));
        headerRow.addView(androidOnly);
        root.addView(headerRow);

        LinearLayout ghRow = new LinearLayout(this);
        ghRow.setOrientation(LinearLayout.HORIZONTAL);
        ghRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ghLp = new LinearLayout.LayoutParams(-1, -2);
        ghLp.topMargin = dp(6);
        ghRow.addView(text("开源项目", 12, cSub, false), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView ghLink = text(GITHUB_SHORT + " ↗", 12, cAccent, false);
        ghLink.setOnClickListener(v -> openUrl(GITHUB_URL));
        ghRow.addView(ghLink);
        root.addView(ghRow, ghLp);

        // 2. Schedule Card
        boolean on = Timer.enabled(this);
        LinearLayout sched = card(root, 18, 18, 16);

        LinearLayout schedTop = new LinearLayout(this);
        schedTop.setOrientation(LinearLayout.HORIZONTAL);
        schedTop.setGravity(Gravity.CENTER_VERTICAL);
        schedTop.addView(text("每天定时打卡", 15, cInk, true), new LinearLayout.LayoutParams(0, -2, 1f));

        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        toggle.setTrackTintList(ColorStateList.valueOf(on ? cAccent : cDiv));
        toggle.setOnCheckedChangeListener((v, b) -> {
            Timer.prefs(this).edit().putBoolean("enabled", b).commit();
            if (!b) Timer.stop(this);
            Timer.daily(this);
            if (b && Build.VERSION.SDK_INT >= 33 && !getSystemService(NotificationManager.class).areNotificationsEnabled()) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 11);
            }
            draw();
        });
        schedTop.addView(toggle);
        sched.addView(schedTop);

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(-1, -2);
        trLp.topMargin = dp(12);

        TextView timeBig = text("21:00", 50, on ? cInk : cMuted, true);
        timeBig.setLetterSpacing(-0.02f);
        timeRow.addView(timeBig, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout metaCol = new LinearLayout(this);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        metaCol.setGravity(Gravity.END);
        long next = Timer.prefs(this).getLong("next", 0);
        TextView nextTv = text(on ? Timer.format(next).replaceFirst(":00$", "") : "定时已关闭", 12, cSub, false);
        metaCol.addView(nextTv);
        countdownView = text(on ? formatCountdown() : "—", 12, cSub, false);
        LinearLayout.LayoutParams cdLp = new LinearLayout.LayoutParams(-2, -2);
        cdLp.topMargin = dp(2);
        metaCol.addView(countdownView, cdLp);
        timeRow.addView(metaCol);
        sched.addView(timeRow, trLp);

        View sep = divider();
        LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        sepLp.topMargin = dp(14);
        sched.addView(sep, sepLp);

        LinearLayout schedFoot = new LinearLayout(this);
        schedFoot.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sfLp = new LinearLayout.LayoutParams(-1, -2);
        sfLp.topMargin = dp(12);
        schedFoot.addView(text("亮屏退回并弹窗 · 息屏自动关屏", 12, cSub, false), new LinearLayout.LayoutParams(0, -2, 1f));
        schedFoot.addView(text(on ? "运行中" : "已暂停", 12, on ? cOk : cMuted, true));
        sched.addView(schedFoot, sfLp);

        // 3. Permissions & System Status Section
        TextView secTitle = text("权限与状态", 13, cSub, true);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(-1, -2);
        stLp.topMargin = dp(16);
        stLp.leftMargin = dp(6);
        root.addView(secTitle, stLp);

        LinearLayout list = card(root, 18, 4, 8);
        boolean accOk = AttendanceService.isEnabled(this);
        addRow(list, true, "无障碍服务", "读取钉钉极速打卡结果",
                accOk ? "已开启" : "去设置 ›", accOk ? cOk : cAccent,
                accOk ? null : v -> new AlertDialog.Builder(this)
                        .setTitle("开启自动打卡")
                        .setMessage("开启无障碍后，只在定时触发后短时间读取钉钉极速打卡结果（弹窗和首页工作通知），不会盲点外勤或写原因页面。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("去设置", (d, w) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                        .show());

        boolean overlayOk = Settings.canDrawOverlays(this);
        addRow(list, false, "悬浮窗与后台弹窗", "到点唤醒并弹出打卡提示",
                overlayOk ? "已开启" : "去设置 ›", overlayOk ? cOk : cAccent,
                overlayOk ? null : v -> settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));

        PowerManager pm = getSystemService(PowerManager.class);
        boolean batteryOk = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        addRow(list, false, "电池优化白名单", "防止待机时被系统清理",
                batteryOk ? "已开启" : "去设置 ›", batteryOk ? cOk : cAccent,
                batteryOk ? null : v -> {
                    try { startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
                    catch (Exception e) {
                        try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
                        catch (Exception e2) { settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS); }
                    }
                });

        boolean notifOk = getSystemService(NotificationManager.class).areNotificationsEnabled();
        boolean exactOk = Timer.exact(this);
        boolean alarmNotifOk = notifOk && exactOk;
        addRow(list, false, "通知与精确闹钟", "准时触发并展示结果通知",
                alarmNotifOk ? "已开启" : "去设置 ›", alarmNotifOk ? cOk : cAccent,
                alarmNotifOk ? null : v -> {
                    if (!exactOk) settings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    else settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                });

        boolean secure = getSystemService(KeyguardManager.class).isDeviceSecure();
        addRow(list, false, "锁屏状态",
                secure ? "已设密码锁，10 分钟内一解锁即触发" : "无密码锁，息屏到点自动唤醒并关屏",
                secure ? "有密码" : "无密码", cSub, null);

        // 4. Primary Action Button
        TextView testBtn = text("15 秒后演练", 15, cBtnFg, true);
        testBtn.setGravity(Gravity.CENTER);
        testBtn.setMinHeight(dp(50));
        testBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x22000000 : 0x33FFFFFF), round(cBtnBg, 14), null));
        testBtn.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("演练极速打卡流程")
                .setMessage("15 秒后自动打开钉钉并退出：亮屏时弹出「打卡成功」卡片，息屏时发锁屏通知并自动关屏（不点击任何打卡按钮）。")
                .setNegativeButton("取消", null)
                .setPositiveButton("开始测试", (d, w) -> {
                    Timer.schedule(this, Timer.TEST, System.currentTimeMillis() + 15000);
                    Timer.status(this, "15 秒测试已安排");
                    Toast.makeText(this, "定时已开始", Toast.LENGTH_SHORT).show();
                    moveTaskToBack(true);
                }).show());
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(-1, -2);
        btnLp.topMargin = dp(16);
        root.addView(testBtn, btnLp);

        // 5. Status & Notes Footer
        TextView statusTv = text("最近记录：" + Timer.prefs(this).getString("status", "暂无运行记录"), 12, cSub, false);
        statusTv.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, -2);
        statusLp.topMargin = dp(16);
        statusLp.leftMargin = dp(4);
        statusLp.rightMargin = dp(4);
        root.addView(statusTv, statusLp);

        TextView noteTv = text("不在学校考勤范围绝不盲点外勤，自动提示「打卡失败，不在学校请自行打卡」。建议在系统应用管理中允许自启动与后台弹窗。", 12, cMuted, false);
        noteTv.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = dp(6);
        noteLp.leftMargin = dp(4);
        noteLp.rightMargin = dp(4);
        root.addView(noteTv, noteLp);

        frame.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        // Cold-start physical shatter Splash overlay (plays once per process launch)
        if (!splashShown) {
            splashShown = true;
            SplashView splash = new SplashView(this, dark, () -> frame.removeView(frame.findViewWithTag("splash")));
            splash.setTag("splash");
            frame.addView(splash, new FrameLayout.LayoutParams(-1, -1));
            splash.start();
        }

        setContentView(frame);
    }
}
