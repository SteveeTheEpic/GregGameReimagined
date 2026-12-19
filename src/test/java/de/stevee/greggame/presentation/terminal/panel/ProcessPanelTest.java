package de.stevee.greggame.presentation.terminal.panel;

import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.MachineGroups;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProcessPanelTest {
    @Test
    void namedMachineLinesGroupTheirJobsAndHeadingsHaveNoCancelAction() {
        ContentBootstrap.initialize();
        var manager = ProcessManager.getInstance();
        var originalGroups = MachineGroups.snapshot();
        int count = Machines.MACERATOR.getCount();
        manager.cancelAll();
        manager.clearHistory();
        try {
            Machines.MACERATOR.setCount(Math.max(1, count));
            var machine = Machines.MACERATOR.getOwnedInstances().getFirst();
            MachineGroups.assign(machine.id(), "Copper Line");
            var passive = new GameProcess("test-copper", "Crush copper", machine, 100, () -> { }, () -> { });
            manager.add(process("Hand work"));
            manager.add(passive);
            var panel = new ProcessPanel("Processes");
            panel.update();
            var list = panel.getList();
            assertTrue(list.getItemAt(0).isHeading());
            assertEquals("Copper Line (1)", list.getItemAt(0).recipeName());
            assertSame(passive, list.getItemAt(1).localProcess());
            assertTrue(panel.getActions().getItemAt(0).toString().contains("Cancel Crush copper"));
            list.navigateBy(-1);
            assertEquals("Select a process", panel.getActions().getItemAt(0).toString());
        } finally {
            manager.cancelAll();
            manager.clearHistory();
            Machines.MACERATOR.setCount(count);
            MachineGroups.restore(originalGroups);
        }
    }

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
