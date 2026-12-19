package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.progression.Progression.Tier;
import de.stevee.greggame.domain.state.GameStateLock;

import java.util.List;

/** A point-to-point pipe feeding an early machine's existing tank. */
public final class SteamSupply {
    static final long FLOW_PER_UPDATE = 500;

    private SteamSupply() {}

    public static boolean accepts(Machine machine) {
        return machine != null && machine.isInstance() && canReceive(machine.getDefinition());
    }

    public static boolean canReceive(Machine definition) {
        return definition == Machines.STEAM_WORKSHOP
                || definition == Machines.GENERATORS.get(Tier.ULV);
    }

    public static boolean canSupply(Machine definition) {
        return definition == Machines.BOILER || definition == Machines.COKE_STEAM_PLANT;
    }

    public static List<Machine> sources() {
        return MachineRegistry.allInstances().stream().filter(machine -> canSupply(machine.getDefinition())).toList();
    }

    public static void connect(Machine receiver, Machine source) {
        synchronized (GameStateLock.LOCK) {
            if (!accepts(receiver) || MachineRegistry.instanceById(receiver.id()) != receiver
                    || source != null && (!canSupply(source.getDefinition())
                    || MachineRegistry.instanceById(source.id()) != source)) {
                throw new IllegalArgumentException("Connect an owned boiler to an owned steam machine");
            }
            receiver.restoreSteamSource(source == null ? "" : source.id());
        }
    }

    public static boolean usesDedicatedSteam(Machine receiver) {
        return receiver.getDefinition() == Machines.STEAM_WORKSHOP || !receiver.getSteamSourceId().isEmpty();
    }

    static void tick(List<Machine> machines) {
        for (Machine receiver : machines) {
            if (receiver.getSteamSourceId().isEmpty() || !receiver.isAvailable()) continue;
            Machine source = MachineRegistry.instanceById(receiver.getSteamSourceId());
            if (source != null) {
                source.getFluidTank().transferTo(receiver.getFluidTank(), Fluids.STEAM, FLOW_PER_UPDATE);
            }
        }
    }

    public static String status(Machine receiver) {
        synchronized (GameStateLock.LOCK) {
            String id = receiver.getSteamSourceId();
            if (id.isEmpty()) return "No boiler connected";
            Machine source = MachineRegistry.instanceById(id);
            if (source == null) return "Connected boiler is missing";
            String state;
            if (!receiver.isAvailable()) state = "receiver paused";
            else if (receiver.getFluidTank().availableCapacity() == 0) state = "receiver tank full";
            else if (source.getFluidTank().available(Fluids.STEAM) == 0) state = "boiler has no steam";
            else state = "up to " + FLOW_PER_UPDATE + " mB per transfer";
            return source.displayName() + " · " + state;
        }
    }
}
