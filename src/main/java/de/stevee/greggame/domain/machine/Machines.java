package de.stevee.greggame.domain.machine;

import static de.stevee.greggame.shared.util.StreamLists.toReadOnlyList;

import de.stevee.greggame.domain.machine.module.Modules;
import de.stevee.greggame.domain.machine.structure.MachineAbility;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.machine.structure.StructureDefinition;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.progression.Progression;

import java.util.List;
import java.util.Map;

public class Machines {

    public static final List<Machine> machines = MachineRegistry.legacyMachinesView();

    public static final Machine NONE = new Machine("Hands").setRole(MachineRole.INFRASTRUCTURE).setCount(2);
    public static final Machine CRAFTING_TABLE = new Machine("Crafting table")
            .setDescription("Starter workbench for simple recipes")
            .setRole(MachineRole.INFRASTRUCTURE)
            .setCount(1);
    public static final Machine FURNACE = new Machine("Furnace")
            .setDescription("Smelts starter dusts and alloys before the electrical grid is built");
    public static final Machine BENDER = new Machine("Bender", 32);
    public static final Machine LATHE = new Machine("Lathe", 32);
    public static final Machine WIRE_MILL = register("Wire Mill", Energy.VF.LV, 2,
            "Draws wire and applies insulation efficiently; its powered rolls save conductor stock at a higher energy cost")
            .setProcessEconomy(0.90, 1.15);
    public static final Machine TEST_MACHINE = new Machine("Test", 32, 4).setCount(0).addModule(Modules.Test);
    public static final Machine BOILER = register("Boiler", Energy.VF.ULV, 1,
            "Burns solid fuel to generate steam without electrical startup power")
            .setFamily("Steam boiler", MachineVariant.SINGLE_BLOCK)
            .setFluidCapacity(64_000);
    public static final Machine STEAM_WORKSHOP = register("Bronze Steam Workshop", Energy.VF.ULV, 1,
            "Uses steam to crush ore at double the hand yield and balance the first turbine rotor")
            .setFluidCapacity(4_000);
    public static final Machine INDUSTRIAL_ASSEMBLER = new Machine("Industrial Assembler", 128, 0)
            .setCount(0)
            .setMaxParallel(32)
            .setVoltageTier(Energy.VF.MV)
            .setMaximumOperatingTier(Energy.VF.MAX)
            .setOverclockingEnabled(true)
            .setFamily("Assembler", MachineVariant.MULTIBLOCK)
            .setDescription("A multiblock assembler for mid-tier components")
            .setRequiredCircuit("Good Circuit")
            .defineMultiblock(StructureDefinition.builder("Industrial Assembler")
                    .requires(MachinePart.CASING, 4)
                    .requiresCasing("Stainless Steel Casing", 4)
                    .requires(MachinePart.ENERGY_INPUT, 1)
                    .requires(MachinePart.ITEM_INPUT, 1)
                    .requires(MachinePart.ITEM_OUTPUT, 1)
                    .requiresAbilities(MachineAbility.ENERGY_INPUT, MachineAbility.ITEM_INPUT, MachineAbility.ITEM_OUTPUT)
                    .tierRange(Energy.VF.MV.ordinal(), Energy.VF.MAX.ordinal())
                    .maximumParts(12)
                    .build(), Energy.VF.MV.ordinal());

    public static final Machine MACERATOR = register("Macerator", Energy.VF.LV, 1,
            "Crushes ores into dust and recovers more metal from raw deposits; low power draw trades for slower cycles")
            .setProcessEconomy(1.15, 0.80);
    public static final Machine ALLOY_SMELTER = register("Alloy Smelter", Energy.VF.LV, 1,
            "Combines metal inputs into useful alloys with an efficient, steady heat cycle")
            .setProcessEconomy(1.10, 0.80);
    public static final Machine COMPRESSOR = register("Compressor", Energy.VF.LV, 1,
            "Compresses plates and powders into dense components");
    public static final Machine CUTTER = register("Cutter", Energy.VF.LV, 2,
            "Cuts plates into gears, foil, and precision parts quickly, at a higher power cost")
            .setProcessEconomy(0.80, 1.20);
    public static final Machine MIXER = register("Mixer", Energy.VF.LV, 1,
            "Mixes alloy and electronic powders");
    public static final Machine CIRCUIT_ASSEMBLER = register("Circuit Assembler", Energy.VF.LV, 2,
            "Builds circuits quickly from prepared boards, wire, and electronic components")
            .setProcessEconomy(0.90, 1.10)
            .setFamily("Assembler", MachineVariant.SINGLE_BLOCK);
    public static final Machine CHEMICAL_REACTOR = register("Chemical Reactor", Energy.VF.LV, 1,
            "Performs chemical and polymer reactions efficiently, but with longer reaction times")
            .setProcessEconomy(1.15, 0.85)
            .setFluidCapacity(64_000);
    public static final Machine CENTRIFUGE = register("Centrifuge", Energy.VF.LV, 2,
            "Separates mixed dusts into byproduct streams quickly, at a higher power cost")
            .setProcessEconomy(0.85, 1.25);
    public static final Machine ELECTROLYZER = register("Electrolyzer", Energy.VF.LV, 1,
            "Separates compounds using controlled electrolysis").setFluidCapacity(64_000);
    public static final Machine FUSION_REACTOR = register("Fusion Reactor", Energy.VF.HV, 1,
            "Uses high-energy confinement to produce hydrogen plasma from hydrogen feedstock")
            .setFluidCapacity(64_000);
    public static final Machine ORE_WASHER = register("Ore Washer", Energy.VF.LV, 1,
            "Uses water to classify crushed ore quickly; recovered secondary materials reward the extra power")
            .setProcessEconomy(0.90, 1.15).setFluidCapacity(64_000);
    public static final Machine DISTILLATION_COLUMN = register("Distillation Column", Energy.VF.LV, 1,
            "Separates volatile mixtures into useful fluid fractions with a slower, efficient thermal cycle")
            .setProcessEconomy(1.15, 0.85).setFluidCapacity(64_000);
    public static final Machine COKE_OVEN = register("Coke Oven", Energy.VF.LV, 1,
            "Carbonizes coal and recovers condensable coal-tar feedstocks").setFluidCapacity(64_000);
    public static final Machine BLAST_FURNACE = register("Blast Furnace", Energy.VF.HV, 1,
            "Processes refractory metals and advanced alloys");
    public static final Machine ELECTRIC_BLAST_FURNACE = new Machine("Electric Blast Furnace",
            Energy.VF.LV.getVoltage())
            .setCount(0)
            .setMaxParallel(32)
            .setVoltageTier(Energy.VF.LV)
            .setMaximumOperatingTier(Energy.VF.MAX)
            .setOverclockingEnabled(true)
            .setFamily("Electric Blast Furnace", MachineVariant.MULTIBLOCK)
            .setDescription("A coil-heated multiblock furnace for high-temperature smelting")
            .setRequiredCircuit(Progression.Tier.LV.circuitName())
            .defineMultiblock(StructureDefinition.builder("Electric Blast Furnace")
                    .requires(MachinePart.CASING, 8)
                    .requiresCasing("Wrought Iron Casing", 8)
                    .requires(MachinePart.HEATING_COIL, HeatingCoil.BLOCKS_PER_SET)
                    .requires(MachinePart.ENERGY_INPUT, 1)
                    .requires(MachinePart.ITEM_INPUT, 1)
                    .requires(MachinePart.ITEM_OUTPUT, 1)
                    .requiresAbilities(MachineAbility.ENERGY_INPUT, MachineAbility.ITEM_INPUT, MachineAbility.ITEM_OUTPUT)
                    .tierRange(Energy.VF.LV.ordinal(), Energy.VF.MAX.ordinal())
                    .maximumParts(24)
                    .build(), Energy.VF.LV.ordinal())
            .supportsHeatingCoils();
    public static final Machine ADVANCED_ASSEMBLER = register("Advanced Circuit Assembler", Energy.VF.EV, 4,
            "Assembles advanced electronics at higher throughput, with a higher power draw")
            .setProcessEconomy(0.80, 1.25);
    public static final Machine ASSEMBLY_LINE = register("Assembly Line", Energy.VF.IV, 8,
            "Coordinates high-throughput multi-component manufacturing; speed costs additional power")
            .setProcessEconomy(0.75, 1.35);
    public static final Machine INDUSTRIAL_FURNACE = register("Industrial Furnace", Energy.VF.LuV, 16,
            "Runs large-scale high-temperature material processing rapidly, with a heavy power demand")
            .setProcessEconomy(0.70, 1.50);
    public static final Machine TRANSDIMENSIONAL_REACTOR = register("Transdimensional Reactor", Energy.VF.ZPM, 24,
            "Stabilizes input matter across a deliberately narrow dimensional seam");
    public static final Machine QUANTUM_FABRICATOR = register("Quantum Fabricator", Energy.VF.UV, 16,
            "Synthesizes rare materials from carefully prepared precursors");
    public static final Machine EVENT_HORIZON_FORGE = register("Event Horizon Forge", Energy.VF.UHV, 24,
            "Compresses engineered matter and synthesizes UU-Matter").setFluidCapacity(64_000);
    public static final Machine EXOTIC_MATTER_ASSEMBLER = register("Exotic Matter Assembler", Energy.VF.UEV, 32,
            "Assembles components from materials normally described as theoretical");
    public static final Machine COSMIC_ASSEMBLER = register("Cosmic Assembler", Energy.VF.UIV, 48,
            "Builds devices at a scale where cosmic background noise is a production input");
    public static final Machine TRANSCENDENT_ASSEMBLER = register("Transcendent Assembler", Energy.VF.UMV, 80,
            "Manufactures equipment from materials that exist beyond conventional causality");
    public static final Machine SPACETIME_FABRICATOR = register("Spacetime Fabricator", Energy.VF.UXV, 88,
            "Uses causality as a consumable process ingredient");
    public static final Machine TEMPORAL_ASSEMBLER = register("Temporal Assembler", Energy.VF.OpV, 104,
            "Assembles components across a carefully constrained temporal interval");
    public static final Machine SLAM = register("SLAM — Shielded Lagrangian Annihilation Matrix",
            Energy.VF.MAX, 96,
            "Contains an improbable reaction in a shielded lagrangian cavity. The warranty excludes causality.");
    public static final Machine ULV_GENERATOR = createGenerator(Progression.Tier.ULV);
    public static final Machine LV_GENERATOR = createGenerator(Progression.Tier.LV);
    public static final Machine MV_GENERATOR = createGenerator(Progression.Tier.MV);
    public static final Machine HV_GENERATOR = createGenerator(Progression.Tier.HV);
    public static final Machine EV_GENERATOR = createGenerator(Progression.Tier.EV);
    public static final Machine IV_GENERATOR = createGenerator(Progression.Tier.IV);
    public static final Machine LUV_GENERATOR = createGenerator(Progression.Tier.LUV);
    public static final Machine ZPM_GENERATOR = createGenerator(Progression.Tier.ZPM);
    public static final Machine UV_GENERATOR = createGenerator(Progression.Tier.UV);
    public static final Machine UHV_GENERATOR = createGenerator(Progression.Tier.UHV);
    public static final Machine UEV_GENERATOR = createGenerator(Progression.Tier.UEV);
    public static final Machine UIV_GENERATOR = createGenerator(Progression.Tier.UIV);
    public static final Machine UMV_GENERATOR = createGenerator(Progression.Tier.UMV);
    public static final Machine UXV_GENERATOR = createGenerator(Progression.Tier.UXV);
    public static final Machine OPV_GENERATOR = createGenerator(Progression.Tier.OpV);
    public static final Machine MAX_GENERATOR = createGenerator(Progression.Tier.MAX);
    public static final Machine NAQUADAH_FUEL_REACTOR = new Machine("Naquadah Fuel Reactor",
            Progression.Tier.ZPM.getVoltage().getVoltage())
            .setCount(0)
            .setVoltageTier(Energy.VF.ZPM)
            .setMaxParallel(1)
            .setDescription("An optional high-output reactor fueled by synthesized Naquadah fuel")
            .setFamily("Naquadah Fuel Reactor", MachineVariant.SINGLE_BLOCK)
            .setGeneratorFluid(de.stevee.greggame.domain.fluid.Fluids.NAQUADAH_FUEL, 100,
                    Progression.Tier.ZPM.getVoltage().getVoltage(), 1_000);
    static {
        NAQUADAH_FUEL_REACTOR.setDisplayName("Naquadah Fuel Reactor");
    }
    public static final Machine ULV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.ULV);
    public static final Machine LV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.LV);
    public static final Machine MV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.MV);
    public static final Machine HV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.HV);
    public static final Machine EV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.EV);
    public static final Machine IV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.IV);
    public static final Machine LUV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.LUV);
    public static final Machine ZPM_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.ZPM);
    public static final Machine UV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.UV);
    public static final Machine UHV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.UHV);
    public static final Machine UEV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.UEV);
    public static final Machine UIV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.UIV);
    public static final Machine UMV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.UMV);
    public static final Machine UXV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.UXV);
    public static final Machine OPV_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.OpV);
    public static final Machine MAX_ENERGY_BUFFER = createEnergyStorage(Progression.Tier.MAX);
    public static final Map<Progression.Tier, Machine> GENERATORS = Map.ofEntries(
            Map.entry(Progression.Tier.ULV, ULV_GENERATOR), Map.entry(Progression.Tier.LV, LV_GENERATOR),
            Map.entry(Progression.Tier.MV, MV_GENERATOR), Map.entry(Progression.Tier.HV, HV_GENERATOR),
            Map.entry(Progression.Tier.EV, EV_GENERATOR), Map.entry(Progression.Tier.IV, IV_GENERATOR),
            Map.entry(Progression.Tier.LUV, LUV_GENERATOR), Map.entry(Progression.Tier.ZPM, ZPM_GENERATOR),
            Map.entry(Progression.Tier.UV, UV_GENERATOR), Map.entry(Progression.Tier.UHV, UHV_GENERATOR),
            Map.entry(Progression.Tier.UEV, UEV_GENERATOR), Map.entry(Progression.Tier.UIV, UIV_GENERATOR),
            Map.entry(Progression.Tier.UMV, UMV_GENERATOR), Map.entry(Progression.Tier.UXV, UXV_GENERATOR),
            Map.entry(Progression.Tier.OpV, OPV_GENERATOR), Map.entry(Progression.Tier.MAX, MAX_GENERATOR));
    public static final Map<Progression.Tier, Machine> ENERGY_STORAGE = Map.ofEntries(
            Map.entry(Progression.Tier.ULV, ULV_ENERGY_BUFFER), Map.entry(Progression.Tier.LV, LV_ENERGY_BUFFER),
            Map.entry(Progression.Tier.MV, MV_ENERGY_BUFFER), Map.entry(Progression.Tier.HV, HV_ENERGY_BUFFER),
            Map.entry(Progression.Tier.EV, EV_ENERGY_BUFFER), Map.entry(Progression.Tier.IV, IV_ENERGY_BUFFER),
            Map.entry(Progression.Tier.LUV, LUV_ENERGY_BUFFER), Map.entry(Progression.Tier.ZPM, ZPM_ENERGY_BUFFER),
            Map.entry(Progression.Tier.UV, UV_ENERGY_BUFFER), Map.entry(Progression.Tier.UHV, UHV_ENERGY_BUFFER),
            Map.entry(Progression.Tier.UEV, UEV_ENERGY_BUFFER), Map.entry(Progression.Tier.UIV, UIV_ENERGY_BUFFER),
            Map.entry(Progression.Tier.UMV, UMV_ENERGY_BUFFER), Map.entry(Progression.Tier.UXV, UXV_ENERGY_BUFFER),
            Map.entry(Progression.Tier.OpV, OPV_ENERGY_BUFFER), Map.entry(Progression.Tier.MAX, MAX_ENERGY_BUFFER));
    public static final Machine COKE_STEAM_PLANT = processPlant("Coke Steam Plant", Progression.Tier.ULV,
            4, 6, 64_000, 1, 1, "Raises industrial quantities of steam from coke and water");
    public static final Machine ORE_RECOVERY_WORKS = processPlant("Ore Recovery Works", Progression.Tier.MV,
            8, 8, 64_000, 1, 1, "Concentrates ores and recovers useful secondary products");
    public static final Machine FRACTIONATION_WORKS = processPlant("Fractionation Works", Progression.Tier.HV,
            8, 10, 128_000, 1, 2, "Recovers fuel, monomers, and by-products from refinery feedstocks");
    public static final Machine WAFER_FABRICATION_SUITE = processPlant("Wafer Fabrication Suite", Progression.Tier.HV,
            8, 8, 64_000, 2, 1, "Processes batches of wafers in a controlled atmosphere");
    public static final Machine VACUUM_QUENCH_CHAMBER = processPlant("Vacuum Quench Chamber", Progression.Tier.HV,
            8, 6, 64_000, 1, 1, "Finishes hot titanium using a recirculating nitrogen atmosphere");
    public static final Machine COMPOUND_FORMING_PRESS = processPlant("Compound Forming Press", Progression.Tier.EV,
            16, 10, 0, 0, 0, "Forms reinforced parts from layered metal stock");
    public static final Machine SPACE_ELEVATOR = orbitalController("Space Elevator",
            Energy.VF.UV, Energy.VF.UIV, Progression.Tier.UV.casingName(), 24, 128_000,
            "Launch orbital mining expeditions. Feed the rig hydrogen plasma and upgrade the hatch for deeper targets.");
    public static final Machine EYE_OF_HARMONY = orbitalController("Eye of Harmony",
            Energy.VF.UMV, Energy.VF.MAX, Progression.Tier.UMV.casingName(), 48, 256_000,
            "Simulate stellar environments using hydrogen and hydrogen plasma to recover endgame materials in bulk.");

    public static final Machine NANOCHIP_ASSEMBLY_COMPLEX = new Machine("Nanochip Assembly Complex",
            Energy.VF.UEV.getVoltage())
            .setVoltageTier(Energy.VF.UEV).setMaximumOperatingTier(Energy.VF.MAX)
            .setFluidCapacity(1_024_000)
            .setMaxParallel(12)
            .setDescription("Distributes power and color-routed component packets to up to twelve circuit production modules.")
            .defineMultiblock(StructureDefinition.builder("Nanochip Assembly Complex")
                    .requiresCasing(Items.NANOCHIP_MESH_CASING.id(), 64)
                    .requires(MachinePart.ENERGY_INPUT, 1).allowsAtMost(MachinePart.ENERGY_INPUT, 1)
                    .requires(MachinePart.ITEM_INPUT, 1).requires(MachinePart.ITEM_OUTPUT, 1)
                    .allowsAtMost(MachinePart.FLUID_INPUT, 2)
                    .tierRange(Energy.VF.UEV.ordinal(), Energy.VF.MAX.ordinal())
                    .maximumParts(96).build(), Energy.VF.UEV.ordinal());

    public static final Map<Progression.Tier, Machine> TIER_PLANTS = createTierPlants();
    public static final Map<Progression.Tier, Machine> TIER_WORKSHOPS = createTierWorkshops();
    public static final Machine PRECISE_ASSEMBLER = processPlant("Precise Assembler",
            Progression.Tier.MAX, 2, 24, 512_000, 1, 0, "Fabricates wafers and circuit stock in industrial lots.");
    public static final Machine ADVANCED_IMPLOSION_COMPRESSOR = processPlant("Advanced Implosion Compressor",
            Progression.Tier.MAX, 2, 32, 512_000, 1, 0, "Compacts Neutronium plates into dense wormhole core lattices.");
    public static final Machine NANO_FORGE = processPlant("Nano Forge", Progression.Tier.UHV, Energy.VF.MAX,
            24, 32, 128_000, 1, 0, "Builds functional nanites from material components, seed nanites, and UU-Matter.");
    public static final Machine BLACK_HOLE_COMPRESSOR = processPlant("Black Hole Compressor",
            Progression.Tier.MAX, 1, 48, 512_000, 2, 0, "Compresses industrial lots into singularities inside a contained black hole.");
    public static final Machine GENERAL_ADVANCED_ASSEMBLY_LINE = processPlant("General Advanced Assembly Line",
            Progression.Tier.MAX, 1, 64, 512_000, 1, 0, "Assembles Stargate hardware from singularities and nanites.")
            .setBaseAmperage(262_144);
    public static final Machine STARGATE = processPlant("Stargate",
            Progression.Tier.MAX, 1, 48, 512_000, 1, 0, "Accepts stabilized stellar plasma to establish its first wormhole.")
            .setBaseAmperage(262_144);
    public static final Machine STELLAR_ENERGY_BANK = register("Stellar Energy Bank", Energy.VF.MAX, 1,
            "Stores two quintillion EU for Stargate projects.")
            .setEnergyStorage(2_000_000_000_000_000_000L, Energy.VF.MAX).setBaseAmperage(1_048_576);
    public static final Machine EVENT_HORIZON_CAPACITOR = register("Event Horizon Capacitor", Energy.VF.MAX, 1,
            "Stores generated energy without a capacity limit. Charges and discharges through the MAX power grid.")
            .setUnlimitedEnergyStorage(Energy.VF.MAX).setBaseAmperage(1_048_576);
    public static final Machine STELLAR_PLASMA_DYNAMO = new Machine("Stellar Plasma Dynamo", Energy.VF.MAX.getVoltage())
            .setCount(0).setVoltageTier(Energy.VF.MAX).setBaseAmperage(262_144)
            .setFluidCapacity(512_000).setDescription("Produces two quadrillion EU/t from stabilized stellar plasma.")
            .defineMultiblock(StructureDefinition.builder("Stellar Plasma Dynamo")
                    .requiresCasing(Progression.Tier.MAX.casingName(), 24)
                    .requires(MachinePart.FLUID_INPUT, 1).requires(MachinePart.DYNAMO_OUTPUT, 1)
                    .tierRange(Energy.VF.MAX.ordinal(), Energy.VF.MAX.ordinal()).maximumParts(32).build(),
                    Energy.VF.MAX.ordinal())
            .setGeneratorFluid(de.stevee.greggame.domain.fluid.Fluids.STABILIZED_PLASMA,
                    20_000, 2_000_000_000_000_000L, 600);
    public static final List<Machine> LARGE_PRODUCTION_MACHINES = createLargeProductionMachines();
    public static final List<Machine> LARGE_GENERATORS = createLargeGenerators();
    public static final Machine QUANTUM_FORCE_TRANSFORMER = MachineCatalog.counterpart(QUANTUM_FABRICATOR);
    public static final Machine MEGA_BLAST_FURNACE = MachineCatalog.counterpart(INDUSTRIAL_FURNACE);
    public static final Machine GODFORGE = MachineCatalog.counterpart(TEMPORAL_ASSEMBLER);
    public static final Machine PLASMA_FORGE = MachineCatalog.counterpart(SPACETIME_FABRICATOR);
    public static final Machine TRANSCENDENT_PLASMA_MIXER = MachineCatalog.counterpart(TRANSCENDENT_ASSEMBLER);

    public static Machine resourceExtractor(Progression.Tier tier) {
        if (tier.ordinal() >= Progression.Tier.UMV.ordinal()) return EYE_OF_HARMONY;
        if (tier.ordinal() >= Progression.Tier.UV.ordinal()) return SPACE_ELEVATOR;
        return TIER_PLANTS.get(tier);
    }

    private static Machine orbitalController(String name, Energy.VF voltage, Energy.VF ceiling,
                                             String casing, int casingCount, long tank, String description) {
        return new Machine(name, voltage.getVoltage()).setCount(0).setVoltageTier(voltage)
                .setMaximumOperatingTier(ceiling).setFluidCapacity(tank).setMaxParallel(1).setDescription(description)
                .defineMultiblock(StructureDefinition.builder(name)
                        .requiresCasing(casing, casingCount)
                        .requires(MachinePart.ENERGY_INPUT, 1).allowsAtMost(MachinePart.ENERGY_INPUT, 4)
                        .requires(MachinePart.FLUID_INPUT, 1).allowsAtMost(MachinePart.FLUID_INPUT, 2)
                        .requires(MachinePart.ITEM_OUTPUT, 1)
                        .requires(MachinePart.MAINTENANCE, 1).allowsAtMost(MachinePart.MAINTENANCE, 1)
                        .tierRange(voltage.ordinal(), ceiling.ordinal()).maximumParts(casingCount + 12).build(),
                        voltage.ordinal());
    }

    private static Machine register(String name, Energy.VF tier, int parallel, String description) {
        Progression.Tier progressionTier = Progression.getInstance().tier(tier.name());
        assert progressionTier != null;
        Machine machine = new Machine(name, tier.getVoltage())
                .setMaxParallel(parallel)
                .setVoltageTier(tier)
                .setRequiredCircuit(progressionTier.circuitName())
                .setDescription(description)
                .setFamily(name, MachineVariant.SINGLE_BLOCK);
        machine.setDisplayName(tier + " " + name);
        return machine;
    }

    private static Machine processPlant(String name, Progression.Tier tier, int parallel, int casings,
                                        long tankCapacity, int fluidInputs, int fluidOutputs, String description) {
        var voltage = tier.getVoltage();
        var upper = voltage == Energy.VF.MAX ? voltage : Progression.nextNetworkVoltage(voltage);
        return processPlant(name, tier, upper, parallel, casings, tankCapacity, fluidInputs, fluidOutputs, description);
    }

    private static Machine processPlant(String name, Progression.Tier tier, Energy.VF upper, int parallel, int casings,
                                        long tankCapacity, int fluidInputs, int fluidOutputs, String description) {
        var voltage = tier.getVoltage();
        var structure = StructureDefinition.builder(name).requiresCasing(tier.casingName(), casings)
                .requires(MachinePart.ITEM_INPUT, 1).requires(MachinePart.ITEM_OUTPUT, 1)
                .tierRange(voltage.ordinal(), upper.ordinal()).maximumParts(casings + 12);
        if (tier != Progression.Tier.ULV) {
            structure.requires(MachinePart.ENERGY_INPUT, 1).allowsAtMost(MachinePart.ENERGY_INPUT, 4);
        }
        if (tier.ordinal() >= Progression.Tier.HV.ordinal()) {
            structure.requires(MachinePart.MAINTENANCE, 1).allowsAtMost(MachinePart.MAINTENANCE, 1);
        }
        if (fluidInputs > 0) structure.requires(MachinePart.FLUID_INPUT, fluidInputs);
        if (fluidOutputs > 0) structure.requires(MachinePart.FLUID_OUTPUT, fluidOutputs);
        return new Machine(name, voltage.getVoltage()).setCount(0)
                .setVoltageTier(voltage).setMaximumOperatingTier(upper)
                .setMaxParallel(parallel).setFluidCapacity(tankCapacity)
                .setRequiredCircuit(tier.circuitName()).setDescription(description)
                .defineMultiblock(structure.build(), voltage.ordinal());
    }

    private static Map<Progression.Tier, Machine> createTierPlants() {
        var plants = new java.util.EnumMap<Progression.Tier, Machine>(Progression.Tier.class);
        addTierPlant(plants, Progression.Tier.ULV, "Timber Treatment Yard", 1, 1, "Processes timber into charcoal and recoverable tar");
        addTierPlant(plants, Progression.Tier.LV, "Brine Recovery Cells", 1, 2, "Recovers useful gases and caustic solution from brine");
        addTierPlant(plants, Progression.Tier.MV, "Board Lamination Hall", 0, 0, "Laminates insulated circuit boards in stacks");
        addTierPlant(plants, Progression.Tier.HV, "Cracker Train", 2, 2, "Processes naphtha into monomers and reusable gas");
        addTierPlant(plants, Progression.Tier.EV, "Tailings Recovery Works", 1, 1, "Reclaims useful metals from refinery tailings");
        addTierPlant(plants, Progression.Tier.IV, "Lead Plate Battery Works", 1, 1, "Assembles battery cells and captures spent electrolyte");
        addTierPlant(plants, Progression.Tier.LUV, "Palladium Cladding Mill", 0, 0, "Rolls rhodium-plated palladium feedstock into cladding plates");
        addTierPlant(plants, Progression.Tier.ZPM, "Enriched Fuel Blender", 1, 1, "Blends enriched naquadah fuel");
        addTierPlant(plants, Progression.Tier.UV, "Osmium Finishing Line", 0, 0, "Finishes high-throughput osmium casing batches");
        addTierPlant(plants, Progression.Tier.UHV, "Neutronium Sintering Hall", 0, 0, "Converts neutronium powder to dense blanks");
        addTierPlant(plants, Progression.Tier.UEV, "Infinity Stock Mill", 0, 0, "Rolls and cuts infinity stock into plates and rods");
        addTierPlant(plants, Progression.Tier.UIV, "Transcendent Foil Cascade", 0, 0, "Reduces transcendent plate stock into foil");
        addTierPlant(plants, Progression.Tier.UMV, "SpaceTime Conductor Line", 0, 0, "Assembles insulated SpaceTime conductors");
        addTierPlant(plants, Progression.Tier.UXV, "Stellar Laminate Works", 0, 0, "Laminates star matter and MagMatter into casing stock");
        addTierPlant(plants, Progression.Tier.OpV, "Temporal Reinforcement Press", 0, 0, "Presses reinforced OpV casings");
        addTierPlant(plants, Progression.Tier.MAX, "Maximum Alloy Fabrication Hall", 0, 0, "Finishes maximum alloy plates and machine casings");
        return java.util.Collections.unmodifiableMap(plants);
    }

    private static void addTierPlant(Map<Progression.Tier, Machine> plants, Progression.Tier tier,
                                     String name, int inputs, int outputs, String description) {
        int parallel = Math.max(4, tier.getMaximumParallel() / 2);
        int casings = Math.min(16, 4 + 2 * tier.ordinal());
        plants.put(tier, processPlant(name, tier, parallel, casings, inputs + outputs == 0 ? 0 : 128_000,
                inputs, outputs, description));
    }

    private static Map<Progression.Tier, Machine> createTierWorkshops() {
        var workshops = new java.util.EnumMap<Progression.Tier, Machine>(Progression.Tier.class);
        addTierPlant(workshops, Progression.Tier.ULV, "Sand Preparation Yard", 1, 1, "Washes gravel into sand and screens out flint");
        addTierPlant(workshops, Progression.Tier.LV, "Wastewater Reclamation Basin", 2, 1, "Recovers water from industrial wastewater");
        addTierPlant(workshops, Progression.Tier.MV, "Elastomer Finishing Works", 2, 1, "Finishes rubber sheets from polymer solution");
        addTierPlant(workshops, Progression.Tier.HV, "Wafer Dicing Hall", 1, 1, "Cuts purified silicon in batches using water cooling");
        addTierPlant(workshops, Progression.Tier.EV, "Refractory Gear Forge", 0, 0, "Forges titanium gears directly from stock");
        addTierPlant(workshops, Progression.Tier.IV, "Platinum Packaging Works", 0, 0, "Packages advanced electronic components with platinum interconnects");
        addTierPlant(workshops, Progression.Tier.LUV, "Catalyst Regeneration Works", 1, 1, "Recovers precious metal from used catalyst stock");
        addTierPlant(workshops, Progression.Tier.ZPM, "High-Pressure Gas Separator", 1, 2, "Separates atmospheric feed into oxygen and nitrogen");
        addTierPlant(workshops, Progression.Tier.UV, "Naquadah Conductor Workshop", 0, 0, "Draws and insulates naquadah alloy cable");
        addTierPlant(workshops, Progression.Tier.UHV, "Dense Rotor Forge", 0, 0, "Forges neutronium rotor assemblies");
        addTierPlant(workshops, Progression.Tier.UEV, "Infinity Fastener Works", 0, 0, "Cuts bolts and threads screws from infinity rods");
        addTierPlant(workshops, Progression.Tier.UIV, "Transcendent Cable Laminator", 0, 0, "Builds insulated transcendent-metal cable from wire");
        addTierPlant(workshops, Progression.Tier.UMV, "SpaceTime Drive Works", 0, 0, "Machines SpaceTime gears and rotor assemblies");
        addTierPlant(workshops, Progression.Tier.UXV, "Star Matter Reclamation Mill", 0, 0, "Recovers star-matter plates from obsolete casings");
        addTierPlant(workshops, Progression.Tier.OpV, "Eternity Alloy Precision Mill", 0, 0, "Rolls eternity alloy plate and foil in one pass");
        addTierPlant(workshops, Progression.Tier.MAX, "Maximum Alloy Drive Foundry", 0, 0, "Forges maximum-alloy gears and rotors");
        return java.util.Collections.unmodifiableMap(workshops);
    }

    private static Machine createGenerator(Progression.Tier tier) {
        String family = generatorFamily(tier);
        Machine generator = register(tier + " Generator", tier.getVoltage(), 1,
                        "Consumes " + generatorFuel(tier).displayName() + " to provide "
                                + tier.getVoltage().getVoltage() + " EU/t")
                .setCount(0)
                .setFamily(family, MachineVariant.SINGLE_BLOCK)
                .setGeneratorFluid(generatorFuel(tier), generatorFuelRate(tier),
                        tier.getVoltage().getVoltage(), 1_000);
        generator.setDisplayName(family);
        return generator;
    }

    private static String generatorFamily(Progression.Tier tier) {
        if (tier == Progression.Tier.ULV) return "Steam Turbine";
        if (tier == Progression.Tier.LV) return "Benzene Gas Turbine";
        if (tier.ordinal() < Progression.Tier.ZPM.ordinal()) {
            return tier + " Nitrobenzene Gas Turbine";
        }
        return tier + " Plasma Generator";
    }

    private static de.stevee.greggame.domain.fluid.Fluid generatorFuel(Progression.Tier tier) {
        if (tier == Progression.Tier.ULV) return de.stevee.greggame.domain.fluid.Fluids.STEAM;
        if (tier == Progression.Tier.LV) return de.stevee.greggame.domain.fluid.Fluids.BENZENE;
        if (tier.ordinal() < Progression.Tier.ZPM.ordinal()) {
            return de.stevee.greggame.domain.fluid.Fluids.NITROBENZENE;
        }
        return de.stevee.greggame.domain.fluid.Fluids.HYDROGEN_PLASMA;
    }

    private static long generatorFuelRate(Progression.Tier tier) {
        return tier == Progression.Tier.ULV ? 8_000
                : tier.ordinal() <= Progression.Tier.HV.ordinal() ? 1_000 : 100;
    }

    private static List<Machine> createLargeProductionMachines() {
        Map<Machine, String> multiblockNames = Map.of(
                INDUSTRIAL_FURNACE, "Mega Blast Furnace",
                TRANSDIMENSIONAL_REACTOR, "Fusion Control Computer Mark II",
                QUANTUM_FABRICATOR, "Quantum Force Transformer",
                EVENT_HORIZON_FORGE, "Void Miner",
                COSMIC_ASSEMBLER, "Space Assembler Module",
                TRANSCENDENT_ASSEMBLER, "Transcendent Plasma Mixer",
                SPACETIME_FABRICATOR, "Dimensionally Transcendent Plasma Forge",
                TEMPORAL_ASSEMBLER, "Forge of the Gods",
                SLAM, "Large SLAM");
        List<Machine> singles = MachineRegistry.all().stream()
                .filter(machine -> machine.getRole() == MachineRole.PRODUCTION
                        && machine.getVariant() == MachineVariant.SINGLE_BLOCK
                        && machine != TEST_MACHINE)
                .collect(toReadOnlyList());
        java.util.Set<String> existingMultiblockFamilies = MachineRegistry.all().stream()
                .filter(machine -> machine.getVariant() == MachineVariant.MULTIBLOCK)
                .map(Machine::getFamily).collect(java.util.stream.Collectors.toSet());
        List<Machine> large = new java.util.ArrayList<>();
        for (Machine single : singles) {
            if (existingMultiblockFamilies.contains(single.getFamily())) continue;
            Machine largeMachine = new Machine("Large " + single.id(), single.getVoltageTier().getVoltage())
                    .setCount(0)
                    .setVoltageTier(single.getVoltageTier())
                    .setMaxParallel(Math.max(8, single.getMaxParallel() * 4))
                    .setDescription("Industrial-scale multiblock counterpart of " + single.displayName())
                    .setFamily(single.getFamily(), MachineVariant.MULTIBLOCK)
                    .setMaximumOperatingTier(Energy.VF.MAX)
                    .setOverclockingEnabled(true);
            largeMachine.setDisplayName(multiblockNames.getOrDefault(single, "Large " + single.displayName()));
            boolean stellarFluids = single == QUANTUM_FABRICATOR || single == TEMPORAL_ASSEMBLER
                    || single == TRANSCENDENT_ASSEMBLER || single == SPACETIME_FABRICATOR;
            boolean hot = single == INDUSTRIAL_FURNACE || single == TEMPORAL_ASSEMBLER
                    || single == SPACETIME_FABRICATOR;
            long tank = stellarFluids ? 1_024_000 : single.getFluidTank().capacity();
            largeMachine.setFluidCapacity(tank);
            Progression.Tier tier = Progression.getInstance().tierForVoltage(single.getVoltageTier().ordinal());
            String casing = Progression.getInstance().casing(tier).name;
            StructureDefinition.Builder structure = StructureDefinition.builder(largeMachine.id())
                    .requiresCasing(casing, 4)
                    .requires(MachinePart.ENERGY_INPUT, 1)
                    .allowsAtMost(MachinePart.ENERGY_INPUT, 4)
                    .requires(MachinePart.ITEM_INPUT, 1)
                    .requires(MachinePart.ITEM_OUTPUT, 1)
                    .requiresAbilities(MachineAbility.ENERGY_INPUT,
                            MachineAbility.ITEM_INPUT, MachineAbility.ITEM_OUTPUT)
                    .tierRange(single.getVoltageTier().ordinal(), Energy.VF.MAX.ordinal())
                    .maximumParts(20);
            if (single.getFluidTank().capacity() > 0) {
                structure.requires(MachinePart.FLUID_INPUT, 1).allows(MachinePart.FLUID_OUTPUT)
                        .requiresAbilities(MachineAbility.FLUID_INPUT);
            }
            if (stellarFluids) structure.allows(MachinePart.FLUID_INPUT).allows(MachinePart.FLUID_OUTPUT);
            if (hot) {
                structure.allowsAtMost(MachinePart.HEATING_COIL, HeatingCoil.BLOCKS_PER_SET);
            }
            largeMachine.defineMultiblock(structure.build(), single.getVoltageTier().ordinal());
            if (hot) largeMachine.supportsHeatingCoils();
            large.add(largeMachine);
            existingMultiblockFamilies.add(single.getFamily());
        }
        return List.copyOf(large);
    }

    private static List<Machine> createLargeGenerators() {
        List<Machine> singles = MachineRegistry.all().stream()
                .filter(machine -> machine.isGenerator() && machine.getVariant() == MachineVariant.SINGLE_BLOCK)
                .collect(java.util.stream.Collectors.toMap(Machine::getFamily, machine -> machine,
                        (first, duplicate) -> first, java.util.LinkedHashMap::new))
                .values().stream().collect(toReadOnlyList());
        List<Machine> large = new java.util.ArrayList<>();
        for (Machine single : singles) {
            Machine largeMachine = new Machine("Large " + single.getFamily(), single.getVoltageTier().getVoltage())
                    .setCount(0)
                    .setVoltageTier(single.getVoltageTier())
                    .setMaxParallel(1)
                    .setDescription("Large-scale fuel-fired counterpart of " + single.displayName())
                    .setFamily(single.getFamily(), MachineVariant.MULTIBLOCK)
                    .setGeneratorFluid(single.getGeneratorFuelFluid(),
                            Math.multiplyExact(single.getGeneratorFluidConsumption(), 4),
                            Math.multiplyExact(single.getGeneratorEuPerTick(), 4), single.getGeneratorBurnTicks());
            largeMachine.setDisplayName("Large " + single.getFamily());
            largeMachine.setFluidCapacity(64_000);
            Progression.Tier tier = Progression.getInstance().tierForVoltage(single.getVoltageTier().ordinal());
            String casing = Progression.getInstance().casing(tier).name;
            largeMachine.defineMultiblock(StructureDefinition.builder(largeMachine.id())
                    .requiresCasing(casing, 4)
                    .requires(MachinePart.FLUID_INPUT, 1)
                    .requires(MachinePart.DYNAMO_OUTPUT, 2)
                    .allowsAtMost(MachinePart.DYNAMO_OUTPUT, 4)
                    .requiresAbilities(MachineAbility.FLUID_INPUT, MachineAbility.DYNAMO_OUTPUT)
                    .tierRange(single.getVoltageTier().ordinal(), Energy.VF.MAX.ordinal())
                    .maximumParts(14).build(), single.getVoltageTier().ordinal());
            large.add(largeMachine);
        }
        return List.copyOf(large);
    }

    private static Machine createEnergyStorage(Progression.Tier tier) {
        long capacity = 16_000;
        for (int i = 0; i < tier.ordinal(); i++) {
            capacity = Math.multiplyExact(capacity, 4);
        }
        Machine storage = register(tier + " Energy Buffer", tier.getVoltage(), 1,
                "Stores up to " + capacity + " EU at " + tier.getVoltage())
                .setCount(0);
        storage.setDisplayName(tier.getVoltage() + " Energy Buffer");
        storage.setEnergyStorage(capacity, tier.getVoltage());
        storage.setCapacity(16);
        return storage;
    }
}
