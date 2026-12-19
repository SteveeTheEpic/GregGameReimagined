package de.stevee.greggame.android;

import de.stevee.greggame.shared.appearance.VoltageTheme;
import de.stevee.greggame.domain.crafting.autocrafting.AutomationVisibility;
import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.crafting.autocrafting.CraftingPattern;

import de.stevee.greggame.application.service.PlayerActions;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import de.stevee.greggame.android.GameDashboard.Row;
import de.stevee.greggame.android.GameDashboard.Tone;
import de.stevee.greggame.application.scheduler.GameTick;
import de.stevee.greggame.application.service.GameMessages;
import de.stevee.greggame.application.service.TutorialService;
import de.stevee.greggame.domain.crafting.*;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.item.AutoFarming;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.machine.*;
import de.stevee.greggame.domain.process.ProcessGroup;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.quest.QuestDefinition;
import de.stevee.greggame.domain.quest.QuestCategory;
import de.stevee.greggame.domain.quest.QuestGoal;
import de.stevee.greggame.domain.quest.Achievements;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.quest.StoryArchive;
import de.stevee.greggame.domain.quest.QuestService.RewardStatus;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import de.stevee.greggame.infrastructure.network.MultiplayerService.AutoCraftAction;
import de.stevee.greggame.infrastructure.persistence.SaveService;
import de.stevee.greggame.infrastructure.persistence.SaveSlot;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import java.util.List;
import java.util.TreeMap;
import de.stevee.greggame.application.service.VoltageTierPreviews;

public final class GameActivity extends Activity {
    private static final long CRAFT_TRANSITION_MILLIS = 250;
    private static boolean loaded;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Runnable> actions = new ArrayList<>();
    private final ArrayList<Row> rows = new ArrayList<>();
    private final VoltageTierPreviews voltagePreviews = new VoltageTierPreviews();
    private AlertDialog voltagePreviewDialog;
    private GameDashboard dashboard;
    private CatalogRows catalogRows;
    private QuestSheet questSheet;
    private StorySheet storySheet;
    private MachineSheet machineSheet;
    private final ArrayDeque<CraftDialog> craftDialogs = new ArrayDeque<>();
    private long craftInputAfter;
    private ArtworkPicker artworkPicker;
    private SharedPreferences appearance;
    private VF highestVoltage;
    private VF selectedVoltage;
    private VF selectedArtwork;
    private String page = "Farming";
    private String query = "";
    private boolean browsingStory;
    private boolean browsingAutomation;
    private List<SaveSlot> saveSlots = List.of();
    private String saveListError;
    private int ticks;
    private final MultiplayerService multiplayer = MultiplayerService.getInstance();
    private final Runnable clock = new Runnable() {
        @Override public void run() {
            multiplayer.processHostCommands();
            GameTick.tick();
            String notification;
            while ((notification = multiplayer.pollNotification(false)) != null) message(notification);
            if (++ticks % 10 == 0) refresh();
            if (ticks % 100 == 0) save(false);
            handler.postDelayed(this, GameTick.INTERVAL_MILLIS);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        System.setProperty("greggame.saveDir", getFilesDir().toPath().resolve("saves").toString());
        ContentBootstrap.initialize();
        catalogRows = new CatalogRows(this::inventoryItem, recipe -> inspect(recipe, null));
        appearance = getSharedPreferences("appearance", MODE_PRIVATE);
        String savedPage = state == null ? appearance.getString("page", "Farming")
                : state.getString("page", "Farming");
        page = switch (savedPage) {
            case "Gather" -> "Farming";
            case "Jobs" -> "Process";
            default -> savedPage;
        };
        if (state != null) {
            browsingStory = state.getBoolean("browsingStory");
            browsingAutomation = state.getBoolean("browsingAutomation");
        }
        if (!loaded) {
            try {
                var startup = SaveService.getInstance().loadLatestOrInitialize();
                loaded = true;
                if (startup.warning() != null) message(startup.warning());
                if (startup.offline().applied()) message(startup.offline().message());
            } catch (IOException error) {
                message(error.getMessage());
            }
        }
        highestVoltage = savedVoltage("highestVoltage");
        if (highestVoltage == null) highestVoltage = VF.ULV;
        VF current = Progression.networkVoltage();
        rememberVoltage(current);
        loadAppearanceSelections();
        int tabOffset = state == null ? appearance.getInt("tabOffset", 0) : state.getInt("tabOffset", 0);
        buildDashboard(activePalette(current), state == null ? "" : state.getString("search", ""), tabOffset);
        if ("Saves".equals(page)) readSaveSlots();
        refresh();
        String questId = state == null ? null : state.getString("quest");
        if (questId != null && ("Quests".equals(page) || "Achievements".equals(page))) {
            QuestDefinition quest = QuestService.getInstance().getDefinition(questId);
            if (quest != null && AutomationVisibility.showsQuest(quest)) openQuest(quest);
        }
        if (state != null && "Machines".equals(page)) {
            Machine machine = MachineRegistry.instanceById(state.getString("machine"));
            if (machine != null) openMachine(machine, state.getString("machineSection"));
        }
        String recordId = state == null ? null : state.getString("storyRecord");
        if (recordId != null) StoryArchive.available().stream()
                .filter(record -> record.id().equals(recordId)).findFirst().ifPresent(this::openStory);
        if (questSheet == null && machineSheet == null && storySheet == null) tutorial();
    }

    private void buildDashboard(VoltageTheme theme, String searchText, int tabOffset) {
        dashboard = new GameDashboard(this, theme, this::selectPage);
        dashboard.select(page);
        dashboard.restoreTabOffset(tabOffset);
        dashboard.search.setText(searchText);
        query = normalizedSearch(searchText);
        dashboard.list.setOnItemClickListener((parent, row, index, id) -> {
            if (!craftDialogs.isEmpty() || SystemClock.uptimeMillis() < craftInputAfter) return;
            if (index < 0 || index >= actions.size()) return;
            Runnable action = actions.get(index);
            if (action != null) action.run();
        });
        setContentView(dashboard);
        getWindow().setStatusBarColor(theme.background());
        getWindow().setNavigationBarColor(theme.surface());
        dashboard.requestFocus();
        dashboard.search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = normalizedSearch(s);
                refresh();
                dashboard.list.setSelection(0);
            }
            @Override public void afterTextChanged(Editable text) { }
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("page", page);
        state.putString("search", dashboard.search.getText().toString());
        state.putInt("tabOffset", dashboard.tabOffset());
        state.putBoolean("browsingStory", browsingStory);
        state.putBoolean("browsingAutomation", browsingAutomation);
        if (storySheet != null && storySheet.isShowing()) state.putString("storyRecord", storySheet.recordId());
        if (questSheet != null && questSheet.isShowing()) state.putString("quest", questSheet.questId());
        if (machineSheet != null && machineSheet.isShowing()) {
            state.putString("machine", machineSheet.machineId());
            state.putString("machineSection", machineSheet.selectedSection());
        }
    }

    private static String normalizedSearch(CharSequence value) {
        return value.toString().strip().toLowerCase(Locale.ROOT);
    }

    private void selectPage(String selected) {
        if (page.equals(selected)) return;
        page = selected;
        if ("Saves".equals(page)) readSaveSlots();
        dashboard.select(page);
        resetBrowsePosition();
    }

    private void resetBrowsePosition() {
        if (dashboard.search.length() > 0) dashboard.search.setText("");
        else refresh();
        getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(dashboard.search.getWindowToken(), 0);
        dashboard.requestFocus();
        dashboard.list.setSelection(0);
    }

    @Override protected void onResume() {
        super.onResume();
        GameMessages.setListener(this::message, false);
        if (loaded) {
            var offline = SaveService.getInstance().resumeOffline();
            if (offline.applied()) {
                refresh();
                message(offline.message());
            }
            handler.post(clock);
        }
    }

    @Override protected void onPause() {
        handler.removeCallbacks(clock);
        appearance.edit().putString("page", page).putInt("tabOffset", dashboard.tabOffset()).apply();
        if (loaded) {
            SaveService.getInstance().markPaused();
            save(true);
        }
        GameMessages.setListener(message -> { });
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (questSheet != null) questSheet.dismiss();
        if (storySheet != null) storySheet.dismiss();
        while (!craftDialogs.isEmpty()) craftDialogs.removeLast().window.dismiss();
        if (machineSheet != null) machineSheet.dismiss();
        if (artworkPicker != null) artworkPicker.dismiss();
        if (voltagePreviewDialog != null) voltagePreviewDialog.dismiss();
        super.onDestroy();
    }

    private int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }

    void message(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void save(boolean closing) {
        if (isGuest()) return;
        try {
            if (closing) SaveService.getInstance().saveOnShutdown();
            else SaveService.getInstance().autosaveIfSafe();
        } catch (IOException error) { if (closing) message(error.getMessage()); }
    }

    private void row(String label, Runnable action) {
        row(label, "", "", Tone.NORMAL, -1, action);
    }

    private void row(String title, String detail, String badge, Tone tone, int progress, Runnable action) {
        row(title, detail, badge, tone, progress, null, action);
    }

    private void row(String title, String detail, String badge, Tone tone, int progress,
                     VoltageTheme preview, Runnable action) {
        if (matchesQuery(title + " " + detail + " " + badge)) {
            addRow(new Row(title, detail, badge, tone, progress, preview, action != null), action);
        }
    }

    private boolean matchesQuery(String value) {
        return query.isEmpty() || normalizedSearch(value).contains(query);
    }

    private void sectionRow(String title, String detail) {
        addRow(new Row(title, detail, "", Tone.SECTION, -1, null, false), null);
    }

    private void addRow(Row row, Runnable action) {
        rows.add(row);
        actions.add(action);
    }

    void refresh() {
        var tier = Progression.networkVoltage();
        rememberVoltage(tier);
        var palette = activePalette(tier);
        boolean retheme = !palette.equals(dashboard.theme) && (questSheet == null || !questSheet.isShowing())
                && (storySheet == null || !storySheet.isShowing())
                && (machineSheet == null || !machineSheet.isShowing())
                && (artworkPicker == null || !artworkPicker.isShowing())
                && craftDialogs.isEmpty() && !dashboard.search.hasFocus();
        int firstRow = retheme ? dashboard.list.getFirstVisiblePosition() : 0;
        var firstView = retheme ? dashboard.list.getChildAt(0) : null;
        int rowTop = firstView == null ? 0 : firstView.getTop();
        if (retheme) buildDashboard(palette, dashboard.search.getText().toString(), dashboard.tabOffset());
        var next = Progression.nextNetworkVoltage(tier);
        String connection = switch (multiplayer.getMode()) {
            case LOCAL -> "Solo";
            case HOST -> "Hosting";
            case CONNECTING -> "Connecting";
            case CLIENT -> "Connected";
        };
        dashboard.updateGrid(tier, activeArtwork(tier), next == null ? "Maximum tier" : "Next · " + next,
                Energy.getStoredExact(), Energy.getCapacity(), Energy.hasUnlimitedStorage(), connection);
        rows.clear();
        actions.clear();
        updatePageHeader();
        switch (page) {
            case "Farming" -> farmingRows();
            case "Inventory" -> catalogRows.inventory(query, this::addRow);
            case "Craft" -> {
                if (browsingAutomation) automationRows();
                else catalogRows.craft(tier, query, this::addRow);
            }
            case "Machines" -> machineRows();
            case "Process" -> processRows();
            case "Multiplayer" -> {
                row("Connection", multiplayer.getStatus(), connection, Tone.NORMAL, -1, () -> { });
                if (multiplayer.isHost()) {
                    var endpoints = multiplayer.getHostEndpoints();
                    if (endpoints.isEmpty()) row("No network address available", () -> { });
                    endpoints.forEach(endpoint -> row("Join address: " + endpoint, () -> {
                        var clipboard = getSystemService(android.content.ClipboardManager.class);
                        String ip = endpoint.startsWith("[") ? endpoint.substring(1, endpoint.indexOf(']'))
                                : endpoint.substring(0, endpoint.lastIndexOf(':'));
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("GregGame host IP", ip));
                    }));
                }
                if (multiplayer.getMode() == MultiplayerService.Mode.LOCAL) {
                    row("Host a game", () -> sessionDialog(true));
                    row("Join a game", () -> sessionDialog(false));
                } else {
                    row("Leave multiplayer", () -> { multiplayer.leave(); refresh(); });
                }
            }
            case "Quests" -> questRows();
            case "Achievements" -> achievementRows();
            case "Settings" -> appearanceRows(tier);
            case "Saves" -> saveRows();
        }
        dashboard.showRows(rows, !query.isEmpty(), page);
        if (retheme) dashboard.list.setSelectionFromTop(firstRow, rowTop);
        if (questSheet != null && questSheet.isShowing()) questSheet.refresh();
        if (machineSheet != null && machineSheet.isShowing()) machineSheet.refresh();
        var craftDialog = craftDialogs.peekLast();
        if (craftDialog != null) craftDialog.refresh();
        refreshVoltagePreview();
    }

    private void updatePageHeader() {
        if ("Quests".equals(page)) {
            dashboard.showPageHeader(browsingStory ? "Story Archive" : "Quests",
                    browsingStory ? "Quests" : "Story Archive", () -> {
                        browsingStory = !browsingStory;
                        resetBrowsePosition();
                    });
        } else if ("Craft".equals(page) && AutomationVisibility.isDiscovered()) {
            dashboard.showPageHeader(browsingAutomation ? "Auto Crafting" : "Craft",
                    browsingAutomation ? "Recipes" : "Auto Crafting", () -> {
                        browsingAutomation = !browsingAutomation;
                        resetBrowsePosition();
                    });
        } else if ("Machines".equals(page) && canManageMachineGroups()) {
            dashboard.showPageHeader(page, "New group", () -> editMachineGroup(null));
        } else {
            if ("Craft".equals(page)) browsingAutomation = false;
            dashboard.showPageHeader(page, "", null);
        }
    }

    private void refreshVoltagePreview() {
        if (multiplayer.getMode() == MultiplayerService.Mode.CONNECTING) {
            voltagePreviews.reset();
            return;
        }
        voltagePreviews.observe(multiplayer.isClient());
        if (!dashboard.hasWindowFocus() || voltagePreviewDialog != null || isFinishing() || isDestroyed()) return;
        var preview = voltagePreviews.poll();
        if (preview == null) return;
        voltagePreviewDialog = new AlertDialog.Builder(this)
                .setTitle(preview.title())
                .setMessage(preview.message())
                .setNegativeButton("Continue", null)
                .setPositiveButton("Open quest", (dialog, button) -> handler.post(() -> {
                    var quest = QuestService.getInstance().getDefinition(preview.questId());
                    if (quest == null || isFinishing() || isDestroyed()) return;
                    selectPage("Quests");
                    openQuest(quest);
                }))
                .create();
        voltagePreviewDialog.setOnDismissListener(dialog -> voltagePreviewDialog = null);
        showDialog(voltagePreviewDialog);
    }

    private void saveRows() {
        String current = SaveService.getInstance().getCurrentSlot();
        row("Current save", current == null ? "No save open" : current, "", Tone.NORMAL, -1, null);
        row("Save current game", () -> {
            if (isGuest()) {
                message("The host saves the shared game");
                return;
            }
            try {
                if (SaveService.getInstance().saveOnShutdown()) {
                    readSaveSlots();
                    refresh();
                    message("Game saved");
                }
                else message("Wait for active jobs to finish before saving");
            } catch (IOException error) { message(error.getMessage()); }
        });
        if (saveListError != null) row("Could not list saved worlds", saveListError, "", Tone.BLOCKED, -1, null);
        for (var slot : saveSlots) {
            if (SaveService.DEVELOPER_SLOT.equals(slot.id())) continue;
            boolean active = slot.id().equals(current);
            row(slot.name(), "", slot.isDamaged() ? "Save issue" : active ? "Active" : "Open",
                    slot.isDamaged() ? Tone.WAITING : active ? Tone.READY : Tone.NORMAL, -1,
                    active ? null : () -> switchWorld(slot.id()));
        }
        row(SaveService.DEVELOPER_SLOT, "All quests unlocked · Tier IV test machines · bulk recipe stock",
                developerWorld() ? "Active" : "Open", Tone.READY, -1,
                developerWorld() ? null : () -> switchWorld(SaveService.DEVELOPER_SLOT));
    }

    private boolean canSwitchWorld() {
        if (multiplayer.getMode() == MultiplayerService.Mode.LOCAL) return true;
        message("Leave multiplayer before switching saves");
        return false;
    }

    private void readSaveSlots() {
        try {
            saveSlots = SaveService.getInstance().listSlots();
            saveListError = null;
        } catch (IOException error) {
            saveSlots = List.of();
            saveListError = error.getMessage();
        }
    }

    private void switchWorld(String slotId) {
        if (!canSwitchWorld()) return;
        try {
            var saves = SaveService.getInstance();
            var result = SaveService.DEVELOPER_SLOT.equals(slotId)
                    ? saves.openDeveloperSave() : saves.switchSave(slotId);
            voltagePreviews.reset();
            rememberVoltage(Progression.networkVoltage());
            loadAppearanceSelections();
            readSaveSlots();
            refresh();
            message(result.offline().applied() ? result.offline().message() : "Opened " + slotId);
        } catch (IOException | IllegalStateException error) {
            message(error.getMessage());
        }
    }

    private void questRows() {
        if (browsingStory) {
            var records = StoryArchive.available();
            if (records.isEmpty() && query.isEmpty()) {
                row("The archive is empty", "Claim the chapter from A Place to Begin to open the archive.",
                        "", Tone.NORMAL, -1, null);
            }
            for (var record : records) {
                row(record.title(), record.source(), record.subchapters().size() + " parts",
                        Tone.NORMAL, -1, () -> openStory(record));
            }
            return;
        }
        var service = QuestService.getInstance();
        var quests = new ArrayList<>(service.getVisibleQuests());
        quests.sort(Comparator.comparingInt((QuestDefinition quest) -> switch (service.getRewardStatus(quest.id())) {
            case AVAILABLE -> 0;
            case LOCKED -> 1;
            case CLAIMED -> 2;
        }).thenComparing(quest -> !quest.main()));
        var groups = new java.util.EnumMap<QuestCategory, List<QuestDefinition>>(QuestCategory.class);
        for (var quest : quests) {
            var category = QuestCategory.of(quest);
            if (matchesQuery(quest.name() + " " + quest.chapterName() + " " + category.title())) {
                groups.computeIfAbsent(category, ignored -> new ArrayList<>()).add(quest);
            }
        }
        groups.forEach((category, visible) -> {
            sectionRow(category.title(), "");
            for (QuestDefinition quest : visible) questRow(quest, service);
        });
    }

    private void questRow(QuestDefinition quest, QuestService service) {
        var status = service.getStatus(quest.id());
        boolean canClaim = service.getRewardStatus(quest.id()) == RewardStatus.AVAILABLE;
        int done = 0;
        for (int index = 0; index < quest.goals().size(); index++) {
            if (service.isObjectiveComplete(quest.id(), index)) done++;
        }
        int required = quest.goalMode() == QuestDefinition.GoalMode.ANY ? 1 : quest.goals().size();
        var record = StoryArchive.claimedReward(quest.id());
        String detail = quest.chapterName() + " · " + QuestSheet.questType(quest);
        if (record != null) detail += " · Chapter recovered";
        addRow(new Row(quest.name(), detail,
                        canClaim ? "Chapter ready" : QuestSheet.statusLabel(status), QuestSheet.statusTone(status),
                        GameDashboard.percent(Math.min(done, required), required), null, true),
                () -> openQuest(quest));
    }

    private void achievementRows() {
        var achievements = Achievements.visible();
        long earned = achievements.stream().filter(Achievements.Achievement::earned).count();
        row("Achievements earned", earned + " of " + achievements.size(), "", Tone.NORMAL,
                GameDashboard.percent(earned, achievements.size()), null);
        for (var achievement : achievements) {
            boolean complete = achievement.earned();
            row(achievement.name(), achievement.milestone().chapterName(), complete ? "Earned" : "Locked",
                    complete ? Tone.READY : Tone.NORMAL, -1, () -> openQuest(achievement.milestone()));
        }
    }

    private void inventoryItem(Item item) {
        boolean pinned = InventoryPins.isPinned(item.id());
        showDialog(new AlertDialog.Builder(this).setTitle(item.displayName())
                .setMessage("In inventory · " + quantity(item.getQuantity()))
                .setNegativeButton("Close", null)
                .setPositiveButton(pinned ? "Unpin" : "Pin", (dialog, button) -> {
                    PlayerActions.togglePin(item);
                    refresh();
                }).create());
    }

    private void automation() {
        browsingAutomation = true;
        if ("Craft".equals(page)) resetBrowsePosition();
        else selectPage("Craft");
    }

    private void automationRows() {
        var service = AutoCraftingService.getInstance();
        if (!service.isUnlocked()) {
            row("Titanium Pattern Matrix required", "Craft the matrix and complete its quest.",
                    "", Tone.WAITING, -1, null);
            return;
        }
        row("New pattern", "Uses a Blank Crafting Pattern", "", Tone.NORMAL, -1, this::newPattern);
        for (var pattern : service.getPatterns()) {
            String name = pattern.getCustomName();
            String output = pattern.isConfigured() ? pattern.getTargetItemId() : "Blank pattern";
            row(name, output, "Choose recipe", Tone.NORMAL, -1, () -> configurePattern(pattern));
            if (pattern.isConfigured()) {
                row("Queue " + name, quantity(pattern.getTargetQuantity()) + " " + output,
                        "", Tone.READY, -1, () -> autoCraft(AutoCraftAction.REQUEST,
                                pattern.getId(), "", "", pattern.getTargetQuantity(),
                                () -> service.request(pattern.getId(), pattern.getTargetQuantity())));
            }
        }
    }

    private void newPattern() {
        var name = new EditText(this);
        name.setSingleLine();
        name.setHint("Pattern name");
        showDialog(new AlertDialog.Builder(this).setTitle("New crafting pattern").setView(name)
                .setNegativeButton("Cancel", null).setPositiveButton("Create", (window, button) -> {
                    String value = name.getText().toString().strip();
                    autoCraft(AutoCraftAction.CREATE, "", value, "", 0,
                            () -> AutoCraftingService.getInstance().createPattern(value));
                }).create());
    }

    private void configurePattern(CraftingPattern pattern) {
        var recipes = RecipeRegistry.all().stream().filter(Recipe::isProgressionUnlocked)
                .filter(recipe -> !recipe.itemOutputs().isEmpty())
                .filter(recipe -> RecipeVisibility.isCraftMenuVisible(recipe, false))
                .sorted(Comparator.comparing(Recipe::displayName))
                .collect(de.stevee.greggame.shared.util.StreamLists.toReadOnlyList());
        showDialog(new AlertDialog.Builder(this).setTitle("Pattern recipe")
                .setNegativeButton("Cancel", null)
                .setItems(recipes.stream().map(Recipe::displayName).toArray(String[]::new), (window, index) -> {
                    Recipe recipe = recipes.get(index);
                    autoCraft(AutoCraftAction.CONFIGURE, pattern.getId(), pattern.getCustomName(), recipe.id(), 1,
                            () -> AutoCraftingService.getInstance().configure(
                                    pattern.getId(), pattern.getCustomName(), recipe, 1));
                }).create());
    }

    private void autoCraft(AutoCraftAction action, String patternId, String name, String recipeId, long quantity,
                           Runnable local) {
        try {
            if (!multiplayer.requestAutoCraft(action, patternId, name, recipeId, quantity)) {
                local.run();
                refresh();
            }
        } catch (IllegalArgumentException | IllegalStateException error) {
            message(error.getMessage());
        }
    }

    private void farmingRows() {
        int count = AutoFarming.snapshot().size();
        row("Auto farming", "Start or stop jobs for individual resources",
                count == 0 ? "Off" : quantity(count), Tone.NORMAL, -1, this::openAutoFarming);
        ItemRegistry.all().stream().filter(item -> item.farmable).forEach(item ->
                row(item.displayName(), "", quantity(item.getQuantity()), Tone.NORMAL, -1, () -> farm(item)));
    }

    private void openAutoFarming() {
        var active = AutoFarming.snapshot().keySet();
        var options = ItemRegistry.all().stream().filter(item -> item.farmable).toList();
        String[] entries = options.stream().map(item -> (active.contains(item) ? "Stop " : "Start ")
                + item.displayName()).toArray(String[]::new);
        var dialog = new AlertDialog.Builder(this).setTitle("Auto farming")
                .setNegativeButton("Cancel", null)
                .setItems(entries, (window, index) -> {
                    Item item = options.get(index);
                    setAutoFarming(item, !active.contains(item));
                });
        showDialog(dialog.create());
    }

    private void setAutoFarming(Item item, boolean active) {
        try {
            PlayerActions.setAutoFarmActive(item, active);
            refresh();
        } catch (IllegalArgumentException | IllegalStateException error) {
            message(error.getMessage());
        }
    }

    private void farm(Item item) {
        try {
            PlayerActions.gather(item);
        } catch (IllegalArgumentException | IllegalStateException error) {
            message(error.getMessage());
        }
        refresh();
    }

    private VF savedVoltage(String key) {
        String value = appearance.getString(key, null);
        if (value == null) return null;
        try {
            return VF.valueOf(value);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private boolean tierStyleUnlocked(VF tier) {
        return developerWorld() || tier.ordinal() <= highestVoltage.ordinal();
    }

    private void rememberVoltage(VF current) {
        if (tierStyleUnlocked(current)) return;
        highestVoltage = current;
        appearance.edit().putString("highestVoltage", current.name()).apply();
    }

    private VoltageTheme activePalette(VF current) {
        return VoltageTheme.forTier(selectedVoltage == null ? current : selectedVoltage);
    }

    private void selectTheme(VF tier) {
        if (tier != null && !tierStyleUnlocked(tier)) return;
        selectedVoltage = tier;
        storeAppearanceSelection(themePreference(), tier);
    }

    private void selectArtwork(VF tier) {
        if (tier != null && !tierStyleUnlocked(tier)) return;
        selectedArtwork = tier;
        storeAppearanceSelection(artworkPreference(), tier);
    }

    private void storeAppearanceSelection(String preference, VF tier) {
        var editor = appearance.edit();
        if (tier == null) editor.remove(preference);
        else editor.putString(preference, tier.name());
        editor.apply();
        refresh();
    }

    private boolean developerWorld() {
        return SaveService.DEVELOPER_SLOT.equals(SaveService.getInstance().getCurrentSlot());
    }

    private String themePreference() {
        return developerWorld() ? "developerSelectedVoltage" : "selectedVoltage";
    }

    private String artworkPreference() {
        return developerWorld() ? "developerSelectedArtworkVoltage" : "selectedArtworkVoltage";
    }

    private void loadAppearanceSelections() {
        selectedVoltage = savedVoltage(themePreference());
        if (selectedVoltage != null && !tierStyleUnlocked(selectedVoltage)) selectedVoltage = null;
        selectedArtwork = savedVoltage(artworkPreference());
        if (selectedArtwork != null && !tierStyleUnlocked(selectedArtwork)) selectedArtwork = null;
    }

    private VF activeArtwork(VF current) {
        return selectedArtwork == null ? current : selectedArtwork;
    }

    private void openArtworkPicker() {
        if (artworkPicker != null && artworkPicker.isShowing()) return;
        var current = Progression.networkVoltage();
        rememberVoltage(current);
        var picker = new ArtworkPicker(dashboard, current, selectedArtwork, this::tierStyleUnlocked, this::selectArtwork);
        artworkPicker = picker;
        picker.setOnDismissListener(ignored -> {
            if (artworkPicker == picker) artworkPicker = null;
        });
        picker.show();
    }

    private void appearanceRows(VF current) {
        VF artwork = activeArtwork(current);
        row("Voltage artwork", artwork + " · " + VoltageIllustration.name(artwork),
                selectedArtwork == null ? "Automatic" : "Pinned", Tone.NORMAL, -1,
                VoltageTheme.forTier(artwork), this::openArtworkPicker);
        boolean automatic = selectedVoltage == null;
        row("Follow grid voltage", "Automatically match the current " + current + " grid",
                automatic ? "Active" : "Automatic", automatic ? Tone.READY : Tone.NORMAL,
                -1, VoltageTheme.forTier(current), () -> selectTheme(null));
        for (VF tier : VF.values()) {
            var theme = VoltageTheme.forTier(tier);
            boolean unlocked = tierStyleUnlocked(tier);
            boolean selected = selectedVoltage == tier;
            String detail = unlocked ? theme.name() : theme.name() + " · Reach " + tier + " grid voltage";
            row(tier + " theme", detail, !unlocked ? "Locked" : selected ? "Active" : "Unlocked",
                    !unlocked ? Tone.BLOCKED : selected ? Tone.READY : Tone.NORMAL,
                    -1, theme, unlocked ? () -> selectTheme(tier) : null);
        }
    }

    private void openQuest(QuestDefinition quest) {
        if (questSheet != null && questSheet.isShowing()) return;
        var sheet = new QuestSheet(dashboard, quest, this::questAction, () -> {
            PlayerActions.claimQuestReward(quest.id());
            refresh();
        }, this::openStory);
        questSheet = sheet;
        sheet.setOnDismissListener(dialog -> {
            if (questSheet == sheet) questSheet = null;
        });
        sheet.show();
    }

    private void openStory(StoryArchive.Record record) {
        if (storySheet != null && storySheet.isShowing()) return;
        var sheet = new StorySheet(dashboard, record);
        storySheet = sheet;
        sheet.setOnDismissListener(dialog -> {
            if (storySheet == sheet) storySheet = null;
        });
        sheet.show();
    }

    private QuestSheet.GoalAction questAction(QuestGoal goal) {
        return switch (goal.type()) {
            case RECIPE_COMPLETED -> recipeAction(RecipeRegistry.get(goal.target()));
            case ITEM_PRODUCED, MACHINE_CONSTRUCTED -> {
                Item item = ItemRegistry.get(goal.target());
                if (item == null) yield null;
                if (item.farmable) {
                    yield new QuestSheet.GoalAction("Find in Farming",
                            () -> openPage("Farming", item.displayName()));
                }
                yield RecipeRegistry.all().stream()
                        .filter(recipe -> recipe.itemOutputs().containsKey(item))
                        .filter(recipe -> RecipeVisibility.isCraftMenuVisible(recipe, false))
                        .findFirst().map(this::recipeAction).orElse(null);
            }
            case MACHINE_OPERATED, STATION_COMMISSIONED, GENERATOR_PRODUCED, MULTIBLOCK_FORMED -> {
                Machine machine = MachineRegistry.get(goal.target());
                if (machine == null || machine.getOwnedInstances().isEmpty()) yield null;
                yield new QuestSheet.GoalAction("Find in Machines", () -> openPage("Machines", machine.displayName()));
            }
            case ITEM_PINNED -> new QuestSheet.GoalAction("Open Inventory", () -> openPage("Inventory", ""));
            case PATTERN_CONFIGURED, AUTOCRAFT_REQUEST_COMPLETED -> AutomationVisibility.isDiscovered()
                    ? new QuestSheet.GoalAction("Open Auto Crafting", this::automation) : null;
            case GRID_VOLTAGE, POWERED_RECIPE_COMPLETED -> null;
        };
    }

    private QuestSheet.GoalAction recipeAction(Recipe recipe) {
        if (!RecipeVisibility.isCraftMenuVisible(recipe, false)) return null;
        return new QuestSheet.GoalAction("View recipe", () -> inspect(recipe, null));
    }

    private void openPage(String target, String search) {
        selectPage(target);
        dashboard.search.setText(search);
        dashboard.list.setSelection(0);
    }

    private static String quantity(long count) {
        return String.format("×%,d", count);
    }

    private record ProcessEntry(ProcessGroup group, String name, String machine, ProcessState state,
                                int progress, Runnable action) { }

    private void processRows() {
        var groups = new TreeMap<ProcessGroup, List<ProcessEntry>>(ProcessGroup.ORDER);
        AutoFarming.jobs().forEach(job -> {
            String name = job.item().displayName();
            addProcess(groups, new ProcessEntry(ProcessGroup.FARMING, name, "", job.state(),
                    job.progressPercent(), () -> showJob(name, job.detail(),
                    () -> PlayerActions.setAutoFarmActive(job.item(), false))));
        });
        if (multiplayer.isClient()) {
            for (var job : multiplayer.getRemoteProcesses()) {
                var machine = MachineRegistry.instanceById(job.machineId());
                addProcess(groups, new ProcessEntry(ProcessGroup.forMachine(job.machineId(), job.recipeName()),
                        job.recipeName(), machine == null ? job.machineId() : machine.displayName(), job.state(),
                        GameDashboard.percent(job.elapsedTicks(), job.durationTicks()),
                        () -> showJob(job.recipeName(), job.diagnostic(), job.isPendingConfirmation() ? null :
                                () -> multiplayer.requestCancelProcess(job.id()))));
            }
        } else {
            for (var job : ProcessManager.getInstance().getAll()) {
                addProcess(groups, new ProcessEntry(ProcessGroup.forMachine(job.getMachine().id(), job.getRecipeName()),
                        job.getRecipeName(), job.getMachine().displayName(), job.getState(), job.getProgressPercent(),
                        () -> showJob(job.getRecipeName(), job.getDiagnostic(), job.isTerminal() ? null :
                                () -> ProcessManager.getInstance().cancel(job))));
            }
        }
        if (AutomationVisibility.isDiscovered()) {
            for (var request : AutoCraftingService.getInstance().getRequests()) {
                var state = ProcessState.valueOf(request.getStatus().name());
                String name = request.getTargetItemId();
                addProcess(groups, new ProcessEntry(ProcessGroup.AUTO_CRAFTING, name, "", state,
                        GameDashboard.percent(request.getCompletedQuantity(), request.getRequestedQuantity()),
                        () -> showJob(name, request.getMessage(), null)));
            }
        }
        groups.forEach((group, entries) -> {
            sectionRow(group.title(), "");
            entries.sort(Comparator.comparing(entry -> entry.state().isTerminal()));
            entries.forEach(this::jobRow);
        });
    }

    private void addProcess(java.util.Map<ProcessGroup, List<ProcessEntry>> groups, ProcessEntry entry) {
        if (matchesQuery(entry.group().title() + " " + entry.name() + " " + entry.machine() + " " + entry.state())) {
            groups.computeIfAbsent(entry.group(), ignored -> new ArrayList<>()).add(entry);
        }
    }

    private void jobRow(ProcessEntry entry) {
        ProcessState state = entry.state();
        Tone tone = switch (state) {
            case RUNNING, COMPLETED -> Tone.READY;
            case WAITING, STALLED -> Tone.WAITING;
            case FAILED, CANCELLED -> Tone.BLOCKED;
        };
        String label = state.name().charAt(0) + state.name().substring(1).toLowerCase(Locale.ROOT);
        addRow(new Row(entry.name(), entry.machine(), label + " · " + entry.progress() + "%",
                tone, entry.progress(), null, true), entry.action());
    }

    private boolean isGuest() {
        return multiplayer.isClient() || multiplayer.getMode() == MultiplayerService.Mode.CONNECTING;
    }

    void showJob(String title, String diagnostic, Runnable cancel) {
        var dialog = new AlertDialog.Builder(this).setTitle(title).setMessage(diagnostic)
                .setNegativeButton("Close", null);
        if (cancel != null) dialog.setPositiveButton("Cancel job", (d, w) -> { cancel.run(); refresh(); });
        showDialog(dialog.create());
    }

    void showDialog(AlertDialog dialog) {
        dialog.show();
        var theme = dashboard.theme;
        dialog.getWindow().setBackgroundDrawable(dashboard.shape(theme.surface(), theme.border(), 18));
        for (int button : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL}) {
            var control = dialog.getButton(button);
            if (control != null) {
                control.setTextColor(theme.accent());
                control.setBackgroundTintList(ColorStateList.valueOf(theme.ripple()));
            }
        }
        if (dialog.getListView() != null) {
            dialog.getListView().setSelector(dashboard.selectionRipple(8));
        }
    }

    private void sessionDialog(boolean hosting) {
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), 0, dp(20), 0);
        EditText address = new EditText(this);
        address.setSingleLine(true);
        address.setBackgroundTintList(ColorStateList.valueOf(dashboard.theme.accent()));
        address.setHint("Host IP address or hostname");
        if (!hosting) fields.addView(address);
        EditText port = new EditText(this);
        port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        port.setBackgroundTintList(ColorStateList.valueOf(dashboard.theme.accent()));
        port.setText("47653");
        port.setHint("Port");
        fields.addView(port);
        var dialog = new AlertDialog.Builder(this).setTitle(hosting ? "Host a game" : "Join a game")
                .setView(fields).setNegativeButton("Cancel", null)
                .setPositiveButton(hosting ? "Host" : "Join", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                int number = Integer.parseInt(port.getText().toString().trim());
                if (number < 1 || number > 65535) throw new IllegalArgumentException("Enter a port from 1 to 65535");
                if (hosting) multiplayer.host(number);
                else multiplayer.join(address.getText().toString(), number);
                dialog.dismiss();
                refresh();
            } catch (NumberFormatException error) {
                port.setError("Enter a port from 1 to 65535");
            } catch (IOException | IllegalArgumentException | IllegalStateException error) {
                message(error.getMessage());
            }
        }));
        showDialog(dialog);
    }

    private void machineRows() {
        var machines = MachineRegistry.allInstances().stream()
                .sorted(Comparator.comparing(Machine::getEffectiveVoltageTier)
                        .thenComparing(Machine::displayName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparingLong(Machine::getInstanceNumber))
                .toList();
        var groups = MachineGroups.browse(machines);

        var jobs = new java.util.HashMap<String, Integer>();
        if (multiplayer.isClient()) {
            multiplayer.getRemoteProcesses().stream().filter(process -> !MachineSheet.terminal(process.state()))
                    .forEach(process -> jobs.merge(process.machineId(), 1, Integer::sum));
        } else {
            ProcessManager.getInstance().getActive()
                    .forEach(process -> jobs.merge(process.getMachine().id(), 1, Integer::sum));
        }
        boolean canEdit = canManageMachineGroups();
        groups.forEach((group, members) -> {
            if (members.isEmpty() && group.kind() != MachineGroups.Kind.CUSTOM) return;
            int first = rows.size();
            for (Machine machine : members) {
                String detail = MachineSheet.description(machine);
                if (!machine.getCustomName().isEmpty()) detail += " · " + machine.getDefinition().displayName();
                if (!machine.getRepeatRecipeId().isEmpty()) detail += " · " + machine.getRepeatRecipeId();
                var status = MachineSheet.status(machine, jobs.getOrDefault(machine.id(), 0));
                if (matchesQuery(group.title()) || matchesQuery(machine.displayName() + " " + detail + " " + status.label())) {
                    addRow(new Row(machine.displayName(), detail, status.label(), status.tone(), -1, null, true),
                            () -> openMachine(machine, null));
                }
            }
            if (first == rows.size() && !matchesQuery(group.title())) return;
            boolean editable = canEdit && group.kind() == MachineGroups.Kind.CUSTOM;
            rows.add(first, new Row(group.title(), members.isEmpty() ? "No machines assigned" : "",
                    editable ? "Edit" : "", Tone.SECTION, -1, null, editable));
            actions.add(first, editable ? () -> editMachineGroup(group.title()) : null);
        });
    }

    boolean canManageMachineGroups() {
        return multiplayer.getMode() == MultiplayerService.Mode.LOCAL || multiplayer.isHost();
    }

    void chooseMachineGroup(Machine machine) {
        if (!canManageMachineGroups()) return;
        var names = MachineGroups.names();
        var options = new ArrayList<String>();
        options.add("No group");
        options.addAll(names);
        options.add("Create group");
        var current = MachineGroups.groupFor(machine.id());
        showDialog(new AlertDialog.Builder(this).setTitle("Machine group")
                .setSingleChoiceItems(options.toArray(String[]::new),
                        current == null ? 0 : names.indexOf(current) + 1, (dialog, index) -> {
                    dialog.dismiss();
                    if (index == options.size() - 1) groupNameDialog("Create group", "",
                            name -> MachineGroups.assign(machine.id(), name));
                    else changeMachineGroups(() -> MachineGroups.assign(machine.id(),
                            index == 0 ? "" : names.get(index - 1)));
                }).setNegativeButton("Cancel", null).create());
    }

    private void editMachineGroup(String oldName) {
        if (!canManageMachineGroups()) return;
        var form = dashboard.column();
        form.setPadding(dp(20), dp(6), dp(20), dp(6));
        var nameField = dashboard.searchField("Group name");
        nameField.setText(oldName == null ? "" : oldName);
        form.addView(nameField, new LinearLayout.LayoutParams(-1, dp(48)));

        var machines = MachineRegistry.allInstances();
        var checklist = new ListView(this);
        checklist.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        var labels = new ArrayList<String>();
        for (var machine : machines) {
            String current = MachineGroups.groupFor(machine.id());
            labels.add(machine.displayName()
                    + (current == null || current.equals(oldName) ? "" : " · " + current));
        }
        checklist.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_multiple_choice, labels));
        if (!machines.isEmpty()) {
            form.addView(checklist, new LinearLayout.LayoutParams(-1, dp(Math.min(240, 48 * machines.size()))));
            for (int index = 0; index < machines.size(); index++) {
                checklist.setItemChecked(index, oldName != null && oldName.equals(MachineGroups.groupFor(machines.get(index).id())));
            }
        }
        var dialog = new AlertDialog.Builder(this).setTitle(oldName == null ? "New group" : "Edit group")
                .setView(form).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (window, button) -> changeMachineGroups(() -> {
                    String name = nameField.getText().toString().trim();
                    if (oldName == null) MachineGroups.create(name);
                    else if (!oldName.equals(name)) MachineGroups.rename(oldName, name);
                    for (int index = 0; index < machines.size(); index++) {
                        String machineId = machines.get(index).id();
                        if (MachineRegistry.instanceById(machineId) == null) continue;
                        if (checklist.isItemChecked(index)) MachineGroups.assign(machineId, name);
                        else if (name.equals(MachineGroups.groupFor(machineId))) MachineGroups.assign(machineId, "");
                    }
                }));
        if (oldName != null) dialog.setNeutralButton("Delete", (window, button) -> showDialog(
                new AlertDialog.Builder(this).setTitle("Delete " + oldName + "?")
                        .setMessage("Its machines will return to the ungrouped lists.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", (confirm, which) ->
                                changeMachineGroups(() -> MachineGroups.delete(oldName))).create()));
        showDialog(dialog.create());
    }

    private void groupNameDialog(String title, String initial, java.util.function.Consumer<String> saveName) {
        var field = dashboard.searchField("Group name");
        field.setText(initial);
        showDialog(new AlertDialog.Builder(this).setTitle(title).setView(field)
                .setNegativeButton("Cancel", null).setPositiveButton("Save", (dialog, button) ->
                        changeMachineGroups(() -> {
                            String name = field.getText().toString().trim();
                            if (name.isEmpty()) throw new IllegalArgumentException("Machine group name cannot be empty");
                            saveName.accept(name);
                        })).create());
    }

    private void changeMachineGroups(Runnable edit) {
        if (!canManageMachineGroups()) return;
        try {
            edit.run();
            refresh();
        } catch (IllegalArgumentException error) {
            message(error.getMessage());
        }
    }

    private void openMachine(Machine machine, String section) {
        if (machineSheet != null && machineSheet.isShowing()) return;
        var sheet = new MachineSheet(this, dashboard, machine, section);
        machineSheet = sheet;
        sheet.setOnDismissListener(dialog -> {
            if (machineSheet == sheet) machineSheet = null;
        });
        sheet.show();
    }

    void inspect(Recipe recipe, Machine machine) {
        if (!craftDialogs.isEmpty() || SystemClock.uptimeMillis() < craftInputAfter) return;
        showCraftDialog(recipe, machine);
    }

    void inspectIngredient(CraftDialog parent, Item item) {
        inspectIngredient(parent, item.displayName(),
                recipe -> recipe.itemOutputs().containsKey(item) && !recipe.itemInputs().containsKey(item),
                item.farmable ? "Gather " + item.displayName() + " in Farming." : null);
    }

    void inspectIngredient(CraftDialog parent, Fluid fluid) {
        inspectIngredient(parent, fluid.displayName(),
                recipe -> recipe.fluidOutputs().containsKey(fluid) && !recipe.fluidInputs().containsKey(fluid), null);
    }

    private void inspectIngredient(CraftDialog parent, String name, java.util.function.Predicate<Recipe> produces,
                                   String fallback) {
        if (!acceptsCraftInput(parent)) return;
        var recipe = RecipeRegistry.all().stream()
                .filter(produces)
                .filter(candidate -> craftDialogs.stream().noneMatch(dialog -> dialog.recipe() == candidate))
                .filter(candidate -> RecipeVisibility.isCraftMenuVisible(candidate, false))
                .min(Comparator.comparing(Recipe::voltage))
                .orElse(null);
        if (recipe == null) {
            message(fallback == null ? "No available recipe for " + name : fallback);
            return;
        }
        showCraftDialog(recipe, null);
    }

    boolean acceptsCraftInput(CraftDialog dialog) {
        return craftDialogs.peekLast() == dialog && dialog.window.isShowing()
                && SystemClock.uptimeMillis() >= craftInputAfter;
    }

    private void showCraftDialog(Recipe recipe, Machine machine) {
        var dialog = new CraftDialog(this, dashboard, recipe, machine);
        var parent = craftDialogs.peekLast();
        craftDialogs.addLast(dialog);
        craftInputAfter = SystemClock.uptimeMillis() + CRAFT_TRANSITION_MILLIS;
        if (parent != null) parent.window.hide();
        dialog.window.setOnDismissListener(ignored -> {
            if (craftDialogs.peekLast() != dialog) return;
            craftDialogs.removeLast();
            craftInputAfter = SystemClock.uptimeMillis() + CRAFT_TRANSITION_MILLIS;
            var previous = craftDialogs.peekLast();
            if (previous != null && !isFinishing() && !isDestroyed()) {
                previous.window.show();
                previous.refresh();
            }
        });
        showDialog(dialog.window);
    }

    boolean craft(Recipe recipe, Machine machine, long amount, boolean maximum) {
        boolean submitted = false;
        try {
            if (machine == null) {
                submitted = maximum ? PlayerActions.craftMaximum(recipe) : PlayerActions.craft(recipe, amount);
            } else {
                submitted = maximum ? PlayerActions.runRecipe(machine, recipe, CraftMultiplier.MAXIMUM)
                        : PlayerActions.runExactRecipe(machine, recipe, amount);
            }
        } catch (IllegalArgumentException | IllegalStateException error) {
            message(error.getMessage());
        }
        refresh();
        return submitted;
    }

    private void tutorial() {
        var tutorial = TutorialService.getInstance();
        var step = tutorial.getStep();
        if (step == null) return;
        showDialog(new AlertDialog.Builder(this).setTitle(step.title()).setMessage(step.instruction())
                .setNegativeButton("Skip tutorial", (d, w) -> tutorial.skip())
                .setPositiveButton("Continue", (d, w) -> { tutorial.advance(); tutorial(); }).create());
    }
}
