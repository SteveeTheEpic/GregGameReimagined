package de.stevee.API.Machine;

import de.stevee.API.Craft.Recipe;
import de.stevee.API.Craft.RecipeRegistry;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Items.Item;
import de.stevee.API.Items.Items;
import de.stevee.API.Machine.Structure.MachinePart;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Registry.ContentBootstrap;
import de.stevee.API.services.HeatingCoilService;
import de.stevee.API.services.QuestService;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ElectricBlastFurnaceTest {
    @Test
    void removedOwnedCopyCannotRemainAvailableForRecipes() {
        ContentBootstrap.initialize();
        Machine furnace = Machines.ELECTRIC_BLAST_FURNACE;
        int originalCount = furnace.getCount();
        try {
            furnace.setCount(0);
            furnace.setCount(2);
            Machine removedCopy = furnace.getOwnedInstances().get(1);

            furnace.setCount(1);

            assertFalse(removedCopy.isAvailable());
            assertFalse(RecipeRegistry.get("Tungsten Dust Smelting").getPlan(removedCopy).craftable());
        } finally {
            furnace.setCount(originalCount);
        }
    }

    @Test
    void coilUpgradeRefundsThePreviousSetAndUnlocksHotterSmelting() {
        ContentBootstrap.initialize();
        Machine furnace = Machines.ELECTRIC_BLAST_FURNACE;
        Map<String, Integer> originalQuantities = Items.Items_List.stream()
                .collect(java.util.stream.Collectors.toMap(item -> item.name, Item::getQuantity));
        int originalCount = furnace.getCount();
        try {
            furnace.setCount(0);
            furnace.setCount(2);
            Machine firstFurnace = furnace.getOwnedInstances().get(0);
            Machine secondFurnace = furnace.getOwnedInstances().get(1);
            for (MachinePart part : MachinePart.values()) {
                firstFurnace.setPartCount(part, 0);
                secondFurnace.setPartCount(part, 0);
            }
            Items.CUPRONICKEL_COIL.restoreQuantity(HeatingCoil.BLOCKS_PER_SET * 2);
            Items.KANTHAL_COIL.restoreQuantity(HeatingCoil.BLOCKS_PER_SET);

            HeatingCoilService.upgrade(firstFurnace, HeatingCoil.CUPRONICKEL);
            HeatingCoilService.upgrade(secondFurnace, HeatingCoil.CUPRONICKEL);
            for (Machine target : java.util.List.of(firstFurnace, secondFurnace)) {
                target.setCasing("Wrought Iron Casing", 8);
                target.setPartCount(MachinePart.ENERGY_INPUT, 1);
                target.setPartCount(MachinePart.ITEM_INPUT, 1);
                target.setPartCount(MachinePart.ITEM_OUTPUT, 1);
                assertTrue(target.isFormed());
            }

            Recipe tungstenSmelting = RecipeRegistry.get("Tungsten Dust Smelting");
            assertEquals(furnace, tungstenSmelting.machine());
            assertEquals(2_700, tungstenSmelting.requiredCoilTemperature());
            assertTrue(tungstenSmelting.getPlan(firstFurnace).reason().contains("Requires heating coils"));
            assertTrue(tungstenSmelting.getPlan(secondFurnace).reason().contains("Requires heating coils"));

            HeatingCoilService.upgrade(firstFurnace, HeatingCoil.KANTHAL);
            assertEquals(0, Items.KANTHAL_COIL.getQuantity());
            assertEquals(HeatingCoil.BLOCKS_PER_SET, Items.CUPRONICKEL_COIL.getQuantity());
            assertEquals(HeatingCoil.KANTHAL, firstFurnace.getHeatingCoil());
            assertEquals(HeatingCoil.CUPRONICKEL, secondFurnace.getHeatingCoil());
            assertTrue(firstFurnace.getHeatingCoilTemperature() >= tungstenSmelting.requiredCoilTemperature());
            assertFalse(tungstenSmelting.getPlan(firstFurnace).reason().contains("Requires heating coils"));
        } finally {
            furnace.setCount(originalCount);
            originalQuantities.forEach((name, quantity) -> Items.find(name).restoreQuantity(quantity));
        }
    }

    @Test
    void perfectOverclockDoublesEnergyForDoubleSpeed() {
        ContentBootstrap.initialize();
        Machine furnaceDefinition = Machines.ELECTRIC_BLAST_FURNACE;
        Map<Machine, Integer> originalCounts = Machines.machines.stream()
                .collect(java.util.stream.Collectors.toMap(machine -> machine, Machine::getCount));
        Map<String, Integer> originalGeneratorTicks = Energy.snapshotGeneratorTicks();
        long originalCapacity = Energy.getBaseCapacity();
        long originalStored = Energy.getStored();
        int originalWood = Items.Wood.getQuantity();
        int originalPlanks = Items.Planks.getQuantity();
        var originalQuestState = QuestService.getInstance().snapshot();
        Machine originalInstance = furnaceDefinition.getOwnedInstances().stream().findFirst().orElse(null);
        String originalCasing = originalInstance == null ? null
                : originalInstance.getAssembly().getCasingName();
        int originalCasingCount = originalInstance == null ? 0
                : originalInstance.getAssembly().getCasingCount();
        Map<MachinePart, Integer> originalParts = originalInstance == null ? Map.of()
                : originalInstance.getAssembly().getParts();
        HeatingCoil originalCoil = originalInstance == null ? null : originalInstance.getHeatingCoil();
        Energy.VF originalHatchTier = originalInstance == null ? Energy.VF.HV
                : originalInstance.getEnergyHatchTier();

        try {
            Machines.machines.forEach(machine -> machine.setCount(0));
            Machines.GENERATORS.get(Progression.Tier.HV).setCount(1);
            Machines.ENERGY_STORAGE.get(Progression.Tier.HV).setCount(1);
            furnaceDefinition.setCount(1);
            Machine furnace = furnaceDefinition.getOwnedInstances().getFirst();
            furnace.setEnergyHatchTier(Energy.VF.HV);
            furnace.setCasing("Wrought Iron Casing", 8);
            furnace.setPartCount(MachinePart.HEATING_COIL, HeatingCoil.BLOCKS_PER_SET);
            furnace.setPartCount(MachinePart.ENERGY_INPUT, 1);
            furnace.setPartCount(MachinePart.ITEM_INPUT, 1);
            furnace.setPartCount(MachinePart.ITEM_OUTPUT, 1);
            furnace.restoreHeatingCoil(HeatingCoil.RTM_ALLOY);

            Energy.setCapacity(1_000_000);
            Energy.setStored(1_000_000);
            Items.Wood.restoreQuantity(1);
            Items.Planks.restoreQuantity(0);
            Recipe recipe = Recipe.builder("perfect-overclock-" + UUID.randomUUID())
                    .input(Items.Wood, 1)
                    .output(Items.Planks, 1)
                    .machine(furnaceDefinition)
                    .voltage(Energy.VF.HV)
                    .energy(80)
                    .duration(200)
                    .coilTemperature(2_700)
                    .build();

            var plan = recipe.getPlan(furnace);
            assertTrue(plan.craftable(), plan.reason());
            assertEquals(100, plan.durationTicks());
            assertEquals(28_880, plan.totalEnergy());
            assertEquals(1, plan.overclockLevels());
        } finally {
            Machine furnace = furnaceDefinition.getOwnedInstances().stream().findFirst().orElse(null);
            if (furnace != null) {
                furnace.setCasing(null, 0);
                for (MachinePart part : MachinePart.values()) furnace.setPartCount(part, 0);
                furnace.restoreHeatingCoil(null);
                furnaceDefinition.setCount(0);
            }
            furnaceDefinition.setCount(originalCounts.get(furnaceDefinition));
            Machine restoredFurnace = furnaceDefinition.getOwnedInstances().stream().findFirst().orElse(null);
            if (restoredFurnace != null && originalInstance != null) {
                restoredFurnace.setCasing(originalCasing, originalCasingCount);
                originalParts.forEach(restoredFurnace::setPartCount);
                restoredFurnace.setEnergyHatchTier(originalHatchTier);
                restoredFurnace.restoreHeatingCoil(originalCoil);
            }
            originalCounts.forEach((machine, count) -> {
                if (machine != furnaceDefinition) machine.setCount(count);
            });
            Items.Wood.restoreQuantity(originalWood);
            Items.Planks.restoreQuantity(originalPlanks);
            Energy.restoreGeneratorTicks(originalGeneratorTicks);
            Energy.setCapacity(originalCapacity);
            Energy.setStored(originalStored);
            QuestService.getInstance().restore(originalQuestState);
        }
    }
}
