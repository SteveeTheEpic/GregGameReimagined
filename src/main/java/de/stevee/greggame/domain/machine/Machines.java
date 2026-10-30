package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.machine.module.Modules;
import de.stevee.greggame.domain.machine.structure.MachineAbility;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.machine.structure.StructureDefinition;
import de.stevee.greggame.domain.energy.Energy;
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
            .setDescription("Smelts dusts and simple materials using ULV power");
    public static final Machine BENDER = new Machine("Bender", 32);
    public static final Machine LATHE = new Machine("Lathe", 32);
    public static final Machine WIRE_MILL = new Machine("Wire Mill", 32);
    public static final Machine TEST_MACHINE = new Machine("Test", 32, 4).setCount(0).addModule(Modules.Test);
    public static final Machine BOILER = register("Boiler", Energy.VF.ULV, 1,
            "Burns solid fuel to generate steam without electrical startup power")
            .setFamily("Steam boiler", MachineVariant.SINGLE_BLOCK)
            .setFluidCapacity(64_000);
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
            "Crushes ores into dust and recovers more metal from raw deposits");
    public static final Machine ALLOY_SMELTER = register("Alloy Smelter", Energy.VF.LV, 1,
            "Combines metal inputs into useful alloys");
    public static final Machine COMPRESSOR = register("Compressor", Energy.VF.LV, 1,
            "Compresses plates and powders into dense components");
    public static final Machine CUTTER = register("Cutter", Energy.VF.LV, 2,
            "Cuts plates into gears, foil, and precision parts");
    public static final Machine MIXER = register("Mixer", Energy.VF.LV, 1,
            "Mixes alloy and electronic powders");
    public static final Machine CIRCUIT_ASSEMBLER = register("Circuit Assembler", Energy.VF.LV, 2,
            "Builds circuits from boards, wire, and electronic components")
            .setFamily("Assembler", MachineVariant.SINGLE_BLOCK);
    public static final Machine CHEMICAL_REACTOR = register("Chemical Reactor", Energy.VF.LV, 1,
            "Performs item-based chemical and polymer reactions")
            .setFluidCapacity(64_000);
    public static final Machine CENTRIFUGE = register("Centrifuge", Energy.VF.LV, 2,
            "Separates mixed dusts into their constituent materials");
    public static final Machine ELECTROLYZER = register("Electrolyzer", Energy.VF.LV, 1,
            "Separates compounds using controlled electrolysis").setFluidCapacity(64_000);
    public static final Machine FUSION_REACTOR = register("Fusion Reactor", Energy.VF.HV, 1,
            "Uses high-energy confinement to produce hydrogen plasma from hydrogen feedstock")
            .setFluidCapacity(64_000);
    public static final Machine ORE_WASHER = register("Ore Washer", Energy.VF.LV, 1,
            "Washes and classifies crushed ore before concentration").setFluidCapacity(64_000);
    public static final Machine DISTILLATION_COLUMN = register("Distillation Column", Energy.VF.LV, 1,
            "Separates volatile mixtures and liquefied industrial gases").setFluidCapacity(64_000);
    public static final Machine COKE_OVEN = register("Coke Oven", Energy.VF.LV, 1,
            "Carbonizes coal and recovers condensable coal-tar feedstocks").setFluidCapacity(64_000);
    public static final Machine BLAST_FURNACE = register("Blast Furnace", Energy.VF.HV, 1,
            "Processes refractory metals and advanced alloys");
    public static final Machine ELECTRIC_BLAST_FURNACE = new Machine("Electric Blast Furnace",
            Energy.VF.HV.getVoltage())
            .setCount(0)
            .setMaxParallel(32)
            .setVoltageTier(Energy.VF.HV)
            .setMaximumOperatingTier(Energy.VF.MAX)
            .setOverclockingEnabled(true)
            .setFamily("Electric Blast Furnace", MachineVariant.MULTIBLOCK)
            .setDescription("A coil-heated multiblock furnace for high-temperature smelting")
            .setRequiredCircuit(Progression.Tier.HV.circuitName())
            .defineMultiblock(StructureDefinition.builder("Electric Blast Furnace")
                    .requires(MachinePart.CASING, 8)
                    .requiresCasing("Wrought Iron Casing", 8)
                    .requires(MachinePart.HEATING_COIL, HeatingCoil.BLOCKS_PER_SET)
                    .requires(MachinePart.ENERGY_INPUT, 1)
                    .requires(MachinePart.ITEM_INPUT, 1)
                    .requires(MachinePart.ITEM_OUTPUT, 1)
                    .requiresAbilities(MachineAbility.ENERGY_INPUT, MachineAbility.ITEM_INPUT, MachineAbility.ITEM_OUTPUT)
                    .tierRange(Energy.VF.HV.ordinal(), Energy.VF.MAX.ordinal())
                    .maximumParts(24)
                    .build(), Energy.VF.HV.ordinal())
            .supportsHeatingCoils();
    public static final Machine ADVANCED_ASSEMBLER = register("Advanced Circuit Assembler", Energy.VF.EV, 4,
            "Assembles advanced electronics from previous-tier circuits");
    public static final Machine ASSEMBLY_LINE = register("Assembly Line", Energy.VF.IV, 8,
            "Coordinates high-throughput multi-component manufacturing");
    public static final Machine INDUSTRIAL_FURNACE = register("Industrial Furnace", Energy.VF.LuV, 16,
            "Runs large-scale high-temperature material processing");
    public static final Machine TRANSDIMENSIONAL_REACTOR = register("Transdimensional Reactor", Energy.VF.ZPM, 24,
            "Stabilizes input matter across a deliberately narrow dimensional seam");
    public static final Machine QUANTUM_FABRICATOR = register("Quantum Fabricator", Energy.VF.UV, 16,
            "Synthesizes rare materials from carefully prepared precursors");
    public static final Machine EVENT_HORIZON_FORGE = register("Event Horizon Forge", Energy.VF.UHV, 24,
            "Compresses engineered matter just short of an inconvenient singularity");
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
    public static final List<Machine> LARGE_PRODUCTION_MACHINES = createLargeProductionMachines();
    public static final List<Machine> LARGE_GENERATORS = createLargeGenerators();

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
        List<Machine> singles = MachineRegistry.all().stream()
                .filter(machine -> machine.getRole() == MachineRole.PRODUCTION
                        && machine.getVariant() == MachineVariant.SINGLE_BLOCK
                        && machine != TEST_MACHINE)
                .toList();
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
            largeMachine.setDisplayName("Large " + single.displayName());
            if (single.getFluidTank().capacity() > 0) {
                largeMachine.setFluidCapacity(single.getFluidTank().capacity());
            }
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
            largeMachine.defineMultiblock(structure.build(), single.getVoltageTier().ordinal());
            large.add(largeMachine);
            existingMultiblockFamilies.add(single.getFamily());
        }
        return List.copyOf(large);
    }

    private static List<Machine> createLargeGenerators() {
        List<Machine> singles = MachineRegistry.all().stream()
                .filter(machine -> machine.isGenerator() && machine.getVariant() == MachineVariant.SINGLE_BLOCK)
                .collect(java.util.stream.Collectors.toMap(Machine::getFamily, machine -> machine,
                        (first, _) -> first, java.util.LinkedHashMap::new))
                .values().stream().toList();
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
        storage.setEnergyStorage(capacity, tier.getVoltage());
        return storage;
    }
}
