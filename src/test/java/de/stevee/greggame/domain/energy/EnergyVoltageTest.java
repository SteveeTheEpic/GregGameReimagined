package de.stevee.greggame.domain.energy;


import de.stevee.greggame.domain.progression.Progression;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.fluid.Fluids;
import java.util.Map;

class EnergyVoltageTest {
    @Test
    void voltageTiersStartAtUlvAndScaleByFour() {
        assertEquals(8, Energy.VF.ULV.getVoltage());
        assertEquals(32, Energy.VF.LV.getVoltage());
        assertEquals(128, Energy.VF.MV.getVoltage());
        assertEquals(512, Energy.VF.HV.getVoltage());
        assertEquals(Energy.VF.ULV, Energy.VF.forVoltage(31));
        assertEquals(Energy.VF.LV, Energy.VF.forVoltage(32));
        assertEquals(Energy.VF.MV, Energy.VF.forVoltage(128));
        assertTrue(Energy.VF.MAX.getVoltage() > Integer.MAX_VALUE);
        assertEquals(Energy.VF.MAX, Energy.VF.forVoltage(Energy.VF.MAX.getVoltage()));
        assertTrue(java.util.Arrays.stream(Energy.VF.values()).map(Energy.VF::getVoltage)
                .distinct().count() == Energy.VF.values().length);
    }

    @org.junit.jupiter.api.Test
    void packetVoltageAndNetworkAmperageLimitPowerDraw() {
        Map<Machine, Integer> originalCounts = Machines.machines.stream().collect(
                java.util.stream.Collectors.toMap(machine -> machine, Machine::getCount));
        Map<String, Integer> originalGeneratorTicks = Energy.snapshotGeneratorTicks();
        long originalCapacity = Energy.getBaseCapacity();
        long originalStored = Energy.getStored();
        try {
            Machines.GENERATORS.values().forEach(machine -> machine.setCount(0));
            Machines.ENERGY_STORAGE.values().forEach(machine -> machine.setCount(0));
            Energy.restoreGeneratorTicks(java.util.Map.of());
            Energy.setCapacity(10_000);
            Energy.setStored(1_000);
            Energy.beginProcessTick();
            assertFalse(Energy.consumeForProcess(33, Energy.VF.ULV, 1));
            assertTrue(Energy.consumeForProcess(32, Energy.VF.ULV, 1));
            assertFalse(Energy.consumeForProcess(1, Energy.VF.ULV, 1),
                    "Four ULV amps are the total transfer budget for the tick");

            Machines.GENERATORS.values().forEach(machine -> machine.setCount(0));
            Machines.ENERGY_STORAGE.values().forEach(machine -> machine.setCount(0));
            Machines.GENERATORS.get(de.stevee.greggame.domain.progression.Progression.Tier.MAX).setCount(1);
            Machines.ENERGY_STORAGE.get(de.stevee.greggame.domain.progression.Progression.Tier.MAX).setCount(1);
            assertTrue(Energy.supportsVoltage(Energy.VF.MAX));
            assertEquals(34_359_738_368L, Energy.getMaxDrawPerTick());
            Machines.ENERGY_STORAGE.get(Progression.Tier.MAX).setCount(2);
            assertEquals(68_719_476_736L, Energy.getMaxDrawPerTick());
            assertEquals(34_359_738_368L, Energy.getMaxDrawPerTick(Energy.VF.MAX),
                    "Additional buffers expand the grid without raising a single process's packet limit");

            var generator = Machines.GENERATORS.get(Progression.Tier.MAX).getOwnedInstances().getFirst();
            long packet = generator.getMaximumGenerationPerTick();
            long fuel = generator.getGeneratorFluidConsumption();
            generator.getFluidTank().add(Fluids.HYDROGEN_PLASMA, fuel);
            Energy.setStored(Energy.getCapacity() - packet + 1);
            Energy.tick();
            assertEquals(fuel, generator.getFluidTank().available(Fluids.HYDROGEN_PLASMA));
            assertFalse(Energy.snapshotGeneratorTicks().containsKey(generator.id()));
            Energy.setStored(Energy.getCapacity() - packet);
            Energy.tick();
            assertEquals(Energy.getCapacity(), Energy.getStored());
            assertEquals(0, generator.getFluidTank().available(Fluids.HYDROGEN_PLASMA));
            int burnRemaining = Energy.snapshotGeneratorTicks().get(generator.id());
            Energy.tick();
            assertEquals(burnRemaining, Energy.snapshotGeneratorTicks().get(generator.id()));
        } finally {
            originalCounts.forEach(Machine::setCount);
            Energy.setCapacity(originalCapacity);
            Energy.setStored(originalStored);
            Energy.restoreGeneratorTicks(originalGeneratorTicks);
        }
    }
}
