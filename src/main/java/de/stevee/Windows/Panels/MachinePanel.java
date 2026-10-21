package de.stevee.Windows.Panels;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import de.stevee.API.Craft.Modifier.Modifier;
import de.stevee.API.Craft.Modifier.ModifierStats;
import de.stevee.API.Fluid.FluidRegistry;
import de.stevee.API.Fluid.Fluids;
import de.stevee.API.Craft.Recipe;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.MachineCatalog;
import de.stevee.API.Machine.MachineRegistry;
import de.stevee.API.Machine.HeatingCoil;
import de.stevee.API.Machine.MachineRole;
import de.stevee.API.Machine.MachineVariant;
import de.stevee.API.Machine.Structure.MachinePart;
import de.stevee.API.Machine.Module.Module;
import de.stevee.API.Machine.Module.Modules;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Render.DefaultPanel;
import de.stevee.API.Render.UI.Component.ScrollingLabel;
import de.stevee.API.Render.UI.Component.HoverActionListBox;
import de.stevee.API.Render.UI.UI;
import de.stevee.API.services.HeatingCoilService;
import de.stevee.API.Network.MultiplayerService;

import java.util.Locale;

public class MachinePanel extends DefaultPanel {
    private final Panel machineInfo = new Panel(new BorderLayout());
    private final TextBox details = new TextBox(new TerminalSize(32, 10), "", TextBox.Style.MULTI_LINE);
    private final TextBox search = new TextBox(new TerminalSize(30, 1));
    private MachineRole roleFilter;
    private Machine inspectedMachine;

    public MachinePanel(String title) {
        super(title);
        addHeaderComponent(search.withBorder(Borders.singleLine("Search machines")));
        Panel roleFilters = new Panel(new LinearLayout(Direction.HORIZONTAL));
        roleFilters.addComponent(new Button("All", () -> setRoleFilter(null)));
        roleFilters.addComponent(new Button("Production", () -> setRoleFilter(MachineRole.PRODUCTION)));
        roleFilters.addComponent(new Button("Generators", () -> setRoleFilter(MachineRole.GENERATOR)));
        roleFilters.addComponent(new Button("Energy storage", () -> setRoleFilter(MachineRole.ENERGY_STORAGE)));
        addHeaderComponent(roleFilters);
        search.setTextChangeListener((text, changedByUser) -> refresh());
        details.setReadOnly(true);
        details.setVerticalFocusSwitching(false);
        details.setHorizontalFocusSwitching(false);
        machineInfo.setVisible(false);
        getRoot().addComponent(machineInfo.withBorder(Borders.singleLine("Machine Details")),
                BorderLayout.Location.CENTER);
    }

    public void refresh() {
        clearItems();
        String query = search.getText().toLowerCase(Locale.ROOT).trim();
        MachineCatalog.definitions().stream()
                .filter(machine -> query.isEmpty()
                        || machine.id().toLowerCase(Locale.ROOT).contains(query)
                        || machine.getName().toLowerCase(Locale.ROOT).contains(query)
                        || machine.getDescription().toLowerCase(Locale.ROOT).contains(query))
                .filter(machine -> roleFilter == null || machine.getRole() == roleFilter)
                .forEach(definition -> {
                    var instances = definition.getOwnedInstances();
                    if (instances.isEmpty()) {
                        addItem("%s | %s | owned: 0".formatted(
                                        definition.getRole().name().replace('_', ' '), definition.displayName()),
                                () -> initPanel(definition));
                    } else {
                        instances.forEach(instance -> addItem("%s | %s".formatted(
                                        instance.getRole().name().replace('_', ' '), instance.displayName()),
                                () -> initPanel(instance)));
                    }
                });
        if (inspectedMachine != null && machineInfo.isVisible()) {
            Machine refreshed = MachineRegistry.instanceById(inspectedMachine.id());
            if (refreshed != null) initPanel(refreshed);
            else hidePanel();
        }
    }

    private void initPanel(Machine machine) {
        inspectedMachine = machine;
        machineInfo.removeAllComponents();
        Panel header = new Panel(new LinearLayout(Direction.HORIZONTAL));
        Label title = new Label(machine.displayName());
        title.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
        header.addComponent(title);
        HoverActionListBox navigation = new HoverActionListBox();
        navigation.addItem("Back to machine list", this::hidePanel);
        header.addComponent(navigation);

        StringBuilder body = new StringBuilder();
        body.append("Role: ").append(machine.getRole()).append('\n')
                .append("Family: ").append(machine.getFamily()).append('\n')
                .append("Variant: ").append(machine.getVariant()).append('\n')
                .append("Instance: ").append(machine.isInstance()
                        ? machine.getDefinition().displayName() + " #" + machine.getInstanceNumber()
                        : "machine type")
                .append('\n')
                .append("Owned copies: ").append(machine.getDefinition().getCount()).append('\n');
        var categories = MachineCatalog.supportedCategories(machine.getDefinition());
        body.append("Processing categories: ")
                .append(categories.isEmpty() ? "none registered" : String.join(", ", categories)).append('\n');
        Machine counterpart = MachineCatalog.counterpart(machine.getDefinition());
        if (counterpart != null) {
            body.append(machine.getVariant() == MachineVariant.SINGLE_BLOCK
                    ? "Industrial upgrade: " : "Single-block counterpart: ")
                    .append(counterpart.displayName()).append('\n');
        }
        Recipe construction = MachineCatalog.constructionRecipe(machine.getDefinition());
        if (construction != null) {
            body.append("Construction recipe: ").append(construction.id());
            if (construction.unlockKey() != null) {
                body.append(" (unlock: ").append(construction.unlockKey()).append(')');
            }
            body.append('\n');
        }
        if (machine.getRequiredCircuit() != null && !machine.getRequiredCircuit().isBlank()) {
            body.append("Required circuit: ").append(machine.getRequiredCircuit()).append('\n');
        }
        boolean energyRelevant = Progression.getInstance().isEnergyRelevant();
        if (energyRelevant) {
            body.append("Rated voltage: ").append(machine.getVoltageTier())
                    .append(" (").append(machine.getMaxUsage()).append(" EU)\n");
            body.append("Operating/hatch tier: ").append(machine.getEffectiveVoltageTier()).append('\n');
            if (machine.isGenerator()) {
                body.append("Generator output: ").append(String.format("%,d EU/t; burn cycle %d ticks",
                        machine.getGeneratorEuPerTick(), machine.getGeneratorBurnTicks())).append('\n');
                if (machine.getGeneratorFuelFluid() != null) {
                    var fuel = machine.getGeneratorFuelFluid();
                    body.append("Accepted fuel: ").append(fuel.displayName()).append('\n')
                            .append("Consumption: ").append(machine.getGeneratorFluidConsumption())
                            .append(" mB per burn cycle\n")
                            .append("Fuel available: ").append(machine.getFluidTank().available(fuel))
                            .append(" mB\n");
                } else if (machine.getGeneratorFuel() != null) {
                    body.append("Accepted fuel: ").append(machine.getGeneratorFuel().displayName())
                            .append("\nFuel available: ")
                            .append(machine.getGeneratorFuel().getAvailableQuantity()).append('\n');
                }
            }
            if (machine.isEnergyStorage()) {
                body.append("Storage: ").append(String.format("%,d EU at %s",
                        machine.getEnergyStorageCapacity(), machine.getStorageVoltageTier())).append('\n');
            }
        }
        body.append("Parallel limit: ").append(machine.getMaxParallel()).append('\n');
        if (machine.getFluidTank().capacity() > 0) {
            body.append("Fluid tank: ").append(machine.getFluidTank().capacity()).append(" mB\n");
            if (machine.getFluidTank().snapshot().isEmpty()) {
                body.append("  Empty\n");
            } else {
                machine.getFluidTank().snapshot().forEach((fluidId, amount) -> {
                    var fluid = FluidRegistry.get(fluidId);
                    body.append("  ").append(fluid == null ? fluidId : fluid.displayName())
                            .append(": ").append(amount).append(" mB\n");
                });
            }
        }
        if (machine.isMultiblock()) {
            body.append("Overclocking: ").append(machine.isOverclockingEnabled() ? "enabled" : "disabled")
                    .append("; ceiling is the installed energy-hatch tier\n");
            body.append("Structure: ").append(machine.isFormed() ? "FORMED" : "INCOMPLETE").append('\n');
            machine.getAssembly().getParts().forEach((part, amount) ->
                    body.append("  %s: %d%n".formatted(part, amount)));
            if (!machine.isFormed()) {
                machine.getAssembly().getLastResult().diagnostics()
                        .forEach(diagnostic -> body.append("  ").append(diagnostic).append('\n'));
            }
        }
        if (machine.hasHeatingCoils()) {
            HeatingCoil coil = machine.getHeatingCoil();
            body.append("Heating coils: ").append(coil == null ? "not installed" : coil.displayName())
                    .append('\n');
            body.append("Coil temperature: ").append(machine.getHeatingCoilTemperature()).append(" C\n")
                    .append("Coil level: ").append(coil == null ? 0 : coil.level()).append('\n')
                    .append("Coil energy discount: ").append(coil == null ? 0 : coil.energyDiscount()).append('\n');
            if (coil != null) {
                body.append("Next coil upgrade refunds ")
                        .append(HeatingCoil.BLOCKS_PER_SET).append(" ").append(coil.displayName()).append('\n');
            }
        }
        body.append("Modifiers\n");
        var modifiers = machine.getAllModifiers();
        if (modifiers.isEmpty()) {
            body.append("  None\n");
        } else {
            for (Modifier modifier : modifiers) body.append("  + ").append(modifier.getName()).append('\n');
        }

        ModifierStats stats = machine.getModifierStats();
        body.append("Effective stats\n")
                .append("  Speed:  x%.2f%n".formatted(stats.getSpeedMultiplier()));
        if (energyRelevant) {
            body.append("  Energy: x%.2f%n".formatted(stats.getEnergyMultiplier()))
                    .append("  Energy offset: %+d EU%n".formatted(stats.getEnergyConstant()));
        }
        body.append("  Inputs: x%.2f%n".formatted(stats.getInputMultiplier()));
        body.append("Installed modules\n");
        if (machine.getModules().isEmpty()) {
            body.append("  None\n");
        } else {
            for (Module module : machine.getModules()) body.append("  ").append(module.getName()).append('\n');
        }

        details.setText(body.toString());
        machineInfo.addComponent(header, BorderLayout.Location.TOP);
        machineInfo.addComponent(details.withBorder(Borders.singleLine("Details — Up/Down to scroll")),
                BorderLayout.Location.CENTER);
        if (machine.isInstance()) {
            if (machine.getFluidTank().capacity() > 0) addFluidControls(machine);
            if (machine.isMultiblock()) addAssemblyControls(machine);
            if (machine.getRole() == MachineRole.PRODUCTION) addModuleControls(machine);
        }
        machineInfo.setVisible(true);
        getList().setVisible(false);
        details.takeFocus();
        getRoot().invalidate();
    }

    private void setRoleFilter(MachineRole role) {
        roleFilter = role;
        refresh();
    }

    private void addFluidControls(Machine machine) {
        HoverActionListBox controls = new HoverActionListBox();
        controls.addItem("Collect groundwater (1,000 mB)", () ->
                collectFluid(machine, Fluids.WATER, 1_000, "groundwater"));
        controls.addItem("Intake atmospheric air (10,000 mB)", () ->
                collectFluid(machine, Fluids.AIR, 10_000, "atmospheric air"));
        controls.addItem("Pump crude oil (1,000 mB)", () ->
                collectFluid(machine, Fluids.CRUDE_OIL, 1_000, "crude oil"));
        machine.getFluidTank().snapshot().forEach((fluidId, amount) -> {
            var fluid = FluidRegistry.get(fluidId);
            if (fluid == null) return;
            MachineRegistry.allInstances().stream()
                    .filter(destination -> destination != machine
                            && destination.getFluidTank().capacity() > 0
                            && destination.getFluidTank().availableCapacity() > 0)
                    .forEach(destination -> controls.addItem(
                            "Transfer %s to %s".formatted(fluid.displayName(), destination.getName()), () -> {
                                if (requestRemote(machine, MultiplayerService.MachineAction.TRANSFER_FLUID,
                                        fluid.id(), destination.id(), amount)) {
                                    initPanel(machine);
                                    return;
                                }
                                long moved = machine.getFluidTank().transferTo(
                                        destination.getFluidTank(), fluid, amount);
                                if (moved == 0) {
                                    UI ui = UI.getINSTANCE();
                                    if (ui != null) ui.logInfo("No available capacity or unreserved fluid to transfer");
                                }
                                initPanel(machine);
                            }));
        });
        machineInfo.addComponent(controls.withBorder(Borders.singleLine("Fluid sources and transfers")));
    }

    private void collectFluid(Machine machine, de.stevee.API.Fluid.Fluid fluid, long requested,
                              String sourceName) {
        if (requestRemote(machine, MultiplayerService.MachineAction.COLLECT_FLUID,
                fluid.id(), "", requested)) {
            initPanel(machine);
            return;
        }
        long amount = Math.min(requested, machine.getFluidTank().availableCapacity());
        if (amount == 0) {
            UI ui = UI.getINSTANCE();
            if (ui != null) ui.logInfo("No free capacity to collect " + sourceName);
        } else {
            machine.getFluidTank().add(fluid, amount);
        }
        initPanel(machine);
    }

    private void addAssemblyControls(Machine machine) {
        HoverActionListBox controls = new HoverActionListBox();
        if (machine.hasHeatingCoils()) addHeatingCoilControls(machine);
        for (de.stevee.API.Energy.Energy.VF tier : de.stevee.API.Energy.Energy.VF.values()) {
            if (tier.ordinal() > machine.getMaximumOperatingTier().ordinal()) continue;
            controls.addItem("Set energy hatch tier to " + tier, () -> {
                if (requestRemote(machine, MultiplayerService.MachineAction.SET_HATCH_TIER,
                        tier.name(), "", 0)) {
                    initPanel(machine);
                    return;
                }
                machine.setEnergyHatchTier(tier);
                initPanel(machine);
            });
        }
        for (MachinePart part : MachinePart.values()) {
            controls.addItem("Add " + part.name().toLowerCase().replace('_', ' '), () -> {
                int current = machine.getAssembly().getParts().getOrDefault(part, 0);
                if (requestRemote(machine, MultiplayerService.MachineAction.SET_PART_COUNT,
                        part.name(), "", current + 1L)) {
                    initPanel(machine);
                    return;
                }
                setPartCount(machine, part, current + 1);
                initPanel(machine);
            });
        }
        controls.addItem("Validate assembly", () -> {
            if (requestRemote(machine, MultiplayerService.MachineAction.VALIDATE_ASSEMBLY,
                    "", "", 0)) {
                initPanel(machine);
                return;
            }
            boolean wasFormed = machine.isFormed();
            machine.validateAssembly();
            reportFormationChange(machine, wasFormed);
            initPanel(machine);
        });
        controls.addItem("Clear assembly", () -> {
            if (requestRemote(machine, MultiplayerService.MachineAction.CLEAR_ASSEMBLY,
                    "", "", 0)) {
                initPanel(machine);
                return;
            }
            boolean wasFormed = machine.isFormed();
            machine.setCasing(null, 0);
            for (MachinePart part : MachinePart.values()) machine.setPartCount(part, 0);
            reportFormationChange(machine, wasFormed);
            initPanel(machine);
        });
        String requiredCasing = machine.getAssembly().getDefinition().requiredCasing();
        if (requiredCasing != null) {
            controls.addItem("Install " + requiredCasing, () -> {
                if (requestRemote(machine, MultiplayerService.MachineAction.SET_CASING,
                        requiredCasing, "", machine.getAssembly().getDefinition().requiredCasingCount())) {
                    initPanel(machine);
                    return;
                }
                boolean wasFormed = machine.isFormed();
                int count = machine.getAssembly().getDefinition().requiredCasingCount();
                machine.setCasing(requiredCasing, count);
                reportFormationChange(machine, wasFormed);
                initPanel(machine);
            });
        }
        if (machine.getAssembly().getDefinition().id().equals("Industrial Assembler")) {
            controls.addItem("Assemble complete example", () -> {
                if (requestRemote(machine, MultiplayerService.MachineAction.ASSEMBLE_EXAMPLE,
                        "", "", 0)) {
                    initPanel(machine);
                    return;
                }
                boolean wasFormed = machine.isFormed();
                machine.setCasing("Stainless Steel Casing", 4);
                machine.setPartCount(MachinePart.ENERGY_INPUT, 1);
                machine.setPartCount(MachinePart.ITEM_INPUT, 1);
                machine.setPartCount(MachinePart.ITEM_OUTPUT, 1);
                reportFormationChange(machine, wasFormed);
                initPanel(machine);
            });
        }
        machineInfo.addComponent(controls.withBorder(Borders.singleLine("Assembly controls")));
    }

    private void addHeatingCoilControls(Machine machine) {
        HoverActionListBox controls = new HoverActionListBox();
        HeatingCoil installed = machine.getHeatingCoil();
        for (HeatingCoil coil : HeatingCoil.values()) {
            if (installed != null && coil.tier() <= installed.tier()) continue;
            String refund = installed == null ? "" : "; refunds 4 " + installed.displayName();
            controls.addItem("Install " + coil.displayName() + " (requires 4" + refund + ")", () -> {
                if (requestRemote(machine, MultiplayerService.MachineAction.UPGRADE_COIL,
                        coil.name(), "", 0)) {
                    initPanel(machine);
                    return;
                }
                boolean wasFormed = machine.isFormed();
                try {
                    HeatingCoilService.upgrade(machine, coil);
                    reportFormationChange(machine, wasFormed);
                } catch (IllegalArgumentException | IllegalStateException exception) {
                    UI ui = UI.getINSTANCE();
                    if (ui != null) ui.logInfo(exception.getMessage());
                }
                initPanel(machine);
            });
        }
        machineInfo.addComponent(controls.withBorder(Borders.singleLine("Heating coil upgrades")));
    }

    private void addModuleControls(Machine machine) {
        HoverActionListBox controls = new HoverActionListBox();
        controls.addItem("Install speed module (x0.8)", () ->
                installModule(machine, "speed", Modules.speed()));
        controls.addItem("Install energy module (x0.8)", () ->
                installModule(machine, "energy", Modules.energy()));
        controls.addItem("Install input module (x0.8)", () ->
                installModule(machine, "input", Modules.input()));
        int moduleIndex = 0;
        for (Module module : machine.getModules()) {
            int index = moduleIndex++;
            controls.addItem("Remove " + module.getName(), () -> {
                if (requestRemote(machine, MultiplayerService.MachineAction.REMOVE_MODULE,
                        "", "", index)) {
                    initPanel(machine);
                    return;
                }
                machine.removeModule(module);
                initPanel(machine);
            });
        }
        machineInfo.addComponent(controls.withBorder(Borders.singleLine("Machine modules")));
    }

    private void installModule(Machine machine, String type, Module module) {
        if (requestRemote(machine, MultiplayerService.MachineAction.INSTALL_MODULE,
                type, "", 0)) {
            initPanel(machine);
            return;
        }
        if (machine.getModules().size() >= machine.getMaxModules()) {
            UI ui = UI.getINSTANCE();
            if (ui != null) ui.logInfo("No free module slots on " + machine.displayName());
        } else {
            machine.addModule(module);
        }
        initPanel(machine);
    }

    private static boolean requestRemote(Machine machine, MultiplayerService.MachineAction action,
                                         String argument, String secondary, long amount) {
        return MultiplayerService.getInstance().requestMachineAction(
                machine, action, argument, secondary, amount);
    }

    private void setPartCount(Machine machine, MachinePart part, int count) {
        boolean wasFormed = machine.isFormed();
        machine.setPartCount(part, count);
        reportFormationChange(machine, wasFormed);
    }

    private void reportFormationChange(Machine machine, boolean wasFormed) {
        if (wasFormed == machine.isFormed()) return;
        UI ui = UI.getINSTANCE();
        if (ui == null) return;
        if (machine.isFormed()) {
            ui.logInfo(machine.name + " multiblock formed");
        } else {
            String reason = String.join("; ", machine.getAssembly().getLastResult().diagnostics());
            ui.logInfo(machine.name + " multiblock invalidated: " + reason);
        }
    }

    public Panel getMachineInfo() { return machineInfo; }
    public HoverActionListBox getMachineList() { return getList(); }
    public TextBox getSearchBox() { return search; }

    public void hidePanel() {
        inspectedMachine = null;
        machineInfo.setVisible(false);
        getList().setVisible(true);
        getList().takeFocus();
        getRoot().invalidate();
    }
}
