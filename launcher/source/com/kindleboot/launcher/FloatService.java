package com.kindleboot.launcher;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * 常驻悬浮入口，可拖动。
 *
 * 交互约定（墨水屏下尽量少刷新）：
 *   - 短按（<1.2s 且没拖动）→ 回桌面，与旧版一致
 *   - 拖动 → 移动位置，松手才落位并写入 SharedPreferences，下次开机沿用
 *   - 长按（≥1.2s 没拖动）→ 复位到默认位置（x=466dp, y=96dp）
 *
 * 坐标注意（实测）：lp.y 从状态栏(33px)下方起算，顶部 90px 被系统 tab 栏吃掉点击，
 * 所以 y 下限取 64dp（实际落屏 ≈97px），保证按钮永远在可点区域内。
 */
public class FloatService extends Service {

    private static final String TAG = "KindleFloat";

    private static final String PREF = "floatpos";
    private static final String KX = "x";
    private static final String KY = "y";

    private static final int W_DP = 56;
    private static final int H_DP = 38;
    private static final int DEF_X_DP = 466;
    private static final int DEF_Y_DP = 96;

    /** 拖动时两次重绘的最小间隔，避免单核 CPU 被 IPC 拖死 */
    private static final long MOVE_THROTTLE_MS = 70;
    /** 短按 / 长按分界 */
    private static final long LONG_PRESS_MS = 1200;

    private WindowManager wm;
    private TextView view;
    private WindowManager.LayoutParams lp;
    private boolean added = false;

    private int slop;
    private int downRawX, downRawY, startX, startY;
    private long downTime, lastMoveTs;
    private boolean dragging;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        slop = ViewConfiguration.get(this).getScaledTouchSlop();
        addFloat();
    }

    private void addFloat() {
        try {
            view = new TextView(this);
            view.setText("桌面");
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            view.setTextColor(Color.BLACK);
            view.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.RECTANGLE);
            g.setColor(Color.WHITE);
            g.setStroke(dp(2), Color.BLACK);
            view.setBackgroundDrawable(g);

            lp = new WindowManager.LayoutParams(
                    dp(W_DP), dp(H_DP),
                    WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.LEFT;

            SharedPreferences sp = getSharedPreferences(PREF, MODE_PRIVATE);
            lp.x = sp.getInt(KX, dp(DEF_X_DP));
            lp.y = sp.getInt(KY, dp(DEF_Y_DP));
            clamp();

            view.setOnTouchListener(new View.OnTouchListener() {
                public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            downRawX = (int) e.getRawX();
                            downRawY = (int) e.getRawY();
                            startX = lp.x;
                            startY = lp.y;
                            downTime = SystemClock.uptimeMillis();
                            lastMoveTs = 0;
                            dragging = false;
                            return true;

                        case MotionEvent.ACTION_MOVE: {
                            int dx = (int) e.getRawX() - downRawX;
                            int dy = (int) e.getRawY() - downRawY;
                            if (!dragging
                                    && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                                dragging = true;
                            }
                            if (!dragging) {
                                return true;
                            }
                            long now = SystemClock.uptimeMillis();
                            if (now - lastMoveTs < MOVE_THROTTLE_MS) {
                                return true;
                            }
                            lastMoveTs = now;
                            moveTo(startX + dx, startY + dy);
                            return true;
                        }

                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL: {
                            long dur = SystemClock.uptimeMillis() - downTime;
                            if (dragging) {
                                moveTo(startX + ((int) e.getRawX() - downRawX),
                                        startY + ((int) e.getRawY() - downRawY));
                                save();
                                Log.i(TAG, "drag end x=" + lp.x + " y=" + lp.y);
                            } else if (dur >= LONG_PRESS_MS) {
                                moveTo(dp(DEF_X_DP), dp(DEF_Y_DP));
                                save();
                                Log.i(TAG, "long press -> reset to default");
                            } else {
                                Log.i(TAG, "tap (" + dur + "ms) -> goHome");
                                goHome();
                            }
                            dragging = false;
                            return true;
                        }
                    }
                    return false;
                }
            });

            wm.addView(view, lp);
            added = true;
            Log.i(TAG, "float added x=" + lp.x + " y=" + lp.y
                    + " size=" + dp(W_DP) + "x" + dp(H_DP) + " slop=" + slop);
        } catch (Throwable t) {
            Log.e(TAG, "float add failed: " + t);
        }
    }

    /** 限位：不得进入顶部 90px tab 栏，也不得压住底部翻页栏 */
    private void clamp() {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int w = dp(W_DP);
        int h = dp(H_DP);
        int minY = dp(64);              // 实际落屏 ≈ 97px，已在 90px tab 栏之下
        int maxY = screenH - h - dp(120);
        if (maxY < minY) {
            maxY = minY;
        }
        if (lp.x < 0) {
            lp.x = 0;
        }
        if (lp.x > screenW - w) {
            lp.x = screenW - w;
        }
        if (lp.y < minY) {
            lp.y = minY;
        }
        if (lp.y > maxY) {
            lp.y = maxY;
        }
    }

    private void moveTo(int x, int y) {
        try {
            lp.x = x;
            lp.y = y;
            clamp();
            wm.updateViewLayout(view, lp);
        } catch (Throwable t) {
            Log.e(TAG, "moveTo failed: " + t);
        }
    }

    private void save() {
        try {
            getSharedPreferences(PREF, MODE_PRIVATE).edit()
                    .putInt(KX, lp.x).putInt(KY, lp.y).apply();
        } catch (Throwable ignored) {
        }
    }

    private void goHome() {
        try {
            Intent i = new Intent(this, HomeActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
            Log.i(TAG, "goHome ok");
        } catch (Throwable t) {
            Log.e(TAG, "goHome failed: " + t);
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void onDestroy() {
        try {
            if (added && view != null && wm != null) {
                wm.removeView(view);
            }
        } catch (Throwable ignored) {
        }
        added = false;
        view = null;
        super.onDestroy();
    }
}
