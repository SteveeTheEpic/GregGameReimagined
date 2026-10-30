package de.stevee.greggame.presentation.terminal.render;

import com.googlecode.lanterna.gui2.*;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import lombok.Getter;

public class DefaultPanel {
    @Getter
    private final Panel root;
    private final Label header;
    private final Panel headerContent;
    @Getter
    private final HoverActionListBox list;

    public DefaultPanel(String title) {
        root = new Panel(new BorderLayout());
        header = new Label(title);
        header.setForegroundColor(com.googlecode.lanterna.TextColor.ANSI.CYAN_BRIGHT);
        headerContent = new Panel(new LinearLayout(Direction.VERTICAL));
        headerContent.addComponent(header);

        list = new HoverActionListBox();

        root.addComponent(headerContent.withBorder(Borders.singleLine()), BorderLayout.Location.TOP);
        root.addComponent(list.withBorder(Borders.singleLine()), BorderLayout.Location.CENTER);
    }

    public void focusDefault() {
        list.takeFocus();
    }

    public void addItem(String label, Runnable action) {
        list.addItem(label, action);
    }

    public void clearItems() {
        this.list.clearItems();
    }

    public void setTitle(String title) {
        header.setText(title);
    }

    protected void addHeaderComponent(Component component) {
        headerContent.addComponent(component);
    }
}
