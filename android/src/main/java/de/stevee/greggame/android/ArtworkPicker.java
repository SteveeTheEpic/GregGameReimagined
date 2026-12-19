package de.stevee.greggame.android;

import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import de.stevee.greggame.domain.energy.Energy.VF;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class ArtworkPicker extends SlideUpSheet {
    ArtworkPicker(GameDashboard dashboard, VF current, VF selected, Predicate<VF> unlocked,
                  Consumer<VF> select) {
        super(dashboard);
        var choices = new ArrayList<Choice>();
        choices.add(new Choice(null, current, "Follow grid voltage", VoltageIllustration.name(current), true,
                selected == null));
        for (VF tier : VF.values()) {
            boolean available = unlocked.test(tier);
            choices.add(new Choice(tier, tier, VoltageIllustration.name(tier),
                    available ? tier + " artwork" : "Reach " + tier + " to unlock", available, selected == tier));
        }
        var list = new ListView(getContext());
        dashboard.configureList(list, new Choices(choices), 16);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Choice choice = choices.get(position);
            if (!choice.available()) return;
            dismiss();
            select.accept(choice.tier());
        });
        var panel = panel(list, "Voltage artwork");
        panel.addView(header("Voltage artwork"));
        panel.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        if (selected != null) list.setSelection(selected.ordinal() + 1);
        installPanel(panel);
    }

    private record Choice(VF tier, VF preview, String title, String detail, boolean available, boolean selected) {}

    private final class Choices extends BaseAdapter {
        private final List<Choice> choices;

        Choices(List<Choice> choices) { this.choices = List.copyOf(choices); }

        @Override public int getCount() { return choices.size(); }
        @Override public Choice getItem(int position) { return choices.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int position) { return getItem(position).available(); }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            var tile = recycled instanceof Tile existing ? existing : new Tile();
            tile.bind(getItem(position));
            return tile;
        }
    }

    private final class Tile extends LinearLayout {
        private final Preview preview;
        private final TextView title;
        private final TextView detail;
        private final TextView marker;

        Tile() {
            super(ArtworkPicker.this.getContext());
            setOrientation(HORIZONTAL);
            setGravity(android.view.Gravity.CENTER_VERTICAL);
            setPadding(dashboard.dp(8), dashboard.dp(6), dashboard.dp(10), dashboard.dp(6));
            preview = new Preview();
            var previewParams = new LayoutParams(dashboard.dp(86), dashboard.dp(56));
            previewParams.setMarginEnd(dashboard.dp(10));
            addView(preview, previewParams);
            var text = dashboard.column();
            title = dashboard.text("", 15, theme.text(), "sans-serif-medium");
            detail = dashboard.text("", 12, theme.muted(), "sans-serif");
            text.addView(title);
            text.addView(detail);
            addView(text, new LayoutParams(0, -2, 1));
            marker = dashboard.text("", 11, theme.accent(), "sans-serif-medium");
            var markerParams = new LayoutParams(-2, -2);
            markerParams.setMarginStart(dashboard.dp(6));
            addView(marker, markerParams);
        }

        void bind(Choice choice) {
            preview.show(choice.preview());
            preview.setAlpha(choice.available() ? 1f : .55f);
            title.setText(choice.title());
            detail.setText(choice.detail());
            marker.setText(choice.selected() ? "Active" : choice.available() ? "" : "Locked");
            marker.setVisibility(marker.length() == 0 ? GONE : VISIBLE);
            setBackground(dashboard.shape(theme.raised(), choice.selected() ? theme.accent() : theme.border(), 12));
        }
    }

    private final class Preview extends View {
        private final VoltageIllustration illustration = new VoltageIllustration();

        Preview() {
            super(ArtworkPicker.this.getContext());
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setBackground(dashboard.shape(theme.background(), 0, 8));
            setClipToOutline(true);
        }

        void show(VF tier) {
            if (illustration.showTier(tier)) invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            illustration.draw(canvas, getWidth(), getHeight(), getWidth(), getHeight());
        }
    }
}
