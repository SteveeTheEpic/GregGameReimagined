package de.stevee.greggame.domain.crafting;

import de.stevee.greggame.domain.crafting.autocrafting.RecipeChainPlanner;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.material.Material;
import de.stevee.greggame.domain.material.Materials;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;
import de.stevee.greggame.domain.quest.QuestTestState;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.quest.QuestService;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class IndustrialProductionTest {
    @Test
    void endgamePartsAndTheirAlternateRecipesPreserveMetalCostsInFoundryStock() {
        var progression = Progression.getInstance();
        var packing = RecipeRegistry.get(Items.FOUNDRY_STOCK.id());
        assertEquals(Map.of(Items.IRON_INGOT, 5_000, Items.COPPER_INGOT, 1_250), packing.itemInputs());
        assertEquals(Map.of(Items.FOUNDRY_STOCK, 1), packing.itemOutputs());
        assertTrue(packing.fluidInputs().isEmpty());
        assertSame(Items.FOUNDRY_STOCK, Items.find("Iron-Copper Nanite Swarm"));
        assertSame(Items.SILICON_WAFER_SINGULARITY, Items.find("Phase-Locked Silicon Nanites"));
        assertSame(Items.COPPER_WIRE_SINGULARITY, Items.find("Self-Winding Copper Nanites"));
        for (Tier tier : List.of(Tier.UEV, Tier.UIV, Tier.UMV, Tier.UXV, Tier.OpV, Tier.MAX)) {
            var products = Set.of(progression.casing(tier), progression.circuit(tier), Items.omnitool(tier),
                    Machines.GENERATORS.get(tier), Machines.ENERGY_STORAGE.get(tier), progression.stationFor(tier));
            for (var product : products) {
                var recipes = RecipeRegistry.all().stream()
                        .filter(recipe -> recipe.itemOutputs().containsKey(product)).toList();
                assertFalse(recipes.isEmpty(), product.id());
                for (var recipe : recipes) {
                    int stock = recipe.itemInputs().getOrDefault(Items.FOUNDRY_STOCK, 0);
                    assertEquals(tier.bulkIronPerBatch(), stock * packing.itemInputs().get(Items.IRON_INGOT), recipe.id());
                    assertEquals(tier.bulkCopperPerBatch(), stock * packing.itemInputs().get(Items.COPPER_INGOT), recipe.id());
                }
            }
        }
        assertFalse(RecipeRegistry.get("Good Circuit").itemInputs().containsKey(Items.FOUNDRY_STOCK));
    }

    @Test
    void catalogReportsReachableRoutesForEveryRegisteredItemAndFluid() {
        ContentBootstrap.initialize();
        RecipeCatalog.CoverageReport report = RecipeCatalog.coverageReport();

        assertTrue(report.unresolvedItems().isEmpty(), () -> report.unresolvedItems().toString());
        assertTrue(report.unresolvedFluids().isEmpty(), () -> report.unresolvedFluids().toString());
        assertEquals(report.itemStatuses().size(), report.routedItemCount());
        assertEquals(RecipeCatalog.RouteStatus.ROUTABLE,
                report.itemStatuses().get(Items.Planks.id()),
                "Previously displayed or produced items must not be promoted to raw sources");
        assertEquals(RecipeCatalog.RouteStatus.SOURCE, report.fluidStatuses().get(Fluids.WATER.id()));
        assertEquals(RecipeCatalog.RouteStatus.ROUTABLE,
                report.fluidStatuses().get(Fluids.SULFURIC_ACID.id()));
        assertEquals(RecipeCatalog.RouteStatus.ROUTABLE,
                report.fluidStatuses().get(Fluids.HYDROGEN_PLASMA.id()));
        assertEquals(RecipeCatalog.RouteStatus.ROUTABLE,
                report.fluidStatuses().get(Fluids.NAQUADAH_FUEL.id()));
        assertEquals(RecipeCatalog.RouteStatus.SOURCE,
                report.itemStatuses().get(Items.Salt.id()));
        assertTrue(report.unreferencedItems().contains(Items.Lapis.id()));
        assertTrue(report.unreferencedFluids().isEmpty());
        assertTrue(report.documentedExceptions().containsKey(Items.Lapis.id()));
        assertTrue(RecipeCatalog.validate().isEmpty(), () -> RecipeCatalog.validate().toString());
        assertTrue(de.stevee.greggame.domain.material.Materials.materialRegistry.validateStaticReferences().isEmpty());
    }

    @Test
    void recipeNetworkCoversChemicalSeparationMetallurgyAndSemiconductors() {
        ContentBootstrap.initialize();

        Recipe airSeparation = RecipeRegistry.get("Atmospheric Fractionation");
        assertEquals(10_000L, airSeparation.fluidInputs().get(Fluids.AIR));
        assertEquals(7_800L, airSeparation.fluidOutputs().get(Fluids.NITROGEN));
        assertEquals(2_100L, airSeparation.fluidOutputs().get(Fluids.OXYGEN));

        Recipe acidSynthesis = RecipeRegistry.get("Sulfur Trioxide Absorption");
        assertEquals(RealismTier.TIER_3, acidSynthesis.realismTier());
        assertEquals(Machines.CHEMICAL_REACTOR, acidSynthesis.machine());
        assertTrue(acidSynthesis.fluidInputs().containsKey(Fluids.SULFUR_TRIOXIDE));
        assertTrue(acidSynthesis.fluidOutputs().containsKey(Fluids.SULFURIC_ACID));

        Recipe alloying = RecipeRegistry.get("Osmiridium Alloy Dust");
        assertEquals(RealismTier.TIER_3, alloying.realismTier());
        assertEquals(1, alloying.itemInputs().get(Items.OSMIUM_INGOT));
        assertEquals(1, alloying.itemInputs().get(Items.IRIDIUM_INGOT));
        assertEquals(2, RecipeRegistry.get("Osmiridium Alloy Smelting")
                .itemInputs().get(Items.OSMIRIDIUM_DUST));

        assertEquals(RealismTier.TIER_4,
                RecipeRegistry.get("Photolithography and Etching").realismTier());
        assertEquals(Machines.CIRCUIT_ASSEMBLER,
                RecipeRegistry.get("Integrated Circuit Assembly").machine());
        assertTrue(RecipeRegistry.get("Lead-Acid Battery Cell").fluidInputs()
                .containsKey(Fluids.SULFURIC_ACID));
        assertEquals(Set.of(RealismTier.values()),
                RecipeRegistry.all().stream().map(Recipe::realismTier).collect(Collectors.toSet()));
    }

    @Test
    void classificationDoesNotConflateElectricalProgressionWithManufacturingComplexity() {
        assertEquals(RealismTier.TIER_1,
                RecipeRegistry.get("Iron Ore Crushing").realismTier());
        assertEquals(RealismTier.TIER_2,
                RecipeRegistry.get("Bronze Alloy Dust").realismTier());
        assertEquals(RealismTier.TIER_4,
                RecipeRegistry.get("Photolithography and Etching").realismTier());
        assertEquals(RealismTier.TIER_5,
                RecipeRegistry.get("Neutronium Alloy Dust").realismTier());
        assertEquals(Arrays.stream(RealismTier.values()).collect(Collectors.toSet()),
                RecipeRegistry.all().stream().map(Recipe::realismTier).collect(Collectors.toSet()));
    }

    @Test
    void autocraftingExpandsChemicalInputsAndTracksNaturalFluidFeeds() {
        ContentBootstrap.initialize();

        RecipeChainPlanner.Plan plan = new RecipeChainPlanner()
                .plan(Items.BatteryCell.id(), 1, "Lead-Acid Battery Cell");
        Set<String> recipes = plan.steps().stream()
                .map(RecipeChainPlanner.Step::recipeId).collect(Collectors.toSet());

        assertTrue(recipes.contains("Sulfur Roasting"));
        assertTrue(recipes.contains("Contact Process Oxidation"));
        assertTrue(recipes.contains("Sulfur Trioxide Absorption"));
        assertTrue(recipes.contains("Atmospheric Fractionation"));
        assertEquals(Set.of(Fluids.AIR.id(), Fluids.WATER.id()), plan.baseFluids().keySet());
    }

    @Test
    void platinumGroupAndNaquadahLinesUseCanonicalMaterialsFluidsAndUnlockedRecipes() {
        ContentBootstrap.initialize();

        assertEquals(Material.Category.ELEMENT, Materials.PLATINUM.category());
        assertEquals("Pt", Materials.PLATINUM.chemicalSymbol());
        assertEquals("Pd", Materials.PALLADIUM.chemicalSymbol());
        assertEquals("Rh", Materials.RHODIUM.chemicalSymbol());
        assertEquals("Ru", Materials.RUTHENIUM.chemicalSymbol());
        assertEquals("Os", Materials.OSMIUM.chemicalSymbol());
        assertEquals("Ir", Materials.IRIDIUM.chemicalSymbol());
        assertEquals(Material.Category.SPECULATIVE, Materials.NAQUADAH.category());
        assertEquals("", Materials.NAQUADAH.chemicalSymbol());
        assertSame(Materials.NAQUADAH, Items.NAQUADAH_DUST.material());
        assertNotNull(Fluids.FLUORINE);

        Recipe separation = RecipeRegistry.get("Platinum-group Separation");
        assertEquals(6, separation.itemOutputs().size());
        assertEquals(de.stevee.greggame.domain.energy.Energy.VF.IV, separation.getRequiredVoltage());
        assertTrue(separation.machine().isMultiblock());
        assertTrue(RecipeRegistry.get("Naquadah Fluorination").getFluidIngredients()
                .containsKey(Fluids.FLUORINE));
        assertTrue(RecipeRegistry.get("Naquadah Enrichment").itemInputs()
                .containsKey(Items.PlatinumGroupCatalyst));
        assertTrue(RecipeRegistry.get("Infinity Alloy Dust").itemInputs()
                .containsKey(Items.NAQUADRIA_INGOT));

        QuestService questService = QuestService.getInstance();
        QuestService.ProgressSnapshot original = questService.snapshot();
        try {
            questService.restore(QuestTestState.through("side.platinum-industry"));
            Set<String> catalystSteps = new RecipeChainPlanner()
                    .plan(Items.PlatinumGroupCatalyst.id(), 2, "Platinum-group Catalyst Production")
                    .steps().stream().map(RecipeChainPlanner.Step::recipeId).collect(Collectors.toSet());
            assertTrue(catalystSteps.containsAll(Set.of("Platinum Ore Crushing",
                    "Platinum-group Leaching", "Platinum-group Separation",
                    "Platinum-group Catalyst Production")));

            questService.restore(QuestTestState.through("side.naquadah-recovery"));
            Set<String> recoverySteps = new RecipeChainPlanner()
                    .plan(Items.NAQUADAH_DUST.id(), 1, "Naquadah Fluorination")
                    .steps().stream().map(RecipeChainPlanner.Step::recipeId).collect(Collectors.toSet());
            assertTrue(recoverySteps.containsAll(Set.of("Naquadah Ore Concentration",
                    "Naquadah Fluorination", "Fluorite Fluorination")));
        } finally {
            questService.restore(original);
        }
    }

    @Test
    void fluorineRecipeRunsThroughNormalProcessAndRecordsQuestProgress() {
        ContentBootstrap.initialize();

        var electrolyzerDefinition = Machines.ELECTROLYZER;
        var electrolyzer = electrolyzerDefinition;
        var generator = Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.LV);
        var buffer = Machines.ENERGY_STORAGE.get(de.stevee.greggame.domain.progression.Progression.Tier.LV);
        var quests = QuestService.getInstance();
        var originalQuests = quests.snapshot();
        Map<String, Long> originalTank = electrolyzerDefinition.getFluidTank().snapshot();
        int originalMachineCount = electrolyzerDefinition.getQuantity();
        int originalFluorite = Items.Fluorite.getQuantity();
        int originalGeneratorCount = generator.getQuantity();
        int originalBufferCount = buffer.getQuantity();
        long originalStoredEnergy = Energy.getStored();
        long originalCapacity = Energy.getBaseCapacity();
        Map<String, Integer> originalGeneratorTicks = Energy.snapshotGeneratorTicks();
        try {
            quests.restore(QuestTestState.through("side.chemical-feedstocks"));
            electrolyzerDefinition.setCount(1);
            electrolyzer = electrolyzerDefinition.getOwnedInstances().getFirst();
            generator.setCount(1);
            buffer.setCount(1);
            Energy.setCapacity(50_000);
            Energy.setStored(50_000);
            electrolyzer.getFluidTank().restore(Map.of(Fluids.WATER.id(), 1_000L));
            Items.Fluorite.restoreQuantity(1);

            Recipe fluoriteProcess = RecipeRegistry.get("Fluorite Fluorination");
            GameProcess process = fluoriteProcess.start(1);
            assertNotNull(process, fluoriteProcess.getPlan().reason());
            for (int tick = 0; tick < process.getDurationTicks(); tick++) {
                ProcessManager.getInstance().tick(1);
            }

            assertEquals(ProcessState.COMPLETED, process.getState(), process.getDiagnostic());
            assertEquals(1_000L, electrolyzer.getFluidTank().quantity(Fluids.FLUORINE));
            assertEquals(500L, electrolyzer.getFluidTank().quantity(Fluids.OXYGEN));
            assertEquals(1, quests.getProgress("side.fluorine-supply", 1));
        } finally {
            ProcessManager.getInstance().cancelAll();
            electrolyzer.getFluidTank().restore(originalTank);
            electrolyzerDefinition.setCount(originalMachineCount);
            Items.Fluorite.restoreQuantity(originalFluorite);
            generator.setCount(originalGeneratorCount);
            buffer.setCount(originalBufferCount);
            Energy.setCapacity(originalCapacity);
            Energy.setStored(originalStoredEnergy);
            Energy.restoreGeneratorTicks(originalGeneratorTicks);
            quests.restore(originalQuests);
        }
    }
}
