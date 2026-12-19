package de.stevee.greggame.domain.process;

import de.stevee.greggame.domain.machine.MachineGroups;
import de.stevee.greggame.domain.machine.MachineRegistry;

import java.util.Comparator;

public record ProcessGroup(Kind kind, String title) {
    public enum Kind { LINE, UNGROUPED_REPEAT, FARMING, AUTO_CRAFTING, OTHER }

    public static final ProcessGroup UNGROUPED_REPEAT = new ProcessGroup(Kind.UNGROUPED_REPEAT, "Ungrouped repeat jobs");
    public static final ProcessGroup FARMING = new ProcessGroup(Kind.FARMING, "Auto farming");
    public static final ProcessGroup AUTO_CRAFTING = new ProcessGroup(Kind.AUTO_CRAFTING, "Auto Crafting");
    public static final ProcessGroup OTHER = new ProcessGroup(Kind.OTHER, "Other processes");
    public static final Comparator<ProcessGroup> ORDER = Comparator.comparing(ProcessGroup::kind)
            .thenComparing(ProcessGroup::title, String.CASE_INSENSITIVE_ORDER);

    public static ProcessGroup forMachine(String machineId, String recipeId) {
        String line = MachineGroups.groupFor(machineId);
        if (line != null) return new ProcessGroup(Kind.LINE, line);
        var machine = MachineRegistry.instanceById(machineId);
        if (machine != null && !machine.getRepeatRecipeId().isEmpty() && machine.getRepeatRecipeId().equals(recipeId)) {
            return UNGROUPED_REPEAT;
        }
        return OTHER;
    }
}
