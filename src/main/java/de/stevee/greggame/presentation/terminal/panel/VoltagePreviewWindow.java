package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TerminalTextUtils;
import com.googlecode.lanterna.gui2.BasicWindow;
import com.googlecode.lanterna.gui2.Button;
import com.googlecode.lanterna.gui2.Direction;
import com.googlecode.lanterna.gui2.LinearLayout;
import com.googlecode.lanterna.gui2.Panel;
import com.googlecode.lanterna.gui2.TextBox;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import de.stevee.greggame.application.service.VoltageTierPreviews.Preview;

import java.util.List;

public final class VoltagePreviewWindow extends BasicWindow {
    public VoltagePreviewWindow(Preview preview, TerminalSize screen, Runnable openQuest) {
        super(preview.title());
        setHints(List.of(Hint.CENTERED, Hint.MODAL));
        int width = Math.max(1, Math.min(screen.getColumns() - 6, 64));
        var lines = TerminalTextUtils.getWordWrappedText(Math.max(1, width - 1), preview.message().split("\n", -1));
        var message = new TextBox(new TerminalSize(width, Math.max(1, Math.min(screen.getRows() - 6, lines.size() + 1))),
                String.join("\n", lines), TextBox.Style.MULTI_LINE);
        message.setReadOnly(true);
        message.setHorizontalFocusSwitching(false);
        message.setVerticalFocusSwitching(false);

        var content = new Panel(new LinearLayout(Direction.VERTICAL));
        content.addComponent(message);
        var actions = new Panel(new LinearLayout(Direction.HORIZONTAL));
        var continueButton = new Button("Continue", this::close);
        actions.addComponent(continueButton);
        actions.addComponent(new Button("Open quest", () -> {
            close();
            openQuest.run();
        }));
        content.addComponent(actions);
        setComponent(content);
        setFocusedInteractable(continueButton);
    }

    @Override public boolean handleInput(KeyStroke key) {
        if (key.getKeyType() == KeyType.Escape) {
            close();
            return true;
        }
        return super.handleInput(key);
    }
}
