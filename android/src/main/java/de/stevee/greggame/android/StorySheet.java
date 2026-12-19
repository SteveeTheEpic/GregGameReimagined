package de.stevee.greggame.android;

import android.widget.LinearLayout;
import android.widget.ScrollView;

import de.stevee.greggame.domain.quest.StoryArchive;

final class StorySheet extends SlideUpSheet {
    private final String recordId;

    StorySheet(GameDashboard dashboard, StoryArchive.Record record) {
        super(dashboard);
        recordId = record.id();
        var scroll = new ScrollView(getContext());
        var sheet = panel(scroll, record.title());
        sheet.addView(header("Story Archive"));
        var body = dashboard.column();
        body.setPadding(dashboard.dp(20), dashboard.dp(12), dashboard.dp(20), dashboard.dp(24));
        var title = dashboard.text(record.title(), 26, theme.text(), "sans-serif-medium");
        title.setAccessibilityHeading(true);
        body.addView(title);
        body.addView(dashboard.text(record.source(), 13, theme.accent(), "sans-serif-medium"));
        for (var subchapter : record.subchapters()) {
            var heading = dashboard.text(subchapter.title(), 19, theme.text(), "sans-serif-medium");
            heading.setAccessibilityHeading(true);
            heading.setPadding(0, dashboard.dp(20), 0, dashboard.dp(6));
            body.addView(heading);
            var transcript = dashboard.text(subchapter.text().strip(), 16, theme.text(), "serif");
            transcript.setLineSpacing(dashboard.dp(4), 1f);
            body.addView(transcript);
        }
        scroll.addView(body);
        sheet.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        installPanel(sheet);
    }

    String recordId() { return recordId; }
}
