package de.stevee.greggame.application.service;

import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.Quests;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Set;

/** Watches campaign milestones, including completions delivered in multiplayer snapshots. */
public final class VoltageTierPreviews {
    private static final Tier[] TIERS = Tier.values();
    private Set<String> previous = Set.of();
    private Boolean sharedWorld;
    private final ArrayDeque<Preview> pending = new ArrayDeque<>();

    public record Preview(String title, String message, String questId) { }

    public void reset() {
        sharedWorld = null;
        pending.clear();
    }

    public void observe(boolean shared) {
        Set<String> completed = QuestService.getInstance().completedQuestIds();
        if (sharedWorld != null && sharedWorld == shared) {
            for (Tier tier : TIERS) {
                String milestone = milestone(tier);
                if (completed.contains(milestone) && !previous.contains(milestone)) pending.add(preview(tier, completed));
            }
        } else {
            pending.clear();
            sharedWorld = shared;
        }
        previous = completed;
    }

    public Preview poll() { return pending.poll(); }

    private static String milestone(Tier tier) {
        return tier == Tier.ULV ? "main.ulv-industry" : "main." + tier.name().toLowerCase(Locale.ROOT) + "-factory";
    }

    private static Preview preview(Tier completed, Set<String> completedQuests) {
        if (completed == Tier.MAX) {
            return new Preview("MAX complete · Stargate Project",
                    "The Stargate Project is now your next goal. Complete MAX Stellar Simulation in the Eye of Harmony, "
                            + "then open the Stargate Project chapter for bulk surveys, advanced processing, and wormhole assembly.",
                    completedQuests.contains("side.max-extraction") ? Quests.SIDE_STARGATE_SURVEY.id() : "side.max-extraction");
        }
        Tier next = TIERS[completed.ordinal() + 1];
        var progression = Progression.getInstance();
        String power = next == Tier.ZPM ? "Hydrogen Plasma or Naquadah Fuel"
                : Machines.GENERATORS.get(next).getGeneratorFuelFluid().displayName();
        return new Preview(completed.getVoltage() + " complete · Next up " + next.getVoltage(),
                "New in " + next.getVoltage() + "\n" + highlight(next) + "\n\n"
                        + "Components   " + progression.casing(next).displayName() + " and " + next.circuitName() + "\n"
                        + "Workshop      " + progression.stationFor(next).displayName() + "\n"
                        + "Power            " + "%,d EU per packet".formatted(next.getVoltage().getVoltage())
                        + " · " + power + "\n\n"
                        + "Start with the " + next.getVoltage() + " Components quest.",
                "main." + next.name().toLowerCase(Locale.ROOT) + "-components");
    }

    private static String highlight(Tier tier) {
        return switch (tier) {
            case ULV -> throw new IllegalArgumentException("ULV has no previous tier");
            case LV -> "Steel parts, the Bender, and benzene power from coal tar.";
            case MV -> "Smelt aluminium with Cupronickel Coils and commission the Industrial Assembler.";
            case HV -> "Stainless Steel components and pattern-based auto crafting.";
            case EV -> "Titanium components, powered extraction, and industrial supply contracts.";
            case IV -> "Tungstensteel and the Assembly Line. Start recovering platinum-group metals.";
            case LUV -> "Rhodium-Plated Palladium and the first Naquadah processing lines.";
            case ZPM -> "Iridium components and two routes to advanced power.";
            case UV -> "Launch orbital mining expeditions with the Space Elevator and smelt the ore in bulk.";
            case UHV -> "Neutronium, the Event Horizon Forge, and QFT shortcuts for titanium and steel.";
            case UEV -> "Infinity components, the Nano Forge, and the Nanochip Assembly Complex.";
            case UIV -> "Make Transcendent Metal and recover Orbital Survey Data from deep orbit.";
            case UMV -> "Use your orbital data to build the Eye of Harmony and simulate stellar material deposits.";
            case UXV -> "Make Star Matter and MagMatter and run Deep Orbit simulations in the Eye of Harmony.";
            case OpV -> "Reinforced Transcendent Metal casings, the Temporal Assembler, and the Forge of the Gods.";
            case MAX -> "Eternity Alloy, the SLAM, and the last factory milestone before the Stargate Project.";
        };
    }
}
