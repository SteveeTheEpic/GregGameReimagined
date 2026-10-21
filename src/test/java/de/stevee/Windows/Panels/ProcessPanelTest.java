package de.stevee.Windows.Panels;

import de.stevee.API.Machine.Machines;
import de.stevee.API.Process.GameProcess;
import de.stevee.API.Process.ProcessManager;
import de.stevee.API.Process.ProcessState;
import de.stevee.API.Registry.ContentBootstrap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProcessPanelTest {
    @Test
    void actionListOnlyOffersAnActionForTheSelectedProcess() {
        ContentBootstrap.initialize();
        ProcessManager manager = ProcessManager.getInstance();
        manager.cancelAll();
        manager.clearHistory();
        GameProcess first = process("First recipe");
        GameProcess second = process("Second recipe");
        manager.add(first);
        manager.add(second);

        try {
            ProcessPanel panel = new ProcessPanel("Processes");
            panel.update();
            assertEquals(2, panel.getList().getItemCount());
            assertEquals(1, panel.getActions().getItemCount());
            assertTrue(panel.getActions().getItemAt(0).toString().contains("Cancel"));

            panel.getList().navigateBy(1);
            assertEquals(1, panel.getActions().getItemCount());
            assertTrue(panel.getActions().getItemAt(0).toString().contains("Cancel"));
            panel.getActions().getItemAt(0).run();

            assertEquals(ProcessState.CANCELLED, second.getState());
            assertEquals(ProcessState.WAITING, first.getState());
        } finally {
            manager.cancelAll();
            manager.clearHistory();
        }
    }

    @Test
    void selectedProcessDetailsOmitEmptyRowsAndZeroPower() {
        ContentBootstrap.initialize();
        ProcessManager manager = ProcessManager.getInstance();
        manager.cancelAll();
        manager.clearHistory();
        GameProcess process = process("Power free recipe");
        manager.add(process);
        try {
            ProcessPanel panel = new ProcessPanel("Processes");
            panel.update();

            String details = panel.getDetailsText();
            assertFalse(details.contains("None"));
            assertFalse(details.contains("Power:"));
            assertTrue(details.contains("Parallel: 1"));
            assertFalse(details.contains("Input:"));
            assertFalse(details.contains("Output:"));
            assertFalse(details.contains("Fluid input:"));
            assertFalse(details.contains("Fluid output:"));
        } finally {
            manager.cancelAll();
            manager.clearHistory();
        }
    }

    private static GameProcess process(String name) {
        return new GameProcess("test-" + name, name, Machines.NONE, 100,
                () -> { }, () -> { });
    }
}
