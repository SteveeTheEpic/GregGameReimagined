package de.stevee.greggame.data.recipe;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeCatalog;
import de.stevee.greggame.domain.crafting.RealismTier;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemStack;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;

import java.util.List;

/** Connected chemical, refining, semiconductor, and electrochemical production routes. */
import java.util.function.Consumer;

final class IndustrialRecipes {
    private final Consumer<Recipe> output;

    IndustrialRecipes(Consumer<Recipe> output) {
        this.output = output;
    }

    void generate() {
        registerChemicalFeedstocks();
        registerChemicalProduction();
        registerMaterialRefining();
        registerElectronics();
        registerEarlyTierSpecialties();
        registerProcessPlants();
    }

    private void registerProcessPlants() {
        output.accept(Recipe.builder("Continuous Coke Steam")
                .category("Power generation").machine(Machines.COKE_STEAM_PLANT)
                .tier(Progression.Tier.ULV).energy(Recipe.euPerTick(Progression.Tier.ULV)).duration(80).parallel(4)
                .input(Items.Coke.getAmount(2)).fluidInput(Fluids.WATER, 8_000)
                .fluidOutput(Fluids.STEAM, 8_000).build());
        output.accept(Recipe.builder("Wet Copper Ore Concentration")
                .category("Ore processing").machine(Machines.ORE_RECOVERY_WORKS)
                .tier(Progression.Tier.MV).energy(Recipe.euPerTick(Progression.Tier.MV)).duration(90).parallel(8)
                .input(Items.COPPER_ORE.getAmount(2)).fluidInput(Fluids.WATER, 500)
                .output(Items.COPPER_DUST.getAmount(5)).output(Items.IRON_DUST.getAmount(1))
                .fluidOutput(Fluids.WASTE_FLUID, 250).build());
        output.accept(Recipe.builder("Multi-cut Petroleum Refining")
                .category("Petroleum refining").machine(Machines.FRACTIONATION_WORKS)
                .tier(Progression.Tier.HV).energy(Recipe.euPerTick(Progression.Tier.HV)).duration(120).parallel(8)
                .fluidInput(Fluids.CRUDE_OIL, 6_000).fluidInput(Fluids.STEAM, 1_000)
                .fluidOutput(Fluids.BENZENE, 2_000).fluidOutput(Fluids.NAPHTHA, 2_000)
                .fluidOutput(Fluids.ETHYLENE, 1_000).fluidOutput(Fluids.WASTE_FLUID, 1_000).build());
        output.accept(Recipe.builder("Controlled-atmosphere Wafer Patterning")
                .category("Semiconductor fabrication").machine(Machines.WAFER_FABRICATION_SUITE)
                .tier(Progression.Tier.HV).energy(Recipe.euPerTick(Progression.Tier.HV)).duration(100).parallel(8)
                .input(Items.ResistCoatedSiliconWafer.getAmount(4)).input(Items.LithographyMask.getAmount(1))
                .fluidInput(Fluids.ETCHANT, 400).fluidInput(Fluids.NITROGEN, 500)
                .output(Items.PhotolithographedWafer.getAmount(4)).fluidOutput(Fluids.WASTE_FLUID, 400).build());
        output.accept(Recipe.builder("Hot Titanium Billet Smelting")
                .category("Smelting").machine(Machines.ELECTRIC_BLAST_FURNACE)
                .tier(Progression.Tier.HV).energy(Recipe.euPerTick(Progression.Tier.HV)).duration(130).parallel(4).coilTemperature(1_800)
                .input(Items.TITANIUM_DUST.getAmount(2)).output(Items.VACUUM_HOT_TITANIUM.getAmount(2)).build());
        output.accept(Recipe.builder("Nitrogen Vacuum Quench")
                .category("Metallurgy").machine(Machines.VACUUM_QUENCH_CHAMBER)
                .tier(Progression.Tier.HV).energy(Recipe.euPerTick(Progression.Tier.HV)).duration(70).parallel(8)
                .input(Items.VACUUM_HOT_TITANIUM.getAmount(2)).fluidInput(Fluids.NITROGEN, 500)
                .output(Items.TITANIUM_INGOT.getAmount(2)).fluidOutput(Fluids.NITROGEN, 450).build());
        output.accept(Recipe.builder("Laminated Titanium Casing Forming")
                .category("Tier progression / casings").machine(Machines.COMPOUND_FORMING_PRESS)
                .tier(Progression.Tier.EV).energy(Recipe.euPerTick(Progression.Tier.EV)).duration(100).parallel(16)
                .unlock(Progression.tierKey(Progression.Tier.EV, "parts"))
                .input(Items.TITANIUM_PLATE.getAmount(4)).input(Items.HV_CASING.getAmount(1))
                .input(Items.PolyethyleneSheet.getAmount(1)).output(Items.EV_CASING.getAmount(3)).build());
    }

    private void registerEarlyTierSpecialties() {
        add("Coke-fired Steam", "Power generation", Machines.BOILER, Progression.Tier.ULV, 0, 1_000,
                List.of(Items.Coke.getAmount(1)), List.of(f(Fluids.WATER, 4_000)),
                List.of(), List.of(f(Fluids.STEAM, 4_000)));
        add("Petroleum Aromatics Recovery", "Petroleum refining", Machines.DISTILLATION_COLUMN,
                Progression.Tier.LV, 24, 1_200, List.of(), List.of(f(Fluids.NAPHTHA, 1_000)),
                List.of(), List.of(f(Fluids.BENZENE, 500), f(Fluids.WASTE_FLUID, 500)));
        add("Polyethylene Sheet Polymerization", "Polymer processing", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 64, 1_600, List.of(),
                List.of(f(Fluids.ETHYLENE, 1_000), f(Fluids.OXYGEN, 250)),
                List.of(Items.PolyethyleneSheet.getAmount(2)), List.of());
        add("Polyethylene Printed Boards", "Electronics", Machines.CIRCUIT_ASSEMBLER,
                Progression.Tier.MV, 64, 1_400, List.of(Items.PolyethyleneSheet.getAmount(1),
                        item("Copper Foil").getAmount(2)), List.of(),
                List.of(Items.PrintedCircuitBoard.getAmount(4)), List.of());
        add("Titanium Chassis Batch", "Tier progression / casings", Machines.ADVANCED_ASSEMBLER,
                Progression.Tier.EV, 256, 1_800, List.of(item("Titanium Plate").getAmount(4),
                        Items.HV_CASING.getAmount(1)), List.of(), List.of(Items.EV_CASING.getAmount(2)), List.of(),
                Progression.tierKey(Progression.Tier.EV, "parts"));
        add("Tungstensteel Chassis Batch", "Tier progression / casings", Machines.ASSEMBLY_LINE,
                Progression.Tier.IV, 1_024, 2_400, List.of(item("Tungstensteel Plate").getAmount(4),
                        Items.EV_CASING.getAmount(1)), List.of(), List.of(Items.IV_CASING.getAmount(2)), List.of(),
                Progression.tierKey(Progression.Tier.IV, "parts"));
    }

    private void registerChemicalFeedstocks() {
        add("Boiler Steam Generation", "Power generation", Machines.BOILER,
                Progression.Tier.ULV, 0, 160, List.of(Items.Coal.getAmount(1)),
                List.of(f(Fluids.WATER, 1_000)), List.of(), List.of(f(Fluids.STEAM, 4_000)));
        add("Steam Iron Ore Crushing", "Steam workshop", Machines.STEAM_WORKSHOP,
                Progression.Tier.ULV, 0, 100, List.of(Items.IRON_ORE.getAmount(1)),
                List.of(f(Fluids.STEAM, 1_000)), List.of(Items.IRON_DUST.getAmount(2)), List.of());
        add("Steam Copper Ore Crushing", "Steam workshop", Machines.STEAM_WORKSHOP,
                Progression.Tier.ULV, 0, 100, List.of(Items.COPPER_ORE.getAmount(1)),
                List.of(f(Fluids.STEAM, 1_000)), List.of(Items.COPPER_DUST.getAmount(2)), List.of(), "steam.refining");
        add("Steam Tin Ore Crushing", "Steam workshop", Machines.STEAM_WORKSHOP,
                Progression.Tier.ULV, 0, 100, List.of(Items.TIN_ORE.getAmount(1)),
                List.of(f(Fluids.STEAM, 1_000)), List.of(Items.TIN_DUST.getAmount(2)), List.of(), "steam.refining");
        add("Steam Turbine Rotor Balancing", "Steam workshop", Machines.STEAM_WORKSHOP,
                Progression.Tier.ULV, 0, 160, List.of(Items.IRON_ROTOR.getAmount(1), Items.BRONZE_PLATE.getAmount(1)),
                List.of(f(Fluids.STEAM, 2_000)), List.of(Items.STEAM_TURBINE_ROTOR.getAmount(1)), List.of(), "steam.refining");
        add("Atmospheric Fractionation", "Gas separation", Machines.DISTILLATION_COLUMN,
                Progression.Tier.LV, 8, 1_200, List.of(), List.of(f(Fluids.AIR, 10_000)),
                List.of(), List.of(f(Fluids.NITROGEN, 7_800), f(Fluids.OXYGEN, 2_100),
                        f(Fluids.WASTE_FLUID, 100)));
        add("Brine Electrolysis", "Electrochemistry", Machines.ELECTROLYZER,
                Progression.Tier.LV, 16, 1_800, List.of(Items.Salt.getAmount(2)),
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
                Progression.Tier.MV, 32, 900, List.of(Items.Sulfur.getAmount(1)),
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
                List.of(Items.Salt.getAmount(1)), List.of(f(Fluids.WATER, 1_000)));
        add("Coal Carbonization and Tar Recovery", "Coking and refining", Machines.COKE_OVEN,
                Progression.Tier.ULV, 0, 1_500, List.of(Items.Coal.getAmount(2)), List.of(),
                List.of(Items.Coke.getAmount(1)), List.of(f(Fluids.COAL_TAR, 1_000)));
        add("Coal Tar Fractionation", "Distillation", Machines.DISTILLATION_COLUMN,
                Progression.Tier.ULV, 0, 1_200, List.of(), List.of(f(Fluids.COAL_TAR, 1_000)),
                List.of(), List.of(f(Fluids.BENZENE, 500), f(Fluids.WASTE_FLUID, 500)));
        add("Crude Oil Fractionation", "Petroleum refining", Machines.DISTILLATION_COLUMN,
                Progression.Tier.LV, 24, 1_500, List.of(), List.of(f(Fluids.CRUDE_OIL, 5_000)),
                List.of(Items.RefinedGeneratorFuel.getAmount(2)),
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
                Progression.Tier.MV, 24, 900, List.of(Items.Rubber.getAmount(1)),
                List.of(f(Fluids.WATER, 1_000)), List.of(), List.of(f(Fluids.RUBBER_SOLUTION, 1_000)));
        add("Latex Coagulation and Vulcanization", "Polymer processing", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_200, List.of(Items.Sulfur.getAmount(1)),
                List.of(f(Fluids.RUBBER_SOLUTION, 1_000), f(Fluids.HYDROCHLORIC_ACID, 100)),
                List.of(Items.RubberSheet.getAmount(1)), List.of(f(Fluids.WASTE_FLUID, 100)));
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
                List.of(Items.Limestone.getAmount(1)),
                List.of(f(Fluids.WASTE_FLUID, 1_000)), List.of(Items.LimeSludge.getAmount(1)),
                List.of(f(Fluids.WATER, 500)));
        add("Phosphate Reduction", "Chemical feedstocks", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_600,
                List.of(Items.PhosphateOre.getAmount(2), Items.Coke.getAmount(1)), List.of(),
                List.of(Items.Phosphorus.getAmount(1)), List.of(f(Fluids.CARBON_DIOXIDE, 1_000)));
        add("Phosphine Dopant Synthesis", "Chemical synthesis", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 900, List.of(Items.Phosphorus.getAmount(1)),
                List.of(f(Fluids.HYDROGEN, 1_000)), List.of(),
                List.of(f(Fluids.PHOSPHINE, 1_000)));
        add("Hydrogen Plasma Production", "Plasma technology", Machines.FUSION_REACTOR,
                Progression.Tier.MV, 96, 2_000, List.of(),
                List.of(f(Fluids.HYDROGEN, 2_000)), List.of(),
                List.of(f(Fluids.HYDROGEN_PLASMA, 1_000)));
    }

    private void registerChemicalProduction() {
        add("Iron Reduction and Slag Tapping", "Smelting", Machines.FURNACE,
                Progression.Tier.ULV, 0, 1_000,
                List.of(item("Iron Dust").getAmount(1), Items.Coke.getAmount(1),
                        Items.Limestone.getAmount(1)), List.of(),
                List.of(item("Iron Ingot").getAmount(1), Items.IronSlag.getAmount(1)), List.of());
        add("Copper Ore Washing", "Ore beneficiation", Machines.ORE_WASHER,
                Progression.Tier.LV, 16, 900, List.of(item("Copper Ore").getAmount(1)),
                List.of(f(Fluids.WATER, 1_000)),
                List.of(Items.CopperConcentrate.getAmount(1), Items.CopperTailings.getAmount(1)), List.of());
        add("Copper Concentrate Leaching", "Hydrometallurgy", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_200, List.of(Items.CopperConcentrate.getAmount(1)),
                List.of(f(Fluids.HYDROCHLORIC_ACID, 1_000)),
                List.of(Items.CopperChloride.getAmount(1)), List.of(f(Fluids.WASTE_FLUID, 500)));
        add("Copper Chloride Electrowinning", "Electrochemistry", Machines.ELECTROLYZER,
                Progression.Tier.MV, 48, 1_400, List.of(Items.CopperChloride.getAmount(1)), List.of(),
                List.of(item("Copper Dust").getAmount(1)), List.of(f(Fluids.CHLORINE, 1_000)));
        add("Bayer Digestion", "Hydrometallurgy", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_400, List.of(item("Aluminium Ore").getAmount(1)),
                List.of(f(Fluids.CAUSTIC_SOLUTION, 1_000)),
                List.of(), List.of(f(Fluids.SODIUM_ALUMINATE_SOLUTION, 750),
                        f(Fluids.WASTE_FLUID, 250)));
        add("Alumina Precipitation", "Chemical separation", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_000, List.of(),
                List.of(f(Fluids.SODIUM_ALUMINATE_SOLUTION, 750), f(Fluids.WATER, 1_000)),
                List.of(Items.Alumina.getAmount(1)),
                List.of(f(Fluids.WASTE_FLUID, 500), f(Fluids.CAUSTIC_SOLUTION, 250)));
        add("Hall-Heroult Aluminium Reduction", "Electrochemistry", Machines.ELECTROLYZER,
                Progression.Tier.MV, 64, 1_800,
                List.of(Items.Alumina.getAmount(1), Items.Cryolite.getAmount(1), Items.Coke.getAmount(1)),
                List.of(), List.of(item("Aluminium Dust").getAmount(1)),
                List.of(f(Fluids.CARBON_DIOXIDE, 1_000)));
        add("Carbon Dioxide Capture and Soda Ash Recovery", "Chemical recovery", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_000, List.of(),
                List.of(f(Fluids.CARBON_DIOXIDE, 1_000), f(Fluids.CAUSTIC_SOLUTION, 1_000)),
                List.of(Items.SodaAsh.getAmount(1)), List.of(f(Fluids.WATER, 1_000)));
        Recipe.Builder glassBatch = Recipe.builder("Soda-Lime Glass Batch")
                .category("Glass forming").machine(Machines.ELECTRIC_BLAST_FURNACE)
                .tier(Progression.Tier.LV).energy(Recipe.euPerTick(Progression.Tier.LV))
                .duration(1_200).parallel(2)
                .coilTemperature(HeatingCoil.requiredTemperature(Progression.Tier.MV))
                .input(Items.Sand.getAmount(8)).input(Items.SodaAsh.getAmount(2))
                .output(Items.Glass.getAmount(12));
        output.accept(glassBatch.build());
    }

    private void registerMaterialRefining() {
        add("Silica Carbothermic Reduction", "High-temperature reduction", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 64, 1_800,
                List.of(Items.Quartz.getAmount(1), Items.Coke.getAmount(2)), List.of(),
                List.of(Items.MetallurgicalSilicon.getAmount(1)),
                List.of(f(Fluids.CARBON_MONOXIDE, 2_000)));
        add("Trichlorosilane Formation", "Semiconductor purification", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_400, List.of(Items.MetallurgicalSilicon.getAmount(1)),
                List.of(f(Fluids.HYDROCHLORIC_ACID, 3_000)), List.of(),
                List.of(f(Fluids.TRICHLOROSILANE, 1_000), f(Fluids.HYDROGEN, 1_000)));
        add("Trichlorosilane Fractional Distillation", "Semiconductor purification",
                Machines.DISTILLATION_COLUMN, Progression.Tier.LV, 24, 1_600, List.of(),
                List.of(f(Fluids.TRICHLOROSILANE, 1_000)), List.of(),
                List.of(f(Fluids.PURIFIED_TRICHLOROSILANE, 950), f(Fluids.WASTE_FLUID, 50)));
        add("Polycrystalline Silicon Deposition", "Semiconductor purification",
                Machines.CHEMICAL_REACTOR, Progression.Tier.MV, 48, 1_800, List.of(),
                List.of(f(Fluids.PURIFIED_TRICHLOROSILANE, 1_000), f(Fluids.HYDROGEN, 1_000)),
                List.of(Items.PurifiedSilicon.getAmount(1)),
                List.of(f(Fluids.HYDROCHLORIC_ACID, 3_000)));
        add("Silicon Wafer Slicing", "Semiconductor substrates", Machines.CUTTER,
                Progression.Tier.LV, 16, 1_200, List.of(Items.PurifiedSilicon.getAmount(1)), List.of(),
                List.of(Items.SiliconWafer.getAmount(2)), List.of());
        add("Silicon Wafer Doping", "Semiconductor fabrication", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_500, List.of(Items.SiliconWafer.getAmount(1)),
                List.of(f(Fluids.PHOSPHINE, 25), f(Fluids.NITROGEN, 975)),
                List.of(Items.DopedSiliconWafer.getAmount(1)), List.of(f(Fluids.NITROGEN, 975)));
        add("Lithography Mask Preparation", "Semiconductor fabrication", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 700,
                List.of(Items.Glass.getAmount(1), Items.CircuitBoard.getAmount(1)), List.of(),
                List.of(Items.LithographyMask.getAmount(1)), List.of());
        add("Photoresist Coating", "Semiconductor fabrication", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 48, 1_000, List.of(Items.DopedSiliconWafer.getAmount(1)),
                List.of(f(Fluids.PHOTORESIST, 250)),
                List.of(Items.ResistCoatedSiliconWafer.getAmount(1)), List.of());
        add("Photolithography and Etching", "Semiconductor fabrication", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 64, 1_800,
                List.of(Items.ResistCoatedSiliconWafer.getAmount(1), Items.LithographyMask.getAmount(1)),
                List.of(f(Fluids.ETCHANT, 100)),
                List.of(Items.PhotolithographedWafer.getAmount(1)), List.of(f(Fluids.WASTE_FLUID, 100)));
        add("Semiconductor Diode Packaging", "Electronics", Machines.CIRCUIT_ASSEMBLER,
                Progression.Tier.MV, 32, 1_200,
                List.of(Items.PhotolithographedWafer.getAmount(1), item("Copper Wire").getAmount(1)),
                List.of(), List.of(Items.Diode.getAmount(2)), List.of());
        add("Transistor Fabrication and Packaging", "Semiconductor fabrication",
                Machines.CIRCUIT_ASSEMBLER, Progression.Tier.MV, 48, 1_500,
                List.of(Items.PhotolithographedWafer.getAmount(1), item("Gold Wire").getAmount(1)),
                List.of(), List.of(Items.Transistor.getAmount(2)), List.of());
        add("Integrated Circuit Assembly", "Electronics", Machines.CIRCUIT_ASSEMBLER,
                Progression.Tier.MV, 64, 2_000,
                List.of(Items.Transistor.getAmount(2), Items.Diode.getAmount(1),
                        Items.PrintedCircuitBoard.getAmount(1), item("Gold Fine Wire").getAmount(2)),
                List.of(), List.of(Items.IntegratedCircuit.getAmount(1)), List.of());
    }

    private void registerElectronics() {
        add("Circuit Board Substrate", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 700,
                List.of(Items.Glass.getAmount(1), Items.RubberSheet.getAmount(1),
                        item("Copper Foil").getAmount(1)), List.of(),
                List.of(Items.CircuitBoard.getAmount(1)), List.of());
        add("Printed Circuit Board Lamination", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 600,
                List.of(Items.CircuitBoard.getAmount(1), item("Copper Foil").getAmount(2)), List.of(),
                List.of(Items.PrintedCircuitBoard.getAmount(1)), List.of());
        add("Printed Circuit Board Chemical Etching", "Electronics", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_200,
                List.of(Items.CircuitBoard.getAmount(3), item("Copper Foil").getAmount(6)),
                List.of(f(Fluids.ETCHANT, 1_000)),
                List.of(Items.PrintedCircuitBoard.getAmount(3), Items.CopperTailings.getAmount(2)),
                List.of(f(Fluids.WASTE_FLUID, 500)));
        add("Carbon Film Resistor Manufacture", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 500,
                List.of(Items.Charcoal.getAmount(1), item("Copper Wire").getAmount(1), Items.Glass.getAmount(1)),
                List.of(), List.of(Items.Resistor.getAmount(2)), List.of());
        add("Ceramic Capacitor Manufacture", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 500,
                List.of(Items.Glass.getAmount(1), item("Copper Foil").getAmount(1)), List.of(),
                List.of(Items.Capacitor.getAmount(2)), List.of());
        add("Basic Electronic Assembly", "Electronics", Machines.CRAFTING_TABLE,
                Progression.Tier.ULV, 0, 800,
                List.of(Items.PrintedCircuitBoard.getAmount(1), Items.Resistor.getAmount(2),
                        Items.Capacitor.getAmount(1), item("Copper Foil").getAmount(1)), List.of(),
                List.of(Items.BasicComponent.getAmount(1)), List.of());
        add("Advanced Electronic Assembly", "Advanced electronics", Machines.CIRCUIT_ASSEMBLER,
                Progression.Tier.MV, 64, 1_200,
                List.of(Items.PrintedCircuitBoard.getAmount(1), Items.Transistor.getAmount(2),
                        Items.Diode.getAmount(1), Items.IntegratedCircuit.getAmount(1),
                        item("Gold Fine Wire").getAmount(2)), List.of(),
                List.of(Items.AdvancedComponent.getAmount(1)), List.of());
        add("Lead-Acid Battery Cell", "Battery chemistry", Machines.CHEMICAL_REACTOR,
                Progression.Tier.MV, 32, 1_200, List.of(item("Lead Plate").getAmount(2)),
                List.of(f(Fluids.SULFURIC_ACID, 1_000)),
                List.of(Items.BatteryCell.getAmount(1)), List.of(f(Fluids.WASTE_FLUID, 500)));
    }

    private void add(String id, String category, Machine machine, Progression.Tier tier,
                            long energyPerTick, long durationTicks,
                            List<ItemStack> itemInputs, List<FluidAmount> fluidInputs,
                            List<ItemStack> itemOutputs, List<FluidAmount> fluidOutputs) {
        add(id, category, machine, tier, energyPerTick, durationTicks, itemInputs, fluidInputs,
                itemOutputs, fluidOutputs, null);
    }

    private void add(String id, String category, Machine machine, Progression.Tier tier,
                     long legacyEnergy, long durationTicks,
                     List<ItemStack> itemInputs, List<FluidAmount> fluidInputs,
                     List<ItemStack> itemOutputs, List<FluidAmount> fluidOutputs, String unlock) {
        int ticks = Recipe.durationTicks(durationTicks);
        Recipe.Builder builder = Recipe.builder(id).category(category)
                .realismTier(RealismTier.forProcess(category, id, tier))
                .machine(machine).tier(tier)
                .energy(Recipe.euPerTick(tier))
                .duration(ticks).parallel(1);
        itemInputs.forEach(input -> builder.input(input.item().getAmount(input.quantity())));
        fluidInputs.forEach(input -> builder.fluidInput(input.fluid(), input.quantity()));
        itemOutputs.forEach(output -> builder.output(output.item().getAmount(output.quantity())));
        fluidOutputs.forEach(output -> builder.fluidOutput(output.fluid(), output.quantity()));
        if (unlock != null) builder.unlock(unlock);
        output.accept(builder.build());
    }


    private static Item item(String name) {
        return RecipeCatalog.item(name);
    }

    private static FluidAmount f(Fluid fluid, long quantity) {
        return new FluidAmount(fluid, quantity);
    }

    private record FluidAmount(Fluid fluid, long quantity) { }
}
