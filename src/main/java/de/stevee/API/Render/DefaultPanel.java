package de.stevee.API.Render;

import com.googlecode.lanterna.gui2.*;
import de.stevee.API.Render.UI.Component.HoverActionListBox;

public class DefaultPanel {
    private final Panel root;
    private final Label header;
    private final Panel headerContent;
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

    public Panel getRoot() {
        return root;
    }

    public void focusDefault() {
        list.takeFocus();
    }

    public HoverActionListBox getList() {
        return list;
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
