package de.stevee.greggame.domain.machine.structure;

import java.util.List;
import java.util.Set;

public record FormationResult(boolean formed, List<String> diagnostics, Set<MachineAbility> abilities) {
    public FormationResult {
        diagnostics = List.copyOf(diagnostics);
        abilities = Set.copyOf(abilities);
    }
}
