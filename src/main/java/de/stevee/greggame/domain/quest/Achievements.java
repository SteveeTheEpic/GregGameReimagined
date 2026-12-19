package de.stevee.greggame.domain.quest;

import de.stevee.greggame.domain.crafting.autocrafting.AutomationVisibility;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import static de.stevee.greggame.shared.util.StreamLists.toReadOnlyList;

/** Milestones use the world's completed quests, so saves and host snapshots carry them automatically. */
public final class Achievements {
    private static final List<Achievement> CATALOG = create();

    private Achievements() {}

    public static List<Achievement> visible() {
        return CATALOG.stream().filter(achievement -> AutomationVisibility.showsQuest(achievement.milestone()))
                .collect(toReadOnlyList());
    }

    private static List<Achievement> create() {
        var result = new ArrayList<>(List.of(
                new Achievement("From Nothing", Quests.MAIN_STARTER_WOOD),
                new Achievement("A Better Tool", Quests.MAIN_FIRST_TOOLS),
                new Achievement("Rock Collector", Quests.MAIN_ESSENTIALS),
                new Achievement("First Furnace", Quests.MAIN_WORKSHOP),
                new Achievement("Under Pressure", Quests.MAIN_FUEL),
                new Achievement("First Cast", Quests.MAIN_METALS),
                new Achievement("Kiln-Tested", Quests.MAIN_STONE),
                new Achievement("Full Steam Ahead", Quests.MAIN_FIRST_GENERATOR),
                new Achievement("The Steelworks", Quests.MAIN_STEEL),
                new Achievement("Small Parts, Big Plans", Quests.MAIN_ULV_PARTS),
                new Achievement("Crushing It", Quests.MAIN_ULV_INDUSTRY),
                new Achievement("Power in Reserve", Quests.SIDE_POWER_STORAGE),
                new Achievement("Within Reach", Quests.SIDE_PIN_ITEM),
                new Achievement("Steel by the Stack", Quests.SIDE_BULK_STEEL),
                new Achievement("Tar to Turbine", Quests.MAIN_LV_FUEL),
                new Achievement("Nitrobenzene Refinery", Quests.MAIN_MV_FUEL),
                new Achievement("Structural Engineer", Quests.SIDE_FIRST_MULTIBLOCK),
                new Achievement("Rubber and Wire", Quests.SIDE_CHEMICAL_RUBBER),
                new Achievement("Industrial Feedstocks", Quests.SIDE_CHEMICAL_FEEDSTOCKS),
                new Achievement("Acid Works", Quests.SIDE_SULFURIC_ACID),
                new Achievement("Polymer Plant", Quests.SIDE_POLYMER_CHEMISTRY),
                new Achievement("Electrowinner", Quests.SIDE_HYDROMETALLURGY),
                new Achievement("Chromium Recovery", Quests.SIDE_CHROMIUM_CHAIN),
                new Achievement("Six Precious Metals", Quests.SIDE_PLATINUM_METALS),
                new Achievement("Alloy Specialist", Quests.SIDE_ADVANCED_INTERMETALLICS),
                new Achievement("Catalyst Engineer", Quests.SIDE_PLATINUM_INDUSTRY),
                new Achievement("Chipmaker", Quests.SIDE_SEMICONDUCTOR_FABRICATION),
                new Achievement("Pattern Matrix", Quests.SIDE_PATTERN_MATRIX),
                new Achievement("Pattern Writer", Quests.SIDE_CONFIGURE_PATTERN),
                new Achievement("Hands Off", Quests.SIDE_AUTOMATED_PRODUCTION),
                new Achievement("Plasma Pilot", Quests.MAIN_ZPM_FUEL),
                new Achievement("Naquadah Enrichment", Quests.SIDE_ENRICHED_NAQUADAH),
                new Achievement("Naquadria Synthesizer", Quests.SIDE_NAQUADRIA),
                new Achievement("An Alternate Current", Quests.SIDE_NAQUADAH_FUEL),
                new Achievement("First Ascent", Quests.require("side.uv-extraction")),
                new Achievement("Circuits in a Vacuum", Quests.require("side.nanochip-complex")),
                new Achievement("Deep Orbit Cartographer", Quests.require("side.uiv-extraction")),
                new Achievement("A Star in a Box", Quests.require("side.umv-extraction"))
        ));
        for (Tier tier : Tier.values()) {
            if (tier == Tier.ULV) continue;
            String id = tier.name().toLowerCase(Locale.ROOT);
            result.add(new Achievement(tier.getVoltage() + " Grid Online", Quests.require("main." + id + "-infrastructure")));
        }
        result.add(new Achievement("The Last Alloy", Quests.require("main.max-factory")));
        var represented = new HashSet<String>();
        result.forEach(achievement -> represented.add(achievement.milestone().id()));
        for (QuestDefinition quest : Quests.ALL.values()) {
            if (represented.add(quest.id())) result.add(new Achievement(quest.name(), quest));
        }
        return List.copyOf(result);
    }

    public record Achievement(String name, QuestDefinition milestone) {
        public boolean earned() {
            return QuestService.getInstance().getStatus(milestone.id()) == QuestService.Status.COMPLETED;
        }
    }
}
