package de.stevee.greggame.application.service;

import de.stevee.greggame.domain.crafting.CraftMultiplier;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.SteamSupply;
import de.stevee.greggame.domain.machine.ItemLogistics;
import de.stevee.greggame.domain.machine.PassiveProcessing;
import de.stevee.greggame.domain.machine.NanochipComplex;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.StoryArchive;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.infrastructure.network.MultiplayerService;

import static de.stevee.greggame.infrastructure.network.MultiplayerService.MachineAction.*;

public final class PlayerActions {
    private PlayerActions() { }

    public static void configureStandardAssembly(Machine machine) {
        if (!MultiplayerService.getInstance().requestMachineAction(machine, CONFIGURE_STANDARD, "", "", 0)) {
            applyStandardAssembly(machine);
        }
    }

    public static void applyStandardAssembly(Machine machine) {
        synchronized (GameStateLock.LOCK) {
            if (!machine.isMultiblock()) throw new IllegalArgumentException("Machine is not a multiblock");
            boolean wasFormed = machine.isFormed();
            var result = machine.getAssembly().configureStandard();
            if (!wasFormed && result.formed()) {
                QuestService.getInstance().recordMultiblockFormed(machine.getDefinition().id());
            }
            GameMessages.publish(result.formed() ? machine.displayName() + " formed"
                    : String.join("; ", result.diagnostics()));
        }
    }

    public static void gather(Item item) {
        if (!MultiplayerService.getInstance().requestFarm(item)) item.farm();
    }

    public static void setAutoFarmActive(Item item, boolean active) {
        if (!MultiplayerService.getInstance().requestAutoFarm(item, active)) AutoFarming.setActive(item, active);
    }

    public static boolean togglePin(Item item) {
        var multiplayer = MultiplayerService.getInstance();
        boolean client = multiplayer.isClient() || multiplayer.getMode() == MultiplayerService.Mode.CONNECTING;
        boolean pinned = InventoryPins.toggle(item, !client);
        if (pinned && client) multiplayer.reportPinnedItem(item);
        return pinned;
    }

    public static void claimQuestReward(String questId) {
        if (MultiplayerService.getInstance().requestQuestReward(questId)) return;
        try {
            boolean claimed = QuestService.getInstance().claimReward(questId);
            var chapter = claimed ? StoryArchive.claimedReward(questId) : null;
            GameMessages.publish(chapter != null ? "Story chapter recovered · " + chapter.title()
                    : claimed ? "Quest rewards claimed" : "Quest rewards already claimed");
        } catch (IllegalArgumentException | IllegalStateException error) {
            GameMessages.publish(error.getMessage());
        }
    }

    public static boolean craft(Recipe recipe, long quantity) {
        return MultiplayerService.getInstance().requestCraft(recipe, quantity)
                || recipe.startWithMultiplier(quantity) != null;
    }

    public static boolean craftMaximum(Recipe recipe) {
        return MultiplayerService.getInstance().requestCraftMaximum(recipe)
                || recipe.start(CraftMultiplier.MAXIMUM) != null;
    }

    public static boolean runRecipe(Machine machine, Recipe recipe, long limit) {
        return MultiplayerService.getInstance().requestMachineAction(machine, RUN_RECIPE, recipe.id(), "", limit)
                || recipe.startOnMachine(machine, limit) != null;
    }

    public static boolean runExactRecipe(Machine machine, Recipe recipe, long quantity) {
        return MultiplayerService.getInstance().requestMachineAction(machine, RUN_RECIPE_EXACT, recipe.id(), "", quantity)
                || recipe.startOnMachineExactly(machine, quantity) != null;
    }

    public static void setProductionPaused(Machine machine, boolean paused) {
        if (!MultiplayerService.getInstance().requestMachineAction(machine, SET_PRODUCTION_PAUSED, "", "", paused ? 1 : 0)) {
            machine.setProductionPaused(paused);
        }
    }

    public static void repeatRecipe(Machine machine, Recipe recipe) {
        if (!MultiplayerService.getInstance().requestMachineAction(machine, SET_REPEAT_RECIPE,
                recipe == null ? "" : recipe.id(), "", 0)) {
            PassiveProcessing.configure(machine, recipe);
        }
    }

    public static void configureNanochip(Machine machine, NanochipComplex.Command command, String argument, int value) {
        if (!MultiplayerService.getInstance().requestMachineAction(machine, NANOCHIP_CONTROL,
                command.name(), argument, value)) machine.nanochip().command(command, argument, value);
    }

    public static void collectFluid(Machine machine, Fluid fluid, long quantity) {
        if (MultiplayerService.getInstance().requestMachineAction(machine, COLLECT_FLUID, fluid.id(), "", quantity)) return;
        synchronized (GameStateLock.LOCK) {
            var tank = machine.getFluidTank();
            long amount = Math.min(quantity, tank.availableCapacity());
            if (amount > 0) tank.add(fluid, amount);
            else GameMessages.publish("No free capacity to collect " + fluid.displayName());
        }
    }

    public static void setFluidLogistics(Machine machine, boolean enabled) {
        if (!MultiplayerService.getInstance().requestMachineAction(machine, SET_FLUID_LOGISTICS, "", "", enabled ? 1 : 0)) {
            machine.setFluidLogisticsEnabled(enabled);
        }
    }

    public static void setItemLogistics(Machine machine, boolean enabled) {
        if (!MultiplayerService.getInstance().requestMachineAction(machine, SET_ITEM_LOGISTICS, "", "", enabled ? 1 : 0)) {
            machine.setItemLogisticsEnabled(enabled);
        }
    }

    public static void configureItemInputLink(Machine destination, String sourceId, Item item, int rate) {
        if (MultiplayerService.getInstance().requestMachineAction(destination, SET_ITEM_INPUT_LINK,
                item.id(), sourceId, rate)) return;
        ItemLogistics.configure(sourceId, destination.id(), item, rate);
    }

    public static void configureItemOutputLink(Machine source, String destinationId, Item item, int rate) {
        if (MultiplayerService.getInstance().requestMachineAction(source, SET_ITEM_OUTPUT_LINK,
                item.id(), destinationId, rate)) return;
        ItemLogistics.configure(source.id(), destinationId, item, rate);
    }

    public static void connectSteam(Machine receiver, Machine source) {
        String sourceId = source == null ? "" : source.id();
        if (!MultiplayerService.getInstance().requestMachineAction(receiver, SET_STEAM_SOURCE, sourceId, "", 0)) {
            SteamSupply.connect(receiver, source);
        }
    }

    public static void transferFluid(Machine source, Machine destination, Fluid fluid, long quantity) {
        if (MultiplayerService.getInstance().requestMachineAction(source, TRANSFER_FLUID, fluid.id(), destination.id(), quantity)) return;
        if (source.getFluidTank().transferTo(destination.getFluidTank(), fluid, quantity) == 0) {
            GameMessages.publish("No available capacity or unreserved fluid to transfer");
        }
    }
}
