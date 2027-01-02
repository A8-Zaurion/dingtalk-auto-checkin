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
    private static final String AUTHOR_URL = "https://zaurion.shengsongkeji.cn/";
    private static final String AUTHOR_SHORT = "zaurion.shengsongkeji.cn";
    private static boolean splashShown = false;

    private final Handler ticker = new Handler(Looper.getMainLooper());
    private TextView countdownView;
    private boolean returnToSetup;
    private boolean dark;
    private int cBg, cCard, cDiv, cInk, cSub, cMuted, cAccent, cOk;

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
        } else {
            cBg = 0xFFF3F4F6;
            cCard = 0xFFFFFFFF;
            cDiv = 0xFFF0F1F4;
            cInk = 0xFF111827;
            cSub = 0xFF6B7280;
            cMuted = 0xFF9CA3AF;
            cAccent = 0xFF1677FF;
            cOk = 0xFF16A34A;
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

        row.addView(text(rightText, 13, rightColor, true));
        container.addView(row);
    }

    private TextView toolButton(String label, View.OnClickListener click) {
        TextView btn = text(label, 13, cInk, true);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(6), dp(12), dp(6), dp(12));
        GradientDrawable bg = round(cCard, 12);
        bg.setStroke(Math.max(1, dp(1)), cDiv);
        btn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x22FFFFFF : 0x14000000), bg, null));
        btn.setOnClickListener(click);
        return btn;
    }

    private void addTopLink(LinearLayout parent, String label, String shortUrl, String url, int topGap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOnClickListener(v -> openUrl(url));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topGap);
        row.addView(text(label, 12, cSub, false), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(text(shortUrl + " ↗", 12, cAccent, false));
        parent.addView(row, lp);
    }

    private boolean isHuawei() {
        return "HUAWEI".equalsIgnoreCase(Build.MANUFACTURER)
                || "HUAWEI".equalsIgnoreCase(Build.BRAND);
    }

    private void setDailyEnabled(boolean enabled) {
        Timer.prefs(this).edit().putBoolean("enabled", enabled).commit();
        if (!enabled) Timer.stop(this);
        Timer.daily(this);
        if (enabled && Build.VERSION.SDK_INT >= 33
                && !getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 11);
        }
        draw();
    }

    private void openSetupSetting(String action) {
        returnToSetup = true;
        try {
            startActivity(new Intent(action, Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException | SecurityException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void showSetupDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(5), dp(22), dp(4));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this, dark
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setTitle("设置向导")
                .setView(scroll)
                .setNegativeButton("关闭", null)
                .setPositiveButton("10 秒测试", (d, w) -> showTestDialog())
                .create();

        boolean enabled = Timer.enabled(this);
        addRow(box, true, "每天 21:00 定时", "到点打开钉钉",
                enabled ? "已开启" : "开启", enabled ? cOk : cAccent,
                enabled ? null : v -> {
                    dialog.dismiss();
                    setDailyEnabled(true);
                    showSetupDialog();
                });
        if (isHuawei()) {
            addRow(box, false, "华为启动管理",
                    "进入「耗电详情 → 启动管理」，关闭自动管理，开启自启动、关联启动和后台活动。\n"
                            + "找不到时，在系统设置搜索「应用启动管理」。",
                    "打开 ›", cAccent, v -> {
                        dialog.dismiss();
                        openSetupSetting(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    });
        }
        if (!Timer.exact(this)) {
            addRow(box, false, "准点提醒", "允许「闹钟和提醒」",
                    "去设置 ›", cAccent, v -> {
                        dialog.dismiss();
                        openSetupSetting(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    });
        }
        if (!Settings.canDrawOverlays(this)) {
            addRow(box, false, "从后台打开钉钉", "允许悬浮窗，并检查系统的后台弹窗设置。",
                    "去设置 ›", cAccent, v -> {
                        dialog.dismiss();
                        openSetupSetting(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                    });
        }
        dialog.show();
    }

    private void showStatusDialog() {
        String status = Timer.prefs(this).getString("daily_status", "");
        new AlertDialog.Builder(this)
                .setTitle("最近一次定时状态")
                .setMessage(status.isEmpty() ? "暂无定时状态" : status)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void showTestDialog() {
        new AlertDialog.Builder(this)
                .setTitle("10 秒后功能测试")
                .setMessage("点开始后可按电源键熄屏，10 秒后观察手机亮屏和钉钉跳转。钉钉会按它自己的设置处理极速打卡。\n\n测试不修改每天 21:00 的定时。")
                .setNegativeButton("取消", null)
                .setPositiveButton("开始 10 秒测试", (d, w) -> {
                    Timer.schedule(this, Timer.TEST, System.currentTimeMillis() + 10000);
                    Timer.status(this, "10 秒测试已安排（可熄屏等待）", false);
                    Toast.makeText(this, "10 秒后开始测试，现在可按电源键熄屏", Toast.LENGTH_SHORT).show();
                    moveTaskToBack(true);
                }).show();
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
        if (returnToSetup) {
            returnToSetup = false;
            showSetupDialog();
        }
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

        // 1. Top Header: 「商大学子权威打卡」 + transparent blue-bean emoji + 「仅限尊贵的安卓用户」 + GitHub & Author links
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(text("商大学子权威打卡", 24, cInk, true));

        ImageView emojiIv = new ImageView(this);
        emojiIv.setImageResource(R.drawable.title_landou);
        emojiIv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams emLp = new LinearLayout.LayoutParams(dp(26), dp(26));
        emLp.leftMargin = dp(6);
        titleRow.addView(emojiIv, emLp);
        root.addView(titleRow);

        TextView androidOnly = text("仅限尊贵的安卓用户", 12, cSub, false);
        LinearLayout.LayoutParams aoLp = new LinearLayout.LayoutParams(-2, -2);
        aoLp.topMargin = dp(4);
        root.addView(androidOnly, aoLp);

        addTopLink(root, "开源项目", GITHUB_SHORT, GITHUB_URL, 8);
        addTopLink(root, "创作者介绍", AUTHOR_SHORT, AUTHOR_URL, 4);

        // 2. Schedule Card
        boolean on = Timer.enabled(this);
        LinearLayout sched = card(root, 18, 18, 14);

        LinearLayout schedTop = new LinearLayout(this);
        schedTop.setOrientation(LinearLayout.HORIZONTAL);
        schedTop.setGravity(Gravity.CENTER_VERTICAL);
        schedTop.addView(text("每天定时打卡", 15, cInk, true), new LinearLayout.LayoutParams(0, -2, 1f));

        Switch toggle = new Switch(this);
        toggle.setChecked(on);
        toggle.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        toggle.setTrackTintList(ColorStateList.valueOf(on ? cAccent : cDiv));
        toggle.setOnCheckedChangeListener((v, b) -> setDailyEnabled(b));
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
        metaCol.addView(text(on ? Timer.format(next).replaceFirst(":00$", "") : "定时已关闭", 12, cSub, false));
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
        schedFoot.addView(text("钉钉按自身设置处理极速打卡", 12, cSub, false), new LinearLayout.LayoutParams(0, -2, 1f));
        schedFoot.addView(text(on ? "运行中" : "已暂停", 12, on ? cOk : cMuted, true));
        sched.addView(schedFoot, sfLp);

        LinearLayout setupCard = card(root, 18, 0, 12);
        addRow(setupCard, true, "设置向导", isHuawei() ? "华为后台设置与熄屏测试" : "定时权限与熄屏测试",
                "打开 ›", cAccent, v -> showSetupDialog());

        // 2.5 Sound & Volume Control Card (opens volume at 21:00 for DingTalk voice & result chime, then restores!)
        boolean soundOn = Timer.soundEnabled(this);
        int level = Timer.soundLevel(this);
        LinearLayout soundCard = card(root, 18, 14, 12);
        LinearLayout soundTop = new LinearLayout(this);
        soundTop.setOrientation(LinearLayout.HORIZONTAL);
        soundTop.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout soundTitleCol = new LinearLayout(this);
        soundTitleCol.setOrientation(LinearLayout.VERTICAL);
        soundTitleCol.addView(text("21:00 临时调高系统媒体音量", 14, cInk, true));
        TextView soundSub = text("专为听清钉钉自带「打卡成功」语音，本软件不发声，打完自动恢复", 11, cSub, false);
        LinearLayout.LayoutParams ssubLp = new LinearLayout.LayoutParams(-1, -2);
        ssubLp.topMargin = dp(2);
        soundTitleCol.addView(soundSub, ssubLp);
        soundTop.addView(soundTitleCol, new LinearLayout.LayoutParams(0, -2, 1f));

        Switch soundSw = new Switch(this);
        soundSw.setChecked(soundOn);
        soundSw.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        soundSw.setTrackTintList(ColorStateList.valueOf(soundOn ? cAccent : cDiv));
        soundSw.setOnCheckedChangeListener((v, b) -> {
            Timer.prefs(this).edit().putBoolean("sound_on", b).commit();
            draw();
        });
        soundTop.addView(soundSw);
        soundCard.addView(soundTop);

        if (soundOn) {
            LinearLayout volRow = new LinearLayout(this);
            volRow.setOrientation(LinearLayout.HORIZONTAL);
            volRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams vrLp = new LinearLayout.LayoutParams(-1, -2);
            vrLp.topMargin = dp(10);

            TextView pctTv = text(level + "%", 12, cInk, true);
            pctTv.setMinWidth(dp(38));
            volRow.addView(pctTv);

            SeekBar bar = new SeekBar(this);
            bar.setMax(100);
            bar.setProgress(level);
            bar.setThumbTintList(ColorStateList.valueOf(cAccent));
            bar.setProgressTintList(ColorStateList.valueOf(cAccent));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                    pctTv.setText(p + "%");
                }
                @Override public void onStartTrackingTouch(SeekBar sb) { }
                @Override public void onStopTrackingTouch(SeekBar sb) {
                    Timer.prefs(Main.this).edit().putInt("sound_level", sb.getProgress()).apply();
                }
            });
            volRow.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
            soundCard.addView(volRow, vrLp);
        }

        // 3. Permissions & System Status Section
        TextView secTitle = text("权限与状态", 13, cSub, true);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(-1, -2);
        stLp.topMargin = dp(16);
        stLp.leftMargin = dp(6);
        root.addView(secTitle, stLp);

        LinearLayout list = card(root, 18, 4, 8);
        boolean accOk = AttendanceService.isEnabled(this);
        addRow(list, true, "无障碍服务", "可选，用于核验钉钉极速打卡结果",
                accOk ? "已开启" : "去设置 ›", accOk ? cOk : cAccent,
                accOk ? null : v -> new AlertDialog.Builder(this)
                        .setTitle("开启你的商大")
                        .setMessage("开启无障碍后，只在定时触发后短时间读取钉钉极速打卡结果（弹窗和首页工作通知），不会盲点外勤或写原因页面。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("去设置", (d, w) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                        .show());

        boolean overlayOk = Settings.canDrawOverlays(this);
        addRow(list, false, "悬浮窗与后台弹窗", "允许后台到点自动拉起钉钉",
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
                secure ? "到点亮屏提醒，解锁后可点通知打开钉钉" : "息屏时到点唤醒并打开钉钉",
                secure ? "有密码" : "无密码", cSub, null);

        LinearLayout toolRow = new LinearLayout(this);
        toolRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams toolLp = new LinearLayout.LayoutParams(-1, -2);
        toolLp.topMargin = dp(14);

        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, -2, 1f);
        b1.rightMargin = dp(8);
        toolRow.addView(toolButton("运行状态", v -> showStatusDialog()), b1);

        toolRow.addView(toolButton("10 秒测试", v -> showTestDialog()), new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(toolRow, toolLp);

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
