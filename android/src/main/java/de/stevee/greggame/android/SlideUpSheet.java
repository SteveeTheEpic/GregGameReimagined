package de.stevee.greggame.android;

import de.stevee.greggame.shared.appearance.VoltageTheme;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;

abstract class SlideUpSheet extends Dialog {
    final GameDashboard dashboard;
    final VoltageTheme theme;

    SlideUpSheet(GameDashboard dashboard) {
        super(dashboard.getContext());
        this.dashboard = dashboard;
        theme = dashboard.theme;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCanceledOnTouchOutside(true);
    }

    LinearLayout panel(View scroll, String title) {
        var sheet = new SwipeSheet(scroll);
        sheet.setBackground(dashboard.shape(theme.surface(), theme.border(), 20));
        sheet.setAccessibilityPaneTitle(title);

        var handle = new View(getContext());
        handle.setBackground(dashboard.shape(theme.border(), 0, 3));
        handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        var handleParams = new LinearLayout.LayoutParams(dashboard.dp(32), dashboard.dp(4));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        handleParams.topMargin = dashboard.dp(8);
        sheet.addView(handle, handleParams);

        return sheet;
    }

    LinearLayout header(String title) {
        var header = dashboard.line();
        header.setPadding(dashboard.dp(20), dashboard.dp(6), dashboard.dp(12), 0);
        var heading = dashboard.text(title, 13, theme.muted(), "sans-serif-medium");
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        var close = new Button(getContext());
        close.setText("Close");
        close.setAllCaps(false);
        close.setTextColor(theme.accent());
        close.setBackgroundTintList(null);
        close.setBackground(dashboard.ripple(theme.raised(), theme.border(), 10));
        close.setOnClickListener(view -> dismiss());
        header.addView(close, new LinearLayout.LayoutParams(-2, dashboard.dp(48)));
        return header;
    }

    void installPanel(LinearLayout sheet) {
        setContentView(sheet);
        var window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        window.setDimAmount(0.60f);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        int animation = getContext().getResources().getIdentifier(
                "DetailSheetAnimation", "style", getContext().getPackageName());
        window.setWindowAnimations(animation);
    }

    @Override protected void onStart() {
        super.onStart();
        var metrics = dashboard.getContext().getSystemService(WindowManager.class).getCurrentWindowMetrics();
        var insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        int width = metrics.getBounds().width() - insets.left - insets.right;
        int height = metrics.getBounds().height() - insets.top - insets.bottom;
        getWindow().setLayout(Math.min(width, dashboard.dp(640)), height * 85 / 100);
    }

    private final class SwipeSheet extends LinearLayout {
        private final View scroll;
        private final int touchSlop;
        private float downX;
        private float downY;
        private boolean canDrag;
        private boolean dragging;

        SwipeSheet(View scroll) {
            super(SlideUpSheet.this.getContext());
            this.scroll = scroll;
            touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            setOrientation(VERTICAL);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    animate().cancel();
                    setTranslationY(0);
                    downX = event.getRawX();
                    downY = event.getRawY();
                    dragging = false;
                    // Let the body scroll normally unless the gesture starts at the top.
                    canDrag = event.getY() < scroll.getTop() || !scroll.canScrollVertically(-1);
                }
                case MotionEvent.ACTION_MOVE -> {
                    trackDrag(event);
                    return dragging;
                }
                case MotionEvent.ACTION_POINTER_DOWN -> canDrag = false;
                default -> { }
            }
            return false;
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> { return canDrag; }
                case MotionEvent.ACTION_MOVE -> trackDrag(event);
                case MotionEvent.ACTION_UP -> finishDrag(true);
                case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> finishDrag(false);
                default -> { }
            }
            return true;
        }

        private void trackDrag(MotionEvent event) {
            if (!canDrag) return;
            float vertical = event.getRawY() - downY;
            float horizontal = Math.abs(event.getRawX() - downX);
            if (!dragging) {
                if (Math.max(Math.abs(vertical), horizontal) <= touchSlop) return;
                if (vertical <= horizontal) {
                    canDrag = false;
                    return;
                }
                dragging = true;
            }
            setTranslationY(Math.max(0, vertical - touchSlop));
        }

        private void finishDrag(boolean released) {
            canDrag = false;
            if (!dragging) return;
            dragging = false;
            if (released && getTranslationY() >= Math.min(dashboard.dp(88), getHeight() / 4f)) {
                dismiss();
            } else {
                animate().translationY(0).setDuration(160).start();
            }
        }
    }

}
