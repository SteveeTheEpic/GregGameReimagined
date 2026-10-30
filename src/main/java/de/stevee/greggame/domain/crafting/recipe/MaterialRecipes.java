package de.stevee.greggame.domain.crafting.recipe;

import de.stevee.greggame.domain.crafting.RecipeCatalog;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.material.Material;
import de.stevee.greggame.domain.material.Materials;
import de.stevee.greggame.domain.progression.Progression;

import java.util.List;
import java.util.Map;

import static de.stevee.greggame.domain.crafting.Recipe.*;
import static de.stevee.greggame.domain.material.Material.FLAGS.*;

public final class MaterialRecipes {
    private static final Map<String, String[]> ALLOY_INPUTS = Map.ofEntries(
            Map.entry("Wrought Iron", new String[]{"Iron Ingot"}),
            Map.entry("Steel", new String[]{"Iron Ingot", "Iron Ingot"}),
            Map.entry("Bronze", new String[]{"Copper Ingot", "Copper Ingot", "Copper Ingot", "Tin Ingot"}),
            Map.entry("Brass", new String[]{"Copper Ingot", "Copper Ingot", "Zinc Ingot"}),
            Map.entry("Electrum", new String[]{"Gold Ingot", "Silver Ingot"}),
            Map.entry("Invar", new String[]{"Iron Ingot", "Nickel Ingot"}),
            Map.entry("Kanthal", new String[]{"Iron Ingot", "Iron Ingot", "Iron Ingot", "Iron Ingot",
                    "Iron Ingot", "Iron Ingot", "Iron Ingot", "Chrome Ingot", "Chrome Ingot",
                    "Aluminium Ingot"}),
            Map.entry("Stainless Steel", new String[]{"Steel Ingot", "Steel Ingot", "Steel Ingot",
                    "Steel Ingot", "Steel Ingot", "Steel Ingot", "Steel Ingot", "Chrome Ingot",
                    "Chrome Ingot", "Nickel Ingot"}),
            Map.entry("Tungstensteel", new String[]{"Tungsten Ingot", "Tungsten Ingot", "Tungsten Ingot",
                    "Tungsten Ingot", "Steel Ingot"}),
            Map.entry("HSS-G", new String[]{"Tungstensteel Ingot", "Tungstensteel Ingot",
                    "Molybdenum Ingot", "Molybdenum Ingot", "Chrome Ingot", "Chrome Ingot",
                    "Vanadium Ingot", "Cobalt Ingot"}),
            Map.entry("Osmiridium", new String[]{"Osmium Ingot", "Iridium Ingot"}),
            Map.entry("Ruridit", new String[]{"Ruthenium Ingot", "Iridium Ingot"}),
            Map.entry("Naquadah Alloy", new String[]{"Enriched Naquadah Ingot",
                    "Tungstensteel Ingot", "Gold Ingot"}),
            Map.entry("Neutronium", new String[]{"Naquadah Alloy Ingot", "Titanium Ingot"}),
            Map.entry("Cosmic Neutronium", new String[]{"Neutronium Ingot", "Osmiridium Ingot"}),
            Map.entry("Infinity", new String[]{"Cosmic Neutronium Ingot",
                    "Naquadah Alloy Ingot", "Naquadria Ingot"}),
            Map.entry("Hypogen", new String[]{"Cosmic Neutronium Ingot", "HSS-G Ingot"}),
            Map.entry("SpaceTime", new String[]{"Hypogen Ingot", "Infinity Ingot"}),
            Map.entry("Transcendent Metal", new String[]{"SpaceTime Ingot", "Hypogen Ingot"}),
            Map.entry("Eternity Alloy", new String[]{"Transcendent Metal Ingot", "Infinity Ingot"}),
            Map.entry("Maximum Alloy", new String[]{"Eternity Alloy Ingot", "SpaceTime Ingot"})
    );
    private static final Map<String, String[]> ALLOY_PROCESS_INPUTS = Map.ofEntries(
            Map.entry("Wrought Iron", new String[]{"Charcoal"}),
            Map.entry("Steel", new String[]{"Charcoal"}));

    private MaterialRecipes() { }

    public static void register() {
        for (Material material : Materials.materialRegistry.all()) {
            registerMaterial(material);
        }
        registerAlloys();
    }

    public static List<String> validateAlloyDefinitions() {
        List<String> errors = new java.util.ArrayList<>();
        for (Material material : Materials.materialRegistry.all()) {
            if (material.category() != Material.Category.ALLOY) continue;
            String[] constituents = ALLOY_INPUTS.get(material.id());
            if (constituents == null || constituents.length == 0) {
                errors.add("Alloy has no declared recipe constituents: " + material.id());
                continue;
            }
            Recipe recipe = RecipeRegistry.get(material.id() + " Alloy Dust");
            Item dust = item(material.id() + " Dust");
            if (recipe == null) {
                errors.add("Alloy has no registered production recipe: " + material.id());
                continue;
            }
            if (!recipe.itemOutputs().containsKey(dust)) {
                errors.add("Alloy constituent recipe does not produce its dust: " + material.id());
            }
            Map<Item, Integer> expected = new java.util.LinkedHashMap<>();
            for (String constituentId : constituents) {
                Item constituent = item(constituentId);
                if (constituent.material() == null) {
                    errors.add("Alloy constituent is not a material form: "
                            + material.id() + " / " + constituentId);
                }
                expected.merge(constituent, 1, Math::addExact);
            }
            Map<Item, Integer> expectedRecipeInputs = new java.util.LinkedHashMap<>(expected);
            for (String processInput : ALLOY_PROCESS_INPUTS.getOrDefault(material.id(), new String[0])) {
                expectedRecipeInputs.merge(item(processInput), 1, Math::addExact);
            }
            expectedRecipeInputs.forEach((item, quantity) -> {
                if (!java.util.Objects.equals(recipe.itemInputs().get(item), quantity)) {
                    errors.add("Alloy recipe constituents do not match declared composition: "
                            + material.id() + " / " + item.id());
                }
            });
            recipe.itemInputs().keySet().stream().filter(input -> !expectedRecipeInputs.containsKey(input))
                    .forEach(input -> errors.add("Alloy recipe has undeclared constituent: "
                            + material.id() + " / " + input.id()));
        }
        for (String alloyId : ALLOY_INPUTS.keySet()) {
            Material material = Materials.materialRegistry.get(alloyId);
            if (material == null || material.category() != Material.Category.ALLOY
                    && material.category() != Material.Category.SPECULATIVE) {
                errors.add("Alloy composition references a non-alloy material: " + alloyId);
            }
        }
        return List.copyOf(errors);
    }

    private static void registerMaterial(Material material) {
        String id = material.id();
        Progression.Tier tier = Progression.getInstance().materialTier(id);
        Progression.Tier processingTier = previousTier(tier);
        Machine station = stationForForms(processingTier);
        if (material.hasFlag(ORE)) {
            Machine oreProcessingStation = tier == Progression.Tier.ULV
                    ? Machines.CRAFTING_TABLE : Machines.MACERATOR;
            if (id.equals("Chrome")) {
                add("Chromium Ore Crushing", "Ore processing", Machines.MACERATOR, Progression.Tier.ULV, 4, 300, 2,
                        inputs(stack(item(id + " Ore"), 1)), outputs(stack(item(id + " Crushed Ore"), 2)));
                add("Chromium Concentration", "Ore processing", Machines.MIXER, Progression.Tier.LV, 16, 600, 2,
                        inputs(stack(item(id + " Crushed Ore"), 2)), outputs(stack(item(id + " Concentrate"), 1)));
                add("Chromium Reduction", "Ore processing", Machines.ALLOY_SMELTER,
                        Progression.Tier.LV, 16, 700, 2,
                        inputs(stack(item(id + " Concentrate"), 1), stack(RecipeCatalog.item("Coke"), 1)),
                        outputs(stack(item(id + " Dust"), 1)));
            } else {
                add(id + " Ore Crushing", "Ore processing", oreProcessingStation, Progression.Tier.ULV,
                        tier == Progression.Tier.ULV ? 0 : 4, 300, 2,
                        inputs(stack(item(id + " Ore"), 1)), outputs(stack(item(id + " Dust"), 2)));
            }
            if (tier.ordinal() <= Progression.Tier.LV.ordinal()) {
                add(id + " Dust Smelting", "Smelting", Machines.FURNACE, Progression.Tier.ULV,
                        tier == Progression.Tier.ULV ? 0 : 8, 500, 2,
                        inputs(stack(item(id + " Dust"), 1)), outputs(stack(item(id + " Ingot"), 1)));
            } else {
                addCoilSmelting(id + " Dust Smelting", tier, 8,
                        inputs(stack(item(id + " Dust"), 1)), outputs(stack(item(id + " Ingot"), 1)));
            }
        }
        if (material.hasFlag(PLATE)) {
            add(id + " Plate Forming", "Metal forming", station, processingTier,
                    earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 4), 450,
                    tier.getMaximumParallel(), inputs(stack(item(id + " Ingot"), 1)),
                    outputs(stack(item(id + " Plate"), 1)));
        }
        if (material.hasFlag(ROD)) {
            add(id + " Rod Turning", "Metal forming", station, processingTier,
                    earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 4), 400,
                    tier.getMaximumParallel(), inputs(stack(item(id + " Ingot"), 1)),
                    outputs(stack(item(id + " Rod"), 2)));
        }
        if (material.hasFlag(GEAR)) {
            add(id + " Gear Cutting", "Precision parts", station, processingTier,
                    earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 3), 550,
                    tier.getMaximumParallel(), inputs(stack(item(id + " Plate"), 4)),
                    outputs(stack(item(id + " Gear"), 1)));
        }
        if (material.hasFlag(BOLT)) {
            add(id + " Bolt Cutting", "Fasteners", station, processingTier,
                    earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 4), 300,
                    tier.getMaximumParallel(), inputs(stack(item(id + " Rod"), 1)),
                    outputs(stack(item(id + " Bolt"), 4)));
        }
        if (material.hasFlag(SCREW)) {
            add(id + " Screw Cutting", "Fasteners", station, processingTier,
                    earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 4), 250,
                    tier.getMaximumParallel(), inputs(stack(item(id + " Bolt"), 1)),
                    outputs(stack(item(id + " Screw"), 2)));
        }
        if (material.hasFlag(ROTOR)) {
            add(id + " Rotor Assembly", "Precision parts", station, processingTier,
                    earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 2), 800,
                    Math.max(1, tier.getMaximumParallel() / 2),
                    inputs(stack(item(id + " Plate"), 4), stack(item(id + " Rod"), 4)),
                    outputs(stack(item(id + " Rotor"), 1)));
        }
        if (material.hasFlag(WIRE)) {
            add(id + " Wire Drawing", "Wire and cable", station, processingTier,
                    earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 3), 450,
                    tier.getMaximumParallel(), inputs(stack(item(id + " Ingot"), 1)),
                    outputs(stack(item(id + " Wire"), 2)));
            add(id + " Fine Wire Drawing", "Wire and cable", station,
                    processingTier, earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 2), 500,
                    tier.getMaximumParallel(), inputs(stack(item(id + " Wire"), 1)),
                    outputs(stack(item(id + " Fine Wire"), 4)));
            add(id + " Foil Rolling", "Wire and cable", station, processingTier,
                    earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 3), 500,
                    tier.getMaximumParallel(), inputs(stack(item(id + " Plate"), 1)),
                    outputs(stack(item(id + " Foil"), 2)));
            add(id + " Cable Insulation", "Wire and cable", station, processingTier,
                    earlyEnergy(tier, station, processingTier.getVoltage().getVoltage() / 2), 400,
                    tier.getMaximumParallel(), inputs(stack(item(id + " Wire"), 1), stack(RecipeCatalog.item("Rubber"), 1)),
                    outputs(stack(item(id + " Cable"), 1)));
        }
    }

    private static void registerAlloys() {
        for (Map.Entry<String, String[]> alloy : ALLOY_INPUTS.entrySet()) {
            Material material = Materials.materialRegistry.get(alloy.getKey());
            if (material == null) throw new IllegalStateException("Missing alloy material " + alloy.getKey());
            Progression.Tier tier = Progression.getInstance().materialTier(alloy.getKey());
            Progression.Tier workTier = tier == Progression.Tier.ULV ? Progression.Tier.ULV : previousTier(tier);
            Machine machine = tier.ordinal() <= Progression.Tier.LV.ordinal()
                    ? Machines.FURNACE : stationForForms(workTier);
            List<Stack> inputs = java.util.Arrays.stream(alloy.getValue())
                    .map(name -> stack(RecipeCatalog.item(name), 1))
                    .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
            for (String processInput : ALLOY_PROCESS_INPUTS.getOrDefault(alloy.getKey(), new String[0])) {
                inputs.add(stack(RecipeCatalog.item(processInput), 1));
            }
            add(alloy.getKey() + " Alloy Dust", "Alloy production", machine, workTier,
                    earlyEnergy(tier, machine, workTier.getVoltage().getVoltage() / 2),
                    600L + tier.ordinal() * 150L, Math.max(1, tier.getMaximumParallel() / 2),
                    inputs, outputs(stack(item(alloy.getKey() + " Dust"), 2)),
                    alloyUnlock(alloy.getKey()));
            if (tier.ordinal() <= Progression.Tier.LV.ordinal()) {
                add(alloy.getKey() + " Alloy Smelting", "Alloy production", Machines.FURNACE,
                        workTier, earlyEnergy(tier, Machines.FURNACE, workTier.getVoltage().getVoltage() / 2),
                        800L + tier.ordinal() * 150L, 1,
                        inputs(stack(item(alloy.getKey() + " Dust"), 2)),
                        outputs(stack(item(alloy.getKey() + " Ingot"), 1)),
                        alloyUnlock(alloy.getKey()));
            } else {
                addCoilSmelting(alloy.getKey() + " Alloy Smelting", tier,
                        workTier.getVoltage().getVoltage() / 2,
                        inputs(stack(item(alloy.getKey() + " Dust"), 2)),
                        outputs(stack(item(alloy.getKey() + " Ingot"), 1)),
                        alloyUnlock(alloy.getKey()));
            }
        }
    }

    private static void addCoilSmelting(String id, Progression.Tier materialTier, long energy,
                                        List<Stack> inputs, List<Stack> outputs) {
        addCoilSmelting(id, materialTier, energy, inputs, outputs, null);
    }

    private static void addCoilSmelting(String id, Progression.Tier materialTier, long energy,
                                        List<Stack> inputs, List<Stack> outputs, String unlockKey) {
        Progression.Tier workTier = previousTier(materialTier);
        int ticks = materialTier == Progression.Tier.UEV ? 2_000 : 500;
        int powerTicks = Recipe.legacyPowerTicks(ticks);
        Recipe.Builder builder = Recipe.builder(id).category("Smelting")
                .realismTier(RealismTier.forProcess("Smelting", id, materialTier))
                .machine(Machines.ELECTRIC_BLAST_FURNACE).tier(workTier)
                .energy(Recipe.euPerTickFromTotalEnergy(Math.max(1, energy), powerTicks))
                .duration(ticks).parallel(2)
                .coilTemperature(HeatingCoil.requiredTemperature(materialTier));
        inputs.forEach(stack -> builder.input(stack.item(), stack.quantity()));
        outputs.forEach(stack -> builder.output(stack.item(), stack.quantity()));
        if (unlockKey != null) builder.unlock(unlockKey);
        RecipeRegistry.register(builder.build());
        RecipeCatalog.record("Smelting");
    }

    private static Progression.Tier previousTier(Progression.Tier tier) {
        int index = tier.ordinal();
        return Progression.Tier.values()[Math.max(0, index - 1)];
    }

    private static Machine stationForForms(Progression.Tier tier) {
        return switch (tier) {
            case ULV -> Machines.CRAFTING_TABLE;
            default -> Progression.getInstance().stationFor(tier);
        };
    }

    private static void add(String id, String category, Machine machine, Progression.Tier tier, long energy,
                            long durationTicks, int parallel, List<Stack> inputs, List<Stack> outputs) {
        add(id, category, machine, tier, energy, durationTicks, parallel, inputs, outputs, null);
    }

    private static void add(String id, String category, Machine machine, Progression.Tier tier, long energy,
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
        RecipeRegistry.register(builder.build());
        RecipeCatalog.record(category);
    }

    private static String alloyUnlock(String id) {
        return switch (id) {
            case "Osmiridium", "Ruridit" -> "chemistry.platinum.intermetallics";
            case "Naquadah Alloy" -> "chemistry.naquadah.enriched";
            case "Infinity" -> "chemistry.naquadah.advanced";
            default -> null;
        };
    }

    private static long earlyEnergy(Progression.Tier materialTier, Machine station, long energy) {
        return materialTier == Progression.Tier.ULV
                && (station == Machines.CRAFTING_TABLE || station == Machines.FURNACE) ? 0 : Math.max(1, energy);
    }

    private static Item item(String name) { return RecipeCatalog.item(name); }
}
