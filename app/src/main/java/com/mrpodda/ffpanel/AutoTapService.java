package com.mrpodda.ffpanel;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.TextView;

public class AutoTapService extends AccessibilityService {

    private WindowManager wm;
    private FrameLayout bubble, cross;
    private WindowManager.LayoutParams bubbleLp, crossLp;
    private TextView bubbleText;

    private boolean running = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int screenW = 1080, screenH = 1920;

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            fire();
            handler.postDelayed(this, 80);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);

        Point p = new Point();
        wm.getDefaultDisplay().getRealSize(p);
        screenW = p.x;
        screenH = p.y;

        buildCross();
        buildBubble();
    }

    /* ---------------- crosshair ---------------- */

    private void buildCross() {
        cross = new FrameLayout(this);
        cross.setBackgroundResource(R.drawable.crosshair);

        crossLp = new WindowManager.LayoutParams(
                dp(52), dp(52),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        crossLp.gravity = Gravity.CENTER;
        crossLp.x = 0;
        crossLp.y = -dp(60);

        cross.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            int sx, sy;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = crossLp.x;
                        sy = crossLp.y;
                        dx = e.getRawX();
                        dy = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float mx = e.getRawX() - dx;
                        float my = e.getRawY() - dy;
                        if (Math.abs(mx) > 6 || Math.abs(my) > 6) moved = true;
                        crossLp.x = sx + (int) mx;
                        crossLp.y = sy + (int) my;
                        wm.updateViewLayout(cross, crossLp);
                        return true;
                    default:
                        return false;
                }
            }
        });

        wm.addView(cross, crossLp);
    }

    /* ---------------- bubble ---------------- */

    private void buildBubble() {
        bubble = new FrameLayout(this);
        bubble.setBackgroundResource(R.drawable.bubble_off);

        bubbleText = new TextView(this);
        bubbleText.setText("AUTO");
        bubbleText.setTextColor(0xFFFFFFFF);
        bubbleText.setTextSize(11);
        bubbleText.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        bubble.addView(bubbleText, fp);

        bubbleLp = new WindowManager.LayoutParams(
                dp(58), dp(58),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        bubbleLp.x = dp(14);
        bubbleLp.y = dp(220);

        bubble.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            int sx, sy;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = bubbleLp.x;
                        sy = bubbleLp.y;
                        dx = e.getRawX();
                        dy = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float mx = e.getRawX() - dx;
                        float my = e.getRawY() - dy;
                        if (Math.abs(mx) > 6 || Math.abs(my) > 6) moved = true;
                        bubbleLp.x = sx + (int) mx;
                        bubbleLp.y = sy + (int) my;
                        wm.updateViewLayout(bubble, bubbleLp);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) toggle();
                        return true;
                    default:
                        return false;
                }
            }
        });

        wm.addView(bubble, bubbleLp);
    }

    /* ---------------- toggle ---------------- */

    private void toggle() {
        running = !running;

        bubbleText.setText(running ? "ON" : "AUTO");
        bubble.setBackgroundResource(running ? R.drawable.bubble_on : R.drawable.bubble_off);

        if (running) {
            crossLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            crossLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        wm.updateViewLayout(cross, crossLp);

        handler.removeCallbacks(loop);
        if (running) handler.post(loop);
    }

    /* ---------------- tap ---------------- */

    private void fire() {
        if (Build.VERSION.SDK_INT < 24) return;

        int x = screenW / 2 + crossLp.x;
        int y = screenH / 2 + crossLp.y;

        Path path = new Path();
        path.moveTo(x, y);

        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 55);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();

        dispatchGesture(gesture, null, null);
    }

    /* ---------------- lifecycle ---------------- */

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(loop);
        if (wm != null) {
            if (bubble != null) try { wm.removeView(bubble); } catch (Exception ignored) {}
            if (cross != null) try { wm.removeView(cross); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
