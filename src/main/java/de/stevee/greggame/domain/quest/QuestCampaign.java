package de.stevee.greggame.domain.quest;

import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.ItemLogistics;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.GeologicalDeposit;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class QuestCampaign {
    private final List<QuestDefinition> quests = new ArrayList<>();

    private QuestCampaign() { }

    public static List<QuestDefinition> create() {
        QuestCampaign campaign = new QuestCampaign();
        campaign.addIntroduction();
        campaign.addTierCampaign();
        campaign.addSupportingLines();
        campaign.addFactoryChallenges();
        campaign.addProspecting();
        campaign.addIndustrialContracts();
        campaign.addNanoForge();
        campaign.addNanochipComplex();
        campaign.addStargateProject();
        return List.copyOf(campaign.quests);
    }

    private void addProspecting() {
        for (GeologicalDeposit deposit : GeologicalDeposit.values()) {
            add(deposit.questId(), deposit.surveyRecipe(),
                    "Build the " + Machines.resourceExtractor(deposit.tier()).displayName()
                            + " and run a prospecting batch to open this deposit. "
                            + "Each load yields " + deposit.yieldDescription() + " in "
                            + deposit.extractionTicks() + " base ticks."
                            + (deposit.waterPerBatch() > 0 ? " Supply " + deposit.waterPerBatch() + " mB of water per load." : ""),
                    "prospecting", "Prospecting", false, false, QuestDefinition.GoalMode.ALL,
                    goals(recipe(deposit.surveyRecipe(), "Survey " + deposit.siteName())),
                    deposit.unlock());
        }
    }

    private void addFactoryChallenges() {
        add("side.steam-demand", "Steam on Two Fronts",
                "Feed the steam workshop and turbine from one boiler. Keep coal and water stocked while both machines draw from the same supply.",
                "steam-age", "Steam Age", false, false, QuestDefinition.GoalMode.ALL,
                goals(batches("Boiler Steam Generation", 4, "Generate four boiler batches"),
                        batches("Steam Iron Ore Crushing", 4, "Crush four batches of iron ore with steam"),
                        new QuestGoal(QuestGoal.Type.GENERATOR_PRODUCED, Machines.GENERATORS.get(Tier.ULV).id(),
                                80, "Deliver 80 ticks of turbine power")), "factory.challenge.steam");
        add("side.lv-production-lines", "Steel and Insulation",
                "Use the blast furnace for steel and keep an independent Wire Mill supplied with copper wire and rubber sheets.",
                "tier-lv", "LV — Steel", false, false, QuestDefinition.GoalMode.ALL,
                goals(logisticsTransfer(Machines.ELECTRIC_BLAST_FURNACE, Machines.BENDER, Items.STEEL_INGOT, 16,
                                "Transfer 16 Steel Ingots from the EBF to the Bender"),
                        batches("Steel Plate Forming", 4, "Form four steel plate batches"),
                        batches("Copper Cable Insulation", 4, "Insulate four cable batches on the Wire Mill")), "factory.challenge.lv");
        add("side.mv-aluminium-throughput", "Aluminium at a Steady Rate",
                "Keep ore feeding through the Macerator, blast furnace and Bender. Give the Bender a destination for its plates to prevent output backup.",
                "tier-mv", "MV — Aluminium", false, false, QuestDefinition.GoalMode.ALL,
                goals(logisticsTransfer(Machines.MACERATOR, Machines.ELECTRIC_BLAST_FURNACE, Items.ALUMINIUM_DUST, 16,
                                "Move 16 Aluminium Dust onto the smelting line"),
                        logisticsTransfer(Machines.ELECTRIC_BLAST_FURNACE, Machines.BENDER, Items.ALUMINIUM_INGOT, 16,
                                "Move 16 Aluminium Ingots to the Bender"),
                        batches("Aluminium Plate Forming", 4, "Form four aluminium plate batches")), "factory.challenge.mv");
        add("side.hv-byproducts", "Keep Both Chemical Streams Moving",
                "Run aluminium reduction, recover its CO₂, and use the recovered Soda Ash in glass production. Leave tank capacity for the next reduction batch.",
                "tier-hv", "HV — Stainless Steel", false, false, QuestDefinition.GoalMode.ALL,
                goals(batches("Hall-Heroult Aluminium Reduction", 4, "Reduce four batches of alumina"),
                        batches("Carbon Dioxide Capture and Soda Ash Recovery", 4, "Capture four batches of CO₂"),
                        batches("Soda-Lime Glass Batch", 4, "Use four batches of Soda Ash in glassmaking")), "factory.challenge.hv");
        add("side.ev-titanium-throughput", "A Second Metallurgy Line",
                "Set up titanium billet smelting and nitrogen quenching beside the aluminium line. Watch both outputs and give the quench chamber room for recovered nitrogen.",
                "tier-ev", "EV — Titanium", false, false, QuestDefinition.GoalMode.ALL,
                goals(logisticsTransfer(Machines.ELECTRIC_BLAST_FURNACE, Machines.VACUUM_QUENCH_CHAMBER,
                                Items.VACUUM_HOT_TITANIUM, 24, "Transfer 24 hot billets to the quench chamber"),
                        batches("Nitrogen Vacuum Quench", 6, "Quench six batches of titanium"),
                        batches("Aluminium Plate Forming", 4, "Form four batches of aluminium plates")), "factory.challenge.ev");
        add("side.iv-shared-metallurgy", "Share the Forming Line",
                "Schedule aluminium and Tungstensteel through your blast furnace and Bender. Route both metals to the forming line and check how changing recipes affects upstream buffers.",
                "tier-iv", "IV — Tungstensteel", false, false, QuestDefinition.GoalMode.ALL,
                goals(logisticsTransfer(Machines.ELECTRIC_BLAST_FURNACE, Machines.BENDER, Items.ALUMINIUM_INGOT, 16,
                                "Route 16 Aluminium Ingots to forming"),
                        logisticsTransfer(Machines.ELECTRIC_BLAST_FURNACE, Machines.BENDER, Items.TUNGSTENSTEEL_INGOT, 16,
                                "Route 16 Tungstensteel Ingots to forming"),
                        batches("Tungstensteel Plate Forming", 4, "Form four Tungstensteel plate batches")), "factory.challenge.iv");
    }

    private void addIntroduction() {
        add("main.starter-wood", "A Place to Begin", "Gather wood with the starter Omni Tool.",
                "first-steps", "Stone Age", true, true,
                QuestDefinition.GoalMode.ALL, goals(item("Wood", 5, "Gather Wood x5")),
                "tools.starter");
        add("main.first-tools", "First Tools", "Turn planks into the first tool upgrade.",
                "first-steps", "Stone Age", true, true, QuestDefinition.GoalMode.ALL,
                goals(recipe("Omnitool Wooden", "Recipe the Wooden Omni Tool")),
                "tools.wooden");
        add("main.essentials", "Quarry Supplies", "Use the Wooden Omni Tool to gather cobblestone for a furnace.",
                "first-steps", "Stone Age", true, true, QuestDefinition.GoalMode.ALL,
                goals(item(Items.COBBLESTONE, 8, "Gather Cobblestone x8")),
                "materials.starter");
        add("main.workshop", "A Better Workshop", "Build a Furnace so basic materials can be smelted.",
                "first-steps", "Stone Age", true, true, QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.FURNACE, "Construct a Furnace")),
                "recipes.primitive-processing");
        add("main.fuel", "Steam for Power",
                "Hand-crush Copper and Tin Ore and smelt their dusts. Alloy three Copper Ingots with one Tin Ingot for bronze, then form plates for the Boiler. Collect water in the Boiler's Fluids panel and burn coal to fill its steam tank.",
                "steam-age", "Steam Age", true, true, QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.BOILER, "Construct a Boiler"),
                        recipe("Boiler Steam Generation", "Generate steam from coal and water")),
                "power.fuels");
        add("main.metals", "First Metals", "Recover Iron and Copper ingots from their ores.",
                "primitive-industry", "Primitive Industry", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(item("Iron Ingot", 2, "Produce Iron Ingots x2"),
                        item("Copper Ingot", 2, "Produce Copper Ingots x2")),
                "materials.metals");
        add("main.steam-workshop", "The Steam Workshop",
                guided("Build a Bronze Steam Workshop. In Fluids, connect it to your Boiler and give the Boiler coal and water. Steam crushes one Iron Ore into two dusts, twice the hand yield. Balance an Iron Rotor here before building your first turbine.",
                        "Steam turns the Boiler from a passive fuel test into a powered processing line, and doubles the iron yield over hand crushing.",
                        "A balanced Iron Rotor for the ULV Steam Turbine.",
                        "Keep enough steam for both the Workshop and the turbine; the first generator needs two full steam batches."),
                "steam-age", "Steam Age", true, true, QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.STEAM_WORKSHOP, "Build a Bronze Steam Workshop"),
                        recipe("Steam Iron Ore Crushing", "Run a steam-powered Iron Ore batch")),
                "steam.refining");
        add("main.steel", "Steel in the Fire", guided("Combine iron, coke, and limestone flux into the alloy that anchors the first factory. The LV Electric Blast Furnace later turns the same steel dust into a larger batch and recovers iron slag.",
                        "Steel is the structural material that moves the workshop from steam equipment to ULV machinery.",
                        "ULV casings and the Primitive Circuit.",
                        "Scale iron and coke into enough plates and circuits to assemble the Macerator and generator."),
                "primitive-industry", "Primitive Industry", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Steel Alloy Smelting", "Complete the Steel alloy smelting recipe")),
                Progression.tierKey(Tier.ULV, "parts"));
        add("main.ulv-parts", "Primitive Components",
                componentRoute(Tier.ULV) + " Use the Crafting Table to make the ULV casing and Primitive Circuit.",
                "primitive-industry", "Primitive Industry", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("ULV Casing", "Recipe a ULV Casing"),
                        recipe("Primitive Circuit", "Recipe a Primitive Circuit")),
                Progression.tierKey(Tier.ULV, "machines"));
        add("main.first-generator", "The First Generator",
                "Finish The Steam Workshop to learn rotor balancing. Use the balanced rotor to build the ULV Steam Turbine, then connect a Boiler in Fluids. A burn needs 8,000 mB of steam, so run at least two batches and leave enough steam for the turbine if the Workshop shares the same Boiler.",
                "power-generation", "Power Generation", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.GENERATORS.get(Progression.Tier.ULV), "Construct a ULV Generator"),
                        generator(Machines.GENERATORS.get(Progression.Tier.ULV),
                                "Supply the ULV Steam Turbine with steam and produce electricity")),
                Progression.tierKey(Tier.ULV, "power"),
                Progression.tierKey(Tier.LV, "parts"),
                Progression.tierKey(Tier.LV, "machines"), "energy.grid");
        add("main.powered-machine", "Commission the Workshop",
                "Bring the steam generator online, then use the Furnace to make Charcoal for steel production.",
                "power-generation", "Power Generation", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Charcoal", "Finish a batch of Charcoal in the Furnace")),
                "power.operation");
        add("main.stone", "Furnace Trial", "Turn cobblestone into stone in the furnace before moving on to steel.",
                "first-steps", "Stone Age", true, true, QuestDefinition.GoalMode.ALL,
                goals(recipe("Stone", "Complete the Stone recipe")),
                "materials.primitive");
        add("main.ulv-industry", "Industrial Foundations",
                "Construct a Macerator and successfully process a recipe with it.",
                "primitive-industry", "Primitive Industry", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.MACERATOR, "Construct a Macerator"),
                        operated(Machines.MACERATOR, "Successfully operate the Macerator")),
                Progression.tierKey(Tier.LV, "parts"));
    }

    private void addTierCampaign() {
        List<Progression.Tier> tiers = Progression.getInstance().getTiers();
        for (int index = 1; index < tiers.size(); index++) {
            Progression.Tier tier = tiers.get(index);
            String tierId = tier.name().toLowerCase(Locale.ROOT);
            String chapterId = "tier-" + tierId;
            String chapterName = tier.getVoltage() + " — " + tier.getCasingMaterial();
            String partsId = "main." + tierId + "-components";
            String infrastructureId = "main." + tierId + "-infrastructure";
            String operationId = "main." + tierId + "-factory";

            Machine componentStation = tier == Tier.LV ? Machines.CRAFTING_TABLE
                    : Progression.getInstance().stationFor(tiers.get(index - 1));
            String partsDescription = componentRoute(tier) + " Use " + componentStation.displayName()
                    + " to make the " + tier.getVoltage() + " casing and " + tier.circuitName() + ".";
            if (tier.bulkIronPerBatch() > 0) {
                partsDescription += " Pack iron and copper into Foundry Stock in the Event Horizon Forge."
                        + " Each component batch uses stock made from %,d iron and %,d copper ingots."
                        .formatted(tier.bulkIronPerBatch(), tier.bulkCopperPerBatch());
                if (tier == Tier.UEV) partsDescription += " Assemble Carbon Nanite seeds in the same forge for Exotic Circuits.";
            }
            Progression.Tier nextTier = index + 1 < tiers.size() ? tiers.get(index + 1) : null;
            partsDescription = guided(partsDescription,
                    "The casing and circuit are the control components that unlock " + tier.getVoltage()
                            + " production equipment.",
                    nextTier == null ? "The final voltage workstation and Maximum Alloy chain."
                            : "The " + tier.getVoltage() + " workstation, generator, and energy buffer.",
                    nextTier == null ? "Complete the Maximum Alloy chain and commission the final workstation."
                            : "Build a sustainable " + tier.getVoltage() + " power supply before the next tier's machines increase demand.");
            // Keep the original casing and circuit objective indices stable for in-progress saves.
            List<QuestGoal> componentGoals = new ArrayList<>(goals(
                    recipe(tier.name() + " Casing", "Recipe " + tier.getCasingMaterial() + " Casing"),
                    recipe(tier.circuitName(), "Recipe " + tier.circuitName())));
            if (tier == Tier.MV) {
                componentGoals.add(item(Items.ALUMINIUM_ORE, 1,
                        "Gather Aluminium Ore with the LV Omni Tool"));
                componentGoals.add(formed(Machines.ELECTRIC_BLAST_FURNACE,
                        "Form the EBF with Cupronickel Coils and LV item/energy hatches"));
                componentGoals.add(recipe("Aluminium Ore Crushing", "Crush Aluminium Ore into dust"));
                componentGoals.add(logisticsTransfer(Machines.MACERATOR, Machines.ELECTRIC_BLAST_FURNACE,
                        Items.ALUMINIUM_DUST, "Link Macerator output to EBF input and transfer Aluminium Dust"));
                componentGoals.add(recipe("Aluminium Dust Smelting", "Smelt Aluminium Dust in the formed EBF"));
                componentGoals.add(logisticsTransfer(Machines.ELECTRIC_BLAST_FURNACE, Machines.BENDER,
                        Items.ALUMINIUM_INGOT, "Link EBF output to Bender input and transfer Aluminium Ingots"));
                componentGoals.add(recipe("Aluminium Plate Forming", "Form Aluminium Plates on the powered Bender"));
            }
            add(partsId, tier.getVoltage() + " Components", partsDescription,
                    chapterId, chapterName, true, true, QuestDefinition.GoalMode.ALL,
                    componentGoals,
                    Progression.tierKey(tier, "machines"), Progression.tierKey(tier, "power"));

            addFuelQuest(tier, chapterId, chapterName);
            Machine station = Progression.getInstance().stationFor(tier);
            Machine generator = Machines.GENERATORS.get(tier);
            Machine storage = Machines.ENERGY_STORAGE.get(tier);
            List<QuestGoal> infrastructureGoals = new ArrayList<>(goals(
                    machine(station, "Construct " + station.displayName()),
                    machine(storage, "Construct " + storage.getName())));
            if (tier != Progression.Tier.ZPM) {
                infrastructureGoals.add(machine(generator, "Construct " + generator.getName()));
                infrastructureGoals.add(generator(generator,
                        "Fuel the generator and verify that it produces energy"));
            }
            if (station.isMultiblock()) {
                infrastructureGoals.add(formed(station,
                        "Form " + station.getName() + " with all required parts and abilities"));
            }
            infrastructureGoals.add(new QuestGoal(QuestGoal.Type.GRID_VOLTAGE,
                    tier.getVoltage().name(), 1, "Reach " + tier.getVoltage() + " grid voltage"));
            String infrastructureDescription = tier == Progression.Tier.ZPM
                            ? "Build the ZPM workstation and energy buffer. Supply the grid with either a Hydrogen Plasma generator or a Large Naquadah Fuel Reactor."
                            : "Build " + station.displayName() + " and a " + tier.getVoltage() + " Energy Buffer. Fuel the "
                            + generator.displayName() + " with " + generator.getGeneratorFuelFluid().displayName()
                            + ". Keep the previous grid running while you build upgrades that consume its machines.";
            infrastructureDescription = guided(infrastructureDescription,
                    "A factory tier only works when its workstation can draw the rated voltage and its buffer can cover recipe bursts.",
                    "A commissioned " + tier.getVoltage() + " workstation that can make the next tier's components.",
                    "Commission the workstation with a powered recipe and check that generation keeps up with its draw.");
            add(infrastructureId, tier.getCircuitFamily() + " Infrastructure",
                    infrastructureDescription,
                    chapterId, chapterName, true, true,
                    QuestDefinition.GoalMode.ALL, infrastructureGoals,
                    Progression.tierKey(tier, "factory"));

            if (index + 1 < tiers.size()) {
                Progression.Tier next = tiers.get(index + 1);
                add(operationId, tier.getCircuitFamily() + " Factory Online",
                        guided("Finish a powered " + tier.getVoltage() + " recipe on " + station.displayName()
                                        + " to unlock the " + next.getVoltage() + " components.",
                                "This proves the station is formed, supplied, and receiving usable power at its rated tier.",
                                "The " + next.getVoltage() + " casing and circuit recipes.",
                                "Secure the next tier's feedstock and fuel chain before expanding its power demand."),
                        chapterId, chapterName, true, true, QuestDefinition.GoalMode.ALL,
                        goals(commissioned(station)),
                        Progression.tierKey(next, "parts"));
            } else {
                add(operationId, "Beyond the Last Voltage",
                        guided("Complete the Maximum Alloy smelting chain and run a MAX recipe on the SLAM. Complete the MAX Stellar Simulation quest to begin the Stargate Project chapter.",
                                "The final tier is a capacity check: the SLAM, power grid, and material chain must all sustain MAX production.",
                                "The Stargate Project and its stellar-scale production lines.",
                                "Survey exotic deposits, then build the dedicated power and processing infrastructure for Stargate batches."),
                        "endgame", "Endgame", true, true, QuestDefinition.GoalMode.ALL,
                        goals(recipe("Maximum Alloy Alloy Smelting", "Produce a Maximum Alloy Ingot"), commissioned(station)),
                        "progression.endgame");
            }
        }
    }

    private static String componentRoute(Tier tier) {
        return switch (tier) {
            case ULV -> "Smelt Wrought Iron and turn it into plates for the first casings.";
            case LV -> "Make Steel Plates and bake Rubber Sheets from natural rubber and sulfur. The LV Wire Mill doubles insulated Copper Cable yield, while the Crafting Table remains a low-power bootstrap route.";
            case MV -> "Gather Aluminium Ore with the LV Omni Tool. For the short line, set the Macerator to repeat Aluminium Ore Crushing, enable item logistics on the Macerator, EBF, and Bender, and link Macerator output → EBF input for Aluminium Dust and EBF output → Bender input for Aluminium Ingots. Form the EBF with Cupronickel Coils; set it to repeat Aluminium Dust Smelting and the Bender to repeat Aluminium Plate Forming. This runs on the LV benzene grid and supplies the first MV casing. The alternate Bayer line uses caustic liquor, recovers caustic at precipitation, and sends reduction CO₂ to soda-ash glass production.";
            case HV -> "Recover chromium, combine it with steel and nickel, and smelt Stainless Steel with Kanthal Coils.";
            case EV -> "Gather Titanium Ore with the MV Omni Tool. Crush it and smelt its dust in the Electric Blast Furnace.";
            case IV -> "Smelt Tungsten, combine it with Steel, and install RTM Alloy Coils for Tungstensteel.";
            case LUV -> "Follow the platinum-group recovery quests for Palladium and Rhodium. Smelt Rhodium-Plated Palladium with HSS-G Coils.";
            case ZPM -> "Use the LuV Omni Tool to gather Iridium Ore, then crush and smelt it before forming the plates.";
            case UV -> "Make Osmium Plates from ore gathered with a LuV or better Omni Tool. The Space Elevator opens once UV is online.";
            case UHV -> "Combine Naquadah Alloy and Titanium to make Neutronium. Install Tritanium Coils to smelt the alloy.";
            case UEV -> "Finish Naquadria synthesis, then alloy it with Cosmic Neutronium and Naquadah Alloy to make Infinity.";
            case UIV -> "Alloy Infinity and Hypogen into Transcendent Metal. Once UIV is online, run a Deep Orbit Survey with the Space Elevator.";
            case UMV -> "Make SpaceTime from Hypogen and Infinity. Keep four Orbital Survey Data for the Eye of Harmony controller.";
            case UXV -> "Combine SpaceTime, Infinity, and Transcendent Metal to make Star Matter. Form MagMatter Plates on the Transcendent Assembler for the casing recipe.";
            case OpV -> "Reserve Transcendent Metal Plates and UXV components for the reinforced casing.";
            case MAX -> "Alloy Transcendent Metal and Infinity into Eternity Alloy. Keep SpaceTime on hand for the final Maximum Alloy batch.";
        };
    }

    private static String guided(String description, String why, String enables, String nextProblem) {
        return description + "\n\nWhy it matters: " + why
                + "\nEnables: " + enables
                + "\nNext factory problem: " + nextProblem;
    }

    private void addFuelQuest(Tier tier,
                              String chapterId, String chapterName) {
        List<QuestGoal> fuelGoals;
        String questId;
        String title;
        String description;
        if (tier == Progression.Tier.LV) {
            questId = "main.lv-fuel";
            title = "Coal Tar to Benzene";
            description = guided("Recover coal tar in a coke oven and fractionate benzene for the LV gas turbine.",
                    "The LV turbine depends on a refined fuel line, so coal alone cannot sustain the higher-voltage grid.",
                    "A benzene supply that can run the LV gas turbine.",
                    "Keep the coke oven, distillation column, and turbine supplied as the first electrified factory starts consuming power.");
            fuelGoals = goals(machine(Machines.COKE_OVEN, "Construct a Coke Oven"),
                    machine(Machines.DISTILLATION_COLUMN, "Construct a Distillation Column"),
                    recipe("Coal Carbonization and Tar Recovery", "Recover coal tar from coal"),
                    recipe("Coal Tar Fractionation", "Fractionate coal tar into benzene"));
        } else if (tier == Progression.Tier.MV) {
            questId = "main.mv-fuel";
            title = "Nitrobenzene Fuel";
            description = guided("Produce hydrogen, nitrogen, ammonia, nitric acid, and nitrobenzene for the MV turbine.",
                    "The MV power plant turns basic gas separation into a linked chemical production line.",
                    "Nitrobenzene fuel for MV generation.",
                    "Balance electrolysis, air separation, and reactor batches so the turbine does not starve while the EBF runs.");
            fuelGoals = goals(machine(Machines.ELECTROLYZER, "Construct an Electrolyzer"),
                    machine(Machines.CHEMICAL_REACTOR, "Construct a Chemical Reactor"),
                    machine(Machines.DISTILLATION_COLUMN, "Construct a Distillation Column"),
                    recipe("Brine Electrolysis", "Produce hydrogen by brine electrolysis"),
                    recipe("Atmospheric Fractionation", "Separate nitrogen and oxygen from air"),
                    recipe("Ammonia Synthesis", "Synthesize ammonia from nitrogen and hydrogen"),
                    recipe("Nitric Acid Synthesis", "Synthesize nitric acid from ammonia"),
                    recipe("Benzene Nitration", "Produce nitrobenzene from benzene and nitric acid"));
        } else if (tier == Progression.Tier.HV) {
            return;
        } else if (tier == Progression.Tier.ZPM) {
            questId = "main.zpm-fuel";
            title = "Hydrogen Plasma";
            description = "Establish plasma generation as one of two available ZPM power branches.";
            fuelGoals = goals(machine(Machines.FUSION_REACTOR, "Construct a Fusion Reactor"),
                    recipe("Hydrogen Plasma Production", "Produce hydrogen plasma from hydrogen"),
                    machine(Machines.GENERATORS.get(tier), "Construct the ZPM Plasma Generator"),
                    generator(Machines.GENERATORS.get(tier),
                            "Fuel the ZPM Plasma Generator and verify that it produces energy"));
        } else {
            return;
        }
        add(questId, title, description, chapterId, chapterName, true,
                tier != Progression.Tier.ZPM, QuestDefinition.GoalMode.ALL,
                fuelGoals, "fuel." + tier.name().toLowerCase(Locale.ROOT));
    }

    private void addSupportingLines() {
        add("side.power-storage", "Store the Current", "Construct a ULV Energy Buffer to increase stored capacity.",
                "power-generation", "Power Generation", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.ENERGY_STORAGE.get(Progression.Tier.ULV),
                        "Construct a ULV Energy Buffer")),
                "power.storage");
        add("side.pin-item", "Keep a Material Close", "Pin any inventory item for quick reference.",
                "logistics", "Logistics", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(new QuestGoal(QuestGoal.Type.ITEM_PINNED, "", 1, "Pin an inventory item")),
                "logistics.pins");
        add("side.bulk-steel", "Scale the Foundry", "Produce four Steel Ingots for casings and machine parts.",
                "materials", "Materials and Processing", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(item("Steel Ingot", 4, "Produce Steel Ingots x4")),
                "materials.bulk-processing");
        add("side.first-multiblock", "A Frame That Holds", "Form the Industrial Assembler using its valid structure.",
                "multiblocks", "Multiblocks", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(formed(Machines.INDUSTRIAL_ASSEMBLER,
                        "Form the Industrial Assembler with its required parts and abilities")),
                "multiblock.industrial-assembly");

        String matrixQuest = "side.pattern-matrix";
        add(matrixQuest, "The Titanium Pattern Matrix",
                "Recipe the actual matrix from Titanium Plates and an Advanced Electronic Component.",
                "automation", "Automation", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(item("Titanium Pattern Matrix", 1, "Recipe the Titanium Pattern Matrix")),
                "automation.patterns");
        add("side.configure-pattern", "A Repeatable Plan", "Configure a reusable pattern from a registered recipe.",
                "automation", "Automation", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(new QuestGoal(QuestGoal.Type.PATTERN_CONFIGURED, "", 1,
                        "Use a Blank Crafting Pattern and select a recipe with an item output")),
                "automation.production");
        add("side.automated-production", "Let the Factory Repeat", "Complete one Auto Crafting production request.",
                "automation", "Automation", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(new QuestGoal(QuestGoal.Type.AUTOCRAFT_REQUEST_COMPLETED, "", 1,
                        "Queue production from a configured pattern and let it finish")),
                "automation.chains");

        Machine chemicalReactor = Machines.CHEMICAL_REACTOR;
        add("side.chemical-rubber", "Rubber and Insulation",
                "Natural latex washing and vulcanization provide a farm-fed alternative to the longer naphtha-to-synthetic-rubber line. The Chemical Reactor route needs acid and leaves wastewater; the LV Wire Mill doubles cable yield per wire compared with the Crafting Table bootstrap recipe.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(chemicalReactor, "Construct a Chemical Reactor"),
                        recipe("Natural Latex Washing", "Wash harvested latex into rubber solution"),
                        recipe("Latex Coagulation and Vulcanization", "Coagulate and vulcanize the rubber sheet"),
                        recipe("Copper Cable Insulation", "Insulate copper wire for electrical service")),
                "chemistry.polymers");
        add("side.chemical-feedstocks", "Air, Brine, and Petroleum",
                "Separate atmospheric gases, electrolyze brine, and fractionate crude oil into industrial feedstocks.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.DISTILLATION_COLUMN, "Construct a Distillation Column"),
                        machine(Machines.ELECTROLYZER, "Construct an Electrolyzer"),
                        recipe("Atmospheric Fractionation", "Separate atmospheric nitrogen and oxygen"),
                        recipe("Brine Electrolysis", "Produce hydrogen, chlorine, and caustic solution"),
                        recipe("Crude Oil Fractionation", "Refine crude oil into naphtha")),
                "chemistry.feedstocks");
        add("side.sulfuric-acid", "The Contact Process",
                "Build a chemical reactor and synthesize sulfuric acid through the industrial contact process.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeMachine(Machines.CHEMICAL_REACTOR), "Construct a Large Chemical Reactor"),
                        recipe("Sulfur Roasting", "Roast sulfur to sulfur dioxide"),
                        recipe("Contact Process Oxidation", "Oxidize sulfur dioxide to sulfur trioxide"),
                        recipe("Sulfur Trioxide Absorption", "Absorb sulfur trioxide to produce sulfuric acid"),
                        formed(largeMachine(Machines.CHEMICAL_REACTOR), "Form the Large Chemical Reactor")),
                "chemistry.acids");
        add("side.polymer-chemistry", "Petrochemicals and Polymers",
                "Recover benzene from coal tar, crack naphtha into ethylene and butadiene, then combine the streams into synthetic rubber solution. The split cracking products make a steady naphtha and steam supply the bottleneck; the same line also supplies polymer and photoresist chemistry.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.COKE_OVEN, "Construct a Coke Oven"),
                        machine(largeMachine(Machines.CHEMICAL_REACTOR), "Construct a Large Chemical Reactor"),
                        recipe("Coal Carbonization and Tar Recovery", "Recover coke and coal tar"),
                        recipe("Coal Tar Fractionation", "Separate benzene from coal tar"),
                        recipe("Boiler Steam Generation", "Generate boiler steam for petrochemical cracking"),
                        recipe("Naphtha Steam Cracking", "Crack naphtha into olefin feedstocks"),
                        recipe("Styrene Monomer Synthesis", "Synthesize styrene from benzene and ethylene"),
                        recipe("Synthetic Rubber Emulsion Polymerization",
                                "Polymerize butadiene and styrene into synthetic rubber"),
                        formed(largeMachine(Machines.CHEMICAL_REACTOR), "Form the Large Chemical Reactor")),
                "chemistry.polymers");
        add("side.hydrometallurgy", "Leaching and Electrorefining",
                "Use washing, acid leaching, and electrowinning for copper. For aluminium, compare direct ore crushing with the Bayer and Hall-Héroult line: caustic liquor partly recycles, alumina reduction emits CO₂, and captured CO₂ makes Soda Ash for high-throughput EBF glass batches.",
                "metallurgy", "Metallurgy", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.ORE_WASHER, "Construct an Ore Washer"),
                        machine(largeMachine(Machines.CHEMICAL_REACTOR), "Construct a Large Chemical Reactor"),
                        recipe("Copper Ore Washing", "Concentrate copper ore by washing"),
                        recipe("Copper Concentrate Leaching", "Leach copper concentrate with hydrochloric acid"),
                        recipe("Copper Chloride Electrowinning", "Recover copper by electrowinning"),
                        recipe("Bayer Digestion", "Digest aluminium ore in caustic solution"),
                        recipe("Alumina Precipitation", "Precipitate alumina from sodium aluminate"),
                        formed(Machines.ELECTRIC_BLAST_FURNACE,
                                "Form the EBF with MV-rated coils for Soda-Lime Glass Batching"),
                        recipe("Hall-Heroult Aluminium Reduction",
                                "Reduce alumina by the Hall-Heroult electrolysis process"),
                        recipe("Carbon Dioxide Capture and Soda Ash Recovery",
                                "Capture reduction CO₂ as Soda Ash"),
                        recipe("Soda-Lime Glass Batch", "Use Soda Ash to batch-produce glass in the EBF"),
                        formed(largeMachine(Machines.CHEMICAL_REACTOR), "Form the Large Chemical Reactor")),
                "metallurgy.hydrometallurgy");
        add("side.semiconductor-fabrication", "From Silicon to Integrated Circuits",
                "Build circuits through either the low-power Crafting Table route or chemical board etching, which returns copper tailings for later recovery. Then purify silicon, prepare doped wafers, use photolithography, and assemble integrated circuits in the Circuit Assembler.",
                "electronics", "Electronics", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.INDUSTRIAL_ASSEMBLER, "Construct the Industrial Assembler"),
                        recipe("Silica Carbothermic Reduction", "Reduce silica to metallurgical silicon"),
                        recipe("Trichlorosilane Formation", "Form volatile trichlorosilane"),
                        recipe("Trichlorosilane Fractional Distillation",
                                "Purify trichlorosilane by fractional distillation"),
                        recipe("Printed Circuit Board Chemical Etching",
                                "Batch-etch printed boards and recover copper tailings"),
                        recipe("Polycrystalline Silicon Deposition", "Deposit high-purity silicon"),
                        recipe("Silicon Wafer Slicing", "Slice purified silicon into wafers"),
                        recipe("Phosphine Dopant Synthesis", "Prepare phosphine dopant gas"),
                        recipe("Silicon Wafer Doping", "Dope silicon wafers with phosphine"),
                        recipe("Photoresist Formulation", "Formulate semiconductor photoresist"),
                        recipe("Photolithography and Etching",
                                "Pattern and etch a resist-coated silicon wafer"),
                        recipe("Integrated Circuit Assembly", "Assemble an integrated circuit"),
                        formed(Machines.INDUSTRIAL_ASSEMBLER, "Form the Industrial Assembler")),
                "electronics.semiconductors");
        add("side.chromium-chain", "Recover the Chromium",
                "Complete the registered crushing, concentration, and reduction route.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Chromium Ore Crushing", "Crush Chromium Ore"),
                        recipe("Chromium Concentration", "Concentrate the crushed ore"),
                        recipe("Chromium Reduction", "Reduce Chromium Concentrate")),
                "chemistry.ore-recovery");
        Machine largeMacerator = largeMachine(Machines.MACERATOR);
        Machine largeChemicalReactor = largeMachine(Machines.CHEMICAL_REACTOR);
        Machine largeCentrifuge = largeMachine(Machines.CENTRIFUGE);
        add("side.platinum-preparation", "Prepare the Precious Ore",
                "Build and operate a large Macerator to prepare platinum-bearing ore at IV.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeMacerator, "Construct the Large Macerator"),
                        recipe("Platinum Ore Crushing", "Crush platinum-bearing ore")),
                "chemistry.platinum");
        add("side.precious-concentrate", "The Precious Concentrate",
                "Leach prepared ore with sulfuric acid in a large Chemical Reactor to recover a platinum-group concentrate.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeChemicalReactor, "Construct a Large Chemical Reactor"),
                        recipe("Platinum-group Leaching", "Produce platinum-group concentrate")),
                "chemistry.platinum.separation");
        add("side.platinum-metals", "Six Valuable Metals",
                "Separate the concentrate and recover all six platinum-group metals.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeCentrifuge, "Construct a Large Centrifuge"),
                        recipe("Platinum-group Separation", "Separate the platinum-group concentrate"),
                        item(Items.PLATINUM_DUST, 1, "Recover Platinum Dust"),
                        item(Items.PALLADIUM_DUST, 1, "Recover Palladium Dust"),
                        item(Items.RHODIUM_DUST, 1, "Recover Rhodium Dust"),
                        item(Items.RUTHENIUM_DUST, 1, "Recover Ruthenium Dust"),
                        item(Items.OSMIUM_DUST, 1, "Recover Osmium Dust"),
                        item(Items.IRIDIUM_DUST, 1, "Recover Iridium Dust")),
                "chemistry.platinum.intermetallics");
        add("side.advanced-intermetallics", "Advanced Intermetallics",
                "Use recovered metals to produce Osmiridium and Ruridit.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Osmiridium Alloy Smelting", "Smelt Osmiridium"),
                        recipe("Ruridit Alloy Smelting", "Smelt Ruridit")),
                "chemistry.platinum.catalysts");
        add("side.platinum-industry", "Platinum in Industry",
                "Mount Platinum, Palladium, and Rhodium on a Ruridit support to make an industrial catalyst.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Platinum Dust Smelting", "Refine Platinum Dust into an ingot"),
                        recipe("Platinum-group Catalyst Production", "Produce a platinum-group catalyst")),
                "chemistry.platinum.industry");
        add("side.fluorine-supply", "Establish the Fluorine Supply",
                "Process Fluorite in an Electrolyzer to supply fluorine for advanced refining.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.ELECTROLYZER, "Construct an Electrolyzer"),
                        recipe("Fluorite Fluorination", "Produce fluorine from Fluorite")),
                "chemistry.fluorine");
        add("side.naquadah-ore", "A Rare Industrial Material",
                "Reach LuV industry and obtain Naquadah-bearing ore.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(item(Items.NAQUADAH_ORE, 1, "Obtain Naquadah-bearing Ore")),
                "chemistry.naquadah.raw");
        add("side.naquadah-concentrate", "Concentrate the Naquadah",
                "Prepare Naquadah-bearing ore in the large Macerator.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Naquadah Ore Concentration", "Produce Naquadah Concentrate")),
                "chemistry.naquadah.concentrate");
        add("side.naquadah-recovery", "Fluorine-based Recovery",
                "Use fluorine in a large Chemical Reactor to recover Naquadah from its concentrate.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Naquadah Fluorination", "Recover Naquadah Dust")),
                "chemistry.naquadah.recovery");
        add("side.enriched-naquadah", "Enriched Naquadah",
                "Enrich recovered Naquadah with fluorine, hydrogen, and a platinum-group catalyst.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Naquadah Enrichment", "Produce Enriched Naquadah Dust")),
                "chemistry.naquadah.enriched");
        add("side.naquadria", "Beyond Conventional Materials",
                "Use high-tier chemical processing and fluorine to produce Naquadria.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Naquadria Synthesis", "Produce Naquadria Dust")),
                "chemistry.naquadah.advanced");
        Machine naquadahReactor = Machines.LARGE_GENERATORS.stream()
                .filter(machine -> machine.getFamily().equals(Machines.NAQUADAH_FUEL_REACTOR.getFamily()))
                .findFirst().orElseThrow();
        add("side.naquadah-fuel", "Naquadah Fuel Reactor",
                "Build the alternative ZPM power branch from enriched Naquadah, fluorine chemistry, and a platinum-group catalyst; it does not require a plasma generator.",
                "endgame-power", "Endgame Power", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeMachine(Machines.CHEMICAL_REACTOR), "Construct a Large Chemical Reactor"),
                        recipe("Naquadah Fuel Synthesis",
                                "Produce Naquadah fuel from Enriched Naquadah Dust, nitric acid, and a PGM catalyst"),
                        machine(naquadahReactor, "Construct the Large Naquadah Fuel Reactor"),
                        formed(naquadahReactor, "Form the large reactor with two dynamo outputs"),
                        generator(naquadahReactor,
                                "Transfer Naquadah fuel and produce power"),
                        formed(largeMachine(Machines.CHEMICAL_REACTOR), "Form the Large Chemical Reactor")),
                "fuel.naquadah");
    }

    private void addNanochipComplex() {
        var machine = Machines.NANOCHIP_ASSEMBLY_COMPLEX;
        add("side.nanochip-complex", "The Nanochip Assembly Complex",
                "Form the controller with one energy hatch and item buses. Use Fabricator Nanites for the Part module and Silver Nanites for the Trace module. Install Board, Part, Etch, Cut, Trace, Splitter, and Matrix modules, then finish a Primitive circuit batch.",
                "tier-uev", "UEV — " + Tier.UEV.getCasingMaterial(), false, false, QuestDefinition.GoalMode.ALL,
                goals(formed(machine, "Form the Nanochip Assembly Complex"),
                        operated(machine, "Finish a circuit batch in the Nanochip Assembly Matrix")),
                "industry.nanochip");
    }

    private void addNanoForge() {
        add("side.nano-forge", "From Carbon to Nanites",
                "Use hydrogen plasma in the Event Horizon Forge to synthesize UU-Matter. Assemble Carbon Nanite seeds, build and form a Nano Forge, then make Iron-Copper Fabricator Nanites for the Nanochip Part module. This quest unlocks a recipe that doubles UU-Matter yield. In Upgrades, develop the Nano Forge for new programs, larger batches, and the Tier IV Nanite Lab.",
                "tier-uev", "UEV — " + Tier.UEV.getCasingMaterial(), false, false, QuestDefinition.GoalMode.ALL,
                goals(recipe("Carbon Nanite Seed Assembly", "Assemble Carbon Nanite seeds"),
                        formed(Machines.NANO_FORGE, "Form a Nano Forge"),
                        recipe(Items.IRON_COPPER_FABRICATOR_NANITES.id(), "Fabricate Iron-Copper Fabricator Nanites")),
                "industry.nanoforge");
    }

    private void addIndustrialContracts() {
        for (Tier tier : Tier.values()) {
            if (tier.ordinal() < Tier.EV.ordinal()) continue;
            String id = tier.name().toLowerCase(Locale.ROOT);
            String voltage = tier.getVoltage().toString();
            Machine plant = Machines.resourceExtractor(tier);
            Machine workshop = Machines.TIER_WORKSHOPS.get(tier);
            String title = voltage + " Extraction Commission";
            String detail = "Form " + plant.displayName() + " and run its powered extraction program.";
            String objective = "Complete a resource extraction batch";
            if (plant == Machines.SPACE_ELEVATOR) {
                title = voltage + " Orbital Mining";
                detail = "Form the Space Elevator, install a hatch rated for " + voltage
                        + ", and supply its mining rig with hydrogen plasma.";
                if (tier == Tier.UV) detail += " Smelt the recovered iron and copper ore in bulk in a UV Electric Blast Furnace.";
                if (tier == Tier.UIV) detail += " Recover Orbital Survey Data for the Eye of Harmony.";
                objective = "Complete a Space Elevator mining expedition";
            } else if (plant == Machines.EYE_OF_HARMONY) {
                title = voltage + " Stellar Simulation";
                detail = "Build the Eye of Harmony using survey data from UIV orbital mining. Form it, install a "
                        + voltage + " hatch, and feed it hydrogen and hydrogen plasma.";
                objective = "Complete an Eye of Harmony simulation";
            }
            add("side." + id + "-extraction", title, detail,
                    "tier-" + id, voltage + " — Resource Production", false, false, QuestDefinition.GoalMode.ALL,
                    goals(formed(plant, "Form " + plant.displayName()),
                            recipe(voltage + " Resource Extraction", objective)),
                    "industry." + id + ".extracted");
            add("side." + id + "-supply", voltage + " Industrial Supply Contract",
                    "Build and form " + workshop.displayName() + ". Feed it casings and circuits to complete three industrial shipments.",
                    "tier-" + id, voltage + " — Industrial Contracts", false, false, QuestDefinition.GoalMode.ALL,
                    goals(formed(workshop, "Form " + workshop.displayName()),
                            new QuestGoal(QuestGoal.Type.RECIPE_COMPLETED, voltage + " Industrial Supply Contract", 3,
                                    "Complete three supply contract batches")),
                    "industry." + id + ".supplied");
        }
    }

    private void addStargateProject() {
        stargate("survey", "Survey the Stargate Sites",
                "Run three new Eye of Harmony simulations with a MAX hatch. Terrestrial runs yield ores, coal, and sand. Dense and stellar surveys yield exotic dusts. Each survey returns 100 million units of each listed deposit.",
                "stargate.thermal",
                recipe("Stargate Terrestrial Survey", "Run a terrestrial survey"),
                recipe("Stargate Dense Matter Survey", "Run a dense matter survey"),
                recipe("Stargate Stellar Matter Survey", "Run a stellar matter survey"));
        stargate("thermal", "Fire the Godforge",
                "Upgrade the Mega Blast Furnace, Forge of the Gods, Plasma Forge, and Plasma Mixer to MAX hatches. Fit Kanthal or hotter coils in the Mega Blast Furnace and Tritanium coils in both forges. To automate fluids, use separate machines for each repeated recipe and turn on Automatic fluid supply in their Fluids panels.",
                "stargate.quantum",
                recipe("Mega Blast Steelmaking", "Make bulk Steel Plates in the Mega Blast Furnace"),
                recipe("Godforge Eternity Casting", "Melt Eternity dust, then cast a lot of plates"),
                recipe("Godforge Hydrogen Ionization", "Ionize hydrogen from the Plasma Mixer"),
                recipe("Dimensionally Shifted Plasma Production", "Shift hydrogen plasma in the Plasma Forge"),
                recipe("Stellar Plasma Stabilization", "Stabilize shifted plasma in the Plasma Mixer"));
        stargate("quantum", "Bypass the Processing Lines",
                "Upgrade the Quantum Force Transformer to a MAX hatch. Use stabilized plasma to bypass Naquadah refining and silicon purification. Form a Precise Assembler for wafers and conductors and an Advanced Implosion Compressor for the Neutronium lattice. Make a Black Hole Opener in the transformer and use it with an extra implosion compressor to build the Black Hole Compressor.",
                "stargate.power",
                recipe("QFT Naquadah Line Bypass", "Process a lot of Naquadah Ore in the QFT"),
                recipe("QFT Silicon Line Bypass", "Purify a lot of silicon in the QFT"),
                recipe("Precision Silicon Wafer Run", "Fabricate the first lot of wafers"),
                recipe("Precision Copper Conductor Run", "Draw the first lot of copper conductors"),
                recipe("Neutronium Lattice Compaction", "Compact the first lot of Neutronium lattices"));
        stargate("power", "Commission the Stellar Power Grid",
                "Build a Stellar Energy Bank and fabricate Eternity Nanites for the Stellar Plasma Dynamo. Form the dynamo and fuel it with Stabilized Stellar Plasma. The bank supplies the high amperage needed for each 10¹⁸ EU Stargate batch.",
                "stargate.fabrication",
                machine(Machines.STELLAR_ENERGY_BANK, "Build a Stellar Energy Bank"),
                formed(Machines.STELLAR_PLASMA_DYNAMO, "Form the Stellar Plasma Dynamo"),
                generator(Machines.STELLAR_PLASMA_DYNAMO, "Generate power from Stabilized Stellar Plasma"));
        stargate("compression", "Power at the Event Horizon",
                "Compress iron and copper into a Foundry Singularity and recover twenty units of Foundry Stock in the Event Horizon Forge. Make Iron and Eternal Singularities from molten stock, then combine them with Eternity Nanites in the advanced assembly line to make a Gravitational Core for the unlimited-capacity Event Horizon Capacitor.",
                "stargate.compression",
                recipe("Bulk Foundry Nanite Fabrication", "Recover twenty units of Foundry Stock"),
                recipe(Items.GRAVITATIONAL_CORE.id(), "Assemble a Gravitational Core"),
                machine(Machines.EVENT_HORIZON_CAPACITOR, "Construct the Event Horizon Capacitor"));
        stargate("parts", "Fabricate the Five Stargate Pieces",
                "Form the General Advanced Assembly Line. Each piece needs 30 singularities across three stocks, plus Iron-Copper Foundry Stock and stabilized plasma. Each singularity represents 100 million units of stock. Use the Black Hole Compressor for the singularities and a MAX Nano Forge for the Address Matrix's silicon and copper nanites and the Wormhole Core's Magmatter Field Nanites.",
                "stargate.assembly",
                recipe(Items.STARGATE_RING_SEGMENT.id(), "Fabricate the Ring Segment"),
                recipe(Items.STARGATE_CHEVRON_ARRAY.id(), "Fabricate the Chevron Array"),
                recipe(Items.STARGATE_HORIZON_LENS.id(), "Fabricate the Horizon Lens"),
                recipe(Items.STARGATE_WORMHOLE_CORE.id(), "Fabricate the Wormhole Core"),
                recipe(Items.STARGATE_ADDRESS_MATRIX.id(), "Fabricate the Address Matrix"));
        stargate("assembly", "Form the Stargate",
                "Assemble the five pieces on the General Advanced Assembly Line and form the finished gate from its Machines panel.",
                "stargate.activation", recipe(Machines.STARGATE.id(), "Assemble the five pieces"),
                formed(Machines.STARGATE, "Form the Stargate"));
        stargate("activation", "Establish the First Wormhole",
                "Transfer 100,000 mB of Stabilized Stellar Plasma to the Stargate and run its activation program to earn the Stargate Link Crystal.",
                "stargate.complete", recipe("Establish the First Wormhole", "Activate the Stargate"));
    }

    private void stargate(String id, String title, String description, String unlock, QuestGoal... objectives) {
        add("side.stargate-" + id, title, description, "stargate", "Stargate Project", false, false,
                QuestDefinition.GoalMode.ALL, goals(objectives), unlock);
    }

    private void add(String id, String name, String description, String chapterId, String chapterName,
                     boolean main, boolean mandatory, QuestDefinition.GoalMode goalMode,
                     List<QuestGoal> goals, String... rewards) {
        Progression.QuestRule rule = Progression.questRule(id);
        quests.add(new QuestDefinition(id, name, description, chapterId, chapterName, main, mandatory,
                rule.mode(), rule.prerequisites(), goalMode, goals, List.of(rewards)));
    }

    private static List<QuestGoal> goals(QuestGoal... goals) { return List.of(goals); }
    private static QuestGoal item(String id, long amount, String description) {
        return new QuestGoal(QuestGoal.Type.ITEM_PRODUCED, id, amount, description);
    }
    private static QuestGoal item(Item item, long amount, String description) {
        return new QuestGoal(QuestGoal.Type.ITEM_PRODUCED, item.id(), amount, description);
    }
    private static QuestGoal recipe(String id, String description) {
        return batches(id, 1, description);
    }
    private static QuestGoal batches(String id, long amount, String description) {
        return new QuestGoal(QuestGoal.Type.RECIPE_COMPLETED, id, amount, description);
    }
    private static QuestGoal machine(Machine machine, String description) {
        return new QuestGoal(QuestGoal.Type.MACHINE_CONSTRUCTED, machine.name, 1, description);
    }
    private static QuestGoal operated(Machine machine, String description) {
        return new QuestGoal(QuestGoal.Type.MACHINE_OPERATED, machine.name, 1, description);
    }
    private static QuestGoal commissioned(Machine machine) {
        return new QuestGoal(QuestGoal.Type.STATION_COMMISSIONED, machine.id(), 1,
                "Finish a powered " + machine.getVoltageTier() + " recipe on " + machine.displayName());
    }
    private static QuestGoal generator(Machine machine, String description) {
        return new QuestGoal(QuestGoal.Type.GENERATOR_PRODUCED, machine.name, 1, description);
    }
    private static QuestGoal formed(Machine machine, String description) {
        return new QuestGoal(QuestGoal.Type.MULTIBLOCK_FORMED, machine.name, 1, description);
    }
    private static QuestGoal logisticsTransfer(Machine source, Machine destination,
                                               Item item, String description) {
        return logisticsTransfer(source, destination, item, 1, description);
    }
    private static QuestGoal logisticsTransfer(Machine source, Machine destination,
                                               Item item, long amount, String description) {
        return new QuestGoal(QuestGoal.Type.ITEM_LOGISTICS_TRANSFERRED,
                ItemLogistics.questTransferTarget(source, destination, item), amount, description);
    }
    private static Machine largeMachine(Machine singleBlock) {
        return Machines.LARGE_PRODUCTION_MACHINES.stream()
                .filter(machine -> machine.getFamily().equals(singleBlock.getFamily()))
                .findFirst().orElseThrow(() ->
                        new IllegalStateException("No multiblock for machine family " + singleBlock.getFamily()));
    }
}
