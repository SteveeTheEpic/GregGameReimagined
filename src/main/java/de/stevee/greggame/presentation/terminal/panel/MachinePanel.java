package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import de.stevee.greggame.domain.crafting.modifier.Modifier;
import de.stevee.greggame.domain.crafting.modifier.ModifierStats;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineCatalog;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.MachineGroups;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.MachineRole;
import de.stevee.greggame.domain.machine.MachineVariant;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.machine.module.Module;
import de.stevee.greggame.domain.machine.module.Modules;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.presentation.terminal.render.DefaultPanel;
import de.stevee.greggame.presentation.terminal.render.CraftabilityStyle;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import de.stevee.greggame.presentation.terminal.ui.UI;
import de.stevee.greggame.application.service.HeatingCoilService;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import lombok.Getter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class MachinePanel extends DefaultPanel {
    @Getter
    private final Panel machineInfo = new Panel(new BorderLayout());
    @Getter
    private final HoverActionListBox processingCategories = new HoverActionListBox();
    @Getter
    private final Panel groupsMenu = new Panel(new LinearLayout(Direction.VERTICAL));
    @Getter
    private final Button renameMachineButton = new Button("Rename selected machine", this::renameSelectedMachine);
    @Getter
    private final TextBox details = new TextBox(new TerminalSize(1, 1), "", TextBox.Style.MULTI_LINE);
    private final TextBox search = new TextBox(new TerminalSize(30, 1));
    private final Panel browserControls = new Panel(new LinearLayout(Direction.HORIZONTAL));
    private final Panel tabBar = new Panel(new LinearLayout(Direction.HORIZONTAL));
    private final Panel tabContent = new Panel(new BorderLayout());
    private final Set<String> expandedProcessingCategories = new HashSet<>();
    private List<ProcessingRow> displayedProcessingRows = List.of();
    private Panel detailsTab;
    private Panel processingTab;
    private Panel modulesTab;
    @Getter
    private HoverActionListBox moduleControls;
    private Button detailsTabButton;
    private Button processingTabButton;
    private Button modulesTabButton;
    private Machine inspectedMachine;
    private Machine selectedMachine;
    private Machine selectedDefinition;
    private String selectedGroup;
    private boolean browsingGroups;
    private boolean selectingGroupMembers;
    private String selectedProcessingRowKey;
    private boolean processingTabActive;
    private String activeTab = "Details";

    public MachinePanel(String title) {
        super(title);
        addHeaderComponent(search.withBorder(Borders.singleLine("Search machines")));
        browserControls.addComponent(new Button("Machines", this::showMachineTypes));
        browserControls.addComponent(new Button("Groups", this::openGroups));
        browserControls.addComponent(new Button("Group actions", this::toggleGroupsMenu));
        renameMachineButton.setVisible(false);
        browserControls.addComponent(renameMachineButton);
        groupsMenu.addComponent(new Button("Create group", this::openCreateGroupDialog));
        groupsMenu.addComponent(new Button("Rename selected group", this::openRenameGroupDialog));
        groupsMenu.addComponent(new Button("Delete selected group", this::deleteSelectedGroup));
        groupsMenu.setVisible(false);
        addHeaderComponent(browserControls);
        addHeaderComponent(groupsMenu);
        search.setTextChangeListener((_, _) -> refresh());
        details.setReadOnly(true);
        details.setVerticalFocusSwitching(false);
        details.setHorizontalFocusSwitching(false);
        processingCategories.setListItemRenderer(new AbstractListBox.ListItemRenderer<>() {
            @Override
            public void drawItem(TextGUIGraphics graphics, ActionListBox list, int index,
                                 Runnable item, boolean selected, boolean focused) {
                if (!(item instanceof ProcessingRow row)) return;
                graphics.setBackgroundColor(selected && focused
                        ? TextColor.ANSI.BLUE : TextColor.ANSI.BLACK);
                graphics.setForegroundColor(row.color());
                graphics.fill(' ');
                if (graphics.getSize().getColumns() > 0 && graphics.getSize().getRows() > 0) {
                    graphics.putString(0, 0, row.label());
                }
            }
        });
        machineInfo.setVisible(false);
        getRoot().addComponent(machineInfo.withBorder(Borders.singleLine("Machine")),
                BorderLayout.Location.RIGHT);
    }

    public void refresh() {
        clearItems();
        String query = search.getText().toLowerCase(Locale.ROOT).trim();
        if (browsingGroups) {
            refreshGroups(query);
        } else if (selectedDefinition == null) {
            MachineCatalog.definitions().stream()
                    .filter(definition -> !definition.getOwnedInstances().isEmpty())
                    .filter(definition -> matches(definition, query)
                            || definition.getOwnedInstances().stream()
                            .anyMatch(instance -> matches(instance, query)))
                    .forEach(definition -> addItem("%s (%d)".formatted(
                            definition.displayName(), definition.getCount()), () -> {
                        selectedDefinition = definition;
                        refresh();
                    }));
        } else {
            addItem("← All machine types", this::showMachineTypes);
            selectedDefinition.getOwnedInstances().stream()
                    .filter(instance -> matches(instance, query))
                    .forEach(instance -> addItem(instance.displayName(), () -> selectMachine(instance)));
        }
        if (inspectedMachine != null && machineInfo.isVisible()) {
            Machine refreshed = MachineRegistry.instanceById(inspectedMachine.id());
            if (refreshed != null) initPanel(refreshed);
            else hidePanel();
        }
    }

    private void refreshGroups(String query) {
        if (selectedGroup == null) {
            addItem("← All machine types", this::showMachineTypes);
            MachineGroups.names().stream()
                    .filter(name -> !MachineGroups.machines(name).isEmpty())
                    .filter(name -> query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query))
                    .forEach(name -> addItem("%s (%d)".formatted(name, MachineGroups.machines(name).size()), () -> {
                        selectedGroup = name;
                        refresh();
                    }));
            return;
        }
        addItem("← All groups", () -> {
            selectedGroup = null;
            hidePanel();
            refresh();
        });
        if (selectingGroupMembers) {
            addItem("← Back to group", () -> {
                selectingGroupMembers = false;
                refresh();
            });
            MachineRegistry.allInstances().stream()
                    .filter(instance -> matches(instance, query))
                    .filter(instance -> !selectedGroup.equals(MachineGroups.groupFor(instance.id())))
                    .forEach(instance -> addItem("%s%s".formatted(
                            instance.displayName(),
                            MachineGroups.groupFor(instance.id()) == null ? ""
                                    : " (currently in " + MachineGroups.groupFor(instance.id()) + ")"),
                            () -> {
                                MachineGroups.assign(instance.id(), selectedGroup);
                                selectingGroupMembers = false;
                                refresh();
                            }));
            return;
        }
        addItem("+ Add machines to this group", () -> {
            selectingGroupMembers = true;
            refresh();
        });
        MachineGroups.machines(selectedGroup).stream()
                .filter(instance -> matches(instance, query))
                .forEach(instance -> addItem(instance.displayName(), () -> selectMachine(instance)));
    }

    private static boolean matches(Machine machine, String query) {
        return query.isEmpty()
                || machine.id().toLowerCase(Locale.ROOT).contains(query)
                || machine.getName().toLowerCase(Locale.ROOT).contains(query)
                || machine.getCustomName().toLowerCase(Locale.ROOT).contains(query)
                || machine.displayName().toLowerCase(Locale.ROOT).contains(query)
                || machine.getDescription().toLowerCase(Locale.ROOT).contains(query);
    }

    public void showMachineTypes() {
        browsingGroups = false;
        selectedGroup = null;
        selectingGroupMembers = false;
        selectedDefinition = null;
        selectedMachine = null;
        renameMachineButton.setVisible(false);
        hidePanel();
        refresh();
    }

    public void openGroups() {
        browsingGroups = true;
        selectedGroup = null;
        selectingGroupMembers = false;
        selectedDefinition = null;
        selectedMachine = null;
        renameMachineButton.setVisible(false);
        hidePanel();
        refresh();
    }

    private void selectMachine(Machine machine) {
        selectedMachine = machine;
        renameMachineButton.setVisible(true);
        initPanel(machine);
    }

    private void renameSelectedMachine() {
        if (selectedMachine != null && selectedMachine.isInstance()) {
            openRenameDialog(selectedMachine);
        }
    }

    private void toggleGroupsMenu() {
        groupsMenu.setVisible(!groupsMenu.isVisible());
        getRoot().invalidate();
    }

    private void initPanel(Machine machine) {
        inspectedMachine = machine;
        machineInfo.removeAllComponents();
        Panel header = new Panel(new LinearLayout(Direction.HORIZONTAL));
        Label title = new Label(machine.displayName());
        title.setForegroundColor(TextColor.ANSI.CYAN_BRIGHT);
        header.addComponent(title);
        if (machine.isInstance()) {
            header.addComponent(new Button("Rename", () -> openRenameDialog(machine)));
            String groupName = MachineGroups.groupFor(machine.id());
            header.addComponent(new Button(groupName == null ? "Set group" : "Group: " + groupName,
                    () -> openAssignGroupDialog(machine)));
        }
        HoverActionListBox navigation = new HoverActionListBox();
        navigation.addItem("Back to machine list", this::hidePanel);
        header.addComponent(navigation);

        StringBuilder body = new StringBuilder();
        body.append("Variant: ").append(machine.getVariant()).append('\n')
                .append("Instance: ").append(machine.isInstance()
                        ? machine.getDefinition().displayName() + " #" + machine.getInstanceNumber()
                        : "machine type")
                .append('\n');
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
        var modifiers = machine.getAllModifiers();
        if (modifiers.isEmpty()) {
            body.append("Modifiers\n  None\n");
        } else {
            body.append("Modifiers\n");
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
        details.setText(body.toString());
        detailsTab = new Panel(new BorderLayout());
        Panel detailControls = new Panel(new LinearLayout(Direction.VERTICAL));
        detailsTab.addComponent(details.withBorder(Borders.singleLine("Details — Up/Down to scroll")),
                BorderLayout.Location.CENTER);
        detailsTab.addComponent(detailControls, BorderLayout.Location.BOTTOM);
        processingTab = new Panel(new BorderLayout());
        processingTab.addComponent(processingCategories.withBorder(
                Borders.singleLine("Processing categories — select to expand")), BorderLayout.Location.CENTER);
        modulesTab = null;
        moduleControls = null;
        tabBar.removeAllComponents();
        detailsTabButton = new Button("Details", () -> showTab("Details"));
        processingTabButton = new Button("Processing", () -> showTab("Processing"));
        tabBar.addComponent(detailsTabButton);
        tabBar.addComponent(processingTabButton);
        if (machine.getRole() == MachineRole.PRODUCTION) {
            modulesTab = new Panel(new LinearLayout(Direction.VERTICAL));
            modulesTabButton = new Button("Modules", () -> showTab("Modules"));
            tabBar.addComponent(modulesTabButton);
            addModuleSummary(machine, modulesTab);
        } else {
            modulesTabButton = null;
        }
        machineInfo.addComponent(header, BorderLayout.Location.TOP);
        machineInfo.addComponent(tabBar, BorderLayout.Location.TOP);
        machineInfo.addComponent(tabContent, BorderLayout.Location.CENTER);
        showTab("Details");
        refreshProcessingCategories(machine);
        if (machine.isInstance()) {
            if (machine.getFluidTank().capacity() > 0) addFluidControls(machine, detailControls);
            if (machine.isMultiblock()) addAssemblyControls(machine, detailControls);
            if (machine.getRole() == MachineRole.PRODUCTION) addModuleControls(machine, modulesTab);
        }
        machineInfo.setVisible(true);
        getList().setVisible(true);
        focusActiveTab();
        getRoot().invalidate();
    }

    private void showTab(String tab) {
        if (detailsTab == null || processingTab == null) return;
        if (tab.equals("Modules") && modulesTab == null) return;
        activeTab = tab;
        processingTabActive = tab.equals("Processing");
        tabContent.removeAllComponents();
        Panel selectedTab = switch (tab) {
            case "Processing" -> processingTab;
            case "Modules" -> modulesTab;
            default -> detailsTab;
        };
        tabContent.addComponent(selectedTab, BorderLayout.Location.CENTER);
        detailsTabButton.setLabel(tab.equals("Details") ? "[ Details ]" : "Details");
        processingTabButton.setLabel(tab.equals("Processing") ? "[ Processing ]" : "Processing");
        if (modulesTabButton != null) {
            modulesTabButton.setLabel(tab.equals("Modules") ? "[ Modules ]" : "Modules");
        }
        tabContent.invalidate();
        machineInfo.invalidate();
        if (machineInfo.isVisible()) focusActiveTab();
    }

    private void focusActiveTab() {
        switch (activeTab) {
            case "Processing" -> processingCategories.takeFocus();
            case "Modules" -> {
                if (moduleControls != null) moduleControls.takeFocus();
            }
            default -> details.takeFocus();
        }
    }

    public void toggleTab() {
        if (inspectedMachine == null || !machineInfo.isVisible()) return;
        if (activeTab.equals("Details")) showTab("Processing");
        else if (activeTab.equals("Processing") && modulesTab != null) showTab("Modules");
        else showTab("Details");
    }

    public boolean isProcessingTabActive() {
        return processingTabActive;
    }

    public boolean hasModulesTab() {
        return modulesTab != null;
    }

    public boolean isModulesTabActive() {
        return activeTab.equals("Modules");
    }

    private void addModuleSummary(Machine machine, Panel target) {
        String installed = machine.getModules().isEmpty() ? "None"
                : machine.getModules().stream().map(Module::getName).collect(
                        java.util.stream.Collectors.joining("\n"));
        TextBox moduleList = new TextBox(new TerminalSize(1, 1),
                "Installed modules:\n" + installed, TextBox.Style.MULTI_LINE);
        moduleList.setReadOnly(true);
        moduleList.setVerticalFocusSwitching(false);
        moduleList.setHorizontalFocusSwitching(false);
        target.addComponent(moduleList.withBorder(Borders.singleLine("Installed modules")));
    }

    private void refreshProcessingCategories(Machine machine) {
        int oldIndex = processingCategories.getSelectedIndex();
        if (oldIndex >= 0 && oldIndex < displayedProcessingRows.size()) {
            selectedProcessingRowKey = displayedProcessingRows.get(oldIndex).key();
        }

        Map<String, List<Recipe>> grouped = new LinkedHashMap<>();
        for (Recipe recipe : MachineCatalog.supportedRecipes(machine)) {
            grouped.computeIfAbsent(recipe.category(), ignored -> new ArrayList<>()).add(recipe);
        }

        List<ProcessingRow> rows = new ArrayList<>();
        grouped.forEach((category, recipes) -> {
            long readyCount = recipes.stream().filter(recipe -> recipe.getReadiness(machine).ready()).count();
            TextColor color = categoryColor(readyCount, recipes.size());
            boolean expanded = expandedProcessingCategories.contains(category);
            String count = readyCount + "/" + recipes.size() + " ready";
            rows.add(new ProcessingRow("category:" + category,
                    (expanded ? "▼ " : "▶ ") + category + " (" + count + ")", null, color, () -> {
                if (!expandedProcessingCategories.add(category)) expandedProcessingCategories.remove(category);
                refreshProcessingCategories(machine);
            }));
            if (expanded) {
                for (Recipe recipe : recipes) {
                    Recipe.Readiness readiness = recipe.getReadiness(machine);
                    String label = "  %s %s".formatted(readiness.status().label(), recipe.displayName());
                    rows.add(new ProcessingRow("recipe:" + recipe.id(), label, recipe,
                            CraftabilityStyle.foreground(readiness.ready()), () -> { }));
                }
            }
        });

        displayedProcessingRows = List.copyOf(rows);
        processingCategories.clearItems();
        displayedProcessingRows.forEach(processingCategories::addItem);
        int selectedIndex = -1;
        if (selectedProcessingRowKey != null) {
            for (int index = 0; index < displayedProcessingRows.size(); index++) {
                if (displayedProcessingRows.get(index).key().equals(selectedProcessingRowKey)) {
                    selectedIndex = index;
                    break;
                }
            }
        }
        if (selectedIndex < 0 && !displayedProcessingRows.isEmpty()) {
            selectedIndex = Math.clamp(oldIndex < 0 ? 0 : oldIndex, 0, displayedProcessingRows.size() - 1);
        }
        if (selectedIndex >= 0) {
            processingCategories.setSelectedIndex(selectedIndex);
            selectedProcessingRowKey = displayedProcessingRows.get(selectedIndex).key();
        } else {
            selectedProcessingRowKey = null;
        }
    }

    static TextColor categoryColor(long readyCount, int total) {
        if (readyCount == 0) return TextColor.ANSI.WHITE;
        if (readyCount == total) return TextColor.ANSI.GREEN_BRIGHT;
        return new TextColor.RGB(255, 190, 80);
    }

    private record ProcessingRow(String key, String label, Recipe recipe,
                                 TextColor color, Runnable action) implements Runnable {
        @Override public void run() { action.run(); }
        @Override public String toString() { return label; }
    }

    private void openRenameDialog(Machine machine) {
        if (UI.gui == null) return;
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Rename machine", "Choose a name for this machine",
                machine.getCustomName(), name -> {
                    try {
                        if (requestRemote(machine, MultiplayerService.MachineAction.RENAME, name, "", 0)) {
                            return;
                        }
                        machine.setCustomName(name);
                        refresh();
                    } catch (IllegalArgumentException | IllegalStateException exception) {
                        UI ui = UI.getINSTANCE();
                        if (ui != null) ui.logInfo(exception.getMessage());
                    }
                });
        UI.gui.addWindow(dialog);
        UI.gui.moveToTop(dialog);
    }

    private void openAssignGroupDialog(Machine machine) {
        if (UI.gui == null) return;
        String currentGroup = MachineGroups.groupFor(machine.id());
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Machine group", "Enter a group name; leave blank to remove the current group",
                Objects.toString(currentGroup, ""), group -> {
                    try {
                        MachineGroups.assign(machine.id(), group);
                        refresh();
                    } catch (IllegalArgumentException exception) {
                        UI ui = UI.getINSTANCE();
                        if (ui != null) ui.logInfo(exception.getMessage());
                    }
                });
        UI.gui.addWindow(dialog);
        UI.gui.moveToTop(dialog);
    }

    private void openCreateGroupDialog() {
        if (UI.gui == null) return;
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Create machine group", "Name a group for organizing owned machines", "",
                name -> {
                    try {
                        MachineGroups.create(name);
                        openGroups();
                    } catch (IllegalArgumentException exception) {
                        UI ui = UI.getINSTANCE();
                        if (ui != null) ui.logInfo(exception.getMessage());
                    }
                });
        UI.gui.addWindow(dialog);
        UI.gui.moveToTop(dialog);
    }

    private void openRenameGroupDialog() {
        if (UI.gui == null || selectedGroup == null) return;
        String oldName = selectedGroup;
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Rename machine group", "Choose a new group name", oldName,
                name -> {
                    try {
                        MachineGroups.rename(oldName, name);
                        selectedGroup = MachineGroups.names().stream()
                                .filter(candidate -> candidate.equalsIgnoreCase(name.trim()))
                                .findFirst().orElse(null);
                        refresh();
                    } catch (IllegalArgumentException exception) {
                        UI ui = UI.getINSTANCE();
                        if (ui != null) ui.logInfo(exception.getMessage());
                    }
                });
        UI.gui.addWindow(dialog);
        UI.gui.moveToTop(dialog);
    }

    private void deleteSelectedGroup() {
        if (selectedGroup == null) return;
        MachineGroups.delete(selectedGroup);
        selectedGroup = null;
        selectingGroupMembers = false;
        hidePanel();
        refresh();
    }

    private void addFluidControls(Machine machine, Panel target) {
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
        target.addComponent(controls.withBorder(Borders.singleLine("Fluid sources and transfers")));
    }

    private void collectFluid(Machine machine, de.stevee.greggame.domain.fluid.Fluid fluid, long requested,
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

    private void addAssemblyControls(Machine machine, Panel target) {
        HoverActionListBox controls = new HoverActionListBox();
        if (machine.hasHeatingCoils()) addHeatingCoilControls(machine, target);
        for (de.stevee.greggame.domain.energy.Energy.VF tier : de.stevee.greggame.domain.energy.Energy.VF.values()) {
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
        target.addComponent(controls.withBorder(Borders.singleLine("Assembly controls")));
    }

    private void addHeatingCoilControls(Machine machine, Panel target) {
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
        target.addComponent(controls.withBorder(Borders.singleLine("Heating coil upgrades")));
    }

    private void addModuleControls(Machine machine, Panel target) {
        HoverActionListBox controls = new HoverActionListBox();
        moduleControls = controls;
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
        target.addComponent(controls.withBorder(Borders.singleLine("Machine modules")));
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
