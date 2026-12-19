package de.stevee.greggame.presentation.terminal.panel;

import de.stevee.greggame.domain.crafting.autocrafting.AutomationVisibility;

import de.stevee.greggame.application.service.PlayerActions;

import com.googlecode.lanterna.TextColor;
import de.stevee.greggame.presentation.terminal.component.AccentLabel;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import de.stevee.greggame.domain.crafting.modifier.Modifier;
import de.stevee.greggame.domain.crafting.modifier.ModifierStats;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.crafting.CraftMultiplier;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.MachineCatalog;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.MachineGroups;
import de.stevee.greggame.domain.machine.SteamSupply;
import de.stevee.greggame.domain.machine.ItemLogistics;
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
import de.stevee.greggame.shared.appearance.MultiblockConsole;
import de.stevee.greggame.domain.machine.MachineDevelopment;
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
    private HoverActionListBox processingCommands;
    private final Label processingStatus = new Label("");
    private final Label consoleStatus = new AccentLabel("");
    private long lastProcessingRefresh;
    private Panel modulesTab;
    private Panel upgradesTab;
    private Panel structureTab;
    private NanochipPanel nanochipTab;
    private DevelopmentConsolePanel developmentTab;
    private Button developmentTabButton;
    private Button nanochipTabButton;
    private HoverActionListBox upgradeControls;
    private HoverActionListBox structureControls;
    private Button upgradesTabButton;
    private Button structureTabButton;
    @Getter
    private HoverActionListBox moduleControls;
    private Button detailsTabButton;
    private Button processingTabButton;
    private Button modulesTabButton;
    private Machine inspectedMachine;
    private Machine selectedMachine;
    private Machine selectedDefinition;
    private MachineGroups.Group selectedGroup;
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
        search.setTextChangeListener((text, changedByUser) -> refresh());
        details.setReadOnly(true);
        details.setVerticalFocusSwitching(false);
        details.setHorizontalFocusSwitching(false);
        processingCategories.setListItemRenderer(new AbstractListBox.ListItemRenderer<>() {
            @Override
            public void drawItem(TextGUIGraphics graphics, ActionListBox list, int index,
                                 Runnable item, boolean selected, boolean focused) {
                if (!(item instanceof ProcessingRow row)) return;
                graphics.setBackgroundColor(DesktopTheme.listBackground(list, selected && focused));
                graphics.setForegroundColor(DesktopTheme.semantic(list, row.color()));
                graphics.fill(' ');
                if (graphics.getSize().getColumns() > 0 && graphics.getSize().getRows() > 0) {
                    graphics.putString(0, 0, row.label());
                }
            }
        });
        processingCategories.addListener(ignored -> updateProcessingStatus());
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
            if (refreshed != null) {
                String previousTab = activeTab;
                initPanel(refreshed);
                showTab(previousTab);
            }
            else hidePanel();
        }
    }

    private void refreshGroups(String query) {
        var machines = MachineRegistry.allInstances();
        var groups = MachineGroups.browse(machines);
        if (selectedGroup != null && !groups.containsKey(selectedGroup)) {
            selectedGroup = null;
            selectingGroupMembers = false;
        }
        if (selectedGroup == null) {
            addItem("← All machine types", this::showMachineTypes);
            groups.forEach((group, members) -> {
                if (members.isEmpty() && group.kind() != MachineGroups.Kind.CUSTOM) return;
                if (!groupMatches(group, query) && members.stream().noneMatch(machine -> matches(machine, query))) return;
                long repeating = members.stream().filter(machine -> !machine.getRepeatRecipeId().isEmpty()).count();
                String label = "%s (%d)".formatted(group.title(), members.size());
                if (repeating > 0) label += " · " + repeating + " repeating";
                addItem(label, () -> { selectedGroup = group; refresh(); });
            });
            return;
        }
        addItem("← All groups", () -> {
            selectedGroup = null;
            selectingGroupMembers = false;
            hidePanel();
            refresh();
        });
        boolean editable = selectedGroup.kind() == MachineGroups.Kind.CUSTOM && canManageGroups();
        if (editable && selectingGroupMembers) {
            addItem("← Back to group", () -> {
                selectingGroupMembers = false;
                refresh();
            });
            String group = selectedGroup.title();
            machines.stream()
                    .filter(instance -> matches(instance, query))
                    .filter(instance -> !group.equals(MachineGroups.groupFor(instance.id())))
                    .forEach(instance -> addItem("%s%s".formatted(
                            instance.displayName(),
                            MachineGroups.groupFor(instance.id()) == null ? ""
                                    : " (currently in " + MachineGroups.groupFor(instance.id()) + ")"),
                            () -> {
                                if (!canManageGroups()) return;
                                MachineGroups.assign(instance.id(), group);
                                selectingGroupMembers = false;
                                refresh();
                            }));
            return;
        }
        if (editable) {
            addItem("+ Add machines to this group", () -> {
                selectingGroupMembers = true;
                refresh();
            });
        }
        groups.get(selectedGroup).stream()
                .filter(instance -> groupMatches(selectedGroup, query) || matches(instance, query))
                .forEach(instance -> addItem(instance.displayName(), () -> selectMachine(instance)));
    }

    private static boolean groupMatches(MachineGroups.Group group, String query) {
        return group.title().toLowerCase(Locale.ROOT).contains(query);
    }

    private static boolean matches(Machine machine, String query) {
        return query.isEmpty()
                || machine.id().toLowerCase(Locale.ROOT).contains(query)
                || machine.getName().toLowerCase(Locale.ROOT).contains(query)
                || machine.getCustomName().toLowerCase(Locale.ROOT).contains(query)
                || machine.displayName().toLowerCase(Locale.ROOT).contains(query)
                || machine.getRepeatRecipeId().toLowerCase(Locale.ROOT).contains(query)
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
        if (!canManageGroups()) return;
        groupsMenu.setVisible(!groupsMenu.isVisible());
        getRoot().invalidate();
    }

    private void initPanel(Machine machine) {
        boolean nanochip = machine.isInstance() && machine.getDefinition() == Machines.NANOCHIP_ASSEMBLY_COMPLEX;
        boolean developed = machine.isInstance() && machine.hasPerfectOverclocking();
        boolean reuseDevelopmentTab = inspectedMachine == machine && developmentTab != null;
        boolean sameInstance = inspectedMachine != null && inspectedMachine.id().equals(machine.id());
        String preferredTab = sameInstance && (!activeTab.equals("Control") || developed) ? activeTab
                : nanochip ? "Nanochip" : developed ? "Control" : "Details";
        inspectedMachine = machine;
        machineInfo.removeAllComponents();
        var console = MultiblockConsole.forMachine(machine);
        Panel header = new Panel(new LinearLayout(Direction.HORIZONTAL));
        Label title = new AccentLabel(machine.displayName());
        if (console == null) header.addComponent(title);
        if (machine.isInstance()) {
            header.addComponent(new Button("Rename", () -> openRenameDialog(machine)));
            String groupName = MachineGroups.groupFor(machine.id());
            if (canManageGroups()) {
                header.addComponent(new Button(groupName == null ? "Set group" : "Group: " + groupName,
                        () -> openAssignGroupDialog(machine)));
            } else if (groupName != null) header.addComponent(new Label(groupName));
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
                String capacity = machine.isUnlimitedEnergyStorage() ? "Unlimited"
                        : "%,d EU".formatted(machine.getEnergyStorageCapacity());
                body.append("Storage: %s at %s%n".formatted(capacity, machine.getStorageVoltageTier()));
            }
        }
        body.append("Base parallel limit: ").append(machine.getMaxParallel()).append('\n');
        body.append("Native process economics: ").append("%.2f× time · %.2f× EU per craft"
                .formatted(machine.getProcessTimeMultiplier(), machine.getProcessEnergyMultiplier())).append('\n');
        if (MachineDevelopment.forMachine(machine) != null) {
            body.append("Development tier: ").append(machine.getDevelopmentTier()).append(" / 4\n");
            if (machine.getDevelopmentTier() >= 3) body.append("Development batch bonus: 4×\n");
        }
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
                    .append('\n');
            body.append("%,d A per power hatch%n".formatted(machine.getPortAmperage()));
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
        Panel operationControls = new Panel(new LinearLayout(Direction.VERTICAL));
        operationControls.addComponent(processingStatus);
        if (machine.isInstance()) {
            processingCommands = new HoverActionListBox();
            processingCommands.addItem("Run one operation", () -> runSelectedRecipe(machine, 1));
            processingCommands.addItem("Run largest available batch", () -> runSelectedRecipe(machine, CraftMultiplier.MAXIMUM));
            if (machine.getRole() == MachineRole.PRODUCTION) {
                processingCommands.addItem("Repeat selected recipe", () -> configureRepeat(machine, true));
                processingCommands.addItem("Disable repeating recipe", () -> configureRepeat(machine, false));
                boolean pause = !machine.isProductionPaused();
                processingCommands.addItem(pause ? "Pause production" : "Resume production", () -> {
                    PlayerActions.setProductionPaused(machine, pause);
                    initPanel(machine);
                    showTab("Processing");
                });
            }
            operationControls.addComponent(processingCommands);
        } else {
            processingCommands = null;
        }
        processingTab.addComponent(operationControls, BorderLayout.Location.BOTTOM);
        modulesTab = null;
        moduleControls = null;
        tabBar.removeAllComponents();
        detailsTabButton = new Button("Details", () -> showTab("Details"));
        processingTabButton = new Button("Processing", () -> showTab("Processing"));
        if (nanochip) {
            if (nanochipTab == null || !sameInstance) nanochipTab = new NanochipPanel(machine);
            else nanochipTab.rebind(machine);
            nanochipTabButton = new Button("Nanochip", () -> showTab("Nanochip"));
            tabBar.addComponent(nanochipTabButton);
        } else {
            nanochipTab = null;
            nanochipTabButton = null;
        }
        tabBar.addComponent(detailsTabButton);
        if (!developed) developmentTab = null;
        else if (!reuseDevelopmentTab) developmentTab = new DevelopmentConsolePanel(machine);
        developmentTabButton = developed ? new Button("Control", () -> showTab("Control")) : null;
        if (developmentTabButton != null) tabBar.addComponent(developmentTabButton);
        if (!nanochip) tabBar.addComponent(processingTabButton);
        if (machine.getRole() == MachineRole.PRODUCTION && !nanochip) {
            modulesTab = new Panel(new LinearLayout(Direction.VERTICAL));
            modulesTabButton = new Button("Modules", () -> showTab("Modules"));
            tabBar.addComponent(modulesTabButton);
            addModuleSummary(machine, modulesTab);
        } else {
            modulesTabButton = null;
        }
        upgradesTab = null;
        structureTab = null;
        structureTabButton = null;
        structureControls = null;
        upgradeControls = null;
        upgradesTabButton = null;
        if (machine.isInstance() && machine.isMultiblock()) {
            upgradesTab = new Panel(new LinearLayout(Direction.VERTICAL));
            upgradesTabButton = new Button("Upgrades", () -> showTab("Upgrades"));
            tabBar.addComponent(upgradesTabButton);
            addUpgradeControls(machine, upgradesTab);
            if (console != null) {
                structureTab = new Panel(new BorderLayout());
                structureControls = assemblyControls(machine);
                structureTab.addComponent(structureControls.withBorder(Borders.singleLine("Assembly controls")),
                        BorderLayout.Location.CENTER);
                structureTabButton = new Button("Structure", () -> showTab("Structure"));
                tabBar.addComponent(structureTabButton);
            }
        }
        Panel heading = new Panel(new LinearLayout(Direction.VERTICAL));
        if (console != null) heading.addComponent(title);
        heading.addComponent(header);
        if (console != null) {
            heading.addComponent(consoleStatus.withBorder(Borders.singleLine("Multiblock telemetry")));
            updateConsole(machine);
        }
        heading.addComponent(tabBar);
        machineInfo.addComponent(heading, BorderLayout.Location.TOP);
        machineInfo.addComponent(tabContent, BorderLayout.Location.CENTER);
        showTab(preferredTab);
        refreshProcessingCategories(machine);
        if (machine.isInstance()) {
            if (machine.getRole() == MachineRole.PRODUCTION) addItemLogisticsControls(machine, detailControls);
            if (machine.getFluidTank().capacity() > 0) addFluidControls(machine, detailControls);
            if (machine.isMultiblock() && structureTab == null) {
                detailControls.addComponent(assemblyControls(machine).withBorder(Borders.singleLine("Assembly controls")));
            }
            if (modulesTab != null) addModuleControls(machine, modulesTab);
        }
        machineInfo.setVisible(true);
        getList().setVisible(true);
        focusActiveTab();
        getRoot().invalidate();
    }

    private void showTab(String tab) {
        if (detailsTab == null || processingTab == null) return;
        if ((tab.equals("Modules") && modulesTab == null) || (tab.equals("Upgrades") && upgradesTab == null)
                || (tab.equals("Structure") && structureTab == null)
                || (tab.equals("Nanochip") && nanochipTab == null)
                || (tab.equals("Control") && developmentTab == null)) return;
        activeTab = tab;
        processingTabActive = tab.equals("Processing");
        tabContent.removeAllComponents();
        Panel selectedTab = switch (tab) {
            case "Processing" -> processingTab;
            case "Modules" -> modulesTab;
            case "Upgrades" -> upgradesTab;
            case "Structure" -> structureTab;
            case "Nanochip" -> nanochipTab;
            case "Control" -> developmentTab;
            default -> detailsTab;
        };
        tabContent.addComponent(selectedTab, BorderLayout.Location.CENTER);
        detailsTabButton.setLabel(tab.equals("Details") ? "[ Details ]" : "Details");
        processingTabButton.setLabel(tab.equals("Processing") ? "[ Processing ]" : "Processing");
        if (modulesTabButton != null) {
            modulesTabButton.setLabel(tab.equals("Modules") ? "[ Modules ]" : "Modules");
        }
        if (upgradesTabButton != null) upgradesTabButton.setLabel(tab.equals("Upgrades") ? "[ Upgrades ]" : "Upgrades");
        if (structureTabButton != null) structureTabButton.setLabel(tab.equals("Structure") ? "[ Structure ]" : "Structure");
        if (nanochipTabButton != null) nanochipTabButton.setLabel(tab.equals("Nanochip") ? "[ Nanochip ]" : "Nanochip");
        if (developmentTabButton != null) developmentTabButton.setLabel(tab.equals("Control") ? "[ Control ]" : "Control");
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
            case "Upgrades" -> upgradeControls.takeFocus();
            case "Structure" -> structureControls.takeFocus();
            case "Nanochip" -> nanochipTab.focusDefault();
            case "Control" -> developmentTab.focusDefault();
            default -> details.takeFocus();
        }
    }

    public void toggleTab() {
        if (inspectedMachine == null || !machineInfo.isVisible()) return;
        if (nanochipTab != null) {
            showTab(switch (activeTab) {
                case "Nanochip" -> "Details";
                case "Details" -> "Structure";
                case "Structure" -> "Upgrades";
                default -> "Nanochip";
            });
            return;
        }
        if (activeTab.equals("Details") && developmentTab != null) showTab("Control");
        else if (activeTab.equals("Details") || activeTab.equals("Control")) showTab("Processing");
        else if (activeTab.equals("Processing") && modulesTab != null) showTab("Modules");
        else if (!activeTab.equals("Upgrades") && !activeTab.equals("Structure") && upgradesTab != null) showTab("Upgrades");
        else if (activeTab.equals("Upgrades") && structureTab != null) showTab("Structure");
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
            if (!AutomationVisibility.showsRecipe(recipe)) continue;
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
                            CraftabilityStyle.foreground(readiness.ready()), () -> {
                                if (processingCommands != null) processingCommands.takeFocus();
                            }));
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
        updateProcessingStatus();
    }

    public void refreshProcessing() {
        if (!machineInfo.isVisible() || inspectedMachine == null) return;
        long now = System.nanoTime();
        if (now - lastProcessingRefresh < 500_000_000L) return;
        lastProcessingRefresh = now;
        if (MultiblockConsole.forMachine(inspectedMachine) != null) updateConsole(inspectedMachine);
        if (nanochipTab != null && activeTab.equals("Nanochip")) nanochipTab.refresh();
        if (developmentTab != null && activeTab.equals("Control")) developmentTab.refresh();
        if (processingTabActive) refreshProcessingCategories(inspectedMachine);
    }

    private void updateConsole(Machine machine) {
        var profile = MultiblockConsole.forMachine(machine);
        var multiplayer = MultiplayerService.getInstance();
        int progress = multiplayer.isClient()
                ? multiplayer.getRemoteProcesses().stream().filter(job -> machine.id().equals(job.machineId()))
                        .mapToInt(job -> (int) (100d * job.elapsedTicks() / Math.max(1, job.durationTicks()))).max().orElse(0)
                : ProcessManager.getInstance().getActive().stream().filter(job -> job.getMachine() == machine)
                        .mapToInt(job -> job.getProgressPercent()).max().orElse(0);
        String readout = profile.readout(machine);
        if (profile == MultiblockConsole.NANOCHIP && machine.isInstance()) {
            var telemetry = machine.nanochip().telemetry();
            progress = telemetry.progress();
            readout = telemetry.active() + " active modules";
        }
        int bars = Math.clamp(progress / 10, 0, 10);
        String text = "%s  %s  %s\n%s · %s   %s%s %d%%".formatted(
                profile.emblem(), profile.title(), machine.getEffectiveVoltageTier(), MultiblockConsole.structure(machine),
                readout, "━".repeat(bars), "─".repeat(10 - bars), progress);
        if (!text.equals(consoleStatus.getText())) consoleStatus.setText(text);
    }

    private Recipe selectedProcessingRecipe() {
        int index = processingCategories.getSelectedIndex();
        return index >= 0 && index < displayedProcessingRows.size() ? displayedProcessingRows.get(index).recipe() : null;
    }

    private void updateProcessingStatus() {
        if (inspectedMachine == null) return;
        var multiplayer = MultiplayerService.getInstance();
        long active = multiplayer.isClient()
                ? multiplayer.getRemoteProcesses().stream().filter(job -> inspectedMachine.id().equals(job.machineId())).count()
                : ProcessManager.getInstance().getActive().stream().filter(job -> job.getMachine() == inspectedMachine).count();
        Recipe recipe = selectedProcessingRecipe();
        String preview = "Select a recipe to inspect its batch.";
        if (recipe != null) {
            var plan = recipe.getPlan(inspectedMachine);
            preview = plan.craftable()
                    ? "Batch x%d | %d ticks | %d EU".formatted(plan.parallel(), plan.durationTicks(), plan.totalEnergy())
                    : plan.reason();
        }
        Recipe repeat = RecipeRegistry.get(inspectedMachine.getRepeatRecipeId());
        String mode = repeat == null ? "Off" : repeat.displayName();
        if (repeat != null && active == 0) {
            var plan = repeat.getRepeatPlan(inspectedMachine);
            mode += plan.craftable() ? " · ×%,d per batch".formatted(plan.parallel()) : " · " + plan.reason();
        }
        processingStatus.setText((inspectedMachine.isProductionPaused() ? "Paused | " : "")
                + "Active jobs: " + active + " | Repeat: " + mode + "\n" + preview);
    }

    private void configureRepeat(Machine machine, boolean enable) {
        Recipe recipe = enable ? selectedProcessingRecipe() : null;
        UI ui = UI.getINSTANCE();
        if (enable && recipe == null) {
            if (ui != null) ui.logInfo("Select a recipe to repeat.");
            return;
        }
        try {
            PlayerActions.repeatRecipe(machine, recipe);
            updateProcessingStatus();
        } catch (IllegalStateException | IllegalArgumentException error) {
            if (ui != null) ui.logInfo(error.getMessage());
        }
    }

    private void runSelectedRecipe(Machine machine, long limit) {
        Recipe recipe = selectedProcessingRecipe();
        if (recipe == null) return;
        try {
            PlayerActions.runRecipe(machine, recipe, limit);
        } catch (IllegalStateException | IllegalArgumentException failure) {
            UI ui = UI.getINSTANCE();
            if (ui != null) ui.logInfo(failure.getMessage());
        }
        refreshProcessingCategories(machine);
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
        if (UI.gui == null || !canManageGroups()) return;
        String currentGroup = MachineGroups.groupFor(machine.id());
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Machine group", "Enter a group name; leave blank to remove the current group",
                Objects.toString(currentGroup, ""), group -> {
                    try {
                        if (!canManageGroups()) return;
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
        if (UI.gui == null || !canManageGroups()) return;
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Create machine group", "Name a group for organizing owned machines", "",
                name -> {
                    try {
                        if (!canManageGroups()) return;
                        MachineGroups.create(name);
                        openGroups();
                        selectedGroup = MachineGroups.Group.named(name.trim());
                        refresh();
                    } catch (IllegalArgumentException exception) {
                        UI ui = UI.getINSTANCE();
                        if (ui != null) ui.logInfo(exception.getMessage());
                    }
                });
        UI.gui.addWindow(dialog);
        UI.gui.moveToTop(dialog);
    }

    private void openRenameGroupDialog() {
        if (UI.gui == null || !selectedGroupEditable()) return;
        String oldName = selectedGroup.title();
        TextInputWindow dialog = new TextInputWindow(UI.gui, UI.gui.getScreen().getTerminalSize(),
                "Rename machine group", "Choose a new group name", oldName,
                name -> {
                    try {
                        if (!canManageGroups()) return;
                        MachineGroups.rename(oldName, name);
                        selectedGroup = MachineGroups.Group.named(name.trim());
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
        if (!selectedGroupEditable()) return;
        MachineGroups.delete(selectedGroup.title());
        selectedGroup = null;
        selectingGroupMembers = false;
        hidePanel();
        refresh();
    }

    private boolean selectedGroupEditable() {
        return selectedGroup != null && selectedGroup.kind() == MachineGroups.Kind.CUSTOM && canManageGroups();
    }

    private static boolean canManageGroups() {
        var mode = MultiplayerService.getInstance().getMode();
        return mode == MultiplayerService.Mode.LOCAL || mode == MultiplayerService.Mode.HOST;
    }

    private void addFluidControls(Machine machine, Panel target) {
        HoverActionListBox controls = new HoverActionListBox();
        if (SteamSupply.accepts(machine)) {
            controls.addItem("Steam pipe · " + SteamSupply.status(machine), () -> { });
            for (Machine boiler : SteamSupply.sources()) {
                if (boiler.id().equals(machine.getSteamSourceId())) continue;
                controls.addItem("Connect steam from " + boiler.displayName(), () -> {
                    PlayerActions.connectSteam(machine, boiler);
                    initPanel(machine);
                });
            }
            if (!machine.getSteamSourceId().isEmpty()) controls.addItem("Disconnect steam pipe", () -> {
                PlayerActions.connectSteam(machine, null);
                initPanel(machine);
            });
        }
        controls.addItem("Automatic fluid supply: " + (machine.isFluidLogisticsEnabled() ? "On" : "Off"), () -> {
            PlayerActions.setFluidLogistics(machine, !machine.isFluidLogisticsEnabled());
            initPanel(machine);
        });
        controls.addItem("Collect groundwater (1,000 mB)", () ->
                collectFluid(machine, Fluids.WATER, 1_000));
        controls.addItem("Intake atmospheric air (10,000 mB)", () ->
                collectFluid(machine, Fluids.AIR, 10_000));
        controls.addItem("Pump crude oil (1,000 mB)", () ->
                collectFluid(machine, Fluids.CRUDE_OIL, 1_000));
        machine.getFluidTank().snapshot().forEach((fluidId, amount) -> {
            var fluid = FluidRegistry.get(fluidId);
            if (fluid == null) return;
            MachineRegistry.allInstances().stream()
                    .filter(destination -> destination != machine
                            && destination.getFluidTank().capacity() > 0
                            && destination.getFluidTank().availableCapacity() > 0)
                    .forEach(destination -> controls.addItem(
                            "Transfer %s to %s".formatted(fluid.displayName(), destination.getName()), () -> {
                                PlayerActions.transferFluid(machine, destination, fluid, amount);
                                initPanel(machine);
                            }));
        });
        target.addComponent(controls.withBorder(Borders.singleLine("Fluid sources and transfers")));
    }

    private void collectFluid(Machine machine, de.stevee.greggame.domain.fluid.Fluid fluid, long requested) {
        PlayerActions.collectFluid(machine, fluid, requested);
        initPanel(machine);
    }

    private void addItemLogisticsControls(Machine machine, Panel target) {
        HoverActionListBox controls = new HoverActionListBox();
        var inputBuffer = machine.getItemInputBuffer();
        int bufferedInputs = inputBuffer.snapshot().values().stream().mapToInt(Integer::intValue).sum();
        controls.addItem("Input buffer · %d / %d items".formatted(bufferedInputs, inputBuffer.capacity()), () -> { });
        inputBuffer.snapshot().forEach((itemId, amount) -> addBufferedItem(controls, itemId, amount, "in"));
        var outputBuffer = machine.getItemOutputBuffer();
        int bufferedOutputs = outputBuffer.snapshot().values().stream().mapToInt(Integer::intValue).sum();
        controls.addItem("Output buffer · %d / %d items".formatted(bufferedOutputs, outputBuffer.capacity()), () -> { });
        outputBuffer.snapshot().forEach((itemId, amount) -> addBufferedItem(controls, itemId, amount, "out"));
        controls.addItem("Item logistics: " + (machine.isItemLogisticsEnabled() ? "On" : "Off"), () -> {
            PlayerActions.setItemLogistics(machine, !machine.isItemLogisticsEnabled());
            initPanel(machine);
        });

        Recipe repeated = RecipeRegistry.get(machine.getRepeatRecipeId());
        if (repeated != null) {
            var mode = MultiplayerService.getInstance().getMode();
            if (mode == MultiplayerService.Mode.LOCAL || mode == MultiplayerService.Mode.HOST) {
                for (Machine donor : MachineRegistry.allInstances()) {
                    if (donor == machine || !donor.getRepeatRecipeId().equals(repeated.id())
                            || ItemLogistics.linksFor(donor).isEmpty()) continue;
                    controls.addItem("Copy routes from " + donor.displayName(), () -> {
                        int copied = ItemLogistics.copyRoutes(donor, machine);
                        de.stevee.greggame.application.service.GameMessages.publish(
                                "Copied %,d item links to %s".formatted(copied, machine.displayName()));
                        initPanel(machine);
                    });
                }
            }
            var linePlan = repeated.getRepeatPlan(machine);
            controls.addItem("Repeat line status · " + (linePlan.craftable() ? "Ready" : linePlan.reason()), () -> { });
            repeated.getIngredients().forEach((item, amount) -> {
                for (String sourceId : inputSources(machine, item)) {
                    for (int rate : new int[]{1, 4, 16, 64}) {
                        controls.addItem("Input %s ← %s · %d/t".formatted(item.displayName(),
                                ItemLogistics.endpointName(sourceId), rate), () -> {
                            PlayerActions.configureItemInputLink(machine, sourceId, item, rate);
                            initPanel(machine);
                        });
                    }
                }
            });
            repeated.getProducts().keySet().forEach(item -> {
                for (String destinationId : outputDestinations(machine, item)) {
                    for (int rate : new int[]{1, 4, 16, 64}) {
                        controls.addItem("Output %s → %s · %d/t".formatted(item.displayName(),
                                ItemLogistics.endpointName(destinationId), rate), () -> {
                            PlayerActions.configureItemOutputLink(machine, destinationId, item, rate);
                            initPanel(machine);
                        });
                    }
                }
            });
        }

        for (var link : ItemLogistics.linksFor(machine)) {
            controls.addItem("%s: %s → %s · %d/t · %s".formatted(
                    de.stevee.greggame.domain.item.ItemRegistry.get(link.itemId()).displayName(),
                    ItemLogistics.endpointName(link.sourceId()), ItemLogistics.endpointName(link.destinationId()),
                    link.rate(), link.status()), () -> { });
            controls.addItem("Disconnect %s link".formatted(link.itemId()), () -> {
                if (link.destinationId().equals(machine.id())) {
                    PlayerActions.configureItemInputLink(machine, link.sourceId(),
                            de.stevee.greggame.domain.item.ItemRegistry.get(link.itemId()), 0);
                } else {
                    PlayerActions.configureItemOutputLink(machine, link.destinationId(),
                            de.stevee.greggame.domain.item.ItemRegistry.get(link.itemId()), 0);
                }
                initPanel(machine);
            });
        }
        target.addComponent(controls.withBorder(Borders.singleLine("Item buffers and transport lines")));
    }

    private static void addBufferedItem(HoverActionListBox controls, String itemId, int amount, String side) {
        var item = de.stevee.greggame.domain.item.ItemRegistry.get(itemId);
        if (item != null) controls.addItem("  %,d × %s (%s)".formatted(amount, item.displayName(), side), () -> { });
    }

    private static List<String> inputSources(Machine destination, de.stevee.greggame.domain.item.Item item) {
        List<String> sources = new ArrayList<>();
        sources.add(ItemLogistics.INVENTORY);
        for (Machine source : MachineRegistry.allInstances()) {
            if (source == destination) continue;
            Recipe sourceRecipe = RecipeRegistry.get(source.getRepeatRecipeId());
            if (source.getItemOutputBuffer().available(item) > 0
                    || sourceRecipe != null && sourceRecipe.getProducts().containsKey(item)) sources.add(source.id());
        }
        return sources;
    }

    private static List<String> outputDestinations(Machine source, de.stevee.greggame.domain.item.Item item) {
        List<String> destinations = new ArrayList<>();
        destinations.add(ItemLogistics.INVENTORY);
        for (Machine candidate : MachineRegistry.allInstances()) {
            if (candidate == source) continue;
            Recipe recipe = RecipeRegistry.get(candidate.getRepeatRecipeId());
            if (recipe != null && recipe.getIngredients().containsKey(item)) destinations.add(candidate.id());
        }
        return destinations;
    }

    private HoverActionListBox assemblyControls(Machine machine) {
        HoverActionListBox controls = new HoverActionListBox();
        var structure = machine.getAssembly().getDefinition();
        controls.addItem("Configure standard assembly", () -> {
            PlayerActions.configureStandardAssembly(machine);
            initPanel(machine);
        });
        for (MachinePart part : MachinePart.values()) {
            if (part == MachinePart.CASING || part == MachinePart.HEATING_COIL || structure.maximumCount(part) == 0) continue;
            int count = machine.getAssembly().getParts().getOrDefault(part, 0);
            String label = part.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
            if (count < structure.maximumCount(part)) controls.addItem("Add " + label, () ->
                    changeAssemblyPart(machine, part, count + 1));
            if (count > 0) controls.addItem("Remove " + label, () ->
                    changeAssemblyPart(machine, part, count - 1));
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
        return controls;
    }

    private void addUpgradeControls(Machine machine, Panel target) {
        upgradeControls = new HoverActionListBox();
        var options = de.stevee.greggame.application.service.MultiblockUpgrades.availableUpgrades(machine);
        for (var option : options) {
            upgradeControls.addItem(option.label(), () -> {
                try {
                    de.stevee.greggame.application.service.MultiblockUpgrades.install(machine, option);
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    var ui = UI.getINSTANCE();
                    if (ui != null) ui.logInfo(failure.getMessage());
                }
                initPanel(machine);
                showTab("Upgrades");
            });
        }
        if (machine.hasHeatingCoils()) addHeatingCoilControls(machine);
        if (upgradeControls.getItemCount() == 0) target.addComponent(new Label("No further upgrades available"));
        else target.addComponent(upgradeControls.withBorder(Borders.singleLine("Multiblock upgrades")));
    }

    private void addHeatingCoilControls(Machine machine) {
        HeatingCoil installed = machine.getHeatingCoil();
        for (HeatingCoil coil : HeatingCoil.values()) {
            if (installed != null && coil.tier() <= installed.tier()) continue;
            String refund = installed == null ? "" : "; refunds 4 " + installed.displayName();
            upgradeControls.addItem("Install " + coil.displayName() + " (requires 4" + refund + ")", () -> {
                if (requestRemote(machine, MultiplayerService.MachineAction.UPGRADE_COIL,
                        coil.name(), "", 0)) {
                    initPanel(machine);
                    showTab("Upgrades");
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
                showTab("Upgrades");
            });
        }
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

    private void changeAssemblyPart(Machine machine, MachinePart part, int count) {
        if (!requestRemote(machine, MultiplayerService.MachineAction.SET_PART_COUNT, part.name(), "", count)) {
            boolean wasFormed = machine.isFormed();
            machine.setPartCount(part, count);
            reportFormationChange(machine, wasFormed);
        }
        initPanel(machine);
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
