package de.stevee.API.Craft.recipes;

import de.stevee.API.Craft.Recipe;
import de.stevee.API.Craft.RecipeCatalog;
import de.stevee.API.Craft.RecipeRegistry;
import de.stevee.API.Craft.RealismTier;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Items.Items;
import de.stevee.API.Items.Tool;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Progression.Progression.Tier;
import de.stevee.API.services.QuestService;

import java.util.List;

import static de.stevee.API.Craft.Recipe.*;
import static de.stevee.API.Craft.RecipeCatalog.item;

public final class BasicRecipes {
    private BasicRecipes() { }

    public static void register() {
        add("Planks", "Vanilla", Machines.NONE, Progression.Tier.ULV, 0, 100, 4,
                inputs(stack(Items.Wood, 1)), outputs(stack(Items.Planks, 4)));
        add("Sticks", "Vanilla", Machines.NONE, Progression.Tier.ULV, 0, 50, 4,
                inputs(stack(Items.Planks, 2)), outputs(stack(Items.Stick, 4)));
        add("Crafting Table", "Vanilla", Machines.NONE, Progression.Tier.ULV, 0, 100, 1,
                inputs(stack(Items.Planks, 4)), outputs(stack(Machines.CRAFTING_TABLE, 1)));
        add("Furnace", "Machine construction", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 0, 150, 1,
                inputs(stack(Items.Cobblestone, 8)), outputs(stack(Machines.FURNACE, 1)));
        add("Charcoal", "Vanilla", Machines.FURNACE, Progression.Tier.ULV, 0, 600, 2,
                inputs(stack(Items.Wood, 1)), outputs(stack(Items.Charcoal, 1)));
        add("Stone", "Vanilla", Machines.FURNACE, Progression.Tier.ULV, 8, 800, 2,
                inputs(stack(Items.Cobblestone, 1)), outputs(stack(Items.Stone, 1)));
        add("Glass", "Vanilla", Machines.FURNACE, Progression.Tier.ULV, 8, 700, 2,
                inputs(stack(Items.Sand, 1)), outputs(stack(Items.Glass, 1)));
        add("Flint from Gravel", "Vanilla", Machines.MACERATOR, Progression.Tier.ULV, 2, 250, 2,
                inputs(stack(Items.Gravel, 2)), outputs(stack(Items.Flint, 1)));
        add("Rubber Sheet", "Polymer processing", Machines.FURNACE, Progression.Tier.ULV, 0, 700, 2,
                inputs(stack(Items.Rubber, 2), stack(Items.Sulfur, 1)),
                outputs(stack(Items.RubberSheet, 1)));
        add("Machine Hull", "Components", Machines.BENDER, Progression.Tier.LV, 16, 500, 2,
                inputs(stack(item("Steel Plate"), 4), stack(item("Steel Bolt"), 4)),
                outputs(stack(Items.MachineHull, 1)));
        add("Wrench", "Tools", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 2, 150, 1,
                inputs(stack(item("Iron Rod"), 2), stack(item("Iron Plate"), 1)),
                outputs(stack(Items.Wrench, 1)));
        add("Soldering Alloy", "Alloys", Machines.ALLOY_SMELTER, Progression.Tier.LV, 16, 500, 2,
                inputs(stack(item("Tin Ingot"), 3), stack(item("Lead Ingot"), 1)),
                outputs(stack(Items.SolderingAlloy, 4)));
        add("Omnitool Wooden", "Tools", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 0, 150, 1,
                inputs(stack(Items.Planks, 5)), outputs(stack(Items.omnitool(Progression.Tier.LV), 1)));
        add("Titanium Pattern Matrix", "Auto Crafting", Machines.INDUSTRIAL_ASSEMBLER,
                Progression.Tier.MV, 32, 1_200, 1,
                inputs(stack(item("Titanium Plate"), 2), stack(Items.AdvancedComponent, 1)),
                outputs(stack(Items.TitaniumPatternMatrix, 1)),
                Progression.tierKey(Progression.Tier.MV, "factory"));
        add("Blank Crafting Pattern", "Auto Crafting", Machines.INDUSTRIAL_ASSEMBLER,
                Progression.Tier.MV, 16, 800, 2,
                inputs(stack(item("Copper Foil"), 2), stack(Items.BasicComponent, 1),
                        stack(Items.Redstone, 1)),
                outputs(stack(Items.BlankPattern, 1)));
        registerToolUpgrades();
    }

    private static void registerToolUpgrades() {
        Tool lvTool = Items.omnitool(Progression.Tier.LV);
        addTool("Omnitool Steel", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 4, 250,
                inputs(stack(Items.Omnitool, 1), stack(item("Steel Plate"), 2), stack(item("Steel Rod"), 1)),
                lvTool, Items.Omnitool, Progression.Tier.ULV, Progression.Tier.LV);
        for (Progression.Tier tier : Progression.Tier.values()) {
            if (tier.ordinal() <= Progression.Tier.LV.ordinal()) continue;
            String material = tier.getCasingMaterial();
            Progression.Tier previous = "Titanium".equals(material)
                    ? Progression.Tier.MV : Progression.Tier.values()[tier.ordinal() - 1];
            var previousTool = Items.omnitool(previous);
            var resultTool = Items.omnitool(tier);
            addTool("Omnitool " + material, Progression.getInstance().stationFor(tier), tier,
                    tier.getVoltage().getVoltage() / 4, 350L + tier.ordinal() * 50L,
                    inputs(stack(previousTool, 1), stack(item(material + " Plate"), 2),
                            stack(item(material + " Rod"), 1)),
                    resultTool, previousTool, previous, tier);
        }
    }

    private static void addTool(String id, de.stevee.API.Machine.Machine machine, Progression.Tier tier,
                                long energy, long durationTicks, List<Stack> inputs, Tool output,
                                Tool requiredTool, Progression.Tier requiredToolTier,
                                Progression.Tier outputTier) {
        int ticks = Recipe.durationTicks(durationTicks);
        Recipe.Builder builder = Recipe.builder(id).category("Tools")
                .realismTier(RealismTier.forProcess("Tools", id, tier)).machine(machine).tier(tier)
                .energy(Recipe.euPerTickFromTotalEnergy(energy, Recipe.legacyPowerTicks(durationTicks)))
                .duration(ticks).parallel(1);
        inputs.forEach(stack -> builder.input(stack.item(), stack.quantity()));
        builder.output(output, 1).toolOutput(output, outputTier);
        if (requiredTool != null) builder.requireTool(requiredTool, requiredToolTier);
        RecipeRegistry.register(builder.build());
        RecipeCatalog.record("Tools");
    }

    private static Recipe add(String id, String category, de.stevee.API.Machine.Machine machine,
                             Progression.Tier tier, long energy, long durationTicks, int parallel,
                             List<Stack> inputs, List<Stack> outputs) {
        return add(id, category, machine, tier, energy, durationTicks, parallel, inputs, outputs, null);
    }

    private static Recipe add(String id, String category, de.stevee.API.Machine.Machine machine,
                             Progression.Tier tier, long energy, long durationTicks, int parallel,
                             List<Stack> inputs, List<Stack> outputs, String unlockKey) {
        int ticks = Recipe.durationTicks(durationTicks);
        Recipe.Builder builder = Recipe.builder(id).category(category)
                .realismTier(RealismTier.forProcess(category, id, tier)).machine(machine).tier(tier)
                .energy(Recipe.euPerTickFromTotalEnergy(energy, Recipe.legacyPowerTicks(durationTicks)))
                .duration(ticks).parallel(parallel);
        inputs.forEach(stack -> builder.input(stack.item(), stack.quantity()));
        outputs.forEach(stack -> builder.output(stack.item(), stack.quantity()));
        if (unlockKey != null) builder.unlock(unlockKey);
        Recipe recipe = RecipeRegistry.register(builder.build());
        RecipeCatalog.record(category);
        return recipe;
    }
}
