package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.List;
import java.util.function.Consumer;

import static de.stevee.greggame.domain.item.Items.*;

final class StargateRecipes {
    private static final int LOT = 100_000_000;
    private static final String SURVEY = "progression.endgame";
    private static final String THERMAL = "stargate.thermal";
    private static final String QUANTUM = "stargate.quantum";
    private static final String FABRICATION = "stargate.fabrication";
    private static final List<Component> COMPONENTS = List.of(
            new Component(STARGATE_RING_SEGMENT, List.of(
                    new CompressedStock(ETERNITY_ALLOY_PLATE, ETERNITY_PLATE_SINGULARITY, 12),
                    new CompressedStock(TITANIUM_PLATE, TITANIUM_PLATE_SINGULARITY, 9),
                    new CompressedStock(STEEL_PLATE, STEEL_PLATE_SINGULARITY, 9))),
            new Component(STARGATE_CHEVRON_ARRAY, List.of(
                    new CompressedStock(NAQUADAH_ALLOY_PLATE, NAQUADAH_ALLOY_PLATE_SINGULARITY, 11),
                    new CompressedStock(MHD_STAR_MATTER_PLATE, MHD_STAR_MATTER_PLATE_SINGULARITY, 10),
                    new CompressedStock(COPPER_INGOT, COPPER_INGOT_SINGULARITY, 9))),
            new Component(STARGATE_HORIZON_LENS, List.of(
                    new CompressedStock(SPACETIME_PLATE, SPACETIME_PLATE_SINGULARITY, 11),
                    new CompressedStock(TRANSCENDENT_METAL_PLATE, TRANSCENDENT_METAL_PLATE_SINGULARITY, 10),
                    new CompressedStock(INFINITY_PLATE, INFINITY_PLATE_SINGULARITY, 9))),
            new Component(STARGATE_WORMHOLE_CORE, List.of(
                    new CompressedStock(MAXIMUM_ALLOY_PLATE, MAXIMUM_ALLOY_PLATE_SINGULARITY, 12),
                    new CompressedStock(HYPOGEN_PLATE, HYPOGEN_PLATE_SINGULARITY, 10),
                    new CompressedStock(COMPRESSED_NEUTRONIUM_LATTICE, NEUTRONIUM_LATTICE_SINGULARITY, 8))),
            new Component(STARGATE_ADDRESS_MATRIX, List.of(
                    new CompressedStock(SiliconWafer, SILICON_WAFER_SINGULARITY, 10),
                    new CompressedStock(COPPER_FINE_WIRE, COPPER_WIRE_SINGULARITY, 10),
                    new CompressedStock(MAGMATTER_PLATE, MAGMATTER_PLATE_SINGULARITY, 10))));

    private StargateRecipes() { }

    static void generate(Consumer<Recipe> output) {
        output.accept(powered("Stellar Hydrogen Separation", "Stellar feedstocks",
                        Machines.TRANSCENDENT_PLASMA_MIXER, SURVEY, 360)
                .fluidInput(Fluids.WATER, 240_000).fluidOutput(Fluids.HYDROGEN, 160_000).build());
        output.accept(powered("Stellar Nitrogen Separation", "Stellar feedstocks",
                        Machines.TRANSCENDENT_PLASMA_MIXER, SURVEY, 360)
                .fluidInput(Fluids.AIR, 150_000).fluidOutput(Fluids.NITROGEN, 100_000).build());

        output.accept(survey("Stargate Terrestrial Survey")
                .output(IRON_ORE.getAmount(LOT)).output(COPPER_ORE.getAmount(LOT)).output(TITANIUM_ORE.getAmount(LOT))
                .output(Sand.getAmount(LOT)).output(Coal.getAmount(LOT)).build());
        output.accept(survey("Stargate Dense Matter Survey")
                .output(NAQUADAH_ORE.getAmount(LOT)).output(NEUTRONIUM_DUST.getAmount(LOT)).output(INFINITY_DUST.getAmount(LOT))
                .output(HYPOGEN_DUST.getAmount(LOT)).output(TRANSCENDENT_METAL_DUST.getAmount(LOT)).build());
        output.accept(survey("Stargate Stellar Matter Survey")
                .output(SPACETIME_DUST.getAmount(LOT)).output(ETERNITY_ALLOY_DUST.getAmount(LOT)).output(MHD_STAR_MATTER_DUST.getAmount(LOT))
                .output(MAGMATTER_DUST.getAmount(LOT)).output(MAXIMUM_ALLOY_DUST.getAmount(LOT)).build());

        output.accept(thermal("Mega Blast Steelmaking", Machines.MEGA_BLAST_FURNACE, HeatingCoil.KANTHAL)
                .input(IRON_ORE.getAmount(LOT)).input(Coal.getAmount(LOT / 4)).output(STEEL_PLATE.getAmount(LOT)).build());
        output.accept(thermal("Mega Blast Titanium Smelting", Machines.MEGA_BLAST_FURNACE, HeatingCoil.KANTHAL)
                .input(TITANIUM_ORE.getAmount(LOT)).output(TITANIUM_PLATE.getAmount(LOT)).build());
        output.accept(thermal("Godforge Bulk Copper Smelting", Machines.GODFORGE, HeatingCoil.CUPRONICKEL)
                .input(COPPER_ORE.getAmount(LOT)).output(COPPER_INGOT.getAmount(LOT)).build());
        output.accept(thermal("Godforge Bulk Iron Smelting", Machines.GODFORGE, HeatingCoil.CUPRONICKEL)
                .input(IRON_ORE.getAmount(LOT)).output(IRON_INGOT.getAmount(LOT)).build());
        output.accept(thermal("Godforge Eternity Melting", Machines.GODFORGE, HeatingCoil.TRITANIUM)
                .input(ETERNITY_ALLOY_DUST.getAmount(LOT)).fluidOutput(Fluids.MOLTEN_ETERNITY, 100_000).build());
        output.accept(powered("Godforge Eternity Casting", "Godforge molten casting", Machines.GODFORGE, THERMAL, 300)
                .fluidInput(Fluids.MOLTEN_ETERNITY, 100_000).output(ETERNITY_ALLOY_PLATE.getAmount(LOT)).build());
        for (var stock : List.of(new Stock(NEUTRONIUM_DUST, NEUTRONIUM_PLATE),
                new Stock(INFINITY_DUST, INFINITY_PLATE), new Stock(HYPOGEN_DUST, HYPOGEN_PLATE),
                new Stock(TRANSCENDENT_METAL_DUST, TRANSCENDENT_METAL_PLATE),
                new Stock(SPACETIME_DUST, SPACETIME_PLATE), new Stock(MHD_STAR_MATTER_DUST, MHD_STAR_MATTER_PLATE),
                new Stock(MAGMATTER_DUST, MAGMATTER_PLATE), new Stock(MAXIMUM_ALLOY_DUST, MAXIMUM_ALLOY_PLATE),
                new Stock(NAQUADAH_ALLOY_DUST, NAQUADAH_ALLOY_PLATE))) {
            output.accept(thermal("Godforge " + stock.plate().id() + " Consolidation", Machines.GODFORGE,
                    HeatingCoil.TRITANIUM).input(stock.dust().getAmount(LOT)).output(stock.plate().getAmount(LOT)).build());
        }
        output.accept(thermal("Godforge Hydrogen Ionization", Machines.GODFORGE, HeatingCoil.NAQUADAH)
                .fluidInput(Fluids.HYDROGEN, 125_000).fluidOutput(Fluids.HYDROGEN_PLASMA, 100_000).build());
        output.accept(thermal("Dimensionally Shifted Plasma Production", Machines.PLASMA_FORGE, HeatingCoil.TRITANIUM)
                .input(HYPOGEN_DUST.getAmount(1_000_000)).fluidInput(Fluids.HYDROGEN_PLASMA, 80_000)
                .fluidOutput(Fluids.SHIFTED_PLASMA, 80_000).build());
        output.accept(powered("Stellar Plasma Stabilization", "Stellar plasma", Machines.TRANSCENDENT_PLASMA_MIXER, THERMAL, 400)
                .fluidInput(Fluids.SHIFTED_PLASMA, 80_000).fluidInput(Fluids.NITROGEN, 20_000)
                .fluidOutput(Fluids.STABILIZED_PLASMA, 100_000).build());

        output.accept(quantum("QFT Naquadah Line Bypass")
                .input(NAQUADAH_ORE.getAmount(LOT)).output(NAQUADAH_ALLOY_DUST.getAmount(LOT)).build());
        output.accept(quantum("QFT Silicon Line Bypass")
                .input(Sand.getAmount(LOT)).output(PurifiedSilicon.getAmount(LOT)).build());
        output.accept(industrialBypass("QFT Titanium Recovery")
                .input(TITANIUM_ORE.getAmount(8_192)).output(TITANIUM_INGOT.getAmount(8_192)).build());
        output.accept(industrialBypass("QFT Steel Synthesis")
                .input(IRON_INGOT.getAmount(8_192)).input(Coal.getAmount(4_096)).output(STEEL_INGOT.getAmount(8_192)).build());
        output.accept(powered("Precision Silicon Wafer Run", "Precision fabrication", Machines.PRECISE_ASSEMBLER, QUANTUM, 360)
                .input(PurifiedSilicon.getAmount(LOT)).fluidInput(Fluids.WATER, 60_000).output(SiliconWafer.getAmount(LOT)).build());
        output.accept(powered("Precision Copper Conductor Run", "Precision fabrication", Machines.PRECISE_ASSEMBLER, QUANTUM, 360)
                .input(COPPER_INGOT.getAmount(LOT)).output(COPPER_FINE_WIRE.getAmount(LOT)).build());
        output.accept(powered("Neutronium Lattice Compaction", "Implosion compaction",
                        Machines.ADVANCED_IMPLOSION_COMPRESSOR, QUANTUM, 500)
                .input(NEUTRONIUM_PLATE.getAmount(LOT)).fluidInput(Fluids.STABILIZED_PLASMA, 4_000)
                .output(COMPRESSED_NEUTRONIUM_LATTICE.getAmount(LOT)).build());
        output.accept(quantum(BLACK_HOLE_OPENER.id()).input(SPACETIME_PLATE.getAmount(16))
                .input(NEUTRONIUM_PLATE.getAmount(32)).input(MAX_CIRCUIT.getAmount(1)).output(BLACK_HOLE_OPENER.getAmount(1)).build());
        output.accept(powered(Machines.BLACK_HOLE_COMPRESSOR.id(), "Stargate stock compression",
                        Machines.SLAM, QUANTUM, 500)
                .input(Machines.ADVANCED_IMPLOSION_COMPRESSOR.getAmount(1)).input(BLACK_HOLE_OPENER.getAmount(1))
                .input(MAX_CASING.getAmount(48)).input(MAX_CIRCUIT.getAmount(8)).output(Machines.BLACK_HOLE_COMPRESSOR.getAmount(1)).build());
        output.accept(powered(Machines.STELLAR_ENERGY_BANK.id(), "Stellar power", Machines.SLAM, "stargate.power", 400)
                .input(MAX_CASING.getAmount(16)).input(MAX_CIRCUIT.getAmount(4)).input(ETERNITY_ALLOY_PLATE.getAmount(1_000))
                .output(Machines.STELLAR_ENERGY_BANK.getAmount(1)).build());
        output.accept(powered(Machines.EVENT_HORIZON_CAPACITOR.id(), "Stellar power", Machines.SLAM, FABRICATION, 500)
                .input(MAX_CASING.getAmount(16)).input(MAX_CIRCUIT.getAmount(8)).input(ETERNITY_ALLOY_PLATE.getAmount(2_000))
                .input(HYPOGEN_PLATE.getAmount(2_000)).input(GRAVITATIONAL_CORE.getAmount(1))
                .output(Machines.EVENT_HORIZON_CAPACITOR.getAmount(1)).build());
        output.accept(powered(Machines.STELLAR_PLASMA_DYNAMO.id(), "Stellar power", Machines.SLAM, "stargate.power", 400)
                .input(MAX_CASING.getAmount(24)).input(MAX_CIRCUIT.getAmount(8)).input(HYPOGEN_PLATE.getAmount(1_000))
                .input(ETERNITY_NANITES.getAmount(4))
                .output(Machines.STELLAR_PLASMA_DYNAMO.getAmount(1)).build());

        for (Component component : COMPONENTS) {
            Item item = component.item();
            var recipe = project(item.id(), "Stargate components", Machines.GENERAL_ADVANCED_ASSEMBLY_LINE,
                            FABRICATION, 800)
                    .fluidInput(Fluids.STABILIZED_PLASMA, 20_000).output(item.getAmount(1));
            for (CompressedStock stock : component.stocks()) {
                recipe.input(stock.compressed().getAmount(stock.lots()));
            }
            if (item == STARGATE_ADDRESS_MATRIX) {
                recipe.input(SILICON_PHASE_CONTROL_NANITES.getAmount(4)).input(COPPER_WINDING_NANITES.getAmount(4));
            }
            if (item == STARGATE_WORMHOLE_CORE) recipe.input(MAGMATTER_FIELD_NANITES.getAmount(4));
            output.accept(recipe.build());
        }
        output.accept(project(Machines.STARGATE.id(), "Stargate project", Machines.GENERAL_ADVANCED_ASSEMBLY_LINE,
                        "stargate.assembly", 1_000)
                .input(STARGATE_RING_SEGMENT.getAmount(1)).input(STARGATE_CHEVRON_ARRAY.getAmount(1)).input(STARGATE_HORIZON_LENS.getAmount(1))
                .input(STARGATE_WORMHOLE_CORE.getAmount(1)).input(STARGATE_ADDRESS_MATRIX.getAmount(1)).output(Machines.STARGATE.getAmount(1)).build());
        output.accept(project("Establish the First Wormhole", "Stargate project", Machines.STARGATE,
                        "stargate.activation", 1_250)
                .fluidInput(Fluids.STABILIZED_PLASMA, 100_000).output(STARGATE_LINK_CRYSTAL.getAmount(1)).build());
    }

    static void generateCompression(Consumer<Recipe> output) {
        meltAndCompress(output, IRON_INGOT, IRON_SINGULARITY, Fluids.MOLTEN_IRON, 100_000, 1);
        output.accept(singularity(FOUNDRY_SINGULARITY, 100)
                .input(IRON_INGOT.getAmount(FoundryRecipes.STOCK_PER_SINGULARITY * Tier.IRON_INGOTS_PER_FOUNDRY_STOCK))
                .input(COPPER_INGOT.getAmount(FoundryRecipes.STOCK_PER_SINGULARITY * Tier.COPPER_INGOTS_PER_FOUNDRY_STOCK)).build());
        output.accept(powered(GRAVITATIONAL_CORE.id(), "Stellar power", Machines.GENERAL_ADVANCED_ASSEMBLY_LINE,
                        FABRICATION, 300)
                .input(IRON_SINGULARITY.getAmount(1)).input(SPACETIME_PLATE_SINGULARITY.getAmount(1)).input(ETERNITY_NANITES.getAmount(8))
                .fluidInput(Fluids.STABILIZED_PLASMA, 4_000).output(GRAVITATIONAL_CORE.getAmount(1)).build());
        for (Component component : COMPONENTS) {
            for (CompressedStock stock : component.stocks()) {
                if (stock.raw() == SPACETIME_PLATE) {
                    meltAndCompress(output, stock.raw(), stock.compressed(), Fluids.MOLTEN_SPACETIME, 72, 200);
                } else if (stock.raw() == COPPER_INGOT) {
                    meltAndCompress(output, stock.raw(), stock.compressed(), Fluids.MOLTEN_COPPER, 100_000, 1);
                } else {
                    output.accept(singularity(stock.compressed(), 60).input(stock.raw().getAmount(LOT)).build());
                }
            }
        }
    }

    private static void meltAndCompress(Consumer<Recipe> output, Item raw, Item product, Fluid fluid,
                                        long volume, int ticks) {
        output.accept(thermal("Melt " + raw.id() + " Lot", Machines.GODFORGE, HeatingCoil.TRITANIUM)
                .input(raw.getAmount(LOT)).fluidOutput(fluid, volume).build());
        output.accept(singularity(product, ticks).fluidInput(fluid, volume).build());
    }

    private static Recipe.Builder singularity(Item product, int ticks) {
        return powered(product.id(), "Stargate singularities", Machines.BLACK_HOLE_COMPRESSOR, QUANTUM, ticks)
                .displayName(product.displayName()).fluidInput(Fluids.STABILIZED_PLASMA, 500)
                .output(product.getAmount(1));
    }

    private static Recipe.Builder survey(String id) {
        return powered(id, "Stargate surveys", Machines.EYE_OF_HARMONY, SURVEY, 500).resourceExtraction()
                .fluidInput(Fluids.HYDROGEN, 20_000).fluidInput(Fluids.HYDROGEN_PLASMA, 10_000);
    }

    private static Recipe.Builder thermal(String id, Machine machine, HeatingCoil heat) {
        return powered(id, "Bulk thermal processing", machine, THERMAL, 420).coilTemperature(heat.temperature());
    }

    private static Recipe.Builder quantum(String id) {
        return powered(id, "Quantum line bypasses", Machines.QUANTUM_FORCE_TRANSFORMER, QUANTUM, 450)
                .fluidInput(Fluids.STABILIZED_PLASMA, 4_000);
    }

    private static Recipe.Builder industrialBypass(String id) {
        return Recipe.builder(id).category("Quantum line bypasses").realismTier(RealismTier.TIER_5)
                .machine(Machines.QUANTUM_FORCE_TRANSFORMER).tier(Tier.UHV).parallel(2).duration(220)
                .unlock(Progression.tierKey(Tier.UHV, "factory")).energy(Recipe.euPerTick(Tier.UHV))
                .fluidInput(Fluids.HYDROGEN_PLASMA, 4_000);
    }

    private static Recipe.Builder project(String id, String category, Machine machine, String unlock, int ticks) {
        return powered(id, category, machine, unlock, ticks);
    }

    private static Recipe.Builder powered(String id, String category, Machine machine, String unlock, int ticks) {
        return Recipe.builder(id).category(category).realismTier(RealismTier.TIER_5).machine(machine)
                .tier(Tier.MAX).unlock(unlock).duration(ticks).energy(Recipe.euPerTick(Tier.MAX)).parallel(1);
    }

    private record Stock(Item dust, Item plate) { }
    private record Component(Item item, List<CompressedStock> stocks) { }
    private record CompressedStock(Item raw, Item compressed, int lots) { }
}
