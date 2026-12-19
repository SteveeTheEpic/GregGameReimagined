package de.stevee.greggame.presentation.terminal.component;

import com.googlecode.lanterna.SGR;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TerminalTextUtils;
import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.graphics.ThemeDefinition;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;
import com.googlecode.lanterna.gui2.AbstractComponent;
import com.googlecode.lanterna.gui2.ComponentRenderer;
import com.googlecode.lanterna.gui2.TextGUIGraphics;
import lombok.Getter;
import lombok.Setter;

import java.lang.ref.WeakReference;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class ScrollingLabel extends AbstractComponent<ScrollingLabel> {
    private static final List<WeakReference<ScrollingLabel>> LABELS = new CopyOnWriteArrayList<>();

    String[] lines;
    int scrollOffset = 0;
    private int pauseCounter = 0;
    private boolean scrolling = false;
    boolean inPause = true;
    @Getter
    @Setter
    private Integer labelWidth;
    private TerminalSize labelSize;
    @Setter
    @Getter
    private TextColor foregroundColor;
    @Setter
    @Getter
    private TextColor backgroundColor;
    private final EnumSet<SGR> additionalStyles;

    public ScrollingLabel(String text, int fixedWidth) {
        this.labelWidth = fixedWidth;
        this.foregroundColor = null;
        this.backgroundColor = null;
        this.additionalStyles = EnumSet.noneOf(SGR.class);
        setText(text);
        LABELS.add(new WeakReference<>(this));
    }

    public static void tickAll() {
        LABELS.removeIf(reference -> {
            ScrollingLabel label = reference.get();
            if (label == null) return true;
            label.tick();
            return false;
        });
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
                    graphics.setForegroundColor(DesktopTheme.semantic(component, component.getForegroundColor()));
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
            int PAUSE_FRAMES = 12;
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
            visible.repeat(" ", spaces);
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
        visible.repeat(" ", areaWidth - widthSoFar);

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
