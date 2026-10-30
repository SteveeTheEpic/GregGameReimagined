package de.stevee.greggame.domain.machine.structure;

import java.util.Optional;

public enum MachinePart {
    CASING(null),
    HEATING_COIL(null),
    ENERGY_INPUT(MachineAbility.ENERGY_INPUT),
    ITEM_INPUT(MachineAbility.ITEM_INPUT),
    ITEM_OUTPUT(MachineAbility.ITEM_OUTPUT),
    FLUID_INPUT(MachineAbility.FLUID_INPUT),
    FLUID_OUTPUT(MachineAbility.FLUID_OUTPUT),
    DYNAMO_OUTPUT(MachineAbility.DYNAMO_OUTPUT),
    MAINTENANCE(MachineAbility.MAINTENANCE);

    private final MachineAbility ability;

    MachinePart(MachineAbility ability) {
        this.ability = ability;
    }

    public Optional<MachineAbility> ability() {
        return Optional.ofNullable(ability);
    }
}
