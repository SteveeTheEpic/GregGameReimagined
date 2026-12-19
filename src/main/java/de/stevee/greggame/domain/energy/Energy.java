package de.stevee.greggame.domain.energy;

import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.domain.quest.QuestService;
import lombok.Getter;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;


public final class Energy {
    private static long baseCapacity = 10_000;
    private static final BigInteger LONG_LIMIT = BigInteger.valueOf(Long.MAX_VALUE);
    private static BigInteger stored = BigInteger.ZERO;
    private static long consumedThisTick;
    private static final Map<Machine, Long> machineConsumedThisTick = new java.util.IdentityHashMap<>();
    private static final int AMPS_PER_BUFFER = 4;
    private static final LinkedHashMap<String, Integer> generatorTicks = new LinkedHashMap<>();

    private Energy() {}

    public static long getStored() {
        synchronized (GameStateLock.LOCK) { return getStoredExact().min(LONG_LIMIT).longValue(); }
    }

    public static BigInteger getStoredExact() {
        synchronized (GameStateLock.LOCK) { return clampToCapacity(stored); }
    }

    public static boolean hasUnlimitedStorage() {
        synchronized (GameStateLock.LOCK) {
            return MachineRegistry.allInstances().stream().anyMatch(Machine::isUnlimitedEnergyStorage);
        }
    }

    /** Capacity of the finite buffers, used as the limit when no unlimited capacitor is installed. */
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
        synchronized (GameStateLock.LOCK) {
            return hasUnlimitedStorage() ? Long.MAX_VALUE : getCapacity() - getStored();
        }
    }

    public static void tick() {
        synchronized (GameStateLock.LOCK) {
            stored = clampToCapacity(stored);
            consumedThisTick = 0;
            machineConsumedThisTick.clear();
            long remainingInput = Math.min(getFreeCapacity(), getMaxDrawPerTick());
            VF storageTier = getStorageTier();
            Map<String, Long> activeGenerators = new LinkedHashMap<>();
            var owned = MachineRegistry.allInstances();
            var installedGenerators = new java.util.HashSet<String>();
            for (Machine machine : owned) {
                if (!machine.isGenerator()) continue;
                installedGenerators.add(machine.id());
                if (!machine.isAvailable() || machine.getVoltageTier().ordinal() > storageTier.ordinal()) continue;
                long machineOutput = machine.getMaximumGenerationPerTick();
                if (machineOutput < 1 || machineOutput > remainingInput) continue;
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
                stored = stored.add(BigInteger.valueOf(machineOutput));
                remainingInput -= machineOutput;
                activeGenerators.merge(machine.getDefinition().name, machineOutput, Energy::saturatingAdd);
                if (remaining <= 1) generatorTicks.remove(machine.id());
                else generatorTicks.put(machine.id(), remaining - 1);
            }
            generatorTicks.keySet().retainAll(installedGenerators);
            activeGenerators.forEach(QuestService.getInstance()::recordGeneratorProduced);
        }
    }

    public static void add(long amount) {
        synchronized (GameStateLock.LOCK) {
            if (amount > 0) stored = clampToCapacity(stored.add(BigInteger.valueOf(amount)));
        }
    }

    public static void setStored(long value) {
        restoreStored(BigInteger.valueOf(value));
    }

    public static void restoreStored(BigInteger value) {
        synchronized (GameStateLock.LOCK) { stored = clampToCapacity(value.max(BigInteger.ZERO)); }
    }

    public static void setCapacity(long value) {
        synchronized (GameStateLock.LOCK) {
            baseCapacity = Math.max(1, value);
            stored = clampToCapacity(stored);
        }
    }

    public static long getBaseCapacity() {
        synchronized (GameStateLock.LOCK) { return baseCapacity; }
    }

    public static boolean supportsVoltage(VF requiredVoltage) {
        synchronized (GameStateLock.LOCK) {
            return requiredVoltage != null
                    && getAvailableTier().getVoltage() >= requiredVoltage.getVoltage();
        }
    }

    public static long getMaxDrawPerTick() {
        synchronized (GameStateLock.LOCK) {
            long voltage = getAvailableTier().getVoltage();
            long transfer = 0;
            for (Machine machine : MachineRegistry.allInstances()) {
                if (!machine.isEnergyStorage()) continue;
                long portVoltage = Math.min(voltage, machine.getStorageVoltageTier().getVoltage());
                transfer = saturatingAdd(transfer, saturatingMultiply(portVoltage, machine.getPortAmperage()));
            }
            return transfer == 0 ? saturatingMultiply(VF.ULV.getVoltage(), AMPS_PER_BUFFER) : transfer;
        }
    }

    public static long getMaxDrawPerTick(VF packetVoltage) {
        return getMaxDrawPerTick(packetVoltage, AMPS_PER_BUFFER);
    }

    public static long getMaxDrawPerTick(VF packetVoltage, long amps) {
        synchronized (GameStateLock.LOCK) {
            if (packetVoltage == null || amps <= 0 || !supportsVoltage(packetVoltage)) return 0;
            return Math.min(getMaxDrawPerTick(),
                    saturatingMultiply(packetVoltage.getVoltage(), amps));
        }
    }

    public static boolean consumeForProcess(long amount, VF voltage, int elapsedTicks) {
        return consumeForProcess(amount, voltage, elapsedTicks, null);
    }

    public static boolean consumeForProcess(long amount, VF voltage, int elapsedTicks, Machine machine) {
        synchronized (GameStateLock.LOCK) {
            if (amount < 0 || elapsedTicks < 1 || !supportsVoltage(voltage) || getStored() < amount) return false;
            long packetLimit = saturatingMultiply(machine == null ? getMaxDrawPerTick(voltage)
                    : machine.getMaxPowerPerTick(voltage), elapsedTicks);
            if (amount > packetLimit) return false;
            long maxEu;
            try {
                maxEu = Math.multiplyExact(getMaxDrawPerTick(), elapsedTicks);
            } catch (ArithmeticException exception) {
                maxEu = Long.MAX_VALUE;
            }
            if (amount > maxEu - Math.min(consumedThisTick, maxEu)) return false;
            if (machine != null) {
                long machineConsumed = machineConsumedThisTick.getOrDefault(machine, 0L);
                if (amount > packetLimit - Math.min(machineConsumed, packetLimit)) return false;
                machineConsumedThisTick.put(machine, machineConsumed + amount);
            }
            consumedThisTick += amount;
            stored = stored.subtract(BigInteger.valueOf(amount));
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
        synchronized (GameStateLock.LOCK) { stored = clampToCapacity(stored); }
    }

    private static BigInteger clampToCapacity(BigInteger amount) {
        return hasUnlimitedStorage() ? amount : amount.min(BigInteger.valueOf(getCapacity()));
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
        long remaining = Math.min(getFreeCapacity(), getMaxDrawPerTick());
        long rate = 0;
        VF storageTier = getStorageTier();
        for (Machine machine : MachineRegistry.allInstances()) {
            if (machine.isGenerator() && machine.isAvailable()
                    && machine.getVoltageTier().ordinal() <= storageTier.ordinal()
                    && generatorTicks.getOrDefault(machine.id(), 0) > 0) {
                long output = machine.getMaximumGenerationPerTick();
                if (output > remaining) continue;
                rate += output;
                remaining -= output;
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

    @Getter
    public enum VF {
        ULV(8), LV(32), MV(128), HV(512), EV(2_048), IV(8_192), LuV(32_768),
        ZPM(131_072), UV(524_288), UHV(2_097_152), UEV(8_388_608),
        UIV(33_554_432), UMV(134_217_728), UXV(536_870_912),
        OpV(2_147_483_648L), MAX(8_589_934_592L);

        private final long voltage;
        VF(long voltage) { this.voltage = voltage; }

        public String getId() { return name(); }
        public int getMaxAmperage() { return AMPS_PER_BUFFER; }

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
