package de.stevee.Windows.Panels;

import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.BasicWindow;
import com.googlecode.lanterna.gui2.Borders;
import com.googlecode.lanterna.gui2.Panel;
import de.stevee.API.Render.UI.Component.HoverActionListBox;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

public final class ContextMenuWindow extends BasicWindow {
    private final Supplier<List<ContextAction>> actionsProvider;
    private final HoverActionListBox actionList = new HoverActionListBox();
    private final TerminalSize screenSize;
    private final LongSupplier multiplier;
    private final Consumer<KeyStroke> observeKey;
    private final Runnable onClose;
    private final TerminalPosition anchor;
    private long renderedMultiplier;
    private List<String> renderedActions = List.of();
    private boolean closed;

    public ContextMenuWindow(Supplier<List<ContextAction>> actionsProvider, TerminalPosition anchor,
                             TerminalSize screenSize, LongSupplier multiplier,
                             Consumer<KeyStroke> observeKey, Runnable onClose) {
        this.actionsProvider = Objects.requireNonNull(actionsProvider);
        this.anchor = Objects.requireNonNull(anchor);
        this.screenSize = Objects.requireNonNull(screenSize);
        this.multiplier = Objects.requireNonNull(multiplier);
        this.observeKey = Objects.requireNonNull(observeKey);
        this.onClose = Objects.requireNonNull(onClose);
        setHints(List.of(Hint.NO_DECORATIONS, Hint.FIXED_SIZE, Hint.MODAL));
        Panel content = new Panel(new com.googlecode.lanterna.gui2.LinearLayout(
                com.googlecode.lanterna.gui2.Direction.VERTICAL));
        content.addComponent(actionList.withBorder(Borders.doubleLine("Actions")));
        setComponent(content);
        rebuild();
    }

    public boolean handleInput(KeyStroke key) {
        if (key instanceof MouseAction mouse) {
            if (mouse.getActionType() == MouseActionType.SCROLL_UP
                    || mouse.getActionType() == MouseActionType.SCROLL_DOWN) {
                if (actionList.containsGlobalPosition(mouse.getPosition())) {
                    actionList.navigateBy(mouse.getActionType() == MouseActionType.SCROLL_UP ? -1 : 1);
                }
                return true;
            }
            if (mouse.getActionType() == MouseActionType.CLICK_RELEASE) {
                if (insideMenu(mouse.getPosition())) {
                    if (mouse.getButton() == 1 && actionList.selectByMouse(mouse)) {
                        actionList.runSelectedItem();
                    }
                } else {
                    close();
                }
            }
            return true;
        }
        if (key.getKeyType() == KeyType.Escape) {
            close();
            return true;
        }
        observeKey.accept(key);
        refreshActions();
        if (key.getKeyType() == KeyType.F10 && key.isShiftDown()) return true;
        return super.handleInput(key);
    }

    public void refreshActions() {
        if (!closed) rebuild();
    }

    public HoverActionListBox getActionList() {
        return actionList;
    }

    public long getRenderedMultiplier() {
        return renderedMultiplier;
    }

    public void close() {
        if (closed) return;
        closed = true;
        if (getTextGUI() != null) getTextGUI().removeWindow(this);
        onClose.run();
    }

    private void rebuild() {
        int previouslySelected = actionList.getSelectedIndex();
        renderedMultiplier = multiplier.getAsLong();
        List<ContextAction> menuActions = List.copyOf(actionsProvider.get());
        List<String> currentActions = menuActions.stream()
                .map(action -> action.id() + "\u0000" + action.labelFor(renderedMultiplier)
                        + "\u0000" + action.enabled())
                .toList();
        if (currentActions.equals(renderedActions)) return;
        renderedActions = currentActions;
        actionList.clearItems();
        for (ContextAction contextAction : menuActions) {
            String label = contextAction.labelFor(renderedMultiplier);
            actionList.addItem(label, () -> {
                if (!contextAction.enabled()) return;
                if (!contextAction.keepOpen()) close();
                contextAction.action().run();
                if (contextAction.keepOpen()) refreshActions();
            });
        }
        if (actionList.getItemCount() > 0) {
            actionList.setSelectedIndex(Math.clamp(previouslySelected, 0, actionList.getItemCount() - 1));
            actionList.takeFocus();
        }
        int width = Math.min(screenSize.getColumns(), Math.max(8, menuActions.stream()
                .mapToInt(action -> action.labelFor(renderedMultiplier).length())
                .max().orElse(8) + 4));
        int height = Math.min(screenSize.getRows(), Math.max(4, menuActions.size() + 4));
        setFixedSize(new TerminalSize(width, height));
        int x = Math.clamp(anchor.getColumn(), 0, Math.max(0, screenSize.getColumns() - width));
        int y = Math.clamp(anchor.getRow(), 0, Math.max(0, screenSize.getRows() - height));
        setPosition(new TerminalPosition(x, y));
        invalidate();
    }

    private boolean insideMenu(TerminalPosition position) {
        TerminalPosition origin = getPosition();
        return position.getColumn() >= origin.getColumn() && position.getRow() >= origin.getRow()
                && position.getColumn() < origin.getColumn() + getSize().getColumns()
                && position.getRow() < origin.getRow() + getSize().getRows();
    }

    public record ContextAction(String id, java.util.function.LongFunction<String> label,
                                boolean enabled, boolean keepOpen, Runnable action) {
        public ContextAction {
            Objects.requireNonNull(id);
            Objects.requireNonNull(label);
            Objects.requireNonNull(action);
        }
        public String labelFor(long quantityMultiplier) { return label.apply(quantityMultiplier); }
        public static ContextAction of(String id, String label, Runnable action) {
            return new ContextAction(id, ignored -> label, true, false, action);
        }
        public static ContextAction stayOpen(String id, String label, Runnable action) {
            return new ContextAction(id, ignored -> label, true, true, action);
        }
    }
}
