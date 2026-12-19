package de.stevee.greggame.presentation.terminal.component;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.gui2.AbstractListBox;
import com.googlecode.lanterna.gui2.Interactable;
import com.googlecode.lanterna.gui2.TextGUIGraphics;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.MouseAction;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.domain.process.ProcessGroup;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;

import java.util.List;
import java.util.function.Consumer;

public class ProgressList extends AbstractListBox<ProgressList.ProcessRow, ProgressList> {
    private Consumer<ProcessRow> selectionListener = ignored -> { };

    public ProgressList() {
        setListItemRenderer(new ProcessRenderer());
    }

    public void setRows(List<ProcessRow> processes) {
        String selectedId = getSelectedIndex() >= 0 && getSelectedIndex() < getItemCount()
                ? getItemAt(getSelectedIndex()).getId() : null;
        clearItems();
        processes.forEach(this::addItem);
        if (getItemCount() > 1 && getItemAt(0).isHeading()) setSelectedIndex(1);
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

    public boolean selectByMouse(MouseAction action) {
        int index = MouseHitTest.rowAt(this, action.getPosition(), scrollOffset);
        if (index < 0) return false;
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
        ProcessRow row = selected >= 0 && selected < getItemCount() ? getItemAt(selected) : null;
        selectionListener.accept(row == null || row.isHeading() ? null : row);
    }

    private static final class ProcessRenderer extends ListItemRenderer<ProcessRow, ProgressList> {
        @Override
        public void drawItem(TextGUIGraphics graphics, ProgressList list, int index,
                             ProcessRow process, boolean selected, boolean focused) {
            int width = graphics.getSize().getColumns();
            if (width <= 0 || graphics.getSize().getRows() <= 0) return;
            TextColor background = DesktopTheme.listBackground(list, selected && focused);
            if (process.isHeading()) {
                graphics.setBackgroundColor(background);
                graphics.setForegroundColor(DesktopTheme.semantic(list, TextColor.ANSI.CYAN_BRIGHT));
                graphics.fill(' ');
                graphics.putString(0, 0, "── " + process.recipeName());
                return;
            }
            TextColor foreground = selected && focused
                    ? TextColor.ANSI.WHITE_BRIGHT : stateColor(process.state());
            graphics.setBackgroundColor(background);
            graphics.setForegroundColor(DesktopTheme.semantic(list, foreground));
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

    public record ProcessRow(GameProcess localProcess, AutoFarming.Job farmingJob, String id, String machineName,
                             String recipeName, ProcessState state, int progressPercent,
                             long elapsedTicks, long durationTicks, long parallel, String diagnostic) {
        public static ProcessRow heading(ProcessGroup group, int count) {
            return new ProcessRow(null, null, "group:" + group.kind() + ":" + group.title(), "",
                    "%s (%d)".formatted(group.title(), count), null, 0, 0, 0, 0, "");
        }

        public boolean isHeading() { return state == null; }

        public ProcessGroup group() {
            if (farmingJob != null) return ProcessGroup.FARMING;
            String machineId = localProcess == null ? machineName : localProcess.getMachine().id();
            return ProcessGroup.forMachine(machineId, recipeName);
        }

        public static ProcessRow from(GameProcess process) {
            return new ProcessRow(process, null, process.getId(), process.getMachine().getName(),
                    process.getRecipeName(), process.getState(), process.getProgressPercent(),
                    process.getElapsedTicks(), process.getDurationTicks(), process.getParallel(),
                    process.getDiagnostic());
        }

        public static ProcessRow remote(String id, String machineName, String recipeName,
                                        ProcessState state, long elapsedTicks, long durationTicks,
                                        long parallel, String diagnostic) {
            int progressPercent = (int) (100d * elapsedTicks / durationTicks);
            return new ProcessRow(null, null, id, machineName, recipeName, state, progressPercent,
                    elapsedTicks, durationTicks, parallel, diagnostic);
        }

        public static ProcessRow farming(AutoFarming.Job job) {
            return new ProcessRow(null, job, "farming:" + job.item().id(), "Auto farming",
                    job.item().displayName(), job.state(), job.progressPercent(),
                    job.elapsedTicks(), GameProcess.TICKS_PER_SECOND, 1, job.detail());
        }

        public String getId() { return id; }
        public long remainingTicks() { return Math.max(0, durationTicks - elapsedTicks); }
    }
}
