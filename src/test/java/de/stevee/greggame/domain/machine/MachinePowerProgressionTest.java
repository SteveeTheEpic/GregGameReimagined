package de.stevee.greggame.domain.machine;


import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.application.service.MultiblockUpgrades;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.QuestTestState;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MachinePowerProgressionTest {
    @Test
    void paidBatchUpgradeAffectsOnlyTheSelectedMultiblock() {
        ContentBootstrap.initialize();
        var definition = Machines.COKE_STEAM_PLANT;
        int count = definition.getCount();
        int casings = Items.ULV_CASING.getQuantity();
        try {
            definition.setCount(count + 2);
            var first = definition.getOwnedInstances().get(count);
            var second = definition.getOwnedInstances().get(count + 1);
            first.getAssembly().configureStandard();
            second.getAssembly().configureStandard();
            Items.ULV_CASING.restoreQuantity(4);
            var option = MultiblockUpgrades.availableUpgrades(first).stream()
                    .filter(upgrade -> upgrade.kind() == MultiblockUpgrades.Kind.PARALLEL).findFirst().orElseThrow();
            MultiblockUpgrades.apply(first, option.kind(), option.target());
            assertEquals(2, Items.ULV_CASING.getQuantity());
            assertEquals(option.target(), first.getMaxParallel());
            assertEquals(definition.getMaxParallel(), second.getMaxParallel());
            var recipe = RecipeRegistry.get("Continuous Coke Steam");
            assertEquals(option.target(), recipe.getMachineBatchLimit(first));
            assertEquals(second.getMaxParallel(), recipe.getMachineBatchLimit(second));
            assertThrows(IllegalArgumentException.class, () ->
                    MultiblockUpgrades.apply(first, option.kind(), option.target()));
            assertEquals(2, Items.ULV_CASING.getQuantity());
            assertTrue(MultiblockUpgrades.availableUpgrades(Machines.BOILER).isEmpty());
        } finally {
            Items.ULV_CASING.restoreQuantity(casings);
            definition.setCount(count);
        }
    }

    @Test
    void hatchTierCapsOverclockWhileAdditionalHatchesIncreaseParallelPower() {
        ContentBootstrap.initialize();
        Machine assemblerDefinition = Machines.INDUSTRIAL_ASSEMBLER;
        Machine assembler = assemblerDefinition;
        Map<Machine, Integer> originalCounts = Machines.machines.stream()
                .collect(java.util.stream.Collectors.toMap(machine -> machine, Machine::getCount));
        String originalCasing = assemblerDefinition.getAssembly().getCasingName();
        int originalCasingCount = assemblerDefinition.getAssembly().getCasingCount();
        Map<MachinePart, Integer> originalParts = assemblerDefinition.getAssembly().getParts();
        Energy.VF originalHatchTier = assemblerDefinition.getEnergyHatchTier();
        Map<String, Integer> originalGeneratorTicks = Energy.snapshotGeneratorTicks();
        long originalCapacity = Energy.getBaseCapacity();
        long originalStored = Energy.getStored();
        int originalWood = Items.Wood.getQuantity();
        int originalPlanks = Items.Planks.getQuantity();
        var originalQuestState = QuestService.getInstance().snapshot();

        try {
            QuestService.getInstance().restore(QuestTestState.through("main.mv-infrastructure"));
            Machines.machines.forEach(machine -> machine.setCount(0));
            Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.MV).setCount(1);
            Machines.ENERGY_STORAGE.get(de.stevee.greggame.domain.progression.Progression.Tier.MV).setCount(1);
            assemblerDefinition.setCount(1);
            assembler = assemblerDefinition.getOwnedInstances().getFirst();
            assembler.setCasing("Stainless Steel Casing", 4);
            assembler.setPartCount(MachinePart.ENERGY_INPUT, 1);
            assembler.setPartCount(MachinePart.ITEM_INPUT, 1);
            assembler.setPartCount(MachinePart.ITEM_OUTPUT, 1);
            Energy.setCapacity(1_000_000);
            Energy.setStored(1_000_000);
            Items.Wood.restoreQuantity(8);
            Items.Planks.restoreQuantity(0);

            Recipe recipe = new Recipe("hatch-overclock-" + UUID.randomUUID())
                    .addItem(Items.Wood.getAmount(1))
                    .addOutput(Items.Planks.getAmount(1))
                    .requireMachine(assembler)
                    .setRequiredVoltage(Energy.VF.LV)
                    .setRequiredEnergy(200_000)
                    .setCraftDurationTicks(10_000)
                    .setMaximumParallel(8);

            assembler.setEnergyHatchTier(Energy.VF.LV);
            var oneHatchPlan = recipe.getPlan(assembler, 8);
            assertTrue(oneHatchPlan.craftable(), oneHatchPlan.reason());
            assertEquals(Energy.VF.LV, oneHatchPlan.operatingVoltage());
            assertEquals(0, oneHatchPlan.overclockLevels());
            assertEquals(3, oneHatchPlan.parallel());

            assembler.setPartCount(MachinePart.ENERGY_INPUT, 2);
            var twoHatchPlan = recipe.getPlan(assembler, 8);
            assertTrue(twoHatchPlan.craftable(), twoHatchPlan.reason());
            assertEquals(Energy.VF.LV, twoHatchPlan.operatingVoltage());
            assertEquals(0, twoHatchPlan.overclockLevels());
            assertEquals(6, twoHatchPlan.parallel());

            assembler.setPartCount(MachinePart.ENERGY_INPUT, 1);
            assembler.setEnergyHatchTier(Energy.VF.MV);
            var largeBatch = recipe.getPlan(assembler, 8);
            assertEquals(3, largeBatch.parallel(), "The higher voltage would reduce the requested batch");
            assertEquals(Energy.VF.LV, largeBatch.operatingVoltage());
            var overclockedPlan = recipe.getPlan(assembler, 1);
            assertTrue(overclockedPlan.craftable(), overclockedPlan.reason());
            assertEquals(Energy.VF.MV, overclockedPlan.operatingVoltage());
            assertEquals(1, overclockedPlan.overclockLevels());
            assertEquals(5_000, overclockedPlan.durationTicks());
            assertEquals(800_000, overclockedPlan.totalEnergy());
        } finally {
            assembler.setCasing(null, 0);
            for (MachinePart part : MachinePart.values()) assembler.setPartCount(part, 0);
            if (originalCasing != null) assembler.setCasing(originalCasing, originalCasingCount);
            originalParts.forEach(assembler::setPartCount);
            assembler.setEnergyHatchTier(originalHatchTier);
            originalCounts.forEach(Machine::setCount);
            Items.Wood.restoreQuantity(originalWood);
            Items.Planks.restoreQuantity(originalPlanks);
            Energy.setCapacity(originalCapacity);
            Energy.setStored(originalStored);
            Energy.restoreGeneratorTicks(originalGeneratorTicks);
            QuestService.getInstance().restore(originalQuestState);
        }
    }

    @Test
    void largeGeneratorConsumesItsFluidFuelAndRespectsDynamoCapacity() {
        Machine singleBlock = Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.ULV);
        Machine generatorDefinition = Machines.LARGE_GENERATORS.stream()
                .filter(candidate -> candidate.getFamily().equals(singleBlock.getFamily()))
                .findFirst().orElseThrow();
        Fluid fuel = generatorDefinition.getGeneratorFuelFluid();
        Map<Machine, Integer> originalCounts = Machines.machines.stream()
                .collect(java.util.stream.Collectors.toMap(machine -> machine, Machine::getCount));
        String originalCasing = generatorDefinition.getAssembly().getCasingName();
        int originalCasingCount = generatorDefinition.getAssembly().getCasingCount();
        Map<MachinePart, Integer> originalParts = generatorDefinition.getAssembly().getParts();
        Energy.VF originalHatchTier = generatorDefinition.getEnergyHatchTier();
        Map<String, Integer> originalGeneratorTicks = Energy.snapshotGeneratorTicks();
        long originalCapacity = Energy.getBaseCapacity();
        long originalStored = Energy.getStored();

        try {
            Machines.machines.forEach(machine -> machine.setCount(0));
            generatorDefinition.setCount(1);
            Machine generator = generatorDefinition.getOwnedInstances().getFirst();
            Machines.ENERGY_STORAGE.get(de.stevee.greggame.domain.progression.Progression.Tier.ULV).setCount(1);
            generator.setCasing(generator.getAssembly().getDefinition().requiredCasing(), 4);
            generator.setPartCount(MachinePart.FLUID_INPUT, 1);
            generator.setPartCount(MachinePart.DYNAMO_OUTPUT, 1);
            assertFalse(generator.isFormed(), "A large generator requires two dynamo outputs");
            assertEquals(16, generator.getMaximumGenerationPerTick());

            generator.setPartCount(MachinePart.DYNAMO_OUTPUT, 2);
            assertTrue(generator.isFormed());
            assertEquals(32, generator.getMaximumGenerationPerTick());
            generator.getFluidTank().restore(Map.of(fuel.id(), 32_000L));
            Energy.setCapacity(100_000);
            Energy.setStored(0);
            Energy.tick();

            assertEquals(32, Energy.getStored());
            assertEquals(0, generator.getFluidTank().available(fuel));
            assertEquals(999, Energy.snapshotGeneratorTicks().get(generator.id()));
        } finally {
            Machine generator = generatorDefinition.getOwnedInstances().stream().findFirst().orElse(generatorDefinition);
            generator.setCasing(null, 0);
            for (MachinePart part : MachinePart.values()) generator.setPartCount(part, 0);
            if (originalCasing != null) generator.setCasing(originalCasing, originalCasingCount);
            originalParts.forEach(generator::setPartCount);
            generator.setEnergyHatchTier(originalHatchTier);
            originalCounts.forEach(Machine::setCount);
            Energy.restoreGeneratorTicks(originalGeneratorTicks);
            Energy.setCapacity(originalCapacity);
            Energy.setStored(originalStored);
        }
    }

    @Test
    void plasmaAndNaquadahBranchesBothConsumeFuelAndGenerateZpmPower() {
        ContentBootstrap.initialize();
        assertSame(Fluids.STEAM,
                Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.ULV).getGeneratorFuelFluid());
        assertSame(Fluids.BENZENE,
                Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.LV).getGeneratorFuelFluid());
        assertSame(Fluids.NITROBENZENE,
                Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.MV).getGeneratorFuelFluid());
        assertSame(Fluids.NITROBENZENE,
                Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.LUV).getGeneratorFuelFluid());
        assertSame(Fluids.HYDROGEN_PLASMA,
                Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.ZPM).getGeneratorFuelFluid());
        assertSame(Fluids.NAQUADAH_FUEL, Machines.NAQUADAH_FUEL_REACTOR.getGeneratorFuelFluid());

        Machine plasmaDefinition = Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.ZPM);
        Machine naquadahDefinition = Machines.NAQUADAH_FUEL_REACTOR;
        Map<Machine, Integer> originalCounts = Machines.machines.stream()
                .collect(java.util.stream.Collectors.toMap(machine -> machine, Machine::getCount));
        Map<String, Integer> originalGeneratorTicks = Energy.snapshotGeneratorTicks();
        long originalCapacity = Energy.getBaseCapacity();
        long originalStored = Energy.getStored();
        var originalQuestState = QuestService.getInstance().snapshot();
        try {
            for (Machine generatorDefinition : java.util.List.of(plasmaDefinition, naquadahDefinition)) {
                Machines.machines.forEach(machine -> machine.setCount(0));
                generatorDefinition.setCount(1);
                Machine generator = generatorDefinition.getOwnedInstances().getFirst();
                Machines.ENERGY_STORAGE.get(de.stevee.greggame.domain.progression.Progression.Tier.ZPM).setCount(1);
                Fluid fuel = generator.getGeneratorFuelFluid();
                generator.getFluidTank().restore(Map.of(fuel.id(), generator.getGeneratorFluidConsumption()));
                Energy.setCapacity(Long.MAX_VALUE);
                Energy.setStored(0);

                Energy.tick();

                assertEquals(generator.getGeneratorEuPerTick(), Energy.getStored());
                assertEquals(0, generator.getFluidTank().available(fuel));
            }
        } finally {
            originalCounts.forEach(Machine::setCount);
            Energy.restoreGeneratorTicks(originalGeneratorTicks);
            Energy.setCapacity(originalCapacity);
            Energy.setStored(originalStored);
            QuestService.getInstance().restore(originalQuestState);
        }
    }
}
