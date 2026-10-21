package de.stevee.Windows;

import de.stevee.API.services.AutoCraftingService;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Machine.MachineRegistry;
import de.stevee.API.Progression.Progression;
import de.stevee.API.services.QuestService;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

public final class PanelAvailability {
    private static final Map<Section, Supplier<Status>> REQUIREMENTS = requirements();

    private PanelAvailability() { }

    public static boolean isAvailable(Section section) {
        return status(section) != Status.HIDDEN;
    }

    public static Status status(Section section) {
        Supplier<Status> requirement = REQUIREMENTS.get(section);
        return requirement == null ? Status.HIDDEN : requirement.get();
    }

    private static Map<Section, Supplier<Status>> requirements() {
        EnumMap<Section, Supplier<Status>> requirements = new EnumMap<>(Section.class);
        requirements.put(Section.FARM, () -> Status.AVAILABLE);
        requirements.put(Section.QUESTBOOK, () -> Status.AVAILABLE);
        requirements.put(Section.CRAFT, () -> Status.AVAILABLE);
        requirements.put(Section.INVENTORY, () -> Status.AVAILABLE);
        requirements.put(Section.SAVES, () -> Status.AVAILABLE);
        requirements.put(Section.QUIT, () -> Status.AVAILABLE);
        requirements.put(Section.PROCESS, () -> Status.AVAILABLE);
        requirements.put(Section.ENERGY, () -> {
            if (!QuestService.getInstance().hasUnlock("energy.grid")) return Status.HIDDEN;
            if (!Progression.getInstance().isEnergyRelevant()) return Status.HIDDEN;
            return Energy.getStored() > 0 ? Status.AVAILABLE : Status.TEMPORARILY_UNAVAILABLE;
        });
        requirements.put(Section.MACHINES, () -> MachineRegistry.all().isEmpty()
                ? Status.HIDDEN : Status.AVAILABLE);
        requirements.put(Section.AUTOCRAFT, () -> AutoCraftingService.getInstance().isUnlocked()
                ? Status.AVAILABLE : Status.HIDDEN);
        return Map.copyOf(requirements);
    }

    public enum Status {
        HIDDEN,
        AVAILABLE,
        TEMPORARILY_UNAVAILABLE
    }
}
