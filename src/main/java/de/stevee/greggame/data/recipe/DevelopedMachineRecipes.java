package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.function.Consumer;

import static de.stevee.greggame.domain.item.Items.*;

final class DevelopedMachineRecipes {
    private DevelopedMachineRecipes() { }

    static void generate(Consumer<Recipe> output) {
        output.accept(program("Carbon Nanite Replication", Machines.NANO_FORGE, Tier.UEV, 110)
                .input(CARBON_NANITES.getAmount(4)).input(Coal.getAmount(128)).input(SiliconWafer.getAmount(24))
                .fluidInput(Fluids.UU_MATTER, 8_000).output(CARBON_NANITES.getAmount(192)).build());
        output.accept(program("Iron-Copper Swarm Annealing", Machines.NANO_FORGE, Tier.UEV, 110)
                .input(CARBON_NANITES.getAmount(4)).input(IRON_PLATE.getAmount(48)).input(COPPER_FINE_WIRE.getAmount(96))
                .fluidInput(Fluids.UU_MATTER, 6_000).output(IRON_COPPER_FABRICATOR_NANITES.getAmount(32)).build());
        output.accept(program("Orbital Iron-Copper Cargo", Machines.SPACE_ELEVATOR, Tier.UHV, 200)
                .resourceExtraction().fluidInput(Fluids.HYDROGEN_PLASMA, 3_000)
                .output(IRON_ORE.getAmount(400_000)).output(COPPER_ORE.getAmount(100_000)).build());
        output.accept(program("Stellar Alloy Survey", Machines.EYE_OF_HARMONY, Tier.UXV, 300)
                .resourceExtraction().fluidInput(Fluids.HYDROGEN, 8_000).fluidInput(Fluids.HYDROGEN_PLASMA, 2_000)
                .output(SPACETIME_DUST.getAmount(24_000)).output(MAGMATTER_DUST.getAmount(16_000)).build());
        output.accept(program("Quantum Aluminium Recovery", Machines.QUANTUM_FORCE_TRANSFORMER, Tier.UHV, 180)
                .input(ALUMINIUM_ORE.getAmount(16_384)).fluidInput(Fluids.HYDROGEN_PLASMA, 4_000)
                .output(ALUMINIUM_INGOT.getAmount(16_384)).build());
        output.accept(program("Mega Blast Tungstensteel Refining", Machines.MEGA_BLAST_FURNACE, Tier.ZPM, 210)
                .coilTemperature(HeatingCoil.RTM_ALLOY.temperature())
                .input(TUNGSTEN_INGOT.getAmount(3_200)).input(STEEL_INGOT.getAmount(800)).output(TUNGSTENSTEEL_INGOT.getAmount(800)).build());
        output.accept(program("Godforge High-Density Ionization", Machines.GODFORGE, Tier.MAX, 440)
                .unlock("stargate.thermal").coilTemperature(HeatingCoil.TRITANIUM.temperature())
                .fluidInput(Fluids.HYDROGEN, 210_000).fluidOutput(Fluids.HYDROGEN_PLASMA, 190_000).build());
        output.accept(program("Precision Wafer Lithography Run", Machines.PRECISE_ASSEMBLER, Tier.MAX, 420)
                .unlock("stargate.quantum").input(PurifiedSilicon.getAmount(200_000_000)).fluidInput(Fluids.WATER, 100_000)
                .output(SiliconWafer.getAmount(200_000_000)).build());
        output.accept(program("Foundry Singularity Series", Machines.BLACK_HOLE_COMPRESSOR, Tier.MAX, 330)
                .unlock("stargate.quantum").fluidInput(Fluids.STABILIZED_PLASMA, 2_000)
                .input(IRON_INGOT.getAmount(4 * FoundryRecipes.STOCK_PER_SINGULARITY * Tier.IRON_INGOTS_PER_FOUNDRY_STOCK))
                .input(COPPER_INGOT.getAmount(4 * FoundryRecipes.STOCK_PER_SINGULARITY * Tier.COPPER_INGOTS_PER_FOUNDRY_STOCK))
                .output(FOUNDRY_SINGULARITY.getAmount(4)).build());
    }

    private static Recipe.Builder program(String id, Machine machine, Tier tier, int duration) {
        return Recipe.builder(id).category("Tier II production programs").realismTier(RealismTier.TIER_5)
                .machine(machine).tier(tier).developmentTier(2).unlock(Progression.tierKey(tier, "factory"))
                .energy(Recipe.euPerTick(tier)).duration(duration).parallel(1);
    }
}
