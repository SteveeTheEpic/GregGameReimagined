package de.stevee.greggame.domain.crafting.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeCatalog;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;

import java.util.List;

/** Connected chemical, refining, semiconductor, and electrochemical production routes. */
public final class IndustrialRecipes {
    private IndustrialRecipes() { }

    public static void register() {
        registerChemicalFeedstocks();
        registerChemicalProduction();
        registerMaterialRefining();
        registerElectronics();
    }

    private static void registerChemicalFeedstocks() {
        add("Boiler Steam Generation", "Power generation", Machines.BOILER,
                Progression.Tier.ULV, 0, 1_000, List.of(stack(Items.Coal, 1)),
                List.of(f(Fluids.WATER, 1_000)), List.of(), List.of(f(Fluids.STEAM, 1_000)));
        add("Atmospheric Fractionation", "Gas separation", Machines.DISTILLATION_COLUMN,
                Progression.Tier.LV, 8, 1_200, List.of(), List.of(f(Fluids.AIR, 10_000)),
                List.of(), List.of(f(Fluids.NITROGEN, 7_800), f(Fluids.OXYGEN, 2_100),
                        f(Fluids.WASTE_FLUID, 100)));
        add("Brine Electrolysis", "Electrochemistry", Machines.ELECTROLYZER,
                Progression.Tier.LV, 16, 1_800, List.of(stack(Items.Salt, 2)),
                List.of(f(Fluids.WATER, 2_000)), List.of(),
                List.of(f(Fluids.HYDROGEN, 2_000), f(Fluids.CHLORINE, 1_000),
                        f(Fluids.CAUSTIC_SOLUTION, 2_000)));
        add("Ammonia Synthesis", "Chemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.LV, 16, 900, List.of(),
                List.of(f(Fluids.NITROGEN, 1_000), f(Fluids.HYDROGEN, 3_000)), List.of(),
                List.of(f(Fluids.AMMONIA, 2_000)));
        add("Nitric Acid Synthesis", "Chemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.LV, 16, 1_000, List.of(),
                List.of(f(Fluids.AMMONIA, 1_000), f(Fluids.OXYGEN, 2_000)), List.of(),
                List.of(f(Fluids.NITRIC_ACID, 1_000), f(Fluids.WATER, 1_000)));
        add("Benzene Nitration", "Chemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.LV, 16, 1_100, List.of(),
                List.of(f(Fluids.BENZENE, 1_000), f(Fluids.NITRIC_ACID, 1_000)), List.of(),
                List.of(f(Fluids.NITROBENZENE, 1_000), f(Fluids.WATER, 1_000)));
        add("Hydrochloric Acid Synthesis", "Chemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 800, List.of(),
                List.of(f(Fluids.HYDROGEN, 1_000), f(Fluids.CHLORINE, 1_000)), List.of(),
                List.of(f(Fluids.HYDROCHLORIC_ACID, 2_000)));
        add("Water Vaporization", "Chemical processing", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 16, 600, List.of(), List.of(f(Fluids.WATER, 1_000)), List.of(),
                List.of(f(Fluids.STEAM, 1_000)));
        add("Sulfur Roasting", "Chemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 900, List.of(stack(Items.Sulfur, 1)),
                List.of(f(Fluids.OXYGEN, 1_000)), List.of(),
                List.of(f(Fluids.SULFUR_DIOXIDE, 1_000)));
        add("Contact Process Oxidation", "Chemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_000, List.of(),
                List.of(f(Fluids.SULFUR_DIOXIDE, 2_000), f(Fluids.OXYGEN, 1_000)), List.of(),
                List.of(f(Fluids.SULFUR_TRIOXIDE, 2_000)));
        add("Sulfur Trioxide Absorption", "Chemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 800, List.of(),
                List.of(f(Fluids.SULFUR_TRIOXIDE, 1_000), f(Fluids.WATER, 1_000)), List.of(),
                List.of(f(Fluids.SULFURIC_ACID, 1_000)));
        add("Acid Neutralization and Salt Recovery", "Chemical recovery", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 24, 700,
                List.of(), List.of(f(Fluids.HYDROCHLORIC_ACID, 1_000),
                        f(Fluids.CAUSTIC_SOLUTION, 1_000)),
                List.of(stack(Items.Salt, 1)), List.of(f(Fluids.WATER, 1_000)));
        add("Coal Carbonization and Tar Recovery", "Coking and refining", Machines.COKE_OVEN,
                Progression.Tier.ULV, 0, 1_500, List.of(stack(Items.Coal, 2)), List.of(),
                List.of(stack(Items.Coke, 1)), List.of(f(Fluids.COAL_TAR, 1_000)));
        add("Coal Tar Fractionation", "Distillation", Machines.DISTILLATION_COLUMN,
                Progression.Tier.ULV, 0, 1_200, List.of(), List.of(f(Fluids.COAL_TAR, 1_000)),
                List.of(), List.of(f(Fluids.BENZENE, 500), f(Fluids.WASTE_FLUID, 500)));
        add("Crude Oil Fractionation", "Petroleum refining", Machines.DISTILLATION_COLUMN,
                Progression.Tier.LV, 24, 1_500, List.of(), List.of(f(Fluids.CRUDE_OIL, 5_000)),
                List.of(stack(Items.RefinedGeneratorFuel, 2)),
                List.of(f(Fluids.NAPHTHA, 2_000), f(Fluids.WASTE_FLUID, 1_000)));
        add("Naphtha Steam Cracking", "Petrochemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_400, List.of(),
                List.of(f(Fluids.NAPHTHA, 1_000), f(Fluids.STEAM, 1_000)), List.of(),
                List.of(f(Fluids.ETHYLENE, 500), f(Fluids.BUTADIENE, 200),
                        f(Fluids.HYDROGEN, 100), f(Fluids.WASTE_FLUID, 200)));
        add("Styrene Monomer Synthesis", "Petrochemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_200, List.of(),
                List.of(f(Fluids.BENZENE, 500), f(Fluids.ETHYLENE, 500)), List.of(),
                List.of(f(Fluids.STYRENE, 500)));
        add("Synthetic Rubber Emulsion Polymerization", "Polymer processing",
                Machines.CHEMICAL_REACTOR, Progression.Tier.MV, 48, 1_800, List.of(),
                List.of(f(Fluids.BUTADIENE, 500), f(Fluids.STYRENE, 500),
                        f(Fluids.WATER, 1_000)), List.of(),
                List.of(f(Fluids.RUBBER_SOLUTION, 1_000)));
        add("Natural Latex Washing", "Polymer processing", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 24, 900, List.of(stack(Items.Rubber, 1)),
                List.of(f(Fluids.WATER, 1_000)), List.of(), List.of(f(Fluids.RUBBER_SOLUTION, 1_000)));
        add("Latex Coagulation and Vulcanization", "Polymer processing", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_200, List.of(stack(Items.Sulfur, 1)),
                List.of(f(Fluids.RUBBER_SOLUTION, 1_000), f(Fluids.HYDROCHLORIC_ACID, 100)),
                List.of(stack(Items.RubberSheet, 1)), List.of(f(Fluids.WASTE_FLUID, 100)));
        add("Photoresist Formulation", "Polymer processing", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 24, 1_200, List.of(),
                List.of(f(Fluids.STYRENE, 500), f(Fluids.BENZENE, 500)),
                List.of(), List.of(f(Fluids.PHOTORESIST, 500)));
        add("Semiconductor Etchant Formulation", "Chemical processing", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 24, 700, List.of(),
                List.of(f(Fluids.HYDROCHLORIC_ACID, 500), f(Fluids.WATER, 500)), List.of(),
                List.of(f(Fluids.ETCHANT, 1_000)));
        add("Wastewater Neutralization and Recovery", "Chemical recovery",
                Machines.CHEMICAL_REACTOR, Progression.Tier.MV, 24, 800,
                List.of(stack(Items.Limestone, 1)),
                List.of(f(Fluids.WASTE_FLUID, 1_000)), List.of(stack(Items.LimeSludge, 1)),
                List.of(f(Fluids.WATER, 500)));
        add("Phosphate Reduction", "Chemical feedstocks", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_600,
                List.of(stack(Items.PhosphateOre, 2), stack(Items.Coke, 1)), List.of(),
                List.of(stack(Items.Phosphorus, 1)), List.of(f(Fluids.CARBON_DIOXIDE, 1_000)));
        add("Phosphine Dopant Synthesis", "Chemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 900, List.of(stack(Items.Phosphorus, 1)),
                List.of(f(Fluids.HYDROGEN, 1_000)), List.of(),
                List.of(f(Fluids.PHOSPHINE, 1_000)));
        add("Hydrogen Plasma Production", "Plasma technology", Machines.FUSION_REACTOR,
                Progression.Tier.MV, 96, 2_000, List.of(),
                List.of(f(Fluids.HYDROGEN, 2_000)), List.of(),
                List.of(f(Fluids.HYDROGEN_PLASMA, 1_000)));
    }

    private static void registerChemicalProduction() {
        add("Iron Reduction and Slag Tapping", "Smelting", Machines.FURNACE,
                Progression.Tier.ULV, 0, 1_000,
                List.of(stack(item("Iron Dust"), 1), stack(Items.Coke, 1),
                        stack(Items.Limestone, 1)), List.of(),
                List.of(stack(item("Iron Ingot"), 1), stack(Items.IronSlag, 1)), List.of());
        add("Copper Ore Washing", "Ore beneficiation", Machines.ORE_WASHER,
                Progression.Tier.LV, 16, 900, List.of(stack(item("Copper Ore"), 1)),
                List.of(f(Fluids.WATER, 1_000)),
                List.of(stack(Items.CopperConcentrate, 1), stack(Items.CopperTailings, 1)), List.of());
        add("Copper Concentrate Leaching", "Hydrometallurgy", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_200, List.of(stack(Items.CopperConcentrate, 1)),
                List.of(f(Fluids.HYDROCHLORIC_ACID, 1_000)),
                List.of(stack(Items.CopperChloride, 1)), List.of(f(Fluids.WASTE_FLUID, 500)));
        add("Copper Chloride Electrowinning", "Electrochemistry", Machines.ELECTROLYZER,
                Progression.Tier.MV, 48, 1_400, List.of(stack(Items.CopperChloride, 1)), List.of(),
                List.of(stack(item("Copper Dust"), 1)), List.of(f(Fluids.CHLORINE, 1_000)));
        add("Bayer Digestion", "Hydrometallurgy", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_400, List.of(stack(item("Aluminium Ore"), 1)),
                List.of(f(Fluids.CAUSTIC_SOLUTION, 1_000)),
                List.of(), List.of(f(Fluids.SODIUM_ALUMINATE_SOLUTION, 750),
                        f(Fluids.WASTE_FLUID, 250)));
        add("Alumina Precipitation", "Chemical separation", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_000, List.of(),
                List.of(f(Fluids.SODIUM_ALUMINATE_SOLUTION, 750), f(Fluids.WATER, 1_000)),
                List.of(stack(Items.Alumina, 1)),
                List.of(f(Fluids.WASTE_FLUID, 500)));
        add("Hall-Heroult Aluminium Reduction", "Electrochemistry", Machines.ELECTROLYZER,
                Progression.Tier.MV, 64, 1_800,
                List.of(stack(Items.Alumina, 1), stack(Items.Cryolite, 1), stack(Items.Coke, 1)),
                List.of(), List.of(stack(item("Aluminium Dust"), 1)),
                List.of(f(Fluids.CARBON_DIOXIDE, 1_000)));
    }

    private static void registerMaterialRefining() {
        add("Silica Carbothermic Reduction", "High-temperature reduction", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 64, 1_800,
                List.of(stack(Items.Quartz, 1), stack(Items.Coke, 2)), List.of(),
                List.of(stack(Items.MetallurgicalSilicon, 1)),
                List.of(f(Fluids.CARBON_MONOXIDE, 2_000)));
        add("Trichlorosilane Formation", "Semiconductor purification", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_400, List.of(stack(Items.MetallurgicalSilicon, 1)),
                List.of(f(Fluids.HYDROCHLORIC_ACID, 3_000)), List.of(),
                List.of(f(Fluids.TRICHLOROSILANE, 1_000), f(Fluids.HYDROGEN, 1_000)));
        add("Trichlorosilane Fractional Distillation", "Semiconductor purification",
                Machines.DISTILLATION_COLUMN, Progression.Tier.LV, 24, 1_600, List.of(),
                List.of(f(Fluids.TRICHLOROSILANE, 1_000)), List.of(),
                List.of(f(Fluids.PURIFIED_TRICHLOROSILANE, 950), f(Fluids.WASTE_FLUID, 50)));
        add("Polycrystalline Silicon Deposition", "Semiconductor purification",
                Machines.CHEMICAL_REACTOR, Progression.Tier.MV, 48, 1_800, List.of(),
                List.of(f(Fluids.PURIFIED_TRICHLOROSILANE, 1_000), f(Fluids.HYDROGEN, 1_000)),
                List.of(stack(Items.PurifiedSilicon, 1)),
                List.of(f(Fluids.HYDROCHLORIC_ACID, 3_000)));
        add("Silicon Wafer Slicing", "Semiconductor substrates", Machines.CUTTER,
                Progression.Tier.LV, 16, 1_200, List.of(stack(Items.PurifiedSilicon, 1)), List.of(),
                List.of(stack(Items.SiliconWafer, 2)), List.of());
        add("Silicon Wafer Doping", "Semiconductor fabrication", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_500, List.of(stack(Items.SiliconWafer, 1)),
                List.of(f(Fluids.PHOSPHINE, 25), f(Fluids.NITROGEN, 975)),
                List.of(stack(Items.DopedSiliconWafer, 1)), List.of(f(Fluids.NITROGEN, 975)));
        add("Lithography Mask Preparation", "Semiconductor fabrication", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 700,
                List.of(stack(Items.Glass, 1), stack(Items.CircuitBoard, 1)), List.of(),
                List.of(stack(Items.LithographyMask, 1)), List.of());
        add("Photoresist Coating", "Semiconductor fabrication", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_000, List.of(stack(Items.DopedSiliconWafer, 1)),
                List.of(f(Fluids.PHOTORESIST, 250)),
                List.of(stack(Items.ResistCoatedSiliconWafer, 1)), List.of());
        add("Photolithography and Etching", "Semiconductor fabrication", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 64, 1_800,
                List.of(stack(Items.ResistCoatedSiliconWafer, 1), stack(Items.LithographyMask, 1)),
                List.of(f(Fluids.ETCHANT, 100)),
                List.of(stack(Items.PhotolithographedWafer, 1)), List.of(f(Fluids.WASTE_FLUID, 100)));
        add("Semiconductor Diode Packaging", "Electronics", Machines.CIRCUIT_ASSEMBLER,
                Progression.Tier.MV, 32, 1_200,
                List.of(stack(Items.PhotolithographedWafer, 1), stack(item("Copper Wire"), 1)),
                List.of(), List.of(stack(Items.Diode, 2)), List.of());
        add("Transistor Fabrication and Packaging", "Semiconductor fabrication",
                Machines.CIRCUIT_ASSEMBLER, Progression.Tier.MV, 48, 1_500,
                List.of(stack(Items.PhotolithographedWafer, 1), stack(item("Gold Wire"), 1)),
                List.of(), List.of(stack(Items.Transistor, 2)), List.of());
        add("Integrated Circuit Assembly", "Electronics", Machines.CIRCUIT_ASSEMBLER,
                Progression.Tier.MV, 64, 2_000,
                List.of(stack(Items.Transistor, 2), stack(Items.Diode, 1),
                        stack(Items.PrintedCircuitBoard, 1), stack(item("Gold Fine Wire"), 2)),
                List.of(), List.of(stack(Items.IntegratedCircuit, 1)), List.of());
    }

    private static void registerElectronics() {
        add("Circuit Board Substrate", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 700,
                List.of(stack(Items.Glass, 1), stack(Items.RubberSheet, 1),
                        stack(item("Copper Foil"), 1)), List.of(),
                List.of(stack(Items.CircuitBoard, 1)), List.of());
        add("Printed Circuit Board Lamination", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 600,
                List.of(stack(Items.CircuitBoard, 1), stack(item("Copper Foil"), 2)), List.of(),
                List.of(stack(Items.PrintedCircuitBoard, 1)), List.of());
        add("Carbon Film Resistor Manufacture", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 500,
                List.of(stack(Items.Charcoal, 1), stack(item("Copper Wire"), 1), stack(Items.Glass, 1)),
                List.of(), List.of(stack(Items.Resistor, 2)), List.of());
        add("Ceramic Capacitor Manufacture", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 500,
                List.of(stack(Items.Glass, 1), stack(item("Copper Foil"), 1)), List.of(),
                List.of(stack(Items.Capacitor, 2)), List.of());
        add("Basic Electronic Assembly", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 800,
                List.of(stack(Items.PrintedCircuitBoard, 1), stack(Items.Resistor, 2),
                        stack(Items.Capacitor, 1), stack(item("Copper Foil"), 1)), List.of(),
                List.of(stack(Items.BasicComponent, 1)), List.of());
        add("Advanced Electronic Assembly", "Advanced electronics", Machines.CIRCUIT_ASSEMBLER,
                Progression.Tier.MV, 64, 1_200,
                List.of(stack(Items.PrintedCircuitBoard, 1), stack(Items.Transistor, 2),
                        stack(Items.Diode, 1), stack(Items.IntegratedCircuit, 1),
                        stack(item("Gold Fine Wire"), 2)), List.of(),
                List.of(stack(Items.AdvancedComponent, 1)), List.of());
        add("Lead-Acid Battery Cell", "Battery chemistry", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_200, List.of(stack(item("Lead Plate"), 2)),
                List.of(f(Fluids.SULFURIC_ACID, 1_000)),
                List.of(stack(Items.BatteryCell, 1)), List.of(f(Fluids.WASTE_FLUID, 500)));
    }

    private static void add(String id, String category, Machine machine, Progression.Tier tier,
                            long energyPerTick, long durationTicks,
                            List<Recipe.Stack> itemInputs, List<FluidAmount> fluidInputs,
                            List<Recipe.Stack> itemOutputs, List<FluidAmount> fluidOutputs) {
        int ticks = Recipe.durationTicks(durationTicks);
        Recipe.Builder builder = Recipe.builder(id).category(category)
                .realismTier(RealismTier.forProcess(category, id, tier))
                .machine(machine).tier(tier)
                .energy(Recipe.euPerTickFromTotalEnergy(
                        energyPerTick, Recipe.legacyPowerTicks(durationTicks)))
                .duration(ticks).parallel(1);
        itemInputs.forEach(input -> builder.input(input.item(), input.quantity()));
        fluidInputs.forEach(input -> builder.fluidInput(input.fluid(), input.quantity()));
        itemOutputs.forEach(output -> builder.output(output.item(), output.quantity()));
        fluidOutputs.forEach(output -> builder.fluidOutput(output.fluid(), output.quantity()));
        RecipeRegistry.register(builder.build());
        RecipeCatalog.record(category);
    }

    private static Recipe.Stack stack(Item item, int quantity) {
        return Recipe.stack(item, quantity);
    }

    private static Item item(String name) {
        return RecipeCatalog.item(name);
    }

    private static FluidAmount f(Fluid fluid, long quantity) {
        return new FluidAmount(fluid, quantity);
    }

    private record FluidAmount(Fluid fluid, long quantity) { }
}
