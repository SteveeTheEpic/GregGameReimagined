package de.stevee.API.services;

import de.stevee.API.Machine.HeatingCoil;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.Machines;
import de.stevee.API.State.GameStateLock;

public final class HeatingCoilService {
    private HeatingCoilService() { }

    public static void upgrade(HeatingCoil nextCoil) {
        var furnace = Machines.ELECTRIC_BLAST_FURNACE.getOwnedInstances().stream()
                .findFirst().orElseThrow(() ->
                        new IllegalStateException("Build an Electric Blast Furnace before installing heating coils"));
        upgrade(furnace, nextCoil);
    }

    public static void upgrade(Machine furnace, HeatingCoil nextCoil) {
        synchronized (GameStateLock.LOCK) {
            if (furnace == null || furnace.getDefinition() != Machines.ELECTRIC_BLAST_FURNACE
                    || !furnace.isInstance()) {
                throw new IllegalArgumentException("Select an owned Electric Blast Furnace instance");
            }
            if (furnace.getDefinition().getOwnedInstance(furnace.getInstanceNumber()) != furnace) {
                throw new IllegalStateException("Build an Electric Blast Furnace before installing heating coils");
            }
            if (nextCoil == null || !furnace.hasHeatingCoils()) {
                throw new IllegalArgumentException("An Electric Blast Furnace coil tier is required");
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
            furnace.setPartCount(de.stevee.API.Machine.Structure.MachinePart.HEATING_COIL, quantity);
        }
    }
}
