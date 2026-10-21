package de.stevee.API.Render;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import lombok.Getter;

public abstract class InfoPanel<T> {
    protected final Panel panel = new Panel(new LinearLayout(Direction.VERTICAL));
    @Getter
    private final Panel root = new Panel(new BorderLayout());

    protected InfoPanel() {
       root.addComponent(panel.withBorder(Borders.singleLine("Recipe Information")), BorderLayout.Location.CENTER);
       root.setPreferredSize(new TerminalSize(48, 1));
    }

    public abstract void setInformation(T information);

    protected void update() { root.invalidate(); }

    public void setVisibility(boolean visible) {
       panel.setVisible(visible);
       root.setVisible(visible);
       update();
    }
}
