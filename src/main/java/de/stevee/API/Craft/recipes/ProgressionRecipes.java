package de.stevee.API.Craft.recipes;

import de.stevee.API.Craft.RecipeCatalog;
import de.stevee.API.Craft.Recipe;
import de.stevee.API.Craft.RecipeRegistry;
import de.stevee.API.Craft.RealismTier;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Items.Item;
import de.stevee.API.Items.Items;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Progression.Progression.Tier;
import de.stevee.API.services.QuestService;

import java.util.ArrayList;
import java.util.List;

import static de.stevee.API.Craft.Recipe.*;

public final class ProgressionRecipes {
    private ProgressionRecipes() { }

    public static void register() {
        registerTierParts();
        registerMachineConstruction();
        registerMachineComponents();
        registerEnergyInfrastructure();
    }

    private static void registerTierParts() {
        List<Progression.Tier> tiers = Progression.getInstance().getTiers();
        for (int i = 0; i < tiers.size(); i++) {
            Progression.Tier tier = tiers.get(i);
            Progression.Tier processingTier = tiers.get(Math.max(0, i - 1));
            Machine station = i <= 1 ? Machines.CRAFTING_TABLE
                    : Progression.getInstance().stationFor(processingTier);
            Item casing = Progression.getInstance().casing(tier);
            Item circuit = Progression.getInstance().circuit(tier);

            List<Stack> casingInputs = new ArrayList<>();
            casingInputs.add(stack(RecipeCatalog.item(tier.getCasingMaterial() + " Ingot"), i == 0 ? 4 : 2));
            if (i == 0) {
                casingInputs.add(stack(RecipeCatalog.item("Iron Bolt"), 4));
            } else {
                casingInputs.add(stack(Progression.getInstance().casing(tiers.get(i - 1)), 1));
                casingInputs.add(stack(Progression.getInstance().circuit(tiers.get(i - 1)), 1));
            }
            add("%s Casing".formatted(tier.name()), "Tier progression / casings", station, processingTier,
                    energyCost(station, processingTier, tier.getVoltage().getVoltage() / 4),
                    600L + i * 100L, Math.max(1, tier.getMaximumParallel() / 4),
                    casingInputs, outputs(stack(casing, 1)), Progression.tierKey(tier, "parts"));

            List<Stack> circuitInputs = new ArrayList<>();
            if (i == 0) {
                circuitInputs.add(stack(RecipeCatalog.item("Copper Wire"), 2));
                circuitInputs.add(stack(RecipeCatalog.item("Iron Plate"), 1));
                circuitInputs.add(stack(Items.Redstone, 1));
            } else {
                circuitInputs.add(stack(Progression.getInstance().circuit(tiers.get(i - 1)), 1));
                circuitInputs.add(stack(Progression.getInstance().casing(tiers.get(i - 1)), 1));
                circuitInputs.add(stack(RecipeCatalog.item(tier.getCasingMaterial() + " Plate"), 1));
                circuitInputs.add(stack(RecipeCatalog.item("Copper Wire"), 2));
                circuitInputs.add(stack(Items.Redstone, 2 + i));
                circuitInputs.add(stack(i < 4 ? Items.BasicComponent : Items.AdvancedComponent, 1));
            }
            add("%s Circuit".formatted(tier.getCircuitFamily()), "Tier progression / circuits",
                    i <= 1 ? Machines.CRAFTING_TABLE : station, processingTier,
                    energyCost(i <= 1 ? Machines.CRAFTING_TABLE : station, processingTier,
                            tier.getVoltage().getVoltage() / 4), 700L + i * 150L,
                    Math.max(1, tier.getMaximumParallel() / 4), circuitInputs, outputs(stack(circuit, 1)),
                    Progression.tierKey(tier, "parts"));
        }

        Machine maxCasingStation = Progression.getInstance().stationFor(Progression.Tier.OpV);
        add("Maximum Alloy Casing", "Tier progression / casings", maxCasingStation, Progression.Tier.OpV,
                energyCost(maxCasingStation, Progression.Tier.OpV,
                        Progression.Tier.OpV.getVoltage().getVoltage() / 4),
                2_200, 1, inputs(stack(RecipeCatalog.item("Maximum Alloy Ingot"), 2),
                        stack(Progression.getInstance().casing(Progression.Tier.MAX), 1),
                        stack(Progression.getInstance().circuit(Progression.Tier.MAX), 1)),
                outputs(stack(Items.MAX_CASING, 1)),
                Progression.tierKey(Progression.Tier.MAX, "parts"));
    }

    private static void registerMachineConstruction() {
        add("Macerator", "Starter machinery", Machines.CRAFTING_TABLE, Progression.Tier.ULV,
                0, 800, 1, inputs(stack(RecipeCatalog.item("Iron Plate"), 4),
                        stack(RecipeCatalog.item("Iron Rod"), 2),
                        stack(RecipeCatalog.item("Copper Wire"), 2), stack(Items.Motor, 1)),
                outputs(stack(Machines.MACERATOR, 1)));
        add(Machines.BOILER.getName(), "Starter machinery", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 900, 1,
                inputs(stack(RecipeCatalog.item("Iron Plate"), 4),
                        stack(RecipeCatalog.item("Copper Wire"), 2), stack(Items.Motor, 1)),
                outputs(stack(Machines.BOILER, 1)));
        for (Machine machine : Machines.machines) {
            if (machine == Machines.NONE || machine == Machines.CRAFTING_TABLE || machine == Machines.FURNACE
                    || machine == Machines.TEST_MACHINE || machine == Machines.MACERATOR || machine == Machines.BOILER
                    || machine.isGenerator() || machine.isEnergyStorage()) continue;
            Progression.Tier tier = Progression.getInstance().tierForVoltage(machine.getVoltageTier().ordinal());
            int index = tier.ordinal();
            if (machine == Machines.ELECTRIC_BLAST_FURNACE) {
                add(machine.getName(), "Machine construction", Machines.BENDER, Tier.LV,
                        energyCost(Machines.BENDER, Tier.LV, Tier.LV.getVoltage().getVoltage() / 2),
                        1_600, 1,
                        inputs(stack(Progression.getInstance().casing(Tier.ULV), 8),
                                stack(Progression.getInstance().circuit(Tier.LV), 1),
                                stack(Items.Motor, 2), stack(Items.MachineHull, 1)),
                        outputs(stack(machine, 1)), Progression.tierKey(Tier.MV, "machines"));
                continue;
            }
            Progression.Tier workTier = index == 0 ? Progression.Tier.ULV
                    : Progression.getInstance().getTiers().get(index - 1);
            Machine workStation = index <= 1 ? Machines.CRAFTING_TABLE
                    : Progression.getInstance().stationFor(workTier);
            Item casing = Progression.getInstance().casing(tier);
            Item circuit = Progression.getInstance().circuit(tier);

            List<Stack> inputs = new ArrayList<>();
            inputs.add(stack(casing, machine == Machines.ELECTRIC_BLAST_FURNACE
                    ? 8 : machine.isMultiblock() ? 4 : 2));
            inputs.add(stack(circuit, 1));
            inputs.add(stack(Items.Motor, index == 0 ? 1 : 2 + index / 3));
            if (index >= 2) inputs.add(stack(Items.MachineHull, 1));
            if (index > 1) inputs.add(stack(Progression.getInstance().circuit(workTier), 1));
            if (machine.isMultiblock()) inputs.add(stack(RecipeCatalog.item("Steel Rotor"), 2));
            add(machine.getName(), "Machine construction", workStation, workTier,
                    energyCost(workStation, workTier, Math.max(1, workTier.getVoltage().getVoltage() / 2)),
                    1_000L + index * 300L, 1, inputs, outputs(stack(machine, 1)),
                    Progression.tierKey(tier, "machines"));
        }
    }

    private static void registerMachineComponents() {
        RecipeRegistry.register(Recipe.builder("Primitive Motor")
                .displayName(Items.Motor.displayName())
                .category("Components").realismTier(RealismTier.TIER_1)
                .machine(Machines.CRAFTING_TABLE).tier(Progression.Tier.ULV)
                .energy(0).duration(250).parallel(2)
                .input(RecipeCatalog.item("Copper Wire"), 2)
                .input(RecipeCatalog.item("Iron Rotor"), 1)
                .input(RecipeCatalog.item("Iron Plate"), 1)
                .input(RecipeCatalog.item("Iron Bolt"), 2)
                .output(Items.Motor, 1).build());
        RecipeCatalog.record("Components");
        add("Basic Piston", "Components", Machines.CRAFTING_TABLE, Progression.Tier.ULV, 0, 250, 2,
                inputs(stack(RecipeCatalog.item("Iron Plate"), 2), stack(Items.Stick, 2), stack(Items.Cobblestone, 1)),
                outputs(stack(Items.Piston, 1)));
    }

    private static void registerEnergyInfrastructure() {
        List<Progression.Tier> tiers = Progression.getInstance().getTiers();
        for (int i = 0; i < tiers.size(); i++) {
            Progression.Tier tier = tiers.get(i);
            Progression.Tier workTier = i == 0 ? Progression.Tier.ULV : tiers.get(i - 1);
            Machine station = i == 0 ? Machines.CRAFTING_TABLE : Progression.getInstance().stationFor(workTier);
            Machine generator = Machines.GENERATORS.get(tier);
            Machine storage = Machines.ENERGY_STORAGE.get(tier);
            List<Stack> generatorInputs;
            List<Stack> storageInputs;
            if (i == 0) {
                generatorInputs = inputs(stack(RecipeCatalog.item("Iron Plate"), 2),
                        stack(RecipeCatalog.item("Copper Wire"), 4), stack(RecipeCatalog.item("Iron Bolt"), 2));
                storageInputs = inputs(stack(RecipeCatalog.item("Iron Plate"), 4),
                        stack(RecipeCatalog.item("Copper Wire"), 4), stack(Items.Glass, 2));
            } else {
                Progression.Tier previousTier = tiers.get(i - 1);
                generatorInputs = inputs(stack(Machines.GENERATORS.get(previousTier), 1),
                        stack(Progression.getInstance().casing(tier), 1),
                        stack(Progression.getInstance().circuit(tier), 1), stack(Items.Motor, 1));
                storageInputs = inputs(stack(Machines.ENERGY_STORAGE.get(previousTier), 1),
                        stack(Progression.getInstance().casing(tier), 1),
                        stack(Progression.getInstance().circuit(tier), 1),
                        stack(RecipeCatalog.item("Copper Wire"), 2));
            }
            long max = Math.max(1, workTier.getVoltage().getVoltage() / 4);
            add(generator.getName(), "Power generation", station, workTier,
                    i == 0 ? 0 : max,
                    800L + i * 100L, 1, generatorInputs, outputs(stack(generator, 1)),
                    i == 0 ? null : Progression.tierKey(tier, "power"));
            add(storage.getName(), "Energy storage", station, workTier,
                    i == 0 ? 0 : max,
                    700L + i * 100L, 1, storageInputs, outputs(stack(storage, 1)),
                    Progression.tierKey(tier, "power"));
        }
        registerOptionalGeneratorConstruction();
        registerLargeGeneratorConstruction();
    }

    private static void registerOptionalGeneratorConstruction() {
        Progression.Tier tier = Progression.Tier.ZPM;
        Progression.Tier workTier = Progression.Tier.LUV;
        Machine station = Progression.getInstance().stationFor(workTier);
        add(Machines.NAQUADAH_FUEL_REACTOR.getName(), "Generator construction", station, workTier,
                energyCost(station, workTier, workTier.getVoltage().getVoltage() / 2),
                2_500, 1, inputs(stack(Progression.getInstance().casing(tier), 2),
                        stack(Progression.getInstance().circuit(tier), 1),
                        stack(Items.MachineHull, 1), stack(Items.Motor, 4),
                        stack(RecipeCatalog.item("Naquadah Alloy Plate"), 4)),
                outputs(stack(Machines.NAQUADAH_FUEL_REACTOR, 1)),
                Progression.tierKey(tier, "machines"));
    }

    private static void registerLargeGeneratorConstruction() {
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
                            == de.stevee.API.Machine.MachineVariant.SINGLE_BLOCK)
                    .filter(candidate -> candidate.getFamily().equals(generator.getFamily()))
                    .findFirst().orElseThrow();
            List<Stack> parts = inputs(stack(singleBlock, 1),
                    stack(Progression.getInstance().casing(tier), 4),
                    stack(Progression.getInstance().circuit(tier), 1));
            add(generator.id(), "Generator construction", station, workTier,
                    energyCost(station, workTier, workTier.getVoltage().getVoltage() / 2),
                    1_500L + tier.ordinal() * 300L, 1, parts, outputs(stack(generator, 1)),
                    Progression.tierKey(tier, "machines"));
        }
    }

    private static Recipe add(String id, String category, Machine machine, Progression.Tier tier, long energy,
                             long durationTicks, int parallel, List<Stack> inputs, List<Stack> outputs) {
        return add(id, category, machine, tier, energy, durationTicks, parallel, inputs, outputs, null);
    }

    private static Recipe add(String id, String category, Machine machine, Progression.Tier tier, long energy,
                             long durationTicks, int parallel, List<Stack> inputs, List<Stack> outputs,
                             String unlockKey) {
        int ticks = Recipe.durationTicks(durationTicks);
        Recipe.Builder builder = Recipe.builder(id).category(category)
                .realismTier(RealismTier.forProcess(category, id, tier)).machine(machine).tier(tier)
                .energy(Recipe.euPerTickFromTotalEnergy(Math.max(0, energy),
                        Recipe.legacyPowerTicks(durationTicks)))
                .duration(ticks).parallel(parallel);
        inputs.forEach(stack -> builder.input(stack.item(), stack.quantity()));
        outputs.forEach(stack -> builder.output(stack.item(), stack.quantity()));
        if (unlockKey != null) builder.unlock(unlockKey);
        Recipe craft = RecipeRegistry.register(builder.build());
        RecipeCatalog.record(category);
        return craft;
    }

    private static long energyCost(Machine machine, Progression.Tier tier, long energy) {
        return tier == Progression.Tier.ULV
                && (machine == Machines.CRAFTING_TABLE || machine == Machines.FURNACE) ? 0 : Math.max(1, energy);
    }
}
