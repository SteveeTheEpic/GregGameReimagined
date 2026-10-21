package de.stevee.API.Energy;

import de.stevee.API.Items.Item;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.MachineRegistry;
import de.stevee.API.Machine.Machines;
import de.stevee.API.State.GameStateLock;
import de.stevee.API.services.QuestService;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Shared, non-spatial EU network. Recipe energy is total EU per parallel operation;
 * processes draw it over their duration while voltage remains an independent packet limit.
 */
public final class Energy {
    private static long baseCapacity = 10_000;
    private static long stored;
    private static long consumedThisTick;
    private static final Map<Machine, Long> machineConsumedThisTick = new java.util.IdentityHashMap<>();
    private static final int NETWORK_AMPS = 4;
    private static final LinkedHashMap<String, Integer> generatorTicks = new LinkedHashMap<>();

    private Energy() {}

    public static long getStored() {
        synchronized (GameStateLock.LOCK) { return Math.min(stored, getCapacity()); }
    }
    public static long getCapacity() {
        synchronized (GameStateLock.LOCK) {
            long result = baseCapacity;
            for (Machine machine : MachineRegistry.allInstances()) {
                if (!machine.isEnergyStorage()) continue;
                try {
                    result = Math.addExact(result, machine.getEnergyStorageCapacity());
                } catch (ArithmeticException exception) {
                    return Long.MAX_VALUE;
                }
            }
            return result;
        }
    }
    public static long getProduction() {
        synchronized (GameStateLock.LOCK) { return generationRate(); }
    }
    public static long getFreeCapacity() {
        synchronized (GameStateLock.LOCK) { return getCapacity() - getStored(); }
    }

    public static void tick() {
        synchronized (GameStateLock.LOCK) {
            stored = Math.min(stored, getCapacity());
            consumedThisTick = 0;
            machineConsumedThisTick.clear();
            boolean canGenerate = getFreeCapacity() > 0;
            long generated = 0;
            Map<String, Long> activeGenerators = new LinkedHashMap<>();
            for (Machine machine : MachineRegistry.allInstances()) {
                if (!machine.isGenerator() || !machine.isAvailable()
                        || machine.getVoltageTier().ordinal() > getStorageTier().ordinal()) {
                    generatorTicks.remove(machine.id());
                    continue;
                }
                if (!canGenerate) continue;
                int remaining = generatorTicks.getOrDefault(machine.id(), 0);
                if (remaining == 0) {
                    if (machine.getGeneratorFuelFluid() != null) {
                        long fuelAmount = machine.getGeneratorFluidConsumption();
                        if (machine.getFluidTank().available(machine.getGeneratorFuelFluid()) < fuelAmount) continue;
                        machine.getFluidTank().drain(machine.getGeneratorFuelFluid(), fuelAmount);
                    } else {
                        Item fuel = machine.getGeneratorFuel();
                        if (fuel == null || fuel.getAvailableQuantity() < 1) continue;
                        fuel.subQuantity(1);
                    }
                    remaining = machine.getGeneratorBurnTicks();
                }
                long machineOutput = machine.getMaximumGenerationPerTick();
                generated = saturatingAdd(generated, machineOutput);
                activeGenerators.merge(machine.getDefinition().name, machineOutput, Energy::saturatingAdd);
                if (remaining <= 1) generatorTicks.remove(machine.id());
                else generatorTicks.put(machine.id(), remaining - 1);
            }
            add(generated);
            if (generated > 0) {
                activeGenerators.forEach(QuestService.getInstance()::recordGeneratorProduced);
            }
        }
    }

    public static boolean canConsume(long amount) {
        synchronized (GameStateLock.LOCK) { return amount >= 0 && getStored() >= amount; }
    }

    public static boolean consume(long amount) {
        synchronized (GameStateLock.LOCK) {
            if (!canConsume(amount)) return false;
            stored -= amount;
            return true;
        }
    }

    public static void add(long amount) {
        synchronized (GameStateLock.LOCK) {
            long capacity = getCapacity();
            long available = Math.max(0, capacity - Math.min(stored, capacity));
            if (amount > 0) stored = amount >= available ? capacity : stored + amount;
        }
    }

    public static void setStored(long value) {
        synchronized (GameStateLock.LOCK) { stored = Math.clamp(value, 0, getCapacity()); }
    }

    public static void setCapacity(long value) {
        synchronized (GameStateLock.LOCK) {
            baseCapacity = Math.max(1, value);
            stored = Math.min(stored, getCapacity());
        }
    }

    public static long getBaseCapacity() {
        synchronized (GameStateLock.LOCK) { return baseCapacity; }
    }

    public static void subStored(long amount) { consume(amount); }

    public static boolean supportsVoltage(VF requiredVoltage) {
        synchronized (GameStateLock.LOCK) {
            return requiredVoltage != null
                    && getAvailableTier().getVoltage() >= requiredVoltage.getVoltage();
        }
    }

    public static long getMaxDrawPerTick() {
        synchronized (GameStateLock.LOCK) {
            return saturatingMultiply(getAvailableTier().getVoltage(), NETWORK_AMPS);
        }
    }

    public static long getMaxDrawPerTick(VF packetVoltage) {
        synchronized (GameStateLock.LOCK) {
            if (packetVoltage == null || !supportsVoltage(packetVoltage)) return 0;
            return Math.min(getMaxDrawPerTick(),
                    saturatingMultiply(packetVoltage.getVoltage(), packetVoltage.getMaxAmperage()));
        }
    }

    public static boolean consumeForProcess(long amount, VF voltage, int elapsedTicks) {
        return consumeForProcess(amount, voltage, elapsedTicks, null);
    }

    public static boolean consumeForProcess(long amount, VF voltage, int elapsedTicks, Machine machine) {
        synchronized (GameStateLock.LOCK) {
            if (amount < 0 || elapsedTicks < 1 || !supportsVoltage(voltage) || getStored() < amount) return false;
            long packetLimit = saturatingMultiply(
                    saturatingMultiply(voltage.getVoltage(), voltage.getMaxAmperage()), elapsedTicks);
            if (amount > packetLimit) return false;
            long maxEu;
            try {
                maxEu = Math.multiplyExact(getMaxDrawPerTick(), elapsedTicks);
            } catch (ArithmeticException exception) {
                maxEu = Long.MAX_VALUE;
            }
            if (amount > maxEu - Math.min(consumedThisTick, maxEu)) return false;
            if (machine != null) {
                long machineLimit;
                try {
                    machineLimit = Math.multiplyExact(machine.getMaxPowerPerTick(voltage), elapsedTicks);
                } catch (ArithmeticException exception) {
                    machineLimit = Long.MAX_VALUE;
                }
                long machineConsumed = machineConsumedThisTick.getOrDefault(machine, 0L);
                if (amount > machineLimit - Math.min(machineConsumed, machineLimit)) return false;
                machineConsumedThisTick.put(machine, machineConsumed + amount);
            }
            consumedThisTick += amount;
            stored -= amount;
            return true;
        }
    }

    public static void beginProcessTick() {
        synchronized (GameStateLock.LOCK) {
            consumedThisTick = 0;
            machineConsumedThisTick.clear();
        }
    }

    public static VF getAvailableTier() {
        synchronized (GameStateLock.LOCK) {
            Machine highestGenerator = null;
            for (Machine machine : MachineRegistry.allInstances()) {
                if (machine.isGenerator()
                        && (highestGenerator == null || machine.getVoltageTier().ordinal()
                        > highestGenerator.getVoltageTier().ordinal())) {
                    highestGenerator = machine;
                }
            }
            if (highestGenerator == null) return VF.ULV;
            VF storageTier = getStorageTier();
            return highestGenerator.getVoltageTier().ordinal() <= storageTier.ordinal()
                    ? highestGenerator.getVoltageTier() : storageTier;
        }
    }

    public static Map<String, Integer> snapshotGeneratorTicks() {
        synchronized (GameStateLock.LOCK) { return Map.copyOf(generatorTicks); }
    }

    public static void restoreGeneratorTicks(Map<String, Integer> snapshot) {
        synchronized (GameStateLock.LOCK) {
            generatorTicks.clear();
            for (Map.Entry<String, Integer> entry : snapshot.entrySet()) {
                Machine machine = MachineRegistry.allInstances().stream()
                        .filter(candidate -> candidate.id().equals(entry.getKey()) && candidate.isGenerator())
                        .findFirst().orElseGet(() -> MachineRegistry.all().stream()
                                .filter(candidate -> candidate.name.equals(entry.getKey()) && candidate.isGenerator())
                                .flatMap(candidate -> candidate.getOwnedInstances().stream())
                                .findFirst().orElse(null));
                if (machine == null) continue;
                int ticks = entry.getValue();
                if (ticks < 1 || ticks > machine.getGeneratorBurnTicks()) {
                    throw new IllegalArgumentException("Invalid generator state for " + entry.getKey());
                }
                generatorTicks.put(entry.getKey(), ticks);
            }
        }
    }

    public static void refreshStorageCapacity() {
        synchronized (GameStateLock.LOCK) { stored = Math.min(stored, getCapacity()); }
    }

    private static VF getStorageTier() {
        VF highest = VF.ULV;
        for (Machine machine : MachineRegistry.allInstances()) {
            if (machine.isEnergyStorage()
                    && machine.getStorageVoltageTier().ordinal() > highest.ordinal()) {
                highest = machine.getStorageVoltageTier();
            }
        }
        return highest;
    }

    private static long generationRate() {
        if (getFreeCapacity() == 0) return 0;
        long rate = 0;
        for (Machine machine : MachineRegistry.allInstances()) {
            if (machine.isGenerator() && machine.isAvailable()
                    && machine.getVoltageTier().ordinal() <= getStorageTier().ordinal()
                    && generatorTicks.getOrDefault(machine.id(), 0) > 0) {
                rate = saturatingAdd(rate,
                        machine.getMaximumGenerationPerTick());
            }
        }
        return rate;
    }

    private static long saturatingAdd(long first, long second) {
        try {
            return Math.addExact(first, second);
        } catch (ArithmeticException exception) {
            return Long.MAX_VALUE;
        }
    }

    private static long saturatingMultiply(long first, long second) {
        try {
            return Math.multiplyExact(first, second);
        } catch (ArithmeticException exception) {
            return Long.MAX_VALUE;
        }
    }

    public enum VF {
        ULV(8), LV(32), MV(128), HV(512), EV(2_048), IV(8_192), LuV(32_768),
        ZPM(131_072), UV(524_288), UHV(2_097_152), UEV(8_388_608),
        UIV(33_554_432), UMV(134_217_728), UXV(536_870_912),
        OpV(2_147_483_640L), MAX(8_589_934_592L);

        private final long voltage;
        VF(long voltage) { this.voltage = voltage; }
        public long getVoltage() { return voltage; }
        public String getId() { return name(); }
        public int getMaxAmperage() { return NETWORK_AMPS; }

        public static VF forVoltage(long voltage) {
            VF result = ULV;
            for (VF tier : values()) {
                if (tier.voltage > voltage) break;
                result = tier;
            }
            return result;
        }
    }
}
