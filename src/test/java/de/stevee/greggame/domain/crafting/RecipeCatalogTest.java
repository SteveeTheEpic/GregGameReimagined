package de.stevee.greggame.domain.crafting;

import de.stevee.greggame.application.service.GameMessages;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineCatalog;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.material.MaterialTags;
import de.stevee.greggame.domain.material.Materials;
import de.stevee.greggame.presentation.terminal.panel.MachinePanel;
import de.stevee.greggame.presentation.terminal.window.PanelAvailability;
import de.stevee.greggame.presentation.terminal.window.Section;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RecipeCatalogTest {
    @Test
    void specialistPlantsHaveConstructionRecipesAndFormTheirRequiredLayouts() {
        assertEquals(java.util.EnumSet.allOf(Tier.class), Machines.TIER_PLANTS.keySet());
        assertEquals(java.util.EnumSet.allOf(Tier.class), Machines.TIER_WORKSHOPS.keySet());
        Machines.TIER_PLANTS.forEach((tier, machine) ->
                assertEquals(tier.getVoltage(), machine.getVoltageTier(), machine.id()));
        Machines.TIER_WORKSHOPS.forEach((tier, machine) -> {
            assertEquals(tier.getVoltage(), machine.getVoltageTier(), machine.id());
            assertTrue(MachineCatalog.supportedRecipes(machine).stream()
                    .filter(recipe -> recipe.machine() == machine && recipe.voltage() == tier.getVoltage())
                    .count() >= 2, machine.id());
        });
        var plants = new java.util.ArrayList<>(Machines.TIER_PLANTS.values());
        plants.addAll(Machines.TIER_WORKSHOPS.values());
        plants.addAll(List.of(Machines.COKE_STEAM_PLANT, Machines.ORE_RECOVERY_WORKS,
                Machines.FRACTIONATION_WORKS, Machines.WAFER_FABRICATION_SUITE,
                Machines.VACUUM_QUENCH_CHAMBER, Machines.COMPOUND_FORMING_PRESS));
        for (Machine definition : plants) {
            assertNotNull(MachineCatalog.constructionRecipe(definition), definition.id());
            assertTrue(MachineCatalog.supportedRecipes(definition).stream()
                    .anyMatch(recipe -> recipe.machine() == definition), definition.id());
            int count = definition.getCount();
            try {
                definition.setCount(count + 1);
                Machine instance = definition.getOwnedInstances().getLast();
                assertFalse(instance.isFormed(), definition.id());
                var formed = instance.getAssembly().configureStandard();
                assertTrue(formed.formed(), () -> definition.id() + " " + formed.diagnostics());
            } finally {
                definition.setCount(count);
            }
        }
    }

    @Test
    void voltageCasingsUseTheirRegisteredGtnhMaterials() {
        for (Progression.Tier tier : Progression.Tier.values()) {
            Recipe recipe = RecipeRegistry.get(tier.name() + " Casing");
            assertTrue(recipe.itemInputs().containsKey(Items.find(tier.getCasingMaterial() + " Plate")), tier.name());
            assertTrue(recipe.itemOutputs().containsKey(Progression.getInstance().casing(tier)), tier.name());
        }
        assertTrue(RecipeRegistry.get("UXV Casing").itemInputs().containsKey(Items.MAGMATTER_PLATE));
        assertTrue(RecipeRegistry.get("Titanium Chassis Batch").itemOutputs().containsKey(Items.EV_CASING));
        assertTrue(RecipeRegistry.get("Tungstensteel Chassis Batch").itemOutputs().containsKey(Items.IV_CASING));
    }

    @Test
    void registersLargeValidatedRecipeSetAndCompleteTierParts() {
        assertTrue(RecipeRegistry.byId().size() >= 200, "Expected a substantial integrated recipe database");
        assertTrue(RecipeRegistry.all().stream()
                        .allMatch(recipe -> RecipeRegistry.get(recipe.id()) == recipe),
                "Each recipe must be the single object stored and executed by the registry");
        assertTrue(RecipeCatalog.validate().isEmpty(), () -> String.join("\n", RecipeCatalog.validate()));
        assertTrue(ItemRegistry.validateStaticReferences().isEmpty(),
                () -> String.join("\n", ItemRegistry.validateStaticReferences()));
        assertTrue(FluidRegistry.validateStaticReferences().isEmpty());
        assertTrue(MachineRegistry.validateStaticReferences().isEmpty());
        assertTrue(MachineCatalog.validate().isEmpty(),
                () -> String.join("\n", MachineCatalog.validate()));
        assertSame(Fluids.HYDROGEN_PLASMA,
                Machines.GENERATORS.get(Progression.Tier.ZPM).getGeneratorFuelFluid());
        assertSame(Fluids.NITROBENZENE,
                Machines.GENERATORS.get(Progression.Tier.LUV).getGeneratorFuelFluid());
        assertSame(Fluids.NAQUADAH_FUEL, Machines.NAQUADAH_FUEL_REACTOR.getGeneratorFuelFluid());
        assertTrue(Machines.LARGE_GENERATORS.stream()
                .anyMatch(machine -> machine.getFamily().equals(Machines.NAQUADAH_FUEL_REACTOR.getFamily())));
        assertTrue(Materials.materialRegistry.validateStaticReferences().isEmpty());
        assertTrue(RecipeRegistry.all().stream().filter(Recipe::isImmutable).allMatch(recipe -> {
                    return MachineCatalog.supportsVoltage(
                            recipe.getRequiredMachine(), recipe.getRequiredVoltage());
                }),
                "Recipes must fit their machine rating or a declared multiblock operating limit");

        for (Progression.Tier tier : Progression.getInstance().getTiers()) {
            assertNotNull(Progression.getInstance().casing(tier), tier + " casing is registered");
            assertNotNull(Progression.getInstance().circuit(tier), tier + " circuit is registered");
            assertTrue(RecipeRegistry.byId().containsKey(tier.name() + " Casing"));
            assertTrue(RecipeRegistry.byId().containsKey(tier.getCircuitFamily() + " Circuit"));
        }
    }

    @Test
    void materialTagsResolveOnlySupportedCanonicalForms() {
        assertSame(Items.find("Iron Ingot"), MaterialTags.INGOTS.get(Materials.IRON));
        assertTrue(MaterialTags.INGOTS.contains(Items.find("Copper Ingot")));
        assertFalse(MaterialTags.INGOTS.contains(Items.Wood));
        assertThrows(IllegalArgumentException.class, () -> MaterialTags.ORES.get(Materials.STEEL));
        assertThrows(IllegalArgumentException.class,
                () -> Recipe.builder("unsupported-material-tag-" + java.util.UUID.randomUUID())
                        .input(MaterialTags.ORES, Materials.STEEL, 1));
    }

    @Test
    void machineCatalogIsIndependentOfOwnedMachineQuantities() {
        var original = Machines.machines.stream().collect(
                java.util.stream.Collectors.toMap(machine -> machine, Machine::getCount));
        try {
            Machines.machines.forEach(machine -> machine.setCount(0));
            var catalog = MachineCatalog.definitions();
            assertEquals(MachineRegistry.all().size(), catalog.size());
            assertTrue(catalog.contains(Machines.MACERATOR));
            assertEquals(0, Machines.MACERATOR.getCount());
            assertTrue(MachineCatalog.supportedCategories(Machines.MACERATOR).contains("Ore processing"));
            assertTrue(MachineCatalog.supportedRecipes(Machines.MACERATOR).stream()
                    .allMatch(recipe -> recipe.machine() == Machines.MACERATOR
                            || Machines.MACERATOR.canPerformFamilyOf(recipe.machine())));
            assertTrue(MachineCatalog.supportedRecipes(Machines.MACERATOR).stream()
                    .allMatch(recipe -> recipe.voltage().ordinal()
                            <= Machines.MACERATOR.getVoltageTier().ordinal()));
            assertNotNull(MachineCatalog.constructionRecipe(Machines.MACERATOR));
            Machine counterpart = MachineCatalog.counterpart(Machines.MACERATOR);
            assertNotNull(counterpart);
            assertEquals(Machines.MACERATOR.getFamily(), counterpart.getFamily());
            assertNotEquals(Machines.MACERATOR.getVariant(), counterpart.getVariant());
            assertFalse(catalog.contains(null));
            assertTrue(PanelAvailability.isAvailable(Section.MACHINES));
            MachinePanel panel = new MachinePanel("Machines");
            panel.openGroups();
            panel.refresh();
            assertEquals(List.of("← All machine types"),
                    java.util.stream.IntStream.range(0, panel.getMachineList().getItemCount())
                            .mapToObj(index -> panel.getMachineList().getItemAt(index).toString()).toList(),
                    "Only the navigation action should remain when there are no owned groups");
            panel.getSearchBox().setText("macerator");
            assertEquals(1, panel.getMachineList().getItemCount());
            assertEquals("← All machine types", panel.getMachineList().getItemAt(0).toString());
        } finally {
            original.forEach(Machine::setCount);
        }
    }

    @Test
    void machineListRemainsVisibleBesideDetailsAndCanFindNamedInstances() {
        int originalCount = Machines.TEST_MACHINE.getCount();
        List<String> originalNames = Machines.TEST_MACHINE.getOwnedInstances().stream()
                .map(Machine::getCustomName).toList();
        try {
            Machines.TEST_MACHINE.setCount(1);
            Machine instance = Machines.TEST_MACHINE.getOwnedInstances().getFirst();
            instance.setCustomName("Workshop Press");
            MachinePanel panel = new MachinePanel("Machines");
            panel.refresh();

            assertTrue(panel.getMachineList().isVisible());
            panel.getSearchBox().setText("Workshop Press");
            assertEquals(1, panel.getMachineList().getItemCount());
            panel.getMachineList().getItemAt(0).run();
            assertEquals(2, panel.getMachineList().getItemCount());
            panel.getMachineList().getItemAt(1).run();
            assertTrue(panel.getMachineList().isVisible());
            assertTrue(panel.getMachineInfo().isVisible());
            assertTrue(panel.getMachineInfo().getChildCount() > 0);
            assertEquals(0, panel.getProcessingCategories().getItemCount(),
                    "A machine with no compatible recipes should not show generic categories");
        } finally {
            Machines.TEST_MACHINE.setCount(0);
            Machines.TEST_MACHINE.setCount(originalCount);
            for (int index = 0; index < Math.min(originalNames.size(),
                    Machines.TEST_MACHINE.getOwnedInstances().size()); index++) {
                Machines.TEST_MACHINE.getOwnedInstances().get(index).setCustomName(originalNames.get(index));
            }
        }
    }

    @Test
    void highEndWorkstationsHaveAReachableOneTierLowerConstructionChain() {
        assertEquals(Machines.COSMIC_ASSEMBLER,
                RecipeRegistry.byId().get(Machines.TRANSCENDENT_ASSEMBLER.getName()).getRequiredMachine());
        assertEquals(Machines.TRANSCENDENT_ASSEMBLER,
                RecipeRegistry.byId().get(Machines.SPACETIME_FABRICATOR.getName()).getRequiredMachine());
        assertEquals(Machines.SPACETIME_FABRICATOR,
                RecipeRegistry.byId().get(Machines.TEMPORAL_ASSEMBLER.getName()).getRequiredMachine());
        assertEquals(Machines.TEMPORAL_ASSEMBLER,
                RecipeRegistry.byId().get(Machines.SLAM.getName()).getRequiredMachine());
        assertNotEquals(Machines.TRANSCENDENT_ASSEMBLER,
                RecipeRegistry.byId().get(Machines.TRANSCENDENT_ASSEMBLER.getName()).getRequiredMachine());
        assertNotEquals(Machines.SPACETIME_FABRICATOR,
                RecipeRegistry.byId().get(Machines.SPACETIME_FABRICATOR.getName()).getRequiredMachine());
        assertNotEquals(Machines.TEMPORAL_ASSEMBLER,
                RecipeRegistry.byId().get(Machines.TEMPORAL_ASSEMBLER.getName()).getRequiredMachine());
        assertNotEquals(Machines.SLAM, RecipeRegistry.byId().get(Machines.SLAM.getName()).getRequiredMachine());

        assertEquals(Energy.VF.UMV, Machines.TRANSCENDENT_ASSEMBLER.getVoltageTier());
        assertEquals(Energy.VF.UXV, Machines.SPACETIME_FABRICATOR.getVoltageTier());
        assertEquals(Energy.VF.OpV, Machines.TEMPORAL_ASSEMBLER.getVoltageTier());
        assertEquals(Energy.VF.MAX, Machines.SLAM.getVoltageTier());
    }

    @Test
    void titaniumOreCanBeGatheredBeforeTheTitaniumOmniToolRequiresIt() {
        Item titaniumOre = Items.find("Titanium Ore");
        Tool mvTool = Items.omnitool(Progression.Tier.MV);
        Tool hvTool = Items.omnitool(Progression.Tier.HV);
        Recipe hvToolRecipe = RecipeRegistry.byId().get("Omnitool Titanium");
        int previousOre = titaniumOre.getQuantity();
        int previousMvTool = mvTool.getQuantity();
        int previousHvTool = hvTool.getQuantity();
        var notices = new java.util.ArrayList<String>();
        GameMessages.setListener(notices::add, false);
        try {
            assertEquals(Progression.Tier.MV.ordinal(), titaniumOre.requiredTier);
            assertTrue(hvToolRecipe.getIngredients().containsKey(Items.find("Titanium Plate")));
            assertTrue(hvToolRecipe.getIngredients().containsKey(Items.find("Titanium Rod")));
            assertTrue(hvToolRecipe.getIngredients().containsKey(mvTool));

            titaniumOre.restoreQuantity(0);
            mvTool.restoreQuantity(1);
            hvTool.restoreQuantity(0);
            titaniumOre.farm();
            assertEquals(1, titaniumOre.getQuantity(),
                    "MV tool access to titanium breaks the pre-HV-tool material loop");
            assertTrue(notices.isEmpty(), "Farming success should be silent when disabled");
        } finally {
            GameMessages.setListener(message -> { });
            titaniumOre.restoreQuantity(previousOre);
            mvTool.restoreQuantity(previousMvTool);
            hvTool.restoreQuantity(previousHvTool);
        }
    }
}
