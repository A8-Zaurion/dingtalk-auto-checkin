package cn.local.ninebell;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 钉钉「极速打卡」自动核验与反馈服务：
 * 1. 触发时记住手机原本是否息屏（wasScreenOff）：
 *    - 原本亮屏（正在用手机）：打开钉钉快速完成极速打卡 -> 自动退出钉钉 -> 弹出「打卡成功」悬浮卡片与通知；
 *    - 原本息屏：唤醒打开钉钉完成极速打卡 -> 退出钉钉 -> 发送锁屏可见的「打卡成功」弹窗通知 -> 自动息屏锁屏；
 * 2. 若不在学校考勤范围导致未触发极速打卡（或弹出外勤/写原因页面）：
 *    - 绝不盲点外勤按钮；提示「打卡失败，不在学校请自行打卡」（亮屏弹悬浮卡片+通知，息屏留锁屏通知并自动息屏）；
 * 3. 若首次打开钉钉后 16 秒内未检测到成功（如定位刚唤醒较慢），自动切回桌面再拉起钉钉重试一次极速打卡。
 */
public final class AttendanceService extends AccessibilityService {
    private static final String TAG = "NineBell";
    private static final String ID = "com.alibaba.android.rimet:id/";
    private static final long COLD_GRACE_MS = 4500;      // 钉钉冷启动宽限期
    private static final long RELAUNCH_AT_MS = 16000;    // 首次未检测到极速打卡时，切出再拉起钉钉重试一次
    private static final long TOTAL_LIMIT_MS = 36000;    // 总观察时限
    private static final Pattern RESULT =
            Pattern.compile("考勤打卡[:：]\\s*(\\d{1,2})[:：](\\d{2}).*成功");
    private static final Pattern QUICK_SUCCESS =
            Pattern.compile("(极速|上班|下班)?打卡成功[！!。]?");

    private static AttendanceService connected;
    private static volatile boolean pendingRun;
    private static volatile boolean pendingDry;
    private static volatile boolean pendingScreenOff;
    private static volatile long pendingUntil;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = this::inspect;
    private long started, startedWall, lastAction, relaunchedAt;
    private int backs, scrolls;
    private boolean dry, wasScreenOff, relaunched;
    private View activeBanner;
    private boolean unlockRegistered;
    private final BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_USER_PRESENT.equals(intent.getAction())) onUserUnlocked();
        }
    };

    static boolean isEnabled(Context context) {
        ComponentName expected = new ComponentName(context, AttendanceService.class);
        AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
        for (AccessibilityServiceInfo info : manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (expected.equals(ComponentName.unflattenFromString(info.getId()))) return true;
        }
        return false;
    }

    /** dry=true 为演练：完整测试打开钉钉、核验读取、退出钉钉、弹窗与（息屏时）自动关屏。 */
    static boolean begin(Context context, boolean dry, boolean wasScreenOff) {
        if (connected != null) {
            connected.startRun(dry, wasScreenOff);
            return true;
        }
        if (isEnabled(context)) {
            pendingRun = true;
            pendingDry = dry;
            pendingScreenOff = wasScreenOff;
            pendingUntil = SystemClock.elapsedRealtime() + 15000;
            Log.i(TAG, "等待无障碍服务连接后启动");
            return true;
        }
        return false;
    }

    static void cancel() {
        pendingRun = false;
        if (connected != null) connected.reset();
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        connected = this;
        if (!unlockRegistered) {
            try {
                IntentFilter filter = new IntentFilter(Intent.ACTION_USER_PRESENT);
                if (Build.VERSION.SDK_INT >= 33) {
                    registerReceiver(unlockReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    registerReceiver(unlockReceiver, filter);
                }
                unlockRegistered = true;
            } catch (RuntimeException ignored) { }
        }
        if (pendingRun && SystemClock.elapsedRealtime() <= pendingUntil) {
            boolean d = pendingDry;
            boolean sOff = pendingScreenOff;
            pendingRun = false;
            startRun(d, sOff);
        } else {
            pendingRun = false;
        }
    }

    @Override public void onDestroy() {
        reset();
        dismissBanner();
        if (unlockRegistered) {
            try { unregisterReceiver(unlockReceiver); } catch (RuntimeException ignored) { }
            unlockRegistered = false;
        }
        if (connected == this) connected = null;
        super.onDestroy();
    }

    @Override public void onInterrupt() { }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (started == 0 || dry || event.getEventType() != AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) return;
        if (event.getPackageName() == null || !Timer.PKG.contentEquals(event.getPackageName())) return;
        StringBuilder all = new StringBuilder();
        for (CharSequence value : event.getText()) all.append(value).append(' ');
        if (event.getParcelableData() instanceof Notification) {
            Bundle extras = ((Notification) event.getParcelableData()).extras;
            if (extras != null) {
                all.append(extras.getCharSequence(Notification.EXTRA_TITLE)).append(' ')
                   .append(extras.getCharSequence(Notification.EXTRA_TEXT)).append(' ')
                   .append(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
            }
        }
        String text = clean(all);
        Log.i(TAG, "钉钉通知: " + text);
        if (QUICK_SUCCESS.matcher(text).find() || resultSince(text, startedWall - 60000)) {
            finishRun(true, "打卡成功", "钉钉极速打卡已自动完成", "打卡成功（钉钉通知确认）");
        }
    }

    private void startRun(boolean dry, boolean wasScreenOff) {
        reset();
        this.dry = dry;
        this.wasScreenOff = wasScreenOff;
        started = SystemClock.elapsedRealtime();
        startedWall = System.currentTimeMillis();
        Log.i(TAG, "开始运行 dry=" + dry + " wasScreenOff=" + wasScreenOff);
        handler.postDelayed(check, 500);
    }

    private void reset() {
        handler.removeCallbacks(check);
        started = startedWall = lastAction = relaunchedAt = 0;
        backs = scrolls = 0;
        dry = wasScreenOff = relaunched = false;
    }

    private void finishRun(boolean success, String popupTitle, String popupMsg, String statusMsg) {
        final boolean screenOffAtStart = this.wasScreenOff;
        reset();
        Timer.status(this, statusMsg);

        // 1. 退出钉钉：原本在用手机时退回上一个应用（若钉钉仍在栈顶再补一次返回/回桌面），原本息屏则直接回桌面
        if (screenOffAtStart) {
            performGlobalAction(GLOBAL_ACTION_HOME);
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK);
            handler.postDelayed(() -> {
                AccessibilityNodeInfo r = getRootInActiveWindow();
                if (r != null && Timer.PKG.contentEquals(r.getPackageName())) {
                    performGlobalAction(GLOBAL_ACTION_BACK);
                }
            }, 300);
        }

        // 2. 弹出结果通知（高优先级、锁屏可见）+ 悬浮弹窗卡片 + 播放提示音并在播完后恢复原音量
        final String noticeTitle = "你的商大 · " + popupTitle;
        final String bannerSub = popupMsg.startsWith("打卡失败，") ? popupMsg.substring(5) : popupMsg;
        handler.postDelayed(() -> {
            Timer.resultNotice(this, success, noticeTitle, popupMsg);
            Timer.playChime(this, false);
            Timer.scheduleRestoreVolume(this, 3000L);
            showBanner(success, popupTitle, bannerSub, screenOffAtStart ? 1500 : 4000);
        }, 450);

        // 3. 若触发前手机是息屏状态，保存待解锁弹窗（穿透免打扰，下次解锁立即弹出），并自动息屏锁屏
        if (screenOffAtStart && Build.VERSION.SDK_INT >= 28) {
            Timer.prefs(this).edit()
                    .putBoolean("pop_ok", success)
                    .putString("pop_title", popupTitle)
                    .putString("pop_sub", bannerSub)
                    .putLong("pop_until", System.currentTimeMillis() + 14400000L)
                    .apply();
            handler.postDelayed(() -> {
                dismissBanner();
                boolean locked = performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
                Log.i(TAG, "自动息屏锁屏: " + locked);
            }, 2000);
        }
    }

    private void onUserUnlocked() {
        SharedPreferences p = Timer.prefs(this);
        long waitUntil = p.getLong("until", 0);
        if (waitUntil > System.currentTimeMillis() && started == 0) {
            boolean waitDry = p.getBoolean("wait_dry", false);
            Timer.stopRetry(this);
            Log.i(TAG, "检测到用户解锁，立即执行待办打卡 dry=" + waitDry);
            Timer.status(this, "已解锁，正在打开钉钉");
            try {
                startActivity(new Intent(this, Open.class)
                        .putExtra("dry", waitDry)
                        .putExtra("screenOff", false)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            } catch (RuntimeException ex) {
                Log.w(TAG, "unlockLaunch", ex);
            }
            return;
        }
        showPendingUnlockPopup();
    }

    private void showPendingUnlockPopup() {
        SharedPreferences p = Timer.prefs(this);
        long until = p.getLong("pop_until", 0);
        if (until <= 0) return;
        boolean ok = p.getBoolean("pop_ok", true);
        String title = p.getString("pop_title", ok ? "打卡成功" : "打卡失败");
        String sub = p.getString("pop_sub", "");
        p.edit().remove("pop_until").remove("pop_title").remove("pop_sub").remove("pop_ok").apply();
        if (System.currentTimeMillis() > until) return;
        handler.postDelayed(() -> showBanner(ok, title, sub, 4500), 400);
    }

    /** 即使无障碍被系统关闭，也可由 Open 直接弹出醒目悬浮提醒，确保用户一定知道状态。 */
    static void showOverlayAlert(Context ctx, boolean success, String title, String message, long durationMs) {
        if (!Settings.canDrawOverlays(ctx)) return;
        Handler main = new Handler(Looper.getMainLooper());
        main.post(() -> {
            try {
                WindowManager wm = ctx.getSystemService(WindowManager.class);
                float d = ctx.getResources().getDisplayMetrics().density;
                int padH = Math.round(20 * d), padV = Math.round(14 * d);

                LinearLayout card = new LinearLayout(ctx);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(padH, padV, padH, padV);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(16 * d);
                bg.setColor(0xF518181B);
                card.setBackground(bg);
                card.setElevation(10 * d);

                View dot = new View(ctx);
                GradientDrawable dotBg = new GradientDrawable();
                dotBg.setShape(GradientDrawable.OVAL);
                dotBg.setColor(success ? 0xFF22C55E : 0xFFEF4444);
                dot.setBackground(dotBg);
                LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(Math.round(9 * d), Math.round(9 * d));
                dotLp.rightMargin = Math.round(12 * d);
                card.addView(dot, dotLp);

                LinearLayout col = new LinearLayout(ctx);
                col.setOrientation(LinearLayout.VERTICAL);

                TextView t1 = new TextView(ctx);
                t1.setText(title);
                t1.setTextColor(Color.WHITE);
                t1.setTextSize(15);
                t1.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                col.addView(t1);

                TextView t2 = new TextView(ctx);
                t2.setText(message);
                t2.setTextColor(0xFFA1A1AA);
                t2.setTextSize(12.5f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.topMargin = Math.round(2 * d);
                col.addView(t2, lp);
                card.addView(col);

                WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT);
                params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                params.y = Math.round(64 * d);

                Runnable remove = () -> {
                    try { wm.removeViewImmediate(card); } catch (RuntimeException ignored) { }
                };
                card.setOnClickListener(v -> remove.run());
                wm.addView(card, params);
                main.postDelayed(remove, durationMs);
            } catch (RuntimeException ex) {
                Log.w(TAG, "showOverlayAlert", ex);
            }
        });
    }

    private void showBanner(boolean success, String title, String message, long durationMs) {
        dismissBanner();
        if (!Settings.canDrawOverlays(this)) return;
        try {
            WindowManager wm = getSystemService(WindowManager.class);
            float d = getResources().getDisplayMetrics().density;
            int padH = Math.round(20 * d), padV = Math.round(14 * d);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(padH, padV, padH, padV);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(16 * d);
            bg.setColor(0xF518181B);
            card.setBackground(bg);
            card.setElevation(10 * d);

            View dot = new View(this);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(success ? 0xFF22C55E : 0xFFEF4444);
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(Math.round(9 * d), Math.round(9 * d));
            dotLp.rightMargin = Math.round(12 * d);
            card.addView(dot, dotLp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);

            TextView t1 = new TextView(this);
            t1.setText(title);
            t1.setTextColor(Color.WHITE);
            t1.setTextSize(15);
            t1.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            col.addView(t1);

            TextView t2 = new TextView(this);
            t2.setText(message);
            t2.setTextColor(0xFFA1A1AA);
            t2.setTextSize(12.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = Math.round(2 * d);
            col.addView(t2, lp);
            card.addView(col);

            card.setOnClickListener(v -> dismissBanner());

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            params.y = Math.round(64 * d);
            wm.addView(card, params);
            activeBanner = card;
            handler.postDelayed(this::dismissBanner, durationMs);
        } catch (RuntimeException ex) {
            Log.w(TAG, "showBanner", ex);
        }
    }

    private void dismissBanner() {
        if (activeBanner == null) return;
        try {
            getSystemService(WindowManager.class).removeViewImmediate(activeBanner);
        } catch (RuntimeException ignored) { }
        activeBanner = null;
    }

    private void inspect() {
        if (started == 0) return;
        long now = SystemClock.elapsedRealtime();
        if (now > started + TOTAL_LIMIT_MS) {
            if (dry) {
                finishRun(false, "演练超时", "未能读取钉钉首页，请检查钉钉是否已登录", "演练超时：未能读取钉钉首页");
            } else {
                finishRun(false, "打卡失败", "打卡失败，不在学校请自行打卡", "打卡失败：未触发极速打卡（可能不在学校）");
            }
            return;
        }
        if (!getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null && root.getPackageName() != null
                    && Timer.PKG.contentEquals(root.getPackageName())) {
                try { examine(new Screen(root), now); }
                catch (RuntimeException ex) { Log.w(TAG, "examine", ex); }
            }
        }
        if (started != 0) handler.postDelayed(check, 400);
    }

    private void examine(Screen s, long now) {
        if (s.login()) {
            finishRun(false, "打卡失败", "打卡失败，请先登录钉钉后自行打卡", "打卡失败：钉钉未登录");
            return;
        }

        // 1. 优先检查界面上是否直接弹出「极速打卡成功」或最近一条工作通知已显示成功
        if (!dry && s.quickPopup()) {
            finishRun(true, "打卡成功", "钉钉极速打卡已自动完成", "打卡成功（极速打卡弹窗确认）");
            return;
        }
        if (!dry && s.resultSince(startedWall - 60000)) {
            finishRun(true, "打卡成功", "钉钉极速打卡已自动完成", "打卡成功（工作通知确认）");
            return;
        }

        // 2. 真实执行且 16 秒仍未检测到成功：退到桌面再拉起钉钉一次，重新触发「从后台打开钉钉」极速打卡
        if (!dry && !relaunched && now - started >= RELAUNCH_AT_MS) {
            relaunched = true;
            relaunchedAt = now;
            backs = 0;
            scrolls = 0;
            Log.i(TAG, "首次未检测到极速打卡，切回桌面再拉起钉钉重试");
            Timer.status(this, "重试唤醒钉钉以触发极速打卡");
            performGlobalAction(GLOBAL_ACTION_HOME);
            handler.postDelayed(() -> {
                if (started == 0) return;
                Intent d = getPackageManager().getLaunchIntentForPackage(Timer.PKG);
                if (d != null) {
                    try {
                        startActivity(d.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                    } catch (RuntimeException ex) {
                        Log.w(TAG, "relaunch", ex);
                    }
                }
            }, 1100);
            return;
        }

        // 3. 在首页「消息」页时，确保停在顶部「消息」列表以读取「工作通知」
        if (s.home()) {
            if (now - lastAction < 1400) return;
            AccessibilityNodeInfo tab = s.messageTab();
            if (tab != null) { lastAction = now; click(tab); return; }
            AccessibilityNodeInfo allTab = s.allMessagesFilter();
            if (allTab != null) { lastAction = now; click(allTab); return; }
            if (s.entry() == null && scrolls < 5) {
                scrolls++;
                lastAction = now;
                scrollToTop(s.rootBounds);
                return;
            }
            // 测试模式：已确认自动打开钉钉并读取到首页，弹出「打卡成功（测试）」提醒
            if (dry && now - started >= 2500) {
                String latest = s.latestAttendanceText();
                String sub = "测试通过，正式 21:00 将自动打卡并按结果提醒";
                String log = "测试完成（" + (wasScreenOff ? "息屏自动关屏" : "亮屏退回弹窗") + "）"
                        + (latest != null ? (" · " + latest) : "");
                finishRun(true, "打卡成功（测试）", sub, log);
            }
            return;
        }

        // 4. 冷启动或重新拉起后的宽限期内不按返回键，给极速打卡弹窗和定位留足时间
        if (now - started < COLD_GRACE_MS) return;
        if (relaunchedAt > 0 && now - relaunchedAt < COLD_GRACE_MS) return;

        // 若钉钉弹出外勤/填写原因等页面（通常表示不在学校考勤范围），不乱点按钮，直接报失败提醒
        if (s.needsManualInput()) {
            finishRun(false, "打卡失败", "打卡失败，不在学校请自行打卡", "打卡失败：钉钉弹出外勤或填写原因页");
            return;
        }
        if (now - lastAction > 1600 && backs < 5) back(now);
    }

    private void back(long now) {
        backs++;
        lastAction = now;
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    private void scrollToTop(Rect bounds) {
        float cx = bounds.width() > 0 ? bounds.exactCenterX() : 540f;
        float h = bounds.height() > 0 ? bounds.height() : 2200f;
        float y1 = bounds.top + h * 0.35f;
        float y2 = bounds.top + h * 0.78f;
        Path path = new Path();
        path.moveTo(cx, y1);
        path.lineTo(cx, y2);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 260)).build();
        Log.i(TAG, "scrollToTop " + cx + ": " + y1 + "->" + y2);
        dispatchGesture(gesture, null, null);
    }

    private boolean click(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo target = Screen.clickable(node);
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        Path path = new Path();
        path.moveTo(r.exactCenterX(), r.exactCenterY());
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 80)).build();
        return dispatchGesture(gesture, null, null);
    }

    static String clean(CharSequence value) {
        return value == null ? "" : value.toString().replaceAll("[\\s\\u00A0\\u3000]+", "");
    }

    /** 文字里含「考勤打卡: HH:mm …成功」，且这个时间不早于 since。 */
    static boolean resultSince(String text, long since) {
        Matcher m = RESULT.matcher(text);
        while (m.find()) {
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(m.group(1)));
            c.set(Calendar.MINUTE, Integer.parseInt(m.group(2)));
            c.set(Calendar.SECOND, 59);
            c.set(Calendar.MILLISECOND, 0);
            long t = c.getTimeInMillis();
            if (t >= since && t <= System.currentTimeMillis() + 120000) return true;
        }
        return false;
    }

    private static final class Screen {
        final List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        final Rect rootBounds = new Rect();

        Screen(AccessibilityNodeInfo root) {
            root.getBoundsInScreen(rootBounds);
            ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
            queue.add(root);
            while (!queue.isEmpty() && nodes.size() < 800) {
                AccessibilityNodeInfo node = queue.removeFirst();
                if (!node.isVisibleToUser()) continue;
                nodes.add(node);
                for (int i = 0; i < node.getChildCount(); i++) {
                    AccessibilityNodeInfo child = node.getChild(i);
                    if (child != null) queue.addLast(child);
                }
            }
        }

        AccessibilityNodeInfo byId(String id, String text) {
            for (AccessibilityNodeInfo n : nodes) {
                if ((ID + id).equals(n.getViewIdResourceName())
                        && (text == null || text.equals(clean(n.getText())))) return n;
            }
            return null;
        }

        boolean includes(String... labels) {
            for (AccessibilityNodeInfo n : nodes) {
                String t = clean(n.getText()), d = clean(n.getContentDescription());
                for (String l : labels) if (l.equals(t) || l.equals(d)) return true;
            }
            return false;
        }

        boolean login() {
            return includes("登录", "同意并登录", "其他方式登录")
                    && includes("手机号", "请输入手机号", "验证码", "请输入验证码", "密码",
                        "请输入密码", "获取验证码", "欢迎使用钉钉");
        }

        boolean home() {
            return byId("home_app_item", null) != null || byId("header_home_org_name", null) != null;
        }

        boolean quickPopup() {
            for (AccessibilityNodeInfo n : nodes) {
                String t = clean(n.getText()), d = clean(n.getContentDescription());
                if (QUICK_SUCCESS.matcher(t).matches() || QUICK_SUCCESS.matcher(d).matches()) return true;
            }
            return false;
        }

        boolean needsManualInput() {
            return includes("外勤打卡", "填写原因", "请输入原因", "必填原因", "打卡原因",
                    "外勤备注", "打卡备注", "拍照打卡", "人脸识别", "刷脸打卡", "异常打卡");
        }

        AccessibilityNodeInfo entry() { return byId("im_ding_kit_item_txt", "打卡"); }

        AccessibilityNodeInfo messageTab() {
            for (AccessibilityNodeInfo n : nodes) {
                if ((ID + "home_app_item").equals(n.getViewIdResourceName())
                        && clean(n.getContentDescription()).equals("消息")) return n;
            }
            return null;
        }

        AccessibilityNodeInfo allMessagesFilter() {
            for (AccessibilityNodeInfo n : nodes) {
                if (n.isClickable() && !n.isSelected() && "消息".equals(clean(n.getText()))
                        && n.getViewIdResourceName() == null) {
                    return n;
                }
            }
            return null;
        }

        boolean resultSince(long since) {
            for (AccessibilityNodeInfo n : nodes) {
                if (AttendanceService.resultSince(clean(n.getText()), since)
                        || AttendanceService.resultSince(clean(n.getContentDescription()), since)) return true;
            }
            return false;
        }

        String latestAttendanceText() {
            for (AccessibilityNodeInfo n : nodes) {
                String t = n.getText() == null ? "" : n.getText().toString().trim();
                if (t.contains("考勤打卡")) return t;
            }
            return null;
        }

        static AccessibilityNodeInfo clickable(AccessibilityNodeInfo node) {
            for (int layer = 0; node != null && layer < 4; layer++, node = node.getParent()) {
                if (node.isEnabled() && node.isClickable()) return node;
            }
            return null;
        }
    }
}
