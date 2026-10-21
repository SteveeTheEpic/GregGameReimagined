package de.stevee.API.Render.UI.Component;

import com.googlecode.lanterna.SGR;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TerminalTextUtils;
import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.graphics.ThemeDefinition;
import com.googlecode.lanterna.gui2.AbstractComponent;
import com.googlecode.lanterna.gui2.ComponentRenderer;
import com.googlecode.lanterna.gui2.TextGUIGraphics;
import de.stevee.Utils.Lists;
import java.util.EnumSet;
import java.util.List;

public class ScrollingLabel extends AbstractComponent<ScrollingLabel> {
    String[] lines;
    int scrollOffset = 0;
    private int pauseCounter = 0;
    private boolean scrolling = false;
    boolean inPause = true;
    private int PAUSE_FRAMES = 12;
    private Integer labelWidth;
    private TerminalSize labelSize;
    private TextColor foregroundColor;
    private TextColor backgroundColor;
    private final EnumSet<SGR> additionalStyles;

    public ScrollingLabel(String text, int fixedWidth) {
        this.labelWidth = fixedWidth;
        this.foregroundColor = null;
        this.backgroundColor = null;
        this.additionalStyles = EnumSet.noneOf(SGR.class);
        Lists.registerScrollingLabel(this);
        setText(text);
    }

    protected void setLines(String[] lines) {
        this.lines = lines;
    }

    protected String[] splitIntoMultipleLines(String text) {
        return text.replace("\r", "").split("\n");
    }

    protected TerminalSize getBounds(String[] lines, TerminalSize currentBounds) {
        if(currentBounds == null) {
            currentBounds = TerminalSize.ZERO;
        }
        currentBounds = currentBounds.withRows(lines.length);
        if(labelWidth == null || labelWidth == 0) {
            int preferredWidth = 0;
            for(String line : lines) {
                int lineWidth = TerminalTextUtils.getColumnWidth(line);
                if(preferredWidth < lineWidth) {
                    preferredWidth = lineWidth;
                }
            }
            currentBounds = currentBounds.withColumns(preferredWidth);
        }
        else {
            List<String> wordWrapped = TerminalTextUtils.getWordWrappedText(labelWidth, lines);
            currentBounds = currentBounds.withColumns(labelWidth).withRows(wordWrapped.size());
        }
        return currentBounds;
    }

    public void setText(String text) {
        setLines(splitIntoMultipleLines(text));
        scrollOffset = 0;
        pauseCounter = 0;
        inPause = false;
        scrolling = lines.length > 0 && TerminalTextUtils.getColumnWidth(lines[0]) > labelWidth;
        labelSize = getBounds(lines, labelSize);
        invalidate();
    }



    @Override
    protected ComponentRenderer<ScrollingLabel> createDefaultRenderer() {
        return new ComponentRenderer<>() {
            @Override
            public TerminalSize getPreferredSize(ScrollingLabel component) {
                return new TerminalSize(labelWidth, 1);  // Fixed single line height
            }

            @Override
            public void drawComponent(TextGUIGraphics graphics, ScrollingLabel component) {
                ThemeDefinition themeDefinition = component.getThemeDefinition();
                graphics.applyThemeStyle(themeDefinition.getNormal());
                if (component.getForegroundColor() != null) {
                    graphics.setForegroundColor(component.getForegroundColor());
                }
                if (component.getBackgroundColor() != null) {
                    graphics.setBackgroundColor(component.getBackgroundColor());
                }
                for (SGR sgr : component.additionalStyles) {
                    graphics.enableModifiers(sgr);
                }

                if (component.lines == null || component.lines.length == 0) return;


                int areaWidth = graphics.getSize().getColumns();
                graphics.putString(0, 0, component.getVisibleText(areaWidth));
            }
        };
    }

    public void tick() {
        if (!scrolling) return;

        int textWidth = TerminalTextUtils.getColumnWidth(lines[0]);

        if (inPause) {
            pauseCounter++;
            if (pauseCounter >= PAUSE_FRAMES) {
                // Start scroll-in from OFFSCREEN RIGHT
                inPause = false;
                scrollOffset = -textWidth;  // Start left of visible area
                pauseCounter = 0;
            }
        } else {
            scrollOffset++;

            // Check if fully scrolled off left side
            if (scrollOffset >= textWidth) {
                // Enter pause phase
                inPause = true;
                pauseCounter = 0;
            }
        }
        invalidate();
    }

    public void setPauseDuration(int frames) {
        this.PAUSE_FRAMES = Math.max(1, frames);
    }

    public Integer getLabelWidth() {
        return labelWidth;
    }
    public void setLabelWidth(Integer labelWidth) {
        this.labelWidth = labelWidth;
    }
    public TextColor getForegroundColor() {
        return foregroundColor;
    }
    public void setForegroundColor(TextColor foregroundColor) {
        this.foregroundColor = foregroundColor;
    }
    public TextColor getBackgroundColor() {
        return backgroundColor;
    }
    public void setBackgroundColor(TextColor backgroundColor) {
        this.backgroundColor = backgroundColor;
    }

    // TODO: Fix this crap
    public String getVisibleText() {
        return getVisibleText(labelWidth != null ? labelWidth : 40);
    }

    public String getVisibleText(int requestedWidth) {
        if (lines == null || lines.length == 0) return "";

        String line = lines[0];
        int areaWidth = Math.max(0, requestedWidth);
        if (areaWidth == 0) return "";

        if (!scrolling || TerminalTextUtils.getColumnWidth(line) <= areaWidth) {
            return clipped(line, areaWidth);
        }
        if (inPause) {
            return " ".repeat(areaWidth); // blank during pause
        }

        int[] codePoints = line.codePoints().toArray();
        StringBuilder visible = new StringBuilder();
        int logicalIndex = 0;
        int colPos = 0;
        while (logicalIndex < codePoints.length && colPos < scrollOffset) {
            char[] tmp = Character.toChars(codePoints[logicalIndex]);
            colPos += TerminalTextUtils.getColumnWidth(new String(tmp));
            logicalIndex++;
        }
        int widthSoFar = 0;
        if (scrollOffset < 0) {
            int spaces = Math.min(areaWidth, -scrollOffset);
            visible.append(" ".repeat(spaces));
            widthSoFar += spaces;
        }
        while (widthSoFar < areaWidth && logicalIndex < codePoints.length) {
            String cpStr = new String(Character.toChars(codePoints[logicalIndex]));
            int cpWidth = TerminalTextUtils.getColumnWidth(cpStr);
            if (widthSoFar + cpWidth > areaWidth) break;
            visible.append(cpStr);
            widthSoFar += cpWidth;
            logicalIndex++;
        }
        visible.append(" ".repeat(areaWidth - widthSoFar));

        return visible.toString();
    }

    private static String clipped(String text, int maxWidth) {
        StringBuilder result = new StringBuilder();
        int width = 0;
        for (int codePoint : text.codePoints().toArray()) {
            String value = new String(Character.toChars(codePoint));
            int codePointWidth = TerminalTextUtils.getColumnWidth(value);
            if (width + codePointWidth > maxWidth) break;
            result.append(value);
            width += codePointWidth;
        }
        return result.toString();
    }
}
