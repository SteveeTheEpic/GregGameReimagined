package de.stevee.greggame.domain.machine;

import de.stevee.greggame.application.service.MultiblockUpgrades;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.infrastructure.persistence.SaveService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

import static de.stevee.greggame.application.service.MultiblockUpgrades.Kind.DEVELOPMENT;
import static de.stevee.greggame.application.service.MultiblockUpgrades.Kind.AMPERAGE;
import static org.junit.jupiter.api.Assertions.*;

class MachineDevelopmentTest {
    @TempDir Path directory;

    @Test
    void nanoForgeUnlocksProgramsParallelBatchesAndPerfectOverclocksInOrder() throws Exception {
        var saves = new SaveService(directory);
        saves.create("original");
        try {
            saves.openDeveloperSave();
            Machines.NANO_FORGE.setCount(3);
            var forge = Machines.NANO_FORGE.getOwnedInstance(1);
            var untouchedForge = Machines.NANO_FORGE.getOwnedInstance(3);
            var recipe = RecipeRegistry.get("Carbon Nanite Replication");
            forge.getFluidTank().restore(Map.of(Fluids.UU_MATTER.id(), 100_000L));
            Items.Coal.restoreQuantity(1_024);
            assertFalse(recipe.getPlan(forge, 1).craftable());
            assertThrows(IllegalStateException.class, () -> MultiblockUpgrades.apply(forge, DEVELOPMENT, 2));

            forge.setEnergyHatchTier(VF.UEV);
            assertTrue(recipe.getPlan(forge, 1).reason().contains("development tier 2"));
            assertThrows(IllegalArgumentException.class, () -> MultiblockUpgrades.apply(forge, DEVELOPMENT, 3));
            int circuits = Items.UEV_CIRCUIT.getQuantity();
            MultiblockUpgrades.apply(forge, DEVELOPMENT, 2);
            assertEquals(circuits - 4, Items.UEV_CIRCUIT.getQuantity());
            assertEquals(1, recipe.getPlan(forge, 4).parallel());
            assertTrue(RecipeRegistry.get("Iron-Copper Swarm Annealing").getPlan(forge, 1).craftable());
            assertEquals(1, untouchedForge.getDevelopmentTier());

            forge.setEnergyHatchTier(VF.UIV);
            MultiblockUpgrades.apply(forge, DEVELOPMENT, 3);
            forge.setOverclockingEnabled(false);
            assertEquals(2, recipe.getPlan(forge, 4).parallel(), "One standard 2 A hatch limits the UEV recipe");
            MultiblockUpgrades.apply(forge, AMPERAGE, 2);
            var baseline = recipe.getPlan(forge, 4);
            assertEquals(4, baseline.parallel(), baseline.limitingCondition());
            var inputBatch = new java.util.LinkedHashMap<String, Integer>();
            baseline.inputs().forEach((item, amount) -> inputBatch.put(item.id(), amount));
            forge.getItemInputBuffer().restore(inputBatch);
            assertEquals(4, recipe.getRepeatPlan(forge).parallel(), recipe.getRepeatPlan(forge).reason());
            var production = recipe.startRepeatedBatch(forge);
            assertNotNull(production);
            ProcessManager.getInstance().tick(production.getDurationTicks());
            assertEquals(ProcessState.COMPLETED, production.getState());
            assertEquals(4 * 192, forge.getItemOutputBuffer().quantity(Items.CARBON_NANITES));

            forge.setEnergyHatchTier(VF.UMV);
            MultiblockUpgrades.apply(forge, DEVELOPMENT, 4);
            var overclocked = recipe.getPlan(forge, 4);
            assertTrue(overclocked.craftable(), overclocked.reason());
            assertTrue(overclocked.durationTicks() < baseline.durationTicks());
            assertEquals(4, overclocked.parallel());
            assertEquals(baseline.totalEnergy(), overclocked.totalEnergy());
            assertEquals("Nanite Lab", MachineDevelopment.forMachine(forge).title());

            saves.create("developed");
            byte[] sharedWorld = saves.exportNetworkSnapshot();
            saves.load("original");
            saves.load("developed");
            assertEquals(4, Machines.NANO_FORGE.getOwnedInstance(1).getDevelopmentTier());
            assertEquals(1, Machines.NANO_FORGE.getOwnedInstance(3).getDevelopmentTier());
            saves.load("original");
            saves.applyNetworkSnapshot(sharedWorld);
            assertTrue(Machines.NANO_FORGE.getOwnedInstance(1).hasPerfectOverclocking());
            assertFalse(Machines.NANO_FORGE.getOwnedInstance(3).hasPerfectOverclocking());
        } finally {
            ProcessManager.getInstance().cancelAll();
            saves.load("original");
        }
    }
}
