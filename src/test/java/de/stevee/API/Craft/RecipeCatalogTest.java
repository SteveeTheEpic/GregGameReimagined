package de.stevee.API.Craft;

import de.stevee.API.Progression.Progression;
import de.stevee.API.Progression.Progression.Tier;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.MachineCatalog;
import de.stevee.API.Machine.MachineRegistry;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Fluid.FluidRegistry;
import de.stevee.API.Items.Item;
import de.stevee.API.Items.ItemRegistry;
import de.stevee.API.Items.Items;
import de.stevee.API.Items.Tool;
import de.stevee.API.Fluid.Fluids;
import de.stevee.API.Material.MaterialTags;
import de.stevee.API.Material.Materials;
import de.stevee.Windows.Panels.MachinePanel;
import de.stevee.Windows.PanelAvailability;
import de.stevee.Windows.Section;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RecipeCatalogTest {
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
            assertNotNull(MachineCatalog.constructionRecipe(Machines.MACERATOR));
            Machine counterpart = MachineCatalog.counterpart(Machines.MACERATOR);
            assertNotNull(counterpart);
            assertEquals(Machines.MACERATOR.getFamily(), counterpart.getFamily());
            assertNotEquals(Machines.MACERATOR.getVariant(), counterpart.getVariant());
            assertFalse(catalog.contains(null));
            assertTrue(PanelAvailability.isAvailable(Section.MACHINES));
            MachinePanel panel = new MachinePanel("Machines");
            panel.refresh();
            assertEquals(catalog.size(), panel.getMachineList().getItemCount());
            panel.getSearchBox().setText("macerator");
            assertEquals(catalog.stream().filter(machine -> machine.id().toLowerCase()
                            .contains("macerator")).count(),
                    panel.getMachineList().getItemCount());
        } finally {
            original.forEach(Machine::setCount);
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
        } finally {
            titaniumOre.restoreQuantity(previousOre);
            mvTool.restoreQuantity(previousMvTool);
            hvTool.restoreQuantity(previousHvTool);
        }
    }
}
