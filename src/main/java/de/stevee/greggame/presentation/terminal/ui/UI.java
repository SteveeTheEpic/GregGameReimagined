package de.stevee.greggame.presentation.terminal.ui;

import de.stevee.greggame.domain.crafting.autocrafting.AutomationVisibility;

import de.stevee.greggame.application.service.PlayerActions;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TerminalPosition;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.gui2.TextBox;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.input.MouseAction;
import com.googlecode.lanterna.input.MouseActionType;
import de.stevee.greggame.presentation.terminal.render.SearchPanel;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;
import de.stevee.greggame.presentation.terminal.render.DesktopAppearance;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.machine.NanochipComplex;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.process.GameProcess;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import de.stevee.greggame.infrastructure.persistence.SaveService;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import de.stevee.greggame.presentation.terminal.component.AccentLabel;
import de.stevee.greggame.presentation.terminal.component.MouseHitTest;
import de.stevee.greggame.presentation.terminal.component.ProgressList;
import de.stevee.greggame.presentation.terminal.component.VoltageBanner;
import de.stevee.greggame.application.service.TutorialService;
import de.stevee.greggame.application.service.VoltageTierPreviews;
import de.stevee.greggame.domain.quest.QuestDefinition;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.presentation.terminal.window.Section;
import de.stevee.greggame.presentation.terminal.window.GameWindow;
import de.stevee.greggame.presentation.terminal.window.PanelAvailability;
import de.stevee.greggame.presentation.terminal.panel.*;
import de.stevee.greggame.application.Controller;
import lombok.Getter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Logger;

public class UI {
    public static WindowBasedTextGUI gui;
    private static final Logger LOGGER = Logger.getLogger(UI.class.getName());

    @Getter
    private static UI INSTANCE = null;
    private final Controller controller;

    @Getter
    private final Panel root;
    private final Panel mainArea;
    private final Panel craftView;
    private final Label notification = new Label("");
    private final VoltageBanner voltageProgress = new VoltageBanner();
    private final VoltageTierPreviews voltagePreviews = new VoltageTierPreviews();
    private final Label networkStatus = new AccentLabel("Multiplayer: offline | H host, J join, L leave");

    private final SidePanel sidePanel;
    private final FarmPanel farmPanel;
    private final CraftPanel craftPanel;
    private final CraftInfoPanel craftInfoPanel;
    private final InventoryPanel inventoryPanel;
    @Getter
    private final MachinePanel machinePanel;
    private final ProductionPanel productionPanel = new ProductionPanel();
    private final EnergyPanel energyPanel;
    @Getter
    private final ProcessPanel processPanel;
    private final SavePanel savePanel;
    private final DesktopAppearance appearance;
    private final SettingsPanel settingsPanel;
    private final AutoCraftingPanel autoCraftingPanel;
    @Getter
    private final QuestPanel questPanel;
    private TutorialOverlay tutorialOverlay;
    private ContextMenuWindow contextMenu;
    private OnScreenKeyboardWindow onScreenKeyboard;
    private final ModifierState modifierState = new ModifierState();
    private List<Section> visibleSections = List.of();
    private long notificationExpiresAt;
    private long autoFarmInventoryRevision;
    private long nanochipInventoryRevision;

    @Getter
    private Section activeSection = Section.CRAFT;

    public UI(Controller controller, DesktopAppearance appearance) {
        ContentBootstrap.initialize();
        de.stevee.greggame.application.service.GameMessages.setListener(this::logInfo);
        QuestService.getInstance().initialize();
        INSTANCE = this;
        this.controller = controller;
        this.appearance = appearance;
        root = new Panel(new BorderLayout());

        sidePanel = new SidePanel();
        sidePanel.setPreferredSize(new TerminalSize(18, 1));
        updateNavigation();
        root.addComponent(sidePanel.withBorder(Borders.singleLine("Navigation")), BorderLayout.Location.LEFT);

        notification.setVisible(false);
        var header = new Panel(new LinearLayout(Direction.VERTICAL));
        voltageProgress.setLayoutData(LinearLayout.createLayoutData(LinearLayout.Alignment.Fill));
        header.addComponent(voltageProgress);
        header.addComponent(notification);
        root.addComponent(header, BorderLayout.Location.TOP);
        root.addComponent(networkStatus, BorderLayout.Location.BOTTOM);

        this.mainArea = new Panel(new BorderLayout());
        root.addComponent(mainArea, BorderLayout.Location.CENTER);

        farmPanel = new FarmPanel();

        inventoryPanel = new InventoryPanel();

        machinePanel = new MachinePanel("Machines");

        processPanel = new ProcessPanel("Processes");

        energyPanel = new EnergyPanel();
        savePanel = new SavePanel();
        settingsPanel = new SettingsPanel(appearance, this::refreshVoltageProgress, this::logInfo);
        autoCraftingPanel = new AutoCraftingPanel(this);
        questPanel = new QuestPanel();
        QuestService.getInstance().setCompletionListener(this::onQuestCompleted);

        craftInfoPanel = new CraftInfoPanel();
        craftPanel = new CraftPanel(craftInfoPanel, modifierState);
        craftView = new Panel(new BorderLayout());
        craftView.addComponent(craftPanel.getRoot(), BorderLayout.Location.CENTER);
        craftView.addComponent(craftInfoPanel.getRoot(), BorderLayout.Location.RIGHT);

        sidePanel.takeFocus();
    }

    public void setActiveSection(Section section) throws IOException {
        if (isRemoteReadOnlyMode() && !isClientReadableSection(section)) {
            logInfo("This panel is host-only in multiplayer");
            return;
        }
        if (!PanelAvailability.isAvailable(section)) {
            logInfo(section.title() + " is not available yet");
            return;
        }
        if (contextMenu != null) contextMenu.close();
        if (onScreenKeyboard != null && !onScreenKeyboard.isClosed()) onScreenKeyboard.dismiss();
        modifierState.reset();
        if (activeSection == Section.INVENTORY && section != Section.INVENTORY) {
            inventoryPanel.clearFocusTarget();
        }
        this.activeSection = section;
        int navIndex = visibleSections.indexOf(section);
        if (navIndex >= 0) sidePanel.setSelectedIndex(navIndex);

        // Swap main content
        mainArea.removeAllComponents();
        switch (section) {
            case FARM -> mainArea.addComponent(farmPanel.getRoot(), BorderLayout.Location.CENTER);
            case QUESTBOOK -> {
                questPanel.refreshNow();
                mainArea.addComponent(questPanel.getRoot(), BorderLayout.Location.CENTER);
            }
            case INVENTORY -> mainArea.addComponent(inventoryPanel.getRoot(), BorderLayout.Location.CENTER);
            case CRAFT -> mainArea.addComponent(craftView, BorderLayout.Location.CENTER);
            case ENERGY -> mainArea.addComponent(energyPanel.getRoot(), BorderLayout.Location.CENTER);
            case MACHINES -> mainArea.addComponent(machinePanel.getRoot(), BorderLayout.Location.CENTER);
            case PRODUCTION -> {
                productionPanel.refresh(true);
                mainArea.addComponent(productionPanel.getRoot(), BorderLayout.Location.CENTER);
            }
            case PROCESS -> mainArea.addComponent(processPanel.getRoot(), BorderLayout.Location.CENTER);
            case SAVES -> {
                savePanel.refresh();
                mainArea.addComponent(savePanel.getRoot(), BorderLayout.Location.CENTER);
            }
            case AUTOCRAFT -> {
                autoCraftingPanel.refresh();
                mainArea.addComponent(autoCraftingPanel.getRoot(), BorderLayout.Location.CENTER);
            }
            case SETTINGS -> {
                settingsPanel.refresh();
                mainArea.addComponent(settingsPanel.getRoot(), BorderLayout.Location.CENTER);
            }
            case QUIT -> {}
        }
        refreshAll();
        root.invalidate();
        focusMain();
    }

    public void refreshEnergy() {
        refreshVoltageProgress();
        energyPanel.refresh();
    }

    private void refreshVoltageProgress() {
        var display = gui;
        if (display != null && Thread.currentThread() != display.getGUIThread().getThread()) {
            display.getGUIThread().invokeLater(this::refreshVoltageProgress);
            return;
        }
        var tier = Progression.networkVoltage();
        boolean developer = SaveService.DEVELOPER_SLOT.equals(SaveService.getInstance().getCurrentSlot());
        boolean changed = appearance.refresh(tier, developer);
        var look = appearance.look();
        voltageProgress.show(tier, look, Energy.getStored(), Energy.getCapacity(), Energy.hasUnlimitedStorage());
        if (activeSection == Section.FARM) farmPanel.refresh();
        if (activeSection == Section.INVENTORY) refreshPassiveInventory();
        if (display != null && display.getTheme() instanceof DesktopTheme theme && theme.tier() != look.theme()) {
            display.setTheme(DesktopTheme.forTier(look.theme()));
        }
        if (changed && activeSection == Section.SETTINGS) settingsPanel.refresh();
        refreshVoltagePreview(display);
    }

    public void resetVoltagePreviews() { voltagePreviews.reset(); }

    private void refreshVoltagePreview(WindowBasedTextGUI display) {
        var mode = MultiplayerService.getInstance().getMode();
        if (mode == MultiplayerService.Mode.CONNECTING) {
            voltagePreviews.reset();
            return;
        }
        voltagePreviews.observe(mode == MultiplayerService.Mode.CLIENT);
        if (display == null || !(display.getActiveWindow() instanceof GameWindow)) return;
        var preview = voltagePreviews.poll();
        if (preview == null) return;
        display.addWindow(new VoltagePreviewWindow(preview, display.getScreen().getTerminalSize(), () -> {
            try {
                setActiveSection(Section.QUESTBOOK);
                questPanel.focusQuest(preview.questId());
            } catch (IOException exception) {
                logInfo(exception.getMessage());
            }
        }));
    }

    private void refreshPassiveInventory() {
        long farm = AutoFarming.harvestRevision();
        long nanochip = NanochipComplex.inventoryRevision();
        if (farm != autoFarmInventoryRevision || nanochip != nanochipInventoryRevision) {
            inventoryPanel.refresh();
            autoFarmInventoryRevision = farm;
            nanochipInventoryRevision = nanochip;
        }
    }
    public void refreshProcesses() {
        processPanel.update();
        if (activeSection == Section.MACHINES) machinePanel.refreshProcessing();
        if (activeSection == Section.PRODUCTION) productionPanel.refresh(false);
    }
    public void refreshCraftAvailability() { craftPanel.refreshAvailability(); }
    public void refreshSaveStatus() { savePanel.refreshStatus(); }
    public void refreshAutoCrafting() { autoCraftingPanel.refresh(); }

    private void onQuestCompleted(QuestDefinition quest) {
        if (AutomationVisibility.showsQuest(quest)) logInfo("Quest complete: " + quest.name());
        questPanel.refreshNow();
        refreshAll();
    }

    public void refreshAll() {
        refreshVoltageProgress();
        refreshPanelAvailability();
        inventoryPanel.refresh();
        machinePanel.refresh();
        energyPanel.refresh();
        craftPanel.refreshAvailabilityNow();
        craftPanel.refreshSelection();
        autoCraftingPanel.refresh();
        questPanel.refresh();
    }


    public void logInfo(String msg) {
        if (msg == null || msg.isBlank()) return;
        LOGGER.info(msg);
        notification.setText(msg);
        notification.setVisible(true);
        notificationExpiresAt = System.nanoTime() + 3_500_000_000L;
        root.invalidate();
    }

    public void refreshPanelAvailability() {
        String status = "Multiplayer: " + MultiplayerService.getInstance().getStatus()
                + (MultiplayerService.getInstance().getMode() == MultiplayerService.Mode.LOCAL
                ? " | H host, J join, L leave" : " | L leave");
        if (!networkStatus.getText().equals(status)) {
            networkStatus.setText(status);
            root.invalidate();
        }
        List<Section> nextVisibleSections = java.util.Arrays.stream(Section.values())
                .filter(PanelAvailability::isAvailable)
                .filter(section -> !isRemoteReadOnlyMode() || isClientReadableSection(section)).toList();
        if (!nextVisibleSections.equals(visibleSections)) {
            visibleSections = nextVisibleSections;
            updateNavigation();
        }
        if (!nextVisibleSections.contains(activeSection)) {
            try {
                setActiveSection(isRemoteReadOnlyMode() ? Section.CRAFT : Section.FARM);
            } catch (IOException exception) {
                throw new IllegalStateException("Could not return to an available panel", exception);
            }
        }
        if (notificationExpiresAt > 0 && System.nanoTime() >= notificationExpiresAt) {
            notificationExpiresAt = 0;
            notification.setVisible(false);
            notification.setText("");
            root.invalidate();
        }
        refreshContextMenu();
        if (activeSection == Section.QUESTBOOK) questPanel.refresh();
    }

    public void toggleInventoryPin() {
        if (activeSection != Section.INVENTORY || inventoryPanel.isSearchFocused()
                || !inventoryPanel.isNormalResultsFocused() && !inventoryPanel.isPinnedResultsFocused()) return;
        Item selected = inventoryPanel.getSelectedItem();
        if (selected == null) {
            logInfo("Select an inventory item to pin");
            return;
        }
        boolean wasPinned = InventoryPins.isPinned(selected.name);
        inventoryPanel.toggleSelectedPin();
        logInfo((wasPinned ? "Unpinned " : "Pinned ") + selected.name);
    }

    public void toggleAdvancedRecipes() {
        if (activeSection == Section.CRAFT && !craftPanel.isSearchFocused()
                && craftPanel.getResults().isFocused()) {
            craftPanel.toggleAdvancedRecipes();
            logInfo(craftPanel.isShowingAdvancedRecipes()
                    ? "Showing all registered recipes" : "Showing recipes within your current energy range");
        }
    }

    public void observeModifiers(KeyStroke key) {
        long previous = modifierState.quantityMultiplier();
        modifierState.observe(key);
        if (previous != modifierState.quantityMultiplier()) {
            craftPanel.refreshMultiplierState();
            refreshContextMenu();
        }
    }

    public long getKeyboardModifierMultiplier() {
        return modifierState.quantityMultiplier();
    }

    private void updateNavigation() {
        Section selected = activeSection;
        List<Section> available = java.util.Arrays.stream(Section.values())
                .filter(PanelAvailability::isAvailable)
                .filter(section -> !isRemoteReadOnlyMode() || isClientReadableSection(section)).toList();
        sidePanel.clearItems();
        for (Section section : available) {
            sidePanel.addItem(section.title(), () -> {
                try {
                    controller.runSelected(section);
                } catch (IOException exception) {
                    logInfo("Could not open " + section.title() + ": " + exception.getMessage());
                }
            });
        }
        int selectedIndex = available.indexOf(selected);
        if (selectedIndex >= 0) sidePanel.setSelectedIndex(selectedIndex);
        visibleSections = available;
    }

    private boolean isRemoteReadOnlyMode() {
        MultiplayerService.Mode mode = MultiplayerService.getInstance().getMode();
        return mode == MultiplayerService.Mode.CLIENT || mode == MultiplayerService.Mode.CONNECTING;
    }

    private static boolean isClientReadableSection(Section section) {
        return section == Section.FARM || section == Section.CRAFT || section == Section.INVENTORY
                || section == Section.ENERGY || section == Section.QUESTBOOK || section == Section.PROCESS
                || section == Section.MACHINES || section == Section.AUTOCRAFT
                || section == Section.SETTINGS || section == Section.QUIT;
    }

    private void refreshContextMenu() {
        if (contextMenu != null) contextMenu.refreshActions();
    }

    public boolean isSectionAvailable(Section section) {
        return PanelAvailability.isAvailable(section);
    }

    public boolean navigateFocusedList(KeyType direction) {
        Interactable focused = gui == null ? null : gui.getFocusedInteractable();
        int distance = 5;
        int delta = switch (direction) {
            case ArrowUp, ArrowLeft -> -distance;
            case ArrowDown, ArrowRight -> distance;
            default -> 0;
        };
        if (delta == 0) return false;
        if (focused instanceof HoverActionListBox list) {
            list.navigateBy(delta);
            return true;
        }
        if (focused instanceof ProgressList list) {
            list.navigateBy(delta);
            return true;
        }
        if (activeSection == Section.CRAFT && craftInfoPanel.isDetailsFocused()) {
            craftInfoPanel.scrollBy(delta);
            return true;
        }
        if (focused instanceof TextBox textBox && textBox.isReadOnly()) {
            KeyType key = delta < 0 ? KeyType.ArrowUp : KeyType.ArrowDown;
            for (int index = 0; index < distance; index++) {
                textBox.handleInput(new KeyStroke(key));
            }
            return true;
        }
        return false;
    }

    public boolean handleMouseInput(MouseAction action) {
        if (action == null) return false;
        if (action.getActionType() == MouseActionType.SCROLL_UP
                || action.getActionType() == MouseActionType.SCROLL_DOWN) {
            Interactable target = findInteractable(action.getPosition());
            if (target instanceof HoverActionListBox list) {
                list.navigateBy(action.getActionType() == MouseActionType.SCROLL_UP ? -1 : 1);
                list.takeFocus();
                return true;
            }
            if (target instanceof ProgressList list) {
                list.navigateBy(action.getActionType() == MouseActionType.SCROLL_UP ? -1 : 1);
                list.takeFocus();
                return true;
            }
            return target != null && target.handleInput(action) != Interactable.Result.UNHANDLED;
        }
        if (action.getActionType() != MouseActionType.CLICK_RELEASE) return true;
        Interactable target = findInteractable(action.getPosition());
        switch (target) {
            case null -> {
                return true;
            }
            case HoverActionListBox list -> {
                if (!list.selectByMouse(action)) return true;
                if (action.getButton() == 1) activateMouseSelection(list);
                else if (action.getButton() == 3) openContextMenu(list, action.getPosition());
                return true;
            }
            case ProgressList list -> {
                if (!list.selectByMouse(action)) return true;
                if (action.getButton() == 3) openContextMenu(list, action.getPosition());
                return true;
            }
            case TextBox textBox when !textBox.isReadOnly() -> {
                openOnScreenKeyboard(textBox);
                return true;
            }
            case Button button when activeSection == Section.SETTINGS || activeSection == Section.MACHINES
                    || activeSection == Section.QUESTBOOK -> {
                if (action.getButton() == 1) {
                    button.takeFocus();
                    button.handleInput(new KeyStroke(KeyType.Enter));
                }
                return true;
            }
            default -> {
            }
        }
        target.takeFocus();
        target.handleInput(action);
        return true;
    }

    private void openOnScreenKeyboard(TextBox target) {
        if (gui == null || onScreenKeyboard != null && !onScreenKeyboard.isClosed()) return;
        onScreenKeyboard = new OnScreenKeyboardWindow(target, gui, gui.getScreen().getTerminalSize());
        gui.addWindow(onScreenKeyboard);
        gui.moveToTop(onScreenKeyboard);
        onScreenKeyboard.focusDefault();
    }

    public void openContextMenuForFocused() {
            Interactable focused = gui == null ? null : gui.getFocusedInteractable();
            if (focused == null) return;
            TerminalPosition position = focused.getGlobalPosition();
            if (position != null) openContextMenu(focused, position);
        }

    public boolean activateCraftWithMultiplier() {
            if (activeSection != Section.CRAFT || gui == null
                    || gui.getFocusedInteractable() != craftPanel.getRecipeList()) return false;
            craftPanel.craftSelected();
            return true;
        }

    public boolean handleTab() {
        if (activeSection == Section.SETTINGS) {
            settingsPanel.toggleCategory();
            return true;
        }
        if (activeSection == Section.CRAFT) {
            craftPanel.cycleFocus();
            return true;
        }
        if (activeSection == Section.INVENTORY) {
            inventoryPanel.toggleFocus();
            return true;
        }
        if (activeSection == Section.AUTOCRAFT) {
            autoCraftingPanel.cycleFocus();
            return true;
        }
        if (activeSection == Section.QUESTBOOK) {
            questPanel.toggleFocus();
            return true;
        }
        if (activeSection == Section.MACHINES && machinePanel.getMachineInfo().isVisible()) {
            machinePanel.toggleTab();
            return true;
        }
        return false;
    }

    private void activateMouseSelection(HoverActionListBox list) {
            if (activeSection == Section.INVENTORY && list == inventoryPanel.getPinnedResults()) {
                list.activateSelectedByMouse();
                return;
            }
            if (activeSection == Section.INVENTORY && list == inventoryPanel.getResults()) {
                Item item = inventoryPanel.getSelectedItem();
                if (item != null) {
                    boolean wasPinned = InventoryPins.isPinned(item.name);
                    PlayerActions.togglePin(item);
                    inventoryPanel.refresh();
                    logInfo((wasPinned ? "Unpinned " : "Pinned ") + item.displayName());
                }
                return;
            }
            if (activeSection == Section.CRAFT && list == craftPanel.getRecipeList()) {
                craftPanel.refreshSelection();
                return;
            }
            list.activateSelectedByMouse();
        }

    private void openContextMenu(Interactable target, TerminalPosition position) {
            if (gui == null || target == null) return;
            List<ContextMenuWindow.ContextAction> actions = contextActions(target);
            if (actions.isEmpty()) return;
            if (contextMenu != null) contextMenu.close();
            ContextMenuWindow[] popupHolder = new ContextMenuWindow[1];
            ContextMenuWindow popup = new ContextMenuWindow(
                    () -> contextActions(target),
                    position,
                    gui.getScreen().getTerminalSize(),
                    modifierState::quantityMultiplier,
                    modifierState::observe,
                    () -> {
                        if (contextMenu == popupHolder[0]) contextMenu = null;
                    });
            popupHolder[0] = popup;
            contextMenu = popup;
            gui.addWindow(popup);
            gui.moveToTop(popup);
        }

    private List<ContextMenuWindow.ContextAction> contextActions(Interactable target) {
            List<ContextMenuWindow.ContextAction> actions = new ArrayList<>();
            if (target == sidePanel) {
                actions.add(ContextMenuWindow.ContextAction.of("open-section", "Open selected section",
                        sidePanel::runSelectedItem));
            } else if (activeSection == Section.INVENTORY
                    && (target == inventoryPanel.getResults() || target == inventoryPanel.getPinnedResults())) {
                Item item = target == inventoryPanel.getPinnedResults()
                        ? inventoryPanel.getSelectedPinnedItem() : inventoryPanel.getSelectedItem();
                if (item != null) {
                    boolean pinned = InventoryPins.isPinned(item.name);
                    actions.add(ContextMenuWindow.ContextAction.of(pinned ? "unpin" : "pin",
                            pinned ? "Unpin" : "Pin", () -> {
                                PlayerActions.togglePin(item);
                                inventoryPanel.refresh();
                                logInfo((pinned ? "Unpinned " : "Pinned ") + item.displayName());
                            }));
                }
            } else if (activeSection == Section.CRAFT && target == craftPanel.getRecipeList()) {
                try {
                    actions.addAll(craftPanel.contextActions(craftPanel.effectiveMultiplier()));
                } catch (IllegalArgumentException ignored) {
                    actions.add(ContextMenuWindow.ContextAction.of("view", "View recipe",
                            craftPanel::refreshSelection));
                }
            } else if (activeSection == Section.FARM && target == farmPanel.getList()
                    && farmPanel.hasManualSelection()) {
                actions.add(ContextMenuWindow.ContextAction.of("harvest", "Harvest",
                        farmPanel.getList()::activateSelectedByMouse));
            } else if (activeSection == Section.MACHINES && target == machinePanel.getMachineList()) {
                actions.add(ContextMenuWindow.ContextAction.of("inspect", "Inspect machine",
                        machinePanel.getMachineList()::activateSelectedByMouse));
            } else if (activeSection == Section.AUTOCRAFT && target == autoCraftingPanel.getPatterns()) {
                actions.add(ContextMenuWindow.ContextAction.of("select-pattern", "Select pattern",
                        autoCraftingPanel.getPatterns()::activateSelectedByMouse));
                if (autoCraftingPanel.hasConfiguredSelection()) {
                    long multiplier;
                    try {
                        multiplier = getKeyboardModifierMultiplier();
                    } catch (IllegalArgumentException exception) {
                        return List.copyOf(actions);
                    }
                    String label = multiplier == 1 ? "Request production"
                            : "Request production x%d".formatted(multiplier);
                    actions.add(ContextMenuWindow.ContextAction.of("request-production", label,
                            () -> autoCraftingPanel.requestProductionWithMultiplier(multiplier)));
                }
            } else if (activeSection == Section.PROCESS && target == processPanel.getList()) {
                GameProcess process = selectedProcess();
                if (process != null && ProcessManager.getInstance().getActive().contains(process)) {
                    actions.add(ContextMenuWindow.ContextAction.of("cancel", "Cancel process",
                            () -> ProcessManager.getInstance().cancel(process)));
                }
            }
            if (actions.isEmpty() && target instanceof HoverActionListBox list
                    && list.getSelectedItem() != null) {
                actions.add(ContextMenuWindow.ContextAction.of("activate", "Activate selected entry",
                        list::activateSelectedByMouse));
            }
            return List.copyOf(actions);
        }

    private GameProcess selectedProcess() {
            int index = processPanel.getList().getSelectedIndex();
            return index >= 0 && index < processPanel.getList().getItemCount()
                    ? processPanel.getList().getItemAt(index).localProcess() : null;
        }

    private Interactable findInteractable(TerminalPosition position) {
            if (gui == null || gui.getActiveWindow() == null) return null;
            List<InteractableAtDepth> candidates = new ArrayList<>();
            collectInteractables(gui.getActiveWindow().getComponent(), position, 0, candidates);
            return candidates.stream().max(Comparator.comparingInt(InteractableAtDepth::depth))
                    .map(InteractableAtDepth::interactable).orElse(null);
        }

    private static void collectInteractables(Component component, TerminalPosition point, int depth,
                                                 List<InteractableAtDepth> found) {
            if (!component.isVisible()) return;
            if (component instanceof Interactable interactable && MouseHitTest.contains(component, point)) {
                found.add(new InteractableAtDepth(interactable, depth));
            }
            if (component instanceof Container container) {
                for (Component child : container.getChildren()) {
                    collectInteractables(child, point, depth + 1, found);
                }
            }
        }

    private record InteractableAtDepth(Interactable interactable, int depth) { }

    public void focusSidebar() {
        inventoryPanel.clearFocusTarget();
        sidePanel.takeFocus();
    }

    public void focusMain() {
        switch (activeSection) {
            case FARM -> farmPanel.focusDefault();
            case QUESTBOOK -> questPanel.focusDefault();
            case INVENTORY -> inventoryPanel.focusDefault();
            case PROCESS -> processPanel.focusDefault();
            case PRODUCTION -> productionPanel.focusDefault();
            case CRAFT -> craftPanel.focusDefault();
            case ENERGY -> energyPanel.focusDefault();
            case MACHINES -> machinePanel.focusDefault();
            case SAVES -> savePanel.focusDefault();
            case SETTINGS -> settingsPanel.focusDefault();
            case AUTOCRAFT -> autoCraftingPanel.focusDefault();
            default -> sidePanel.takeFocus();
        }
    }

    public SearchPanel<?> getSearchPanel() {
        switch (activeSection) {
            case INVENTORY -> {
                return inventoryPanel;
            }
            case CRAFT -> {
                return craftPanel;
            }
            default -> {
                return null;
            }
        }
    }

    public boolean isSearchFocused() {
        return switch (activeSection) {
            case CRAFT -> craftPanel.isSearchFocused();
            case INVENTORY -> inventoryPanel.isSearchFocused();
            case AUTOCRAFT -> autoCraftingPanel.isTextEntryFocused();
            default -> false;
        };
    }

    public boolean isTextInputFocused() {
        if (isSearchFocused()) return true;
        return activeSection == Section.CRAFT && craftPanel.getMultiplierInput().isFocused()
                || activeSection == Section.AUTOCRAFT && autoCraftingPanel.isTextEntryFocused();
    }

    public void focusResults() {
        SearchPanel<?> searchPanel = getSearchPanel();
        if (searchPanel != null) searchPanel.focusResults();
    }

    public boolean isSearchGui() {
        return activeSection == Section.CRAFT || activeSection == Section.INVENTORY;
    }

    public Recipe getSelectedRecipe() { return craftPanel.getSelectedRecipe(); }

    public void showTutorialIfNeeded() {
        if (tutorialOverlay != null || !TutorialService.getInstance().isActive() || gui == null) return;
        tutorialOverlay = new TutorialOverlay(gui, () -> tutorialOverlay = null);
        gui.addWindow(tutorialOverlay);
        gui.moveToTop(tutorialOverlay);
    }

    public boolean isTutorialActive() { return TutorialService.getInstance().isActive(); }

    public boolean handleTutorialInput(KeyStroke key) {
        showTutorialIfNeeded();
        return tutorialOverlay == null || tutorialOverlay.handleTutorialInput(key);
    }
}
