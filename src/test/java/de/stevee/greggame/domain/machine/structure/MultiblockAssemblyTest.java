package de.stevee.greggame.domain.machine.structure;

import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.machine.Machine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MultiblockAssemblyTest {
    @Test
    void standardAssemblyUsesRequiredPartsAndDoesNotSupplyCoils() {
        StructureDefinition definition = StructureDefinition.builder("standard")
                .requiresCasing("Steel Casing", 4)
                .requires(MachinePart.ITEM_INPUT, 2)
                .requires(MachinePart.HEATING_COIL, 1)
                .allows(MachinePart.ITEM_OUTPUT)
                .requiresAbilities(MachineAbility.ITEM_OUTPUT)
                .build();
        Machine machine = new Machine("Standard assembly test").defineMultiblock(definition, 0);
        machine.setPartCount(MachinePart.ENERGY_INPUT, 6);
        var result = machine.getAssembly().configureStandard();
        assertEquals("Steel Casing", machine.getAssembly().getCasingName());
        assertEquals(java.util.Map.of(MachinePart.CASING, 4, MachinePart.ITEM_INPUT, 2,
                MachinePart.ITEM_OUTPUT, 1), machine.getAssembly().getParts());
        assertFalse(result.formed());
        assertTrue(result.diagnostics().stream().anyMatch(line -> line.contains("HEATING_COIL")));
    }

    @Test
    void assemblyFormsOnlyWhenPartsAbilitiesAndTierMatch() {
        StructureDefinition definition = StructureDefinition.builder("test")
                .requires(MachinePart.CASING, 2)
                .requires(MachinePart.ENERGY_INPUT, 1)
                .requires(MachinePart.ITEM_INPUT, 1)
                .requires(MachinePart.ITEM_OUTPUT, 1)
                .requiresAbilities(MachineAbility.ENERGY_INPUT, MachineAbility.ITEM_INPUT, MachineAbility.ITEM_OUTPUT)
                .tierRange(Energy.VF.MV.ordinal(), Energy.VF.HV.ordinal())
                .build();
        Machine machine = new Machine("Structure test", Energy.VF.MV.getVoltage())
                .setCount(1)
                .defineMultiblock(definition, Energy.VF.MV.ordinal());

        assertFalse(machine.isAvailable());
        machine.setPartCount(MachinePart.CASING, 2);
        machine.setPartCount(MachinePart.ENERGY_INPUT, 1);
        machine.setPartCount(MachinePart.ITEM_INPUT, 1);
        assertFalse(machine.isFormed());
        assertTrue(machine.getAssembly().getLastResult().diagnostics().stream()
                .anyMatch(message -> message.contains("ITEM_OUTPUT")));

        machine.setPartCount(MachinePart.ITEM_OUTPUT, 1);
        assertTrue(machine.isFormed());
        assertTrue(machine.isAvailable());

        machine.setPartCount(MachinePart.ENERGY_INPUT, 0);
        assertFalse(machine.isAvailable());
        assertTrue(machine.getAssembly().getLastResult().diagnostics().stream()
                .anyMatch(message -> message.contains("ENERGY_INPUT")));
    }

    @Test
    void assemblyRejectsInadequateVoltageTier() {
        StructureDefinition definition = StructureDefinition.builder("tiered")
                .requires(MachinePart.CASING, 1)
                .tierRange(Energy.VF.MV.ordinal(), Energy.VF.HV.ordinal())
                .build();
        Machine machine = new Machine("Low voltage structure", Energy.VF.LV.getVoltage())
                .setCount(1)
                .defineMultiblock(definition, Energy.VF.LV.ordinal());
        machine.setPartCount(MachinePart.CASING, 1);

        assertFalse(machine.isAvailable());
        assertTrue(machine.getAssembly().getLastResult().diagnostics().stream()
                .anyMatch(message -> message.contains("outside the required range")));
    }
}
