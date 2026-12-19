package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TextColor;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineGroups;
import de.stevee.greggame.domain.machine.Machines;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MachinePanelTest {
    @Test
    void processingCategoriesExpandIntoOnlyRecipesSupportedByTheMachine() {
        ContentBootstrap.initialize();
        int originalCount = Machines.MACERATOR.getCount();
        try {
            Machines.MACERATOR.setCount(0);
            Machines.MACERATOR.setCount(1);
            MachinePanel panel = new MachinePanel("Machines");
            panel.showMachineTypes();
            panel.refresh();
            assertFalse(panel.getRenameMachineButton().isVisible());
            int maceratorIndex = findMachineRow(panel, "Macerator");
            assertTrue(maceratorIndex >= 0);
            assertEquals("LV Macerator (1)", panel.getMachineList().getItemAt(maceratorIndex).toString());
            panel.getMachineList().getItemAt(maceratorIndex).run();
            maceratorIndex = findMachineRow(panel, "Macerator #1");
            assertTrue(maceratorIndex >= 0);
            assertEquals("LV Macerator #1", panel.getMachineList().getItemAt(maceratorIndex).toString());
            panel.getMachineList().getItemAt(maceratorIndex).run();

            int oreProcessingIndex = findProcessingRow(panel, "▶ Ore processing");
            assertTrue(oreProcessingIndex >= 0);
            panel.getProcessingCategories().getItemAt(oreProcessingIndex).run();

            assertTrue(findProcessingRow(panel, "▼ Ore processing") >= 0);
            assertTrue(findProcessingRow(panel, "Ore Crushing") >= 0);
            assertEquals(-1, findProcessingRow(panel, "Boiler Steam Generation"));
            assertFalse(panel.isProcessingTabActive());
            panel.toggleTab();
            assertTrue(panel.isProcessingTabActive());
            panel.toggleTab();
            assertFalse(panel.isProcessingTabActive());
            assertTrue(panel.isModulesTabActive());
            panel.toggleTab();
            assertFalse(panel.isModulesTabActive());
        } finally {
            Machines.MACERATOR.setCount(0);
            Machines.MACERATOR.setCount(originalCount);
        }
    }

    @Test
    void onlyOwnedMachinesAreListedAndProductionMachinesHaveAnAccessibleModulesTab() {
        ContentBootstrap.initialize();
        int originalCount = Machines.MACERATOR.getCount();
        try {
            Machines.MACERATOR.setCount(0);
            MachinePanel panel = new MachinePanel("Machines");
            panel.showMachineTypes();
            panel.refresh();
            assertEquals(-1, findMachineRow(panel, "Macerator"));

            Machines.MACERATOR.setCount(1);
            panel.refresh();
            int maceratorIndex = findMachineRow(panel, "Macerator");
            assertTrue(maceratorIndex >= 0);
            panel.getMachineList().getItemAt(maceratorIndex).run();
            maceratorIndex = findMachineRow(panel, "Macerator #1");
            assertTrue(maceratorIndex >= 0);
            panel.getMachineList().getItemAt(maceratorIndex).run();
            assertFalse(panel.getDetails().getText().contains("Role:"));
            assertFalse(panel.getDetails().getText().contains("Family:"));
            assertTrue(panel.getRenameMachineButton().isVisible());
            assertTrue(panel.hasModulesTab());
            panel.toggleTab();
            panel.toggleTab();
            assertTrue(panel.isModulesTabActive());
            assertTrue(panel.getModuleControls().getItemCount() > 0);
        } finally {
            Machines.MACERATOR.setCount(0);
            Machines.MACERATOR.setCount(originalCount);
        }
    }

    @Test
    void customGroupsCanBeManagedAndShowTheirAssignedOwnedMachines() {
        ContentBootstrap.initialize();
        int originalCount = Machines.MACERATOR.getCount();
        var originalGroups = MachineGroups.snapshot();
        String group = "Test Group " + System.nanoTime();
        try {
            Machines.MACERATOR.setCount(0);
            Machines.MACERATOR.setCount(1);
            Machine instance = Machines.MACERATOR.getOwnedInstances().getFirst();
            MachineGroups.create(group);

            MachinePanel panel = new MachinePanel("Machines");
            assertFalse(panel.getGroupsMenu().isVisible());
            assertEquals(3, panel.getGroupsMenu().getChildCount());
            panel.refresh();
            assertTrue(findMachineRow(panel, "LV Macerator (1)") >= 0,
                    "Machine types are the default view");
            panel.openGroups();
            assertTrue(findMachineRow(panel, group + " (0)") >= 0, "Empty groups can be opened and managed");
            MachineGroups.assign(instance.id(), group);
            panel.refresh();
            int groupRow = findMachineRow(panel, group);
            assertTrue(groupRow >= 0);
            panel.getMachineList().getItemAt(groupRow).run();
            MachineGroups.assign(instance.id(), "");
            int addMachinesRow = findMachineRow(panel, "+ Add machines to this group");
            assertTrue(addMachinesRow >= 0);
            panel.getMachineList().getItemAt(addMachinesRow).run();
            int machineRow = findMachineRow(panel, "Macerator #1");
            assertTrue(machineRow >= 0);
            assertEquals("LV Macerator #1", panel.getMachineList().getItemAt(machineRow).toString());
            panel.getMachineList().getItemAt(machineRow).run();
            assertEquals(group, MachineGroups.groupFor(instance.id()));
            assertTrue(findMachineRow(panel, "Macerator #1") >= 0);

            MachineGroups.rename(group, group + " Renamed");
            assertEquals(group + " Renamed", MachineGroups.groupFor(instance.id()));
            MachineGroups.delete(group + " Renamed");
            assertNull(MachineGroups.groupFor(instance.id()));
        } finally {
            Machines.MACERATOR.setCount(0);
            Machines.MACERATOR.setCount(originalCount);
            MachineGroups.restore(originalGroups);
        }
    }

    @Test
    void processingCategoryReadinessUsesTheSameThreeStateColorsAsRecipes() {
        assertEquals(TextColor.ANSI.WHITE, MachinePanel.categoryColor(0, 3));
        assertEquals(new TextColor.RGB(255, 190, 80), MachinePanel.categoryColor(2, 3));
        assertEquals(TextColor.ANSI.GREEN_BRIGHT, MachinePanel.categoryColor(3, 3));
    }

    private static int findProcessingRow(MachinePanel panel, String text) {
        for (int index = 0; index < panel.getProcessingCategories().getItemCount(); index++) {
            if (panel.getProcessingCategories().getItemAt(index).toString().contains(text)) return index;
        }
        return -1;
    }

    private static int findMachineRow(MachinePanel panel, String text) {
        for (int index = 0; index < panel.getMachineList().getItemCount(); index++) {
            if (panel.getMachineList().getItemAt(index).toString().contains(text)) return index;
        }
        return -1;
    }
}
