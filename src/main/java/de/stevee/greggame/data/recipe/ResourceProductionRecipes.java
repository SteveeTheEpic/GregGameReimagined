package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import de.stevee.greggame.domain.progression.GeologicalDeposit;

import java.util.function.Consumer;

import static de.stevee.greggame.domain.progression.GeologicalDeposit.*;
import java.util.Locale;

final class ResourceProductionRecipes {
    private ResourceProductionRecipes() {}

    static void generate(Consumer<Recipe> output) {
        for (GeologicalDeposit deposit : GeologicalDeposit.values()) {
            Tier tier = deposit.tier();
            output.accept(Recipe.builder(deposit.surveyRecipe()).category("Prospecting")
                    .machine(Machines.resourceExtractor(tier)).tier(tier)
                    .unlock(Progression.tierKey(tier, "factory"))
                    .duration(120).energy(Recipe.euPerTick(tier)).parallel(1)
                    .input(Items.COBBLESTONE.getAmount(4)).input(Items.COPPER_WIRE.getAmount(1))
                    .output(Items.PROSPECTING_NOTES.getAmount(1)).build());
            var extraction = geologicalSite(deposit);
            deposit.yields().forEach(extraction::output);
            if (deposit.waterPerBatch() > 0) extraction.fluidInput(Fluids.WATER, deposit.waterPerBatch());
            output.accept(extraction.build());
        }
        output.accept(bulkSmelting("Bulk Iron Ore Smelting", Items.IRON_ORE, Items.IRON_INGOT, 100_000));
        output.accept(bulkSmelting("Bulk Copper Ore Smelting", Items.COPPER_ORE, Items.COPPER_INGOT, 25_000));
        var progression = Progression.getInstance();
        for (Tier tier : Tier.values()) {
            if (tier.ordinal() < Tier.EV.ordinal()) continue;
            int step = tier.ordinal() - Tier.EV.ordinal();
            var extractor = Machines.resourceExtractor(tier);
            if (extractor == Machines.EYE_OF_HARMONY) {
                output.accept(stellarSimulation(tier));
            } else if (extractor == Machines.SPACE_ELEVATOR) {
                output.accept(orbitalMining(tier));
            } else {
                output.accept(extraction(tier, deposit(tier), 16 + 8 * step)
                        .output(Items.IRON_ORE.getAmount(24 + 8 * step)).build());
            }
            output.accept(Recipe.builder(tier.getVoltage() + " Industrial Supply Contract")
                    .category("Supply contracts").machine(Machines.TIER_WORKSHOPS.get(tier)).tier(tier)
                    .unlock("industry." + tier.name().toLowerCase(Locale.ROOT) + ".extracted").duration(120 + 10 * step)
                    .energy(Recipe.euPerTick(tier)).parallel(1)
                    .input(progression.casing(tier).getAmount(12 + 4 * step))
                    .input(progression.circuit(tier).getAmount(4 + step))
                    .output(Items.INDUSTRIAL_SHIPMENT.getAmount(1)).build());
        }
        output.accept(stellarProgram(Tier.UMV, "Terrestrial Resource Simulation", "Terrestrial Deposits")
                .output(Items.IRON_ORE.getAmount(500_000)).output(Items.COPPER_ORE.getAmount(125_000))
                .output(Items.TITANIUM_ORE.getAmount(8_000)).output(Items.Coal.getAmount(32_000)).output(Items.Sand.getAmount(16_000)).build());
        output.accept(stellarProgram(Tier.UMV, "Asteroid Resource Simulation", "Asteroid Deposits")
                .output(Items.OSMIUM_ORE.getAmount(8_000)).output(Items.IRIDIUM_ORE.getAmount(6_000))
                .output(Items.PlatinumBearingOre.getAmount(8_000)).output(Items.NAQUADAH_ORE.getAmount(6_000)).build());
        output.accept(stellarProgram(Tier.UXV, "Deep Orbit Resource Simulation", "Deep Orbit Deposits")
                .output(Items.NEUTRONIUM_DUST.getAmount(8_000)).output(Items.INFINITY_DUST.getAmount(6_000))
                .output(Items.TRANSCENDENT_METAL_DUST.getAmount(4_000)).output(Items.HYPOGEN_DUST.getAmount(4_000)).build());
    }

    private static Recipe bulkSmelting(String id, Item ore, Item ingot, int amount) {
        return Recipe.builder(id).category("Bulk metallurgy").machine(Machines.ELECTRIC_BLAST_FURNACE)
                .realismTier(RealismTier.forProcess("Bulk metallurgy", id, Tier.UV))
                .tier(Tier.UV).unlock(Progression.tierKey(Tier.UV, "factory"))
                .energy(Recipe.euPerTick(Tier.UV)).duration(200).parallel(2)
                .coilTemperature(HeatingCoil.CUPRONICKEL.temperature())
                .input(ore.getAmount(amount)).output(ingot.getAmount(amount)).build();
    }

    private static Recipe orbitalMining(Tier tier) {
        int depth = tier.ordinal() - Tier.UV.ordinal();
        var recipe = extraction(tier, deposit(tier), 64 + 32 * depth)
                .displayName(tier.getVoltage() + " Space Elevator • " + orbitalTarget(tier))
                .category("Orbital mining").duration(140 + 30 * depth)
                .fluidInput(Fluids.HYDROGEN_PLASMA, 500L + 250L * depth)
                .output(secondaryDeposit(tier).getAmount(32 + 16 * depth))
                .output(Items.IRON_ORE.getAmount(50_000 * (depth + 1)))
                .output(Items.COPPER_ORE.getAmount(12_500 * (depth + 1)));
        if (tier == Tier.UIV) recipe.output(Items.ORBITAL_SURVEY_DATA.getAmount(2));
        return recipe.build();
    }

    private static Recipe stellarSimulation(Tier tier) {
        int depth = tier.ordinal() - Tier.UMV.ordinal();
        return stellarProgram(tier, tier.getVoltage() + " Resource Extraction", stellarTarget(tier))
                .output(deposit(tier).getAmount(4_000 + 2_000 * depth))
                .output(secondaryDeposit(tier).getAmount(2_000 + 1_000 * depth)).build();
    }

    private static Recipe.Builder stellarProgram(Tier tier, String id, String target) {
        int depth = tier.ordinal() - Tier.UMV.ordinal();
        return Recipe.builder(id).machine(Machines.EYE_OF_HARMONY).tier(tier).resourceExtraction()
                .unlock(Progression.tierKey(tier, "factory")).parallel(1)
                .displayName(tier.getVoltage() + " Eye of Harmony • " + target)
                .category("Stellar simulations").duration(220 + 40 * depth)
                .energy(Recipe.euPerTick(tier))
                .fluidInput(Fluids.HYDROGEN, 4_000L + 2_000L * depth)
                .fluidInput(Fluids.HYDROGEN_PLASMA, 1_000L + 500L * depth);
    }

    private static Recipe.Builder geologicalSite(GeologicalDeposit deposit) {
        Tier tier = deposit.tier();
        return Recipe.builder(deposit.extractionRecipe())
                .category("Geological deposits")
                .machine(Machines.resourceExtractor(tier)).tier(tier)
                .unlock(deposit.unlock()).resourceExtraction()
                .displayName("Extract " + deposit.siteName())
                .duration(deposit.extractionTicks()).energy(Recipe.euPerTick(tier)).parallel(1);
    }

    private static String orbitalTarget(Tier tier) {
        return switch (tier) {
            case UV -> "Metal-rich Asteroids";
            case UHV -> "Neutronium Veins";
            case UEV -> "Infinity Belt";
            case UIV -> "Deep Orbit Survey";
            default -> throw new IllegalArgumentException("No orbit for " + tier);
        };
    }

    private static String stellarTarget(Tier tier) {
        return switch (tier) {
            case UMV -> "SpaceTime Accretion";
            case UXV -> "Stellar Core Collapse";
            case OpV -> "Eternity Singularity";
            case MAX -> "Maximum Density Simulation";
            default -> throw new IllegalArgumentException("No simulation for " + tier);
        };
    }

    private static Item secondaryDeposit(Tier tier) {
        return switch (tier) {
            case UV -> Items.IRIDIUM_ORE;
            case UHV -> Items.OSMIUM_ORE;
            case UEV -> Items.COSMIC_NEUTRONIUM_DUST;
            case UIV -> Items.HYPOGEN_DUST;
            case UMV -> Items.HYPOGEN_DUST;
            case UXV -> Items.MAGMATTER_DUST;
            case OpV -> Items.TRANSCENDENT_METAL_DUST;
            case MAX -> Items.ETERNITY_ALLOY_DUST;
            default -> throw new IllegalArgumentException("No secondary deposit for " + tier);
        };
    }

    private static Recipe.Builder extraction(Tier tier, Item deposit, int amount) {
        return Recipe.builder(tier.getVoltage() + " Resource Extraction")
                .category("Resource extraction").machine(Machines.resourceExtractor(tier)).tier(tier)
                .unlock(Progression.tierKey(tier, "factory")).resourceExtraction()
                .duration(100 + tier.ordinal() * 5).energy(Recipe.euPerTick(tier)).parallel(1)
                .output(deposit.getAmount(amount));
    }

    private static Item deposit(Tier tier) {
        return switch (tier) {
            case EV -> Items.TITANIUM_ORE;
            case IV -> Items.PlatinumBearingOre;
            case LUV -> Items.NAQUADAH_ORE;
            case ZPM -> Items.IRIDIUM_ORE;
            case UV -> Items.OSMIUM_ORE;
            case UHV -> Items.NEUTRONIUM_DUST;
            case UEV -> Items.INFINITY_DUST;
            case UIV -> Items.TRANSCENDENT_METAL_DUST;
            case UMV -> Items.SPACETIME_DUST;
            case UXV -> Items.MHD_STAR_MATTER_DUST;
            case OpV -> Items.ETERNITY_ALLOY_DUST;
            case MAX -> Items.MAXIMUM_ALLOY_DUST;
            default -> throw new IllegalArgumentException("No industrial deposit for " + tier);
        };
    }
}
