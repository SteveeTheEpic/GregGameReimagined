package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.RecipeCatalog;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemStack;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static de.stevee.greggame.domain.crafting.Recipe.*;

final class ProgressionRecipes {
    private final Consumer<Recipe> output;

    ProgressionRecipes(Consumer<Recipe> output) {
        this.output = output;
    }

    void generate() {
        registerTierParts();
        registerMachineConstruction();
        registerMachineComponents();
        registerEnergyInfrastructure();
    }

    private void registerTierParts() {
        List<Progression.Tier> tiers = Progression.getInstance().getTiers();
        for (int i = 0; i < tiers.size(); i++) {
            Progression.Tier tier = tiers.get(i);
            Progression.Tier processingTier = tiers.get(Math.max(0, i - 1));
            Machine station = i <= 1 ? Machines.CRAFTING_TABLE
                    : Progression.getInstance().stationFor(processingTier);
            Item casing = Progression.getInstance().casing(tier);
            Item circuit = Progression.getInstance().circuit(tier);

            List<ItemStack> casingInputs = new ArrayList<>();
            casingInputs.add(RecipeCatalog.item(tier.getCasingMaterial() + " Plate").getAmount(i == 0 ? 4 : 2));
            if (tier == Tier.UXV) casingInputs.add(Items.MAGMATTER_PLATE.getAmount(2));
            if (i == 0) {
                casingInputs.add(RecipeCatalog.item("Iron Bolt").getAmount(4));
            } else {
                casingInputs.add(Progression.getInstance().casing(tiers.get(i - 1)).getAmount(1));
                casingInputs.add(Progression.getInstance().circuit(tiers.get(i - 1)).getAmount(1));
            }
            add("%s Casing".formatted(tier.name()), "Tier progression / casings", station, processingTier,
                    Recipe.euPerTick(processingTier),
                    600L + i * 100L, Math.max(1, tier.getMaximumParallel() / 4),
                    casingInputs, outputs(casing.getAmount(1)), Progression.tierKey(tier, "parts"));

            List<ItemStack> circuitInputs = new ArrayList<>();
            if (i == 0) {
                circuitInputs.add(RecipeCatalog.item("Copper Wire").getAmount(2));
                circuitInputs.add(RecipeCatalog.item("Iron Plate").getAmount(1));
                circuitInputs.add(Items.Redstone.getAmount(1));
            } else {
                circuitInputs.add(Progression.getInstance().circuit(tiers.get(i - 1)).getAmount(1));
                circuitInputs.add(Progression.getInstance().casing(tiers.get(i - 1)).getAmount(1));
                circuitInputs.add(RecipeCatalog.item(tier.getCasingMaterial() + " Plate").getAmount(1));
                circuitInputs.add((i == 1 ? Items.COPPER_CABLE : Items.COPPER_WIRE).getAmount(2));
                circuitInputs.add(Items.Redstone.getAmount(2 + i));
                circuitInputs.add((i < 4 ? Items.BasicComponent : NaniteRecipes.circuitComponent(tier)).getAmount(1));
            }
            add("%s Circuit".formatted(tier.getCircuitFamily()), "Tier progression / circuits",
                    i <= 1 ? Machines.CRAFTING_TABLE : station, processingTier,
                    Recipe.euPerTick(processingTier), 700L + i * 150L,
                    Math.max(1, tier.getMaximumParallel() / 4), circuitInputs, outputs(circuit.getAmount(1)),
                    Progression.tierKey(tier, "parts"));
        }

        Machine maxCasingStation = Progression.getInstance().stationFor(Progression.Tier.OpV);
        add("Maximum Alloy Casing", "Tier progression / casings", maxCasingStation, Progression.Tier.OpV,
                Recipe.euPerTick(Progression.Tier.OpV),
                2_200, 1, inputs(RecipeCatalog.item("Maximum Alloy Ingot").getAmount(2),
                        Progression.getInstance().casing(Progression.Tier.MAX).getAmount(1),
                        Progression.getInstance().circuit(Progression.Tier.MAX).getAmount(1)),
                outputs(Items.MAX_CASING.getAmount(1)),
                Progression.tierKey(Progression.Tier.MAX, "parts"));
    }

    private void registerMachineConstruction() {
        add("Macerator", "Starter machinery", Machines.CRAFTING_TABLE, Progression.Tier.ULV,
                0, 800, 1, inputs(RecipeCatalog.item("Iron Plate").getAmount(4),
                        RecipeCatalog.item("Iron Rod").getAmount(2),
                        RecipeCatalog.item("Copper Wire").getAmount(2), Items.Motor.getAmount(1)),
                outputs(Machines.MACERATOR.getAmount(1)));
        add(Machines.BOILER.getName(), "Starter machinery", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 300, 1,
                inputs(Items.BRONZE_PLATE.getAmount(3), Items.Cobblestone.getAmount(4)),
                outputs(Machines.BOILER.getAmount(1)));
        add(Machines.STEAM_WORKSHOP.getName(), "Steam workshop", Machines.CRAFTING_TABLE,
                Tier.ULV, 0, 260, 1,
                inputs(Items.BRONZE_PLATE.getAmount(3), Items.IRON_ROD.getAmount(2), Items.Cobblestone.getAmount(2)),
                outputs(Machines.STEAM_WORKSHOP.getAmount(1)));
        for (Machine machine : Machines.machines) {
            if (machine == Machines.NONE || machine == Machines.CRAFTING_TABLE || machine == Machines.FURNACE
                    || machine == Machines.TEST_MACHINE || machine == Machines.MACERATOR || machine == Machines.BOILER
                    || machine == Machines.STEAM_WORKSHOP
                    || machine == Machines.NANOCHIP_ASSEMBLY_COMPLEX || machine == Machines.STARGATE
                    || machine == Machines.NANO_FORGE || machine == Machines.BLACK_HOLE_COMPRESSOR
                    || machine.isGenerator() || machine.isEnergyStorage()) continue;
            Progression.Tier tier = Progression.getInstance().tierForVoltage(machine.getVoltageTier().ordinal());
            int index = tier.ordinal();
            if (machine == Machines.ELECTRIC_BLAST_FURNACE) {
                // Assemble this in the ULV age from primitive parts so the later
                // steel-line upgrade does not depend on an LV machine.
                add(machine.getName(), "Machine construction", Machines.CRAFTING_TABLE, Tier.ULV,
                        0,
                        1_600, 1,
                        inputs(Progression.getInstance().casing(Tier.ULV).getAmount(8),
                                Progression.getInstance().circuit(Tier.ULV).getAmount(2),
                                Items.Motor.getAmount(2), RecipeCatalog.item("Iron Plate").getAmount(4),
                                Items.COPPER_CABLE.getAmount(2)),
                        outputs(machine.getAmount(1)));
                continue;
            }
            Progression.Tier workTier = index == 0 ? Progression.Tier.ULV
                    : Progression.getInstance().getTiers().get(index - 1);
            Machine workStation = index <= 1 ? Machines.CRAFTING_TABLE
                    : Progression.getInstance().stationFor(workTier);
            Item casing = Progression.getInstance().casing(tier);
            Item circuit = Progression.getInstance().circuit(tier);

            List<ItemStack> inputs = new ArrayList<>();
            int casingCount = machine.isMultiblock()
                    ? Math.max(8, machine.getAssembly().getDefinition().requiredCasingCount()) : 2;
            int megastructureScale = machine.isMultiblock() ? Math.max(0, index - Tier.UV.ordinal() + 1) : 0;
            inputs.add(casing.getAmount(casingCount + 4 * megastructureScale));
            inputs.add(circuit.getAmount(1 + megastructureScale));
            if (machine == Machines.EYE_OF_HARMONY) inputs.add(Items.ORBITAL_SURVEY_DATA.getAmount(4));
            inputs.add(Items.Motor.getAmount(index == 0 ? 1 : 2 + index / 3));
            if (index >= 2) inputs.add(Items.MachineHull.getAmount(1));
            if (index > 1) inputs.add(Progression.getInstance().circuit(workTier).getAmount(1));
            if (machine.isMultiblock()) inputs.add(RecipeCatalog.item("Steel Rotor").getAmount(2));
            add(machine.getName(), "Machine construction", workStation, workTier,
                    Recipe.euPerTick(workTier),
                    1_000L + index * 300L, 1, inputs, outputs(machine.getAmount(1)),
                    Progression.tierKey(tier, "machines"));
        }
    }

    private void registerMachineComponents() {
        add("Workshop Copper Cable", "Components", Machines.CRAFTING_TABLE, Tier.ULV, 0, 100, 2,
                inputs(Items.COPPER_WIRE.getAmount(2), Items.RubberSheet.getAmount(1)),
                outputs(Items.COPPER_CABLE.getAmount(2)), "energy.grid");
        output.accept(Recipe.builder("Primitive Motor")
                .displayName(Items.Motor.displayName())
                .category("Components").realismTier(RealismTier.TIER_1)
                .machine(Machines.CRAFTING_TABLE).tier(Progression.Tier.ULV)
                .energy(Recipe.euPerTick(Progression.Tier.ULV)).duration(250).parallel(2)
                .input(RecipeCatalog.item("Copper Wire").getAmount(2))
                .input(RecipeCatalog.item("Iron Rotor").getAmount(1))
                .input(RecipeCatalog.item("Iron Plate").getAmount(1))
                .input(RecipeCatalog.item("Iron Bolt").getAmount(2))
                .output(Items.Motor.getAmount(1)).build());
        add("Basic Piston", "Components", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 0, 250, 2,
                inputs(RecipeCatalog.item("Iron Plate").getAmount(2), Items.Stick.getAmount(2), Items.Cobblestone.getAmount(1)),
                outputs(Items.Piston.getAmount(1)));
    }

    private void registerEnergyInfrastructure() {
        List<Progression.Tier> tiers = Progression.getInstance().getTiers();
        for (int i = 0; i < tiers.size(); i++) {
            Progression.Tier tier = tiers.get(i);
            Progression.Tier workTier = i == 0 ? Progression.Tier.ULV : tiers.get(i - 1);
            Machine station = i == 0 ? Machines.CRAFTING_TABLE : Progression.getInstance().stationFor(workTier);
            Machine generator = Machines.GENERATORS.get(tier);
            Machine storage = Machines.ENERGY_STORAGE.get(tier);
            List<ItemStack> generatorInputs;
            List<ItemStack> storageInputs;
            if (i == 0) {
                generatorInputs = inputs(RecipeCatalog.item("Iron Plate").getAmount(2),
                        RecipeCatalog.item("Copper Wire").getAmount(4), Items.STEAM_TURBINE_ROTOR.getAmount(1));
                storageInputs = inputs(RecipeCatalog.item("Iron Plate").getAmount(4),
                        RecipeCatalog.item("Copper Wire").getAmount(4), Items.Glass.getAmount(2));
            } else {
                Progression.Tier previousTier = tiers.get(i - 1);
                generatorInputs = inputs(Machines.GENERATORS.get(previousTier).getAmount(1),
                        Progression.getInstance().casing(tier).getAmount(1),
                        Progression.getInstance().circuit(tier).getAmount(1), Items.Motor.getAmount(1));
                storageInputs = inputs(Machines.ENERGY_STORAGE.get(previousTier).getAmount(1),
                        Progression.getInstance().casing(tier).getAmount(1),
                        Progression.getInstance().circuit(tier).getAmount(1),
                        RecipeCatalog.item("Copper Wire").getAmount(2));
            }
            long max = Math.max(1, workTier.getVoltage().getVoltage() / 4);
            add(generator.getName(), "Power generation", station, workTier,
                    i == 0 ? 0 : max,
                    800L + i * 100L, 1, generatorInputs, outputs(generator.getAmount(1)),
                    i == 0 ? null : Progression.tierKey(tier, "power"));
            add(storage.getName(), "Energy storage", station, workTier,
                    i == 0 ? 0 : max,
                    700L + i * 100L, 1, storageInputs, outputs(storage.getAmount(1)),
                    Progression.tierKey(tier, "power"));
        }
        registerOptionalGeneratorConstruction();
        registerLargeGeneratorConstruction();
    }

    private void registerOptionalGeneratorConstruction() {
        Progression.Tier tier = Progression.Tier.ZPM;
        Progression.Tier workTier = Progression.Tier.LUV;
        Machine station = Progression.getInstance().stationFor(workTier);
        add(Machines.NAQUADAH_FUEL_REACTOR.getName(), "Generator construction", station, workTier,
                Recipe.euPerTick(workTier),
                2_500, 1, inputs(Progression.getInstance().casing(tier).getAmount(2),
                        Progression.getInstance().circuit(tier).getAmount(1),
                        Items.MachineHull.getAmount(1), Items.Motor.getAmount(4),
                        RecipeCatalog.item("Naquadah Plate").getAmount(4)),
                outputs(Machines.NAQUADAH_FUEL_REACTOR.getAmount(1)),
                Progression.tierKey(tier, "machines"));
    }

    private void registerLargeGeneratorConstruction() {
        for (Machine generator : Machines.LARGE_GENERATORS) {
            Progression.Tier tier = Progression.getInstance()
                    .tierForVoltage(generator.getVoltageTier().ordinal());
            Progression.Tier workTier = tier.ordinal() == 0
                    ? tier : Progression.Tier.values()[tier.ordinal() - 1];
            Machine station = workTier == Progression.Tier.ULV
                    ? Machines.CRAFTING_TABLE : Progression.getInstance().stationFor(workTier);
            Machine singleBlock = Machines.machines.stream()
                    .filter(Machine::isGenerator)
                    .filter(candidate -> candidate.getVariant()
                            == de.stevee.greggame.domain.machine.MachineVariant.SINGLE_BLOCK)
                    .filter(candidate -> candidate.getFamily().equals(generator.getFamily()))
                    .findFirst().orElseThrow();
            List<ItemStack> parts = inputs(singleBlock.getAmount(1),
                    Progression.getInstance().casing(tier).getAmount(4),
                    Progression.getInstance().circuit(tier).getAmount(1));
            add(generator.id(), "Generator construction", station, workTier,
                    Recipe.euPerTick(workTier),
                    1_500L + tier.ordinal() * 300L, 1, parts, outputs(generator.getAmount(1)),
                    Progression.tierKey(tier, "machines"));
        }
    }

    private void add(String id, String category, Machine machine, Tier tier, long energy,
                            long durationTicks, int parallel, List<ItemStack> inputs, List<ItemStack> outputs) {
        add(id, category, machine, tier, energy, durationTicks, parallel, inputs, outputs, null);
    }

    private void add(String id, String category, Machine machine, Tier tier, long energy,
                            long durationTicks, int parallel, List<ItemStack> inputs, List<ItemStack> outputs,
                            String unlockKey) {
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
