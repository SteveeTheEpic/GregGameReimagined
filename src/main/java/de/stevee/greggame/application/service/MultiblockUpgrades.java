package de.stevee.greggame.application.service;

import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineDevelopment;
import de.stevee.greggame.domain.machine.MachineRole;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.infrastructure.network.MultiplayerService;

import java.util.ArrayList;
import java.util.List;

public final class MultiblockUpgrades {
    public enum Kind { HATCH, PARALLEL, OVERCLOCK, AMPERAGE, DEVELOPMENT }

    public record Option(Kind kind, int target, String description, Item part, int quantity, String blocker) {
        public String label() {
            return description + (quantity == 0 ? "" : " | " + quantity + " " + part.displayName())
                    + (blocker.isEmpty() ? "" : " | " + blocker);
        }
    }

    private MultiblockUpgrades() { }

    public static List<Option> availableUpgrades(Machine machine) {
        synchronized (GameStateLock.LOCK) {
            if (!isOwnedMultiblock(machine)) return List.of();
            var options = new ArrayList<Option>();
            var structure = machine.getAssembly().getDefinition();
            boolean powered = structure.maximumCount(MachinePart.ENERGY_INPUT) > 0;
            var next = Progression.nextNetworkVoltage(machine.getEnergyHatchTier());
            var progression = Progression.getInstance();
            if (powered && next != null && next.ordinal() <= machine.getMaximumOperatingTier().ordinal()) {
                var tier = progression.tierForVoltage(next.ordinal());
                String blocker = Progression.networkVoltage().ordinal() < next.ordinal() ? "Needs " + next + " grid" : "";
                options.add(option(Kind.HATCH, next.ordinal(), "Raise hatch voltage to " + next,
                        progression.circuit(tier), 2, blocker));
            }
            if (machine.getRole() == MachineRole.PRODUCTION) {
                var development = MachineDevelopment.forMachine(machine);
                if (development != null && machine.getDevelopmentTier() < 4) {
                    int target = machine.getDevelopmentTier() + 1;
                    var tier = development.requiredVoltage(target);
                    String blocker = !machine.isFormed() ? "Form the structure first"
                            : machine.getEnergyHatchTier().ordinal() < tier.getVoltage().ordinal()
                            || Progression.networkVoltage().ordinal() < tier.getVoltage().ordinal()
                            ? "Needs a " + tier.getVoltage() + " grid and hatch" : "";
                    String effect = switch (target) {
                        case 2 -> "advanced recipes";
                        case 3 -> "4× batch capacity";
                        default -> development.title() + " and perfect overclocking";
                    };
                    options.add(option(Kind.DEVELOPMENT, target, "Upgrade machine to tier " + target + " · " + effect,
                            progression.circuit(tier), 4 << (target - 2), blocker));
                }
                int amps = machine.getAmperageMultiplier();
                if (powered && amps < 8 && machine.getDefinition() != Machines.NANOCHIP_ASSEMBLY_COMPLEX) {
                    var tier = progression.tierForVoltage(machine.getEnergyHatchTier().ordinal());
                    options.add(option(Kind.AMPERAGE, amps * 2,
                            "Double hatch amperage to %,d A per hatch".formatted(machine.getPortAmperage() * 2),
                            progression.circuit(tier), 2, machine.isFormed() ? "" : "Form the structure first"));
                }
                int base = machine.getDefinition().getMaxParallel();
                int limit = Math.min(1_000_000, base * 2);
                int parallel = machine.getMaxParallel();
                if (parallel < limit) {
                    int target = Math.min(limit, Math.max(base, parallel) + Math.max(1, base / 2));
                    var tier = progression.tierForVoltage(machine.getVoltageTier().ordinal());
                    options.add(option(Kind.PARALLEL, target, "Raise machine batch limit to " + target,
                            progression.casing(tier), 2, machine.isFormed() ? "" : "Form the structure first"));
                }
                if (powered) {
                    boolean enabled = machine.isOverclockingEnabled();
                    options.add(option(Kind.OVERCLOCK, enabled ? 0 : 1,
                            enabled ? "Disable overclocking" : "Enable overclocking", Items.AdvancedComponent,
                            enabled ? 0 : 2, machine.isFormed() ? "" : "Form the structure first"));
                }
            }
            return List.copyOf(options);
        }
    }

    private static Option option(Kind kind, int target, String text, Item part, int quantity, String blocker) {
        if (blocker.isEmpty() && part.getAvailableQuantity() < quantity) blocker = "Missing materials";
        return new Option(kind, target, text, part, quantity, blocker);
    }

    public static void install(Machine machine, Option option) {
        if (!MultiplayerService.getInstance().requestMachineAction(machine,
                MultiplayerService.MachineAction.INSTALL_MULTIBLOCK_UPGRADE, option.kind().name(), "", option.target())) {
            apply(machine, option.kind(), option.target());
        }
    }

    public static void apply(Machine machine, Kind kind, int target) {
        synchronized (GameStateLock.LOCK) {
            Option option = availableUpgrades(machine).stream()
                    .filter(candidate -> candidate.kind() == kind && candidate.target() == target)
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("This upgrade is no longer available"));
            if (!option.blocker().isEmpty()) throw new IllegalStateException(option.label());
            switch (kind) {
                case HATCH -> machine.setEnergyHatchTier(Energy.VF.values()[target]);
                case PARALLEL -> machine.setMaxParallel(target);
                case OVERCLOCK -> machine.setOverclockingEnabled(target == 1);
                case AMPERAGE -> machine.setAmperageMultiplier(target);
                case DEVELOPMENT -> {
                    machine.restoreDevelopmentTier(target);
                    if (machine.hasPerfectOverclocking()) machine.setOverclockingEnabled(true);
                }
            }
            if (option.quantity() > 0) option.part().subQuantity(option.quantity());
        }
    }

    private static boolean isOwnedMultiblock(Machine machine) {
        return machine != null && machine.isInstance() && machine.isMultiblock()
                && machine.getDefinition().getOwnedInstance(machine.getInstanceNumber()) == machine;
    }
}
