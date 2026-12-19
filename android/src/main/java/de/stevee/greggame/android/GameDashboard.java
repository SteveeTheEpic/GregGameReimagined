package de.stevee.greggame.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.AbsListView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import de.stevee.greggame.shared.appearance.VoltageTheme;
import de.stevee.greggame.domain.energy.Energy.VF;

import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

final class GameDashboard extends LinearLayout {
    private static final String[] PAGES = {"Farming", "Craft", "Inventory", "Machines", "Process",
            "Quests", "Achievements", "Saves", "Multiplayer", "Settings"};
    private static final Executor ROW_STATUS_WORKER = Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "Recipe quantities");
        thread.setDaemon(true);
        return thread;
    });
    private static final long STATUS_LIFETIME_MILLIS = 750;

    enum Tone {
        NORMAL, READY, WAITING, BLOCKED, SECTION;

        int color(VoltageTheme theme) {
            return switch (this) {
                case NORMAL -> theme.muted();
                case READY -> theme.ready();
                case WAITING, SECTION -> theme.accent();
                case BLOCKED -> theme.blocked();
            };
        }
    }

    record Row(String title, String detail, String badge, Tone tone, int progress,
               VoltageTheme preview, boolean enabled, Supplier<RowStatus> liveStatus, LongSupplier quantity) {
        Row(String title, String detail, String badge, Tone tone, int progress,
            VoltageTheme preview, boolean enabled) {
            this(title, detail, badge, tone, progress, preview, enabled, null, null);
        }

        Row(String title, String detail, String badge, Tone tone, int progress,
            VoltageTheme preview, boolean enabled, Supplier<RowStatus> liveStatus) {
            this(title, detail, badge, tone, progress, preview, enabled, liveStatus, null);
        }
    }

    record RowStatus(String detail, String badge, Tone tone) {}
    private record CachedStatus(RowStatus status, long evaluatedAt) {}

    final VoltageTheme theme;
    final EditText search;
    final ListView list;
    private final boolean landscape;
    private final LinearLayout brand;
    private final FrameLayout grid;
    private final VoltageIllustration gridArt = new VoltageIllustration();
    private final LinearLayout tierLine;
    private final TextView voltage;
    private final TextView voltageValue;
    private final TextView nextTier;
    private final TextView energy;
    private final TextView connection;
    private final TextView heading;
    private final Button pageAction;
    private final TextView empty;
    private final ProgressBar energyBar;
    private final Map<String, Button> tabs = new LinkedHashMap<>();
    private final Rows adapter = new Rows();
    private final HorizontalScrollView navigation;
    private Integer pendingTabOffset;
    private int tabOffset;

    GameDashboard(Context context, VoltageTheme theme, Consumer<String> onPageSelected) {
        super(context);
        this.theme = theme;
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        setOrientation(VERTICAL);
        setBackgroundColor(theme.background());
        setFocusableInTouchMode(true);

        var main = new LinearLayout(context);
        main.setOrientation(landscape ? HORIZONTAL : VERTICAL);
        addView(main, new LayoutParams(-1, 0, 1));
        var rail = column();
        rail.setPadding(dp(16), dp(6), dp(16), dp(4));
        if (landscape) {
            var scrollRail = new ScrollView(context);
            scrollRail.addView(rail);
            main.addView(scrollRail, new LayoutParams(dp(280), -1));
        } else {
            main.addView(rail, new LayoutParams(-1, -2));
        }

        brand = line();
        var title = text("GregGame", 23, theme.text(), "sans-serif-medium");
        brand.addView(title, new LayoutParams(0, -2, 1));
        connection = text("", 11, theme.accent(), "sans-serif-medium");
        connection.setPadding(dp(9), dp(4), dp(9), dp(4));
        connection.setBackground(shape(theme.raised(), theme.border(), 20));
        brand.addView(connection);
        rail.addView(brand);

        grid = new FrameLayout(context) {
            {
                setWillNotDraw(false);
            }

            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                int artWidth = Math.min(dp(landscape ? 112 : 155), getWidth() / 2);
                gridArt.draw(canvas, getWidth(), getHeight(), artWidth, dp(landscape ? 68 : 90));
            }
        };
        var gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{theme.highlight(), theme.surface(), theme.background()});
        gradient.setCornerRadius(dp(18));
        gradient.setStroke(dp(1), theme.border());
        grid.setBackground(gradient);
        grid.setClipToOutline(true);
        var frameLayout = new LayoutParams(-1, -2);
        frameLayout.topMargin = dp(9);
        frameLayout.bottomMargin = dp(8);
        rail.addView(grid, frameLayout);
        var panel = column();
        panel.setPadding(dp(14), dp(9), dp(14), dp(10));
        grid.addView(panel, new FrameLayout.LayoutParams(-1, -2));
        tierLine = line();
        var tierInfo = column();
        tierInfo.addView(text("VOLTAGE TIER", 10, theme.accent(), "sans-serif-medium"));
        voltage = text("", 30, theme.text(), "sans-serif-condensed-medium");
        tierInfo.addView(voltage);
        voltageValue = text("", 11, theme.muted(), "sans-serif");
        tierInfo.addView(voltageValue);
        nextTier = text("", 12, theme.accent(), "sans-serif-medium");
        tierInfo.addView(nextTier);
        tierLine.addView(tierInfo, new LayoutParams(0, -2, 1));
        tierLine.setMinimumHeight(dp(landscape ? 62 : 76));
        panel.addView(tierLine);
        energyBar = bar(theme.accent());
        var barLayout = new LayoutParams(-1, dp(6));
        barLayout.topMargin = dp(6);
        panel.addView(energyBar, barLayout);
        energy = text("", 11, theme.muted(), "sans-serif");
        var energyLayout = new LayoutParams(-1, -2);
        energyLayout.topMargin = dp(5);
        panel.addView(energy, energyLayout);

        var content = column();
        content.setPadding(dp(16), dp(4), dp(16), 0);
        main.addView(content, landscape ? new LayoutParams(0, -1, 1) : new LayoutParams(-1, 0, 1));
        heading = text("", 22, theme.text(), "sans-serif-medium");
        heading.setAccessibilityHeading(true);
        var headingRow = line();
        headingRow.setGravity(Gravity.CENTER_VERTICAL);
        headingRow.addView(heading, new LayoutParams(0, -2, 1));
        pageAction = new Button(context);
        pageAction.setAllCaps(false);
        pageAction.setTextColor(theme.accent());
        pageAction.setBackgroundTintList(null);
        pageAction.setBackground(ripple(theme.raised(), theme.border(), 11));
        pageAction.setPadding(dp(10), 0, dp(10), 0);
        pageAction.setVisibility(GONE);
        var actionLayout = new LayoutParams(-2, dp(48));
        actionLayout.setMarginStart(dp(8));
        headingRow.addView(pageAction, actionLayout);
        content.addView(headingRow);
        search = searchField("");
        var searchLayout = new LayoutParams(-1, dp(48));
        searchLayout.topMargin = dp(6);
        searchLayout.bottomMargin = dp(8);
        content.addView(search, searchLayout);

        list = new ListView(context);
        configureList(list, adapter, 0);
        var rows = new FrameLayout(context);
        rows.addView(list, new FrameLayout.LayoutParams(-1, -1));
        empty = text("", 15, theme.muted(), "sans-serif");
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(16), dp(12), dp(16), dp(24));
        rows.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        list.setEmptyView(empty);
        content.addView(rows, new LayoutParams(-1, 0, 1));

        navigation = new HorizontalScrollView(context);
        navigation.setFillViewport(true);
        navigation.setHorizontalFadingEdgeEnabled(true);
        navigation.setHorizontalScrollBarEnabled(false);
        navigation.setBackgroundColor(theme.surface());
        var strip = line();
        strip.setPadding(dp(12), dp(6), dp(12), dp(6));
        for (String page : PAGES) {
            var tab = new Button(context);
            tab.setText(page);
            tab.setTextSize(14);
            tab.setAllCaps(false);
            tab.setBackgroundTintList(null);
            tab.setLetterSpacing(0);
            tab.setSingleLine();
            tab.setPadding(dp(13), 0, dp(13), 0);
            tab.setOnClickListener(view -> onPageSelected.accept(page));
            var tabLayout = new LayoutParams(-2, dp(48));
            if (!tabs.isEmpty()) tabLayout.setMarginStart(dp(6));
            strip.addView(tab, tabLayout);
            tabs.put(page, tab);
        }
        navigation.addView(strip, new FrameLayout.LayoutParams(-2, -2));
        navigation.setOnScrollChangeListener((view, x, y, oldX, oldY) -> {
            if (pendingTabOffset == null) tabOffset = Math.round(x / getResources().getDisplayMetrics().density);
        });
        navigation.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (pendingTabOffset == null) return;
            navigation.scrollTo(dp(pendingTabOffset), 0);
            pendingTabOffset = null;
        });
        addView(navigation, new LayoutParams(-1, -2));
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int railWidth = landscape ? dp(280) : MeasureSpec.getSize(widthMeasureSpec);
        int artInset = Math.min(dp(landscape ? 92 : 124), Math.max(0, railWidth / 2 - dp(30)));
        tierLine.setPadding(0, 0, artInset, 0);
        if (!landscape) {
            int height = MeasureSpec.getSize(heightMeasureSpec);
            grid.setVisibility(height < dp(450) ? GONE : VISIBLE);
            brand.setVisibility(height < dp(320) ? GONE : VISIBLE);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    void select(String page) {
        showText(heading, page);
        search.setVisibility("Settings".equals(page) ? GONE : VISIBLE);
        search.setHint("Search " + page.toLowerCase(Locale.ROOT));
        tabs.forEach((name, tab) -> {
            boolean selected = name.equals(page);
            tab.setSelected(selected);
            tab.setTextColor(selected ? theme.background() : theme.text());
            tab.setBackground(ripple(selected ? theme.accent() : theme.raised(),
                    selected ? theme.accent() : theme.border(), 11));
        });
    }

    void showPageHeader(String title, String actionLabel, Runnable action) {
        showText(heading, title);
        String hint = "Search " + title.toLowerCase(Locale.ROOT);
        if (!TextUtils.equals(search.getHint(), hint)) search.setHint(hint);
        pageAction.setVisibility(action == null ? GONE : VISIBLE);
        if (action != null) {
            showText(pageAction, actionLabel);
            pageAction.setOnClickListener(view -> action.run());
        }
    }

    void restoreTabOffset(int offset) {
        tabOffset = offset;
        pendingTabOffset = offset;
    }

    int tabOffset() {
        return tabOffset;
    }

    void updateGrid(VF tier, VF artwork, String next, java.math.BigInteger stored, long capacity,
                    boolean unlimited, String networkStatus) {
        showText(voltage, tier.name());
        showText(voltageValue, String.format("%,d EU per packet", tier.getVoltage()));
        if (gridArt.showTier(artwork)) grid.invalidate();
        showText(nextTier, next);
        showText(energy, "%,d / %s EU stored".formatted(stored, unlimited ? "∞" : "%,d".formatted(capacity)));
        showText(connection, networkStatus);
        int visibility = unlimited ? View.INVISIBLE : View.VISIBLE;
        if (energyBar.getVisibility() != visibility) energyBar.setVisibility(visibility);
        if (!unlimited) energyBar.setProgress(percent(stored.min(java.math.BigInteger.valueOf(capacity)).longValue(), capacity) * 10);
    }

    static int percent(long current, long total) {
        return total <= 0 ? 0 : (int) Math.max(0, Math.min(100, 100d * current / total));
    }

    void showRows(List<Row> rows, boolean searching, String page) {
        adapter.update(rows);
        showText(empty, searching ? "No matches" : switch (page) {
            case "Process" -> "No production jobs yet";
            case "Machines" -> "Build a machine to see it here";
            case "Inventory" -> "Your inventory is empty";
            default -> "Nothing available here yet";
        });
    }

    EditText searchField(String hint) {
        var field = new EditText(getContext());
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setTextSize(14);
        field.setTextColor(theme.text());
        field.setHintTextColor(theme.muted());
        field.setHighlightColor(theme.ripple());
        var cursor = field.getTextCursorDrawable();
        if (cursor != null) cursor.mutate().setTint(theme.accent());
        field.setBackground(shape(theme.surface(), theme.border(), 13));
        field.setPadding(dp(13), 0, dp(13), 0);
        field.setHint(hint);
        return field;
    }

    void configureList(ListView view, ListAdapter rows, int inset) {
        view.setAdapter(rows);
        if (rows instanceof Rows cards) cards.attach(view);
        // Keep the gaps outside the row bounds used by the pressed selector.
        view.setDivider(new ColorDrawable(Color.TRANSPARENT));
        view.setDividerHeight(dp(7));
        view.setPadding(dp(inset), 0, dp(inset), dp(12));
        view.setClipToPadding(false);
        view.setSelector(selectionRipple(12));
        view.setDrawSelectorOnTop(true);
    }

    static void showText(TextView view, String value) {
        if (!TextUtils.equals(view.getText(), value)) view.setText(value);
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    TextView text(String value, int size, int color, String family) {
        var view = new TextView(getContext());
        view.setTypeface(Typeface.create(family, Typeface.NORMAL));
        view.setTextSize(size);
        view.setTextColor(color);
        view.setText(value);
        return view;
    }

    LinearLayout column() {
        var layout = new LinearLayout(getContext());
        layout.setOrientation(VERTICAL);
        return layout;
    }

    LinearLayout line() {
        var layout = new LinearLayout(getContext());
        layout.setOrientation(HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    GradientDrawable shape(int fill, int stroke, int corner) {
        var drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(corner));
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    RippleDrawable ripple(int fill, int stroke, int corner) {
        return new RippleDrawable(ColorStateList.valueOf(theme.ripple()),
                shape(fill, stroke, corner), null);
    }

    RippleDrawable selectionRipple(int corner) {
        return new RippleDrawable(ColorStateList.valueOf(theme.ripple()), null, shape(0xffffffff, 0, corner));
    }

    ProgressBar bar(int color) {
        var bar = new ProgressBar(getContext(), null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgressTintList(ColorStateList.valueOf(color));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(theme.border()));
        return bar;
    }

    final class Rows extends BaseAdapter {
        private List<Row> rows = List.of();
        private final Map<Row, CachedStatus> statuses = new HashMap<>();
        private final Handler main = new Handler(Looper.getMainLooper());
        private ListView list;
        private boolean moving;
        private boolean refreshScheduled;
        private boolean evaluating;

        void attach(ListView view) {
            list = view;
            view.setOnScrollListener(new AbsListView.OnScrollListener() {
                @Override public void onScrollStateChanged(AbsListView owner, int state) {
                    moving = state != SCROLL_STATE_IDLE;
                    refreshAfterLayout();
                }

                @Override public void onScroll(AbsListView owner, int first, int visible, int total) {
                    refreshAfterLayout();
                }
            });
        }

        void update(List<Row> next) {
            if (!rows.equals(next)) {
                rows = List.copyOf(next);
                statuses.clear();
                notifyDataSetChanged();
            }
            refreshAfterLayout();
        }

        private void refreshAfterLayout() {
            if (refreshScheduled) return;
            refreshScheduled = true;
            list.postOnAnimation(() -> {
                refreshScheduled = false;
                refreshVisible();
            });
        }

        private void refreshVisible() {
            if (!list.isShown() || !list.hasWindowFocus()) return;
            List<Row> needed = new ArrayList<>();
            long now = SystemClock.uptimeMillis();
            int first = list.getFirstVisiblePosition();
            for (int index = 0; index < list.getChildCount() && first + index < rows.size(); index++) {
                Row row = rows.get(first + index);
                if (!(list.getChildAt(index) instanceof Tile tile) || tile.row != row) continue;
                if (row.quantity() != null) tile.bindQuantity();
                if (row.liveStatus() == null) continue;
                CachedStatus cached = statuses.get(row);
                if (cached != null) tile.bindLiveStatus(cached.status(), moving);
                if (!evaluating && needed.size() < (moving ? 3 : 8)
                        && (cached == null || !moving && now - cached.evaluatedAt() >= STATUS_LIFETIME_MILLIS)) {
                    needed.add(row);
                }
            }
            if (!needed.isEmpty()) evaluate(needed);
        }

        private void evaluate(List<Row> needed) {
            evaluating = true;
            List<Row> snapshot = rows;
            ROW_STATUS_WORKER.execute(() -> {
                Map<Row, CachedStatus> results = new HashMap<>();
                for (Row row : needed) {
                    RowStatus status;
                    try {
                        status = row.liveStatus().get();
                    } catch (RuntimeException failure) {
                        Log.w("GregGame", "Could not calculate quantity for " + row.title(), failure);
                        status = new RowStatus(row.detail(), row.badge(), row.tone());
                    }
                    results.put(row, new CachedStatus(status, SystemClock.uptimeMillis()));
                }
                main.post(() -> {
                    evaluating = false;
                    if (rows == snapshot) statuses.putAll(results);
                    refreshAfterLayout();
                });
            });
        }
        @Override public int getCount() { return rows.size(); }
        @Override public Row getItem(int position) { return rows.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int position) { return getItem(position).enabled(); }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            var tile = recycled instanceof Tile previous ? previous : new Tile();
            Row row = getItem(position);
            CachedStatus cached = statuses.get(row);
            tile.bind(row, cached == null ? null : cached.status(), moving);
            if (row.liveStatus() != null) refreshAfterLayout();
            return tile;
        }
    }

    final class Tile extends FrameLayout {
        private final LinearLayout card;
        private final TextView title;
        private final View preview;
        private final TextView detail;
        private final TextView badge;
        private final ProgressBar progress;
        private Row row;
        private Tone visibleTone;
        private long visibleQuantity = Long.MIN_VALUE;

        Tile() {
            super(GameDashboard.this.getContext());
            card = column();
            card.setMinimumHeight(dp(55));
            card.setPadding(dp(12), dp(9), dp(12), dp(9));
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(shape(theme.surface(), theme.border(), 12));
            addView(card, new FrameLayout.LayoutParams(-1, -2));
            var upper = line();
            preview = new View(getContext());
            preview.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            var previewLayout = new LinearLayout.LayoutParams(dp(20), dp(20));
            previewLayout.setMarginEnd(dp(8));
            upper.addView(preview, previewLayout);
            title = text("", 15, theme.text(), "sans-serif-medium");
            upper.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
            badge = text("", 11, theme.muted(), "sans-serif-medium");
            badge.setSingleLine(true);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(dp(8), dp(4), dp(8), dp(4));
            badge.setBackground(shape(theme.raised(), 0, 12));
            var badgeLayout = new LinearLayout.LayoutParams(-2, -2);
            badgeLayout.leftMargin = dp(7);
            upper.addView(badge, badgeLayout);
            card.addView(upper);
            detail = text("", 12, theme.muted(), "sans-serif");
            detail.setPadding(0, dp(3), 0, 0);
            card.addView(detail);
            progress = bar(theme.ready());
            var progressLayout = new LinearLayout.LayoutParams(-1, dp(5));
            progressLayout.topMargin = dp(6);
            card.addView(progress, progressLayout);
        }

        void bind(Row next, RowStatus status, boolean moving) {
            showText(title, next.title());
            boolean heading = next.tone() == Tone.SECTION;
            if (row == null || heading != (row.tone() == Tone.SECTION)) {
                title.setTextColor(heading ? theme.accent() : theme.text());
                card.setMinimumHeight(dp(heading ? 36 : 55));
                card.setBackground(heading ? null : shape(theme.surface(), theme.border(), 12));
            }
            if (row == null || !java.util.Objects.equals(row.preview(), next.preview())) {
                preview.setVisibility(next.preview() == null ? GONE : VISIBLE);
                if (next.preview() != null) {
                    preview.setBackground(shape(next.preview().accent(), next.preview().border(), 5));
                }
            }
            if (row != next) {
                visibleQuantity = Long.MIN_VALUE;
                int width = next.quantity() != null ? dp(101) : next.liveStatus() != null ? dp(83) : -2;
                var layout = badge.getLayoutParams();
                if (layout.width != width) {
                    layout.width = width;
                    badge.setLayoutParams(layout);
                }
            }
            row = next;
            if (row.quantity() != null) bindQuantity();
            else if (status == null) bindStatus(row.detail(), row.badge(), row.tone());
            else bindLiveStatus(status, moving);
            progress.setVisibility(next.progress() < 0 ? GONE : VISIBLE);
            progress.setProgress(Math.max(0, next.progress()) * 10);
        }

        void bindQuantity() {
            long quantity = row.quantity().getAsLong();
            if (visibleQuantity == quantity) return;
            visibleQuantity = quantity;
            bindStatus(row.detail(), CatalogRows.quantity(quantity), row.tone());
        }

        void bindLiveStatus(RowStatus status, boolean moving) {
            bindStatus(moving ? row.detail() : status.detail(), status.badge(), status.tone());
        }

        void bindStatus(String description, String label, Tone tone) {
            showText(detail, description);
            detail.setVisibility(description.isEmpty() ? GONE : VISIBLE);
            showText(badge, label);
            badge.setVisibility(label.isEmpty() ? GONE : VISIBLE);
            if (visibleTone != tone) {
                visibleTone = tone;
                badge.setTextColor(tone.color(theme));
                progress.setProgressTintList(ColorStateList.valueOf(tone.color(theme)));
            }
        }
    }

}
