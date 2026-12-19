package de.stevee.greggame.application.service;

import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.state.GameStateLock;

public final class HeatingCoilService {
    private HeatingCoilService() { }

    public static void upgrade(Machine furnace, HeatingCoil nextCoil) {
        synchronized (GameStateLock.LOCK) {
            if (furnace == null || !furnace.isInstance() || !furnace.hasHeatingCoils()) {
                throw new IllegalArgumentException("Select an owned multiblock with heating coils");
            }
            if (furnace.getDefinition().getOwnedInstance(furnace.getInstanceNumber()) != furnace) {
                throw new IllegalStateException("Build the multiblock before installing heating coils");
            }
            if (nextCoil == null) {
                throw new IllegalArgumentException("A heating coil tier is required");
            }
            HeatingCoil currentCoil = furnace.getHeatingCoil();
            if (currentCoil != null && nextCoil.tier() <= currentCoil.tier()) {
                throw new IllegalArgumentException("Heating coils can only be upgraded to a higher tier");
            }
            int quantity = HeatingCoil.BLOCKS_PER_SET;
            if (nextCoil.item().getAvailableQuantity() < quantity) {
                throw new IllegalStateException("Requires %d %s".formatted(quantity, nextCoil.item().name));
            }
            if (currentCoil != null
                    && currentCoil.item().getAvailableOutputCapacity() < quantity) {
                throw new IllegalStateException("Not enough inventory capacity to refund the installed coils");
            }

            nextCoil.item().subQuantity(quantity);
            if (currentCoil != null) currentCoil.item().addQuantity(quantity);
            furnace.restoreHeatingCoil(nextCoil);
            furnace.setPartCount(de.stevee.greggame.domain.machine.structure.MachinePart.HEATING_COIL, quantity);
        }
    }
}
