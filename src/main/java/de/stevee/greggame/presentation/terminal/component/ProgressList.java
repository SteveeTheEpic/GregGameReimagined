package de.stevee.greggame.presentation.terminal.component;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.gui2.AbstractListBox;
import com.googlecode.lanterna.gui2.Interactable;
import com.googlecode.lanterna.gui2.TextGUIGraphics;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;
import com.googlecode.lanterna.TerminalPosition;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessState;

import java.util.List;
import java.util.function.Consumer;

public class ProgressList extends AbstractListBox<ProgressList.ProcessRow, ProgressList> {
    private Consumer<ProcessRow> selectionListener = ignored -> { };

    public ProgressList() {
        setListItemRenderer(new ProcessRenderer());
    }

    public void setProcesses(List<GameProcess> processes) {
        setRows(processes.stream().map(ProcessRow::from).toList());
    }

    public void setRows(List<ProcessRow> processes) {
        String selectedId = getSelectedIndex() >= 0 && getSelectedIndex() < getItemCount()
                ? getItemAt(getSelectedIndex()).getId() : null;
        clearItems();
        processes.forEach(this::addItem);
        if (selectedId != null) {
            for (int i = 0; i < getItemCount(); i++) {
                if (getItemAt(i).getId().equals(selectedId)) {
                    setSelectedIndex(i);
                    break;
                }
            }
        }
        notifySelection();
    }

    public void setSelectionListener(Consumer<ProcessRow> listener) {
        selectionListener = listener == null ? ignored -> { } : listener;
    }

    public boolean containsGlobalPosition(TerminalPosition position) {
        TerminalPosition origin = getGlobalPosition();
        return origin != null && position.getColumn() >= origin.getColumn()
                && position.getRow() >= origin.getRow()
                && position.getColumn() < origin.getColumn() + getSize().getColumns()
                && position.getRow() < origin.getRow() + getSize().getRows();
    }

    public boolean selectByMouse(MouseAction action) {
        if (!containsGlobalPosition(action.getPosition()) || getItemCount() == 0) return false;
        int index = getIndexByMouseAction(new MouseAction(MouseActionType.CLICK_DOWN,
                action.getButton(), action.getPosition()));
        if (index < 0 || index >= getItemCount()) return false;
        takeFocus();
        setSelectedIndex(index);
        notifySelection();
        return true;
    }

    public void navigateBy(int offset) {
        if (getItemCount() == 0) return;
        int current = Math.max(getSelectedIndex(), 0);
        setSelectedIndex(Math.clamp(current + offset, 0, getItemCount() - 1));
        notifySelection();
    }

    @Override
    public Interactable.Result handleKeyStroke(KeyStroke keyStroke) {
        int previous = getSelectedIndex();
        Interactable.Result result = super.handleKeyStroke(keyStroke);
        if (getSelectedIndex() != previous) notifySelection();
        return result;
    }

    private void notifySelection() {
        int selected = getSelectedIndex();
        selectionListener.accept(selected >= 0 && selected < getItemCount() ? getItemAt(selected) : null);
    }

    private static final class ProcessRenderer extends ListItemRenderer<ProcessRow, ProgressList> {
        @Override
        public void drawItem(TextGUIGraphics graphics, ProgressList list, int index,
                             ProcessRow process, boolean selected, boolean focused) {
            int width = graphics.getSize().getColumns();
            if (width <= 0 || graphics.getSize().getRows() <= 0) return;
            TextColor background = selected && focused
                    ? TextColor.ANSI.BLUE : TextColor.ANSI.BLACK;
            TextColor foreground = selected && focused
                    ? TextColor.ANSI.WHITE_BRIGHT : stateColor(process.state());
            graphics.setBackgroundColor(background);
            graphics.setForegroundColor(foreground);
            graphics.fill(' ');

            String text = "%s | %s | %s %d%% | %d ticks (%.1f s) left%s".formatted(
                    process.machineName(), process.recipeName(),
                    process.state(), process.progressPercent(), process.remainingTicks(),
                    process.remainingTicks() / (double) GameProcess.TICKS_PER_SECOND,
                    process.state() == ProcessState.STALLED ? " - " + process.diagnostic() : "");
            graphics.putString(0, 0, text);
        }

        private static TextColor stateColor(ProcessState state) {
            return switch (state) {
                case WAITING -> TextColor.ANSI.YELLOW_BRIGHT;
                case RUNNING -> TextColor.ANSI.GREEN_BRIGHT;
                case STALLED -> TextColor.ANSI.RED_BRIGHT;
                case COMPLETED -> TextColor.ANSI.CYAN_BRIGHT;
                case FAILED, CANCELLED -> TextColor.ANSI.MAGENTA_BRIGHT;
            };
        }
    }

    public record ProcessRow(GameProcess localProcess, String id, String machineName,
                             String recipeName, ProcessState state, int progressPercent,
                             long elapsedTicks, long durationTicks, long parallel, String diagnostic) {
        public static ProcessRow from(GameProcess process) {
            return new ProcessRow(process, process.getId(), process.getMachine().getName(),
                    process.getRecipeName(), process.getState(), process.getProgressPercent(),
                    process.getElapsedTicks(), process.getDurationTicks(), process.getParallel(),
                    process.getDiagnostic());
        }

        public static ProcessRow remote(String id, String machineName, String recipeName,
                                        ProcessState state, long elapsedTicks, long durationTicks,
                                        long parallel, String diagnostic) {
            int progressPercent = (int) (100d * elapsedTicks / durationTicks);
            return new ProcessRow(null, id, machineName, recipeName, state, progressPercent,
                    elapsedTicks, durationTicks, parallel, diagnostic);
        }

        public String getId() { return id; }
        public long remainingTicks() { return Math.max(0, durationTicks - elapsedTicks); }
    }
}
