package de.stevee.greggame.domain.crafting;

import de.stevee.greggame.infrastructure.content.ContentBootstrap;

import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.FluidTank;
import de.stevee.greggame.domain.fluid.FluidStack;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.ItemStack;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FluidRecipeTest {
    @BeforeEach
    void resetProcesses() {
        ProcessManager.getInstance().cancelAll();
        ProcessManager.getInstance().clearHistory();
    }

    @Test
    void itemAndFluidStacksMergeAndSplitWithoutMutatingDefinitions() {
        ItemStack items = new ItemStack(Items.Wood, 7);
        ItemStack mergedItems = items.merge(new ItemStack(Items.Wood, 3));
        ItemStack.Split itemSplit = mergedItems.split(4);
        assertEquals(10, mergedItems.quantity());
        assertEquals(6, itemSplit.remaining().quantity());
        assertEquals(4, itemSplit.extracted().quantity());
        assertThrows(IllegalArgumentException.class,
                () -> items.merge(new ItemStack(Items.Planks, 1)));
        assertThrows(ArithmeticException.class,
                () -> new ItemStack(Items.Wood, Integer.MAX_VALUE).merge(new ItemStack(Items.Wood, 1)));

        FluidStack fluid = new FluidStack(Fluids.WATER, 750);
        FluidStack mergedFluid = fluid.merge(new FluidStack(Fluids.WATER, 250));
        FluidStack.Split fluidSplit = mergedFluid.split(400);
        assertEquals(1_000, mergedFluid.milliBuckets());
        assertEquals(600, fluidSplit.remaining().milliBuckets());
        assertEquals(400, fluidSplit.extracted().milliBuckets());
        assertThrows(IllegalArgumentException.class,
                () -> fluid.merge(new FluidStack(Fluids.STEAM, 1)));
    }

    @Test
    void tankReservationsCommitAndReleaseWithoutChangingStoredFluidEarly() {
        FluidTank tank = new FluidTank(2_000);
        tank.add(new FluidStack(Fluids.WATER, 1_500));
        assertTrue(tank.reserveInput(Fluids.WATER, 1_000));
        assertTrue(tank.reserveOutput(Fluids.STEAM, 500));
        assertEquals(1_500, tank.quantity(Fluids.WATER));
        assertEquals(500, tank.available(Fluids.WATER));
        assertEquals(0, tank.availableCapacity());
        assertThrows(IllegalArgumentException.class, () -> tank.drain(Fluids.WATER, 501));

        tank.releaseInput(Fluids.WATER, 1_000);
        tank.releaseOutput(Fluids.STEAM, 500);
        assertEquals(1_500, tank.available(Fluids.WATER));
        assertEquals(500, tank.availableCapacity());

        assertTrue(tank.reserveInput(Fluids.WATER, 1_000));
        assertTrue(tank.reserveOutput(Fluids.STEAM, 500));
        tank.commitInput(Fluids.WATER, 1_000);
        tank.commitOutput(Fluids.STEAM, 500);
        assertEquals(500, tank.quantity(Fluids.WATER));
        assertEquals(500, tank.quantity(Fluids.STEAM));
        assertEquals(new FluidStack(Fluids.STEAM, 250), tank.drain(Fluids.STEAM, 250));
        assertEquals(250, tank.quantity(Fluids.STEAM));
        assertThrows(IllegalArgumentException.class, () -> tank.restore(Map.of("unknown", 1L)));
    }

    @Test
    void machineFluidTransferRespectsReservationsAndDestinationCapacity() {
        FluidTank source = new FluidTank(3_000);
        FluidTank destination = new FluidTank(1_000);
        source.add(Fluids.WATER, 2_500);
        assertTrue(source.reserveInput(Fluids.WATER, 500));

        assertEquals(1_000, source.transferTo(destination, Fluids.WATER, 2_000));
        assertEquals(1_500, source.quantity(Fluids.WATER));
        assertEquals(1_000, destination.quantity(Fluids.WATER));
        assertEquals(0, source.transferTo(destination, Fluids.WATER, 1_000));
        source.releaseInput(Fluids.WATER, 500);
        destination.drain(Fluids.WATER, 500);
        assertEquals(500, source.transferTo(destination, Fluids.WATER, 500));
        assertEquals(1_000, source.quantity(Fluids.WATER));
        assertEquals(1_000, destination.quantity(Fluids.WATER));
    }

    @Test
    void registeredRecipeIsImmutableAndExecutesFluidReservationsExactlyOnce() {
        ContentBootstrap.initialize();
        Machine reactorDefinition = Machines.CHEMICAL_REACTOR;
        int previousMachineCount = reactorDefinition.getQuantity();
        int previousWood = Items.Wood.getQuantity();
        int previousPlanks = Items.Planks.getQuantity();
        Recipe.Builder builder = Recipe.builder("test-fluid-" + UUID.randomUUID())
                .machine(reactorDefinition).voltage(Energy.VF.LV)
                .input(Items.Wood, 1).fluidInput(Fluids.WATER, 1_000)
                .output(Items.Planks, 1).fluidOutput(Fluids.STEAM, 500)
                .energy(0).duration(2);
        try {
            reactorDefinition.setCount(0);
            reactorDefinition.setCount(1);
            Machine reactor = reactorDefinition.getOwnedInstances().getFirst();
            reactor.getFluidTank().restore(Map.of("water", 3_000L));
            Items.Wood.restoreQuantity(1);
            Items.Planks.restoreQuantity(0);

            Recipe definition = builder.build();
            RecipeRegistry.register(definition);
            builder.input(Items.Wood, 1);
            assertEquals(1, definition.itemInputs().get(Items.Wood));
            assertThrows(UnsupportedOperationException.class,
                    () -> definition.fluidInputs().put(Fluids.STEAM, 1L));
            assertThrows(IllegalArgumentException.class, () -> RecipeRegistry.register(definition));

            Recipe executor = RecipeRegistry.byId().get(definition.id());
            assertSame(definition, executor, "The registry must execute the definition object directly");
            GameProcess process = executor.start(1);
            assertNotNull(process);
            assertEquals(Map.of(Fluids.WATER, 1_000L), process.getFluidInputs());
            assertEquals(Map.of(Fluids.STEAM, 500L), process.getFluidOutputs());
            assertEquals(3_000, reactor.getFluidTank().quantity(Fluids.WATER));
            assertEquals(2_000, reactor.getFluidTank().available(Fluids.WATER));
            assertTrue(ProcessManager.getInstance().cancel(process));
            assertEquals(ProcessState.CANCELLED, process.getState());
            assertEquals(3_000, reactor.getFluidTank().available(Fluids.WATER));
            assertEquals(0, reactor.getFluidTank().quantity(Fluids.STEAM));

            GameProcess completed = executor.start(1);
            assertNotNull(completed);
            ProcessManager.getInstance().tick(100);
            assertEquals(ProcessState.COMPLETED, completed.getState());
            assertEquals(2_000, reactor.getFluidTank().quantity(Fluids.WATER));
            assertEquals(500, reactor.getFluidTank().quantity(Fluids.STEAM));
            assertEquals(0, Items.Wood.getQuantity());
            assertEquals(1, Items.Planks.getQuantity());
        } finally {
            ProcessManager.getInstance().cancelAll();
            reactorDefinition.setCount(0);
            reactorDefinition.setCount(previousMachineCount);
            Items.Wood.restoreQuantity(previousWood);
            Items.Planks.restoreQuantity(previousPlanks);
        }
    }
}
