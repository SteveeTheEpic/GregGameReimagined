package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.item.ItemStack;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;

import java.util.List;
import java.util.function.Consumer;

import static de.stevee.greggame.domain.crafting.Recipe.*;
import static de.stevee.greggame.domain.crafting.RecipeCatalog.item;

final class BasicRecipes {
    private final Consumer<Recipe> output;

    BasicRecipes(Consumer<Recipe> output) {
        this.output = output;
    }

    void generate() {
        add("Planks", "Vanilla", Machines.NONE, Progression.Tier.ULV, 0, 100, 4,
                inputs(Items.Wood.getAmount(1)), outputs(Items.Planks.getAmount(4)));
        add("Sticks", "Vanilla", Machines.NONE, Progression.Tier.ULV, 0, 50, 4,
                inputs(Items.Planks.getAmount(2)), outputs(Items.Stick.getAmount(4)));
        add("Crafting Table", "Vanilla", Machines.NONE, Progression.Tier.ULV, 0, 100, 1,
                inputs(Items.Planks.getAmount(4)), outputs(Machines.CRAFTING_TABLE.getAmount(1)));
        add("Furnace", "Machine construction", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 0, 150, 1,
                inputs(Items.Cobblestone.getAmount(8)), outputs(Machines.FURNACE.getAmount(1)));
        add("Charcoal", "Vanilla", Machines.FURNACE, Progression.Tier.ULV, 0, 600, 2,
                inputs(Items.Wood.getAmount(1)), outputs(Items.Charcoal.getAmount(1)));
        add("Stone", "Vanilla", Machines.FURNACE, Progression.Tier.ULV, 8, 800, 2,
                inputs(Items.Cobblestone.getAmount(1)), outputs(Items.Stone.getAmount(1)));
        add("Glass", "Vanilla", Machines.FURNACE, Progression.Tier.ULV, 8, 700, 2,
                inputs(Items.Sand.getAmount(1)), outputs(Items.Glass.getAmount(1)));
        add("Flint from Gravel", "Vanilla", Machines.MACERATOR, Progression.Tier.ULV, 2, 250, 2,
                inputs(Items.Gravel.getAmount(2)), outputs(Items.Flint.getAmount(1)));
        add("Rubber Sheet", "Polymer processing", Machines.FURNACE, Progression.Tier.ULV, 0, 700, 2,
                inputs(Items.Rubber.getAmount(2), Items.Sulfur.getAmount(1)),
                outputs(Items.RubberSheet.getAmount(1)));
        add("Machine Hull", "Components", Machines.BENDER, Progression.Tier.LV, 16, 500, 2,
                inputs(item("Steel Plate").getAmount(4), item("Steel Bolt").getAmount(4)),
                outputs(Items.MachineHull.getAmount(1)));
        add("Wrench", "Tools", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 2, 150, 1,
                inputs(item("Iron Rod").getAmount(2), item("Iron Plate").getAmount(1)),
                outputs(Items.Wrench.getAmount(1)));
        add("Soldering Alloy", "Alloys", Machines.ALLOY_SMELTER, Progression.Tier.LV, 16, 500, 2,
                inputs(item("Tin Ingot").getAmount(3), item("Lead Ingot").getAmount(1)),
                outputs(Items.SolderingAlloy.getAmount(4)));
        add("Omnitool Wooden", "Tools", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 0, 150, 1,
                inputs(Items.Planks.getAmount(5)), outputs(Items.omnitool(Progression.Tier.LV).getAmount(1)));
        add("Titanium Pattern Matrix", "Auto Crafting", Machines.INDUSTRIAL_ASSEMBLER,
                Progression.Tier.MV, 32, 1_200, 1,
                inputs(item("Titanium Plate").getAmount(2), Items.AdvancedComponent.getAmount(1)),
                outputs(Items.TitaniumPatternMatrix.getAmount(1)),
                Progression.tierKey(Progression.Tier.MV, "factory"));
        add("Blank Crafting Pattern", "Auto Crafting", Machines.INDUSTRIAL_ASSEMBLER,
                Progression.Tier.MV, 16, 800, 2,
                inputs(item("Copper Foil").getAmount(2), Items.BasicComponent.getAmount(1),
                        Items.Redstone.getAmount(1)),
                outputs(Items.BlankPattern.getAmount(1)));
        registerToolUpgrades();
    }

    private void registerToolUpgrades() {
        Tool lvTool = Items.omnitool(Progression.Tier.LV);
        addTool("Omnitool Steel", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 4, 250,
                inputs(Items.Omnitool.getAmount(1), item("Steel Plate").getAmount(2), item("Steel Rod").getAmount(1)),
                lvTool, Items.Omnitool, Progression.Tier.ULV, Progression.Tier.LV);
        for (Progression.Tier tier : Progression.Tier.values()) {
            if (tier.ordinal() <= Progression.Tier.LV.ordinal()) continue;
            String material = switch (tier) {
                case LUV -> "HSS-G";
                case ZPM -> "Osmiridium";
                case UV -> "Naquadah Alloy";
                case UEV -> "Cosmic Neutronium";
                case UIV -> "Hypogen";
                case UMV -> "Infinity";
                case UXV -> "SpaceTime";
                default -> tier.getCasingMaterial();
            };
            Progression.Tier previous = "Titanium".equals(material)
                    ? Progression.Tier.MV : Progression.Tier.values()[tier.ordinal() - 1];
            var previousTool = Items.omnitool(previous);
            var resultTool = Items.omnitool(tier);
            addTool("Omnitool " + material, Progression.getInstance().stationFor(tier), tier,
                    tier.getVoltage().getVoltage() / 4, 350L + tier.ordinal() * 50L,
                    inputs(previousTool.getAmount(1), item(material + " Plate").getAmount(2),
                            item(material + " Rod").getAmount(1)),
                    resultTool, previousTool, previous, tier);
        }
    }

    private void addTool(String id, Machine machine, Progression.Tier tier,
                         long energy, long durationTicks, List<ItemStack> inputs, Tool outputTool,
                         Tool requiredTool, Progression.Tier requiredToolTier, Progression.Tier outputTier) {
        int ticks = Recipe.durationTicks(durationTicks);
        Recipe.Builder builder = Recipe.builder(id).category("Tools")
                .realismTier(RealismTier.forProcess("Tools", id, tier)).machine(machine).tier(tier)
                .energy(Recipe.euPerTick(tier))
                .duration(ticks).parallel(1);
        inputs.forEach(stack -> builder.input(stack.item().getAmount(stack.quantity())));
        builder.output(outputTool.getAmount(1)).toolOutput(outputTool, outputTier);
        if (requiredTool != null) builder.requireTool(requiredTool, requiredToolTier);
        output.accept(builder.build());
    }

    private void add(String id, String category, Machine machine,
                            Progression.Tier tier, long energy, long durationTicks, int parallel,
                            List<ItemStack> inputs, List<ItemStack> outputs) {
        add(id, category, machine, tier, energy, durationTicks, parallel, inputs, outputs, null);
    }

    private void add(String id, String category, Machine machine,
                            Progression.Tier tier, long energy, long durationTicks, int parallel,
                            List<ItemStack> inputs, List<ItemStack> outputs, String unlockKey) {
        int ticks = Recipe.durationTicks(durationTicks);
        Recipe.Builder builder = Recipe.builder(id).category(category)
                .realismTier(RealismTier.forProcess(category, id, tier)).machine(machine).tier(tier)
                .energy(Recipe.euPerTick(tier))
                .duration(ticks).parallel(parallel);
        inputs.forEach(stack -> builder.input(stack.item().getAmount(stack.quantity())));
        outputs.forEach(stack -> builder.output(stack.item().getAmount(stack.quantity())));
        if (unlockKey != null) builder.unlock(unlockKey);
        output.accept(builder.build());
    }
}
