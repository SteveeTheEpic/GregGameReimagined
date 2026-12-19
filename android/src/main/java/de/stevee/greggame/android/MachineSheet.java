package de.stevee.greggame.android;

import android.app.AlertDialog;
import android.graphics.Rect;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import de.stevee.greggame.android.GameDashboard.Row;
import de.stevee.greggame.android.GameDashboard.Tone;
import de.stevee.greggame.application.service.HeatingCoilService;
import de.stevee.greggame.application.service.MultiblockUpgrades;
import de.stevee.greggame.application.service.PlayerActions;
import de.stevee.greggame.application.service.NanochipControls;
import de.stevee.greggame.application.service.NanochipControls.Choice;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.crafting.autocrafting.AutomationVisibility;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.SteamSupply;
import de.stevee.greggame.domain.machine.MachineCatalog;
import de.stevee.greggame.domain.machine.MachineDevelopment;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.MachineRole;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.NanochipComplex;
import de.stevee.greggame.domain.machine.NanochipComplex.Command;
import de.stevee.greggame.domain.machine.NanochipModule;
import de.stevee.greggame.domain.progression.Progression.Tier;
import de.stevee.greggame.domain.machine.PassiveProcessing;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.process.ProcessState;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import de.stevee.greggame.infrastructure.network.MultiplayerService.MachineAction;
import de.stevee.greggame.shared.appearance.MultiblockConsole;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongConsumer;

final class MachineSheet extends SlideUpSheet {
    private static final long MAX_FLUID_TRANSFER = 1_000_000_000L;
    private enum Section { OVERVIEW, NANOCHIP, CONTROL, RECIPES, FLUIDS, STRUCTURE, UPGRADES }

    private final GameActivity activity;
    private final MultiplayerService multiplayer = MultiplayerService.getInstance();
    private final String machineId;
    private final ListView list;
    private final EditText search;
    private final TextView title;
    private final TextView summary;
    private final GameDashboard.Rows adapter;
    private final MultiblockTelemetry telemetry;
    private final Map<Section, Button> tabs = new EnumMap<>(Section.class);
    private final List<Row> rows = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private List<RecipeCard> recipeCards = List.of();
    private Energy.VF recipeTier;
    private boolean automationVisible;
    private Section section = Section.OVERVIEW;
    private final List<Recipe> developmentPrograms;

    MachineSheet(GameActivity activity, GameDashboard dashboard, Machine machine, String restoredSection) {
        super(dashboard);
        this.activity = activity;
        machineId = machine.id();
        boolean tiered = MachineDevelopment.forMachine(machine) != null;
        developmentPrograms = tiered ? MachineCatalog.developmentPrograms(machine) : List.of();
        adapter = dashboard.new Rows();
        list = new ListView(getContext());
        dashboard.configureList(list, adapter, 16);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < actions.size() && actions.get(position) != null) actions.get(position).run();
        });

        var panel = panel(list, machine.displayName());
        var header = header(machine.displayName());
        title = (TextView) header.getChildAt(0);
        title.setAccessibilityHeading(true);
        title.setTextSize(19);
        title.setMaxLines(2);
        panel.addView(header);
        summary = dashboard.text("", 13, theme.muted(), "sans-serif-medium");
        summary.setPadding(dashboard.dp(20), dashboard.dp(2), dashboard.dp(20), dashboard.dp(4));
        panel.addView(summary);
        var console = MultiblockConsole.forMachine(machine);
        telemetry = console == null ? null : new MultiblockTelemetry(dashboard, machine, console);
        if (telemetry != null) {
            var layout = new LinearLayout.LayoutParams(-1, dashboard.dp(91));
            layout.setMargins(dashboard.dp(16), dashboard.dp(3), dashboard.dp(16), dashboard.dp(4));
            panel.addView(telemetry, layout);
        }

        var navigation = new HorizontalScrollView(getContext());
        navigation.setHorizontalScrollBarEnabled(false);
        navigation.setHorizontalFadingEdgeEnabled(true);
        var strip = dashboard.line();
        strip.setPadding(dashboard.dp(16), dashboard.dp(4), dashboard.dp(16), dashboard.dp(8));
        for (Section page : Section.values()) {
            boolean nanochip = machine.getDefinition() == Machines.NANOCHIP_ASSEMBLY_COMPLEX;
            if (page == Section.NANOCHIP && !nanochip || page == Section.RECIPES && nanochip) continue;
            if (page == Section.CONTROL && !tiered) continue;
            if (page == Section.RECIPES && (machine.isGenerator() || machine.isEnergyStorage())
                    || page == Section.FLUIDS && machine.getFluidTank().capacity() == 0
                    || (page == Section.STRUCTURE || page == Section.UPGRADES) && !machine.isMultiblock()) continue;
            var tab = new Button(getContext());
            tab.setText(label(page));
            tab.setAllCaps(false);
            tab.setSingleLine();
            tab.setBackgroundTintList(null);
            tab.setOnClickListener(view -> select(page));
            var params = new LinearLayout.LayoutParams(-2, dashboard.dp(48));
            params.setMarginEnd(dashboard.dp(5));
            strip.addView(tab, params);
            tabs.put(page, tab);
            boolean available = page != Section.CONTROL || machine.hasPerfectOverclocking();
            if (!available) tab.setVisibility(View.GONE);
            if (available && page.name().equals(restoredSection)) section = page;
        }
        navigation.addView(strip, new FrameLayout.LayoutParams(-2, -2));
        navigation.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                revealSection());
        panel.addView(navigation);

        search = dashboard.searchField("Search this machine's recipes");
        var searchParams = new LinearLayout.LayoutParams(-1, dashboard.dp(48));
        searchParams.setMargins(dashboard.dp(16), 0, dashboard.dp(16), dashboard.dp(8));
        panel.addView(search, searchParams);
        panel.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                refresh();
                list.setSelection(0);
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        panel.setFocusableInTouchMode(true);
        panel.requestFocus();
        installPanel(panel);
        select(section);
    }

    String machineId() { return machineId; }
    String selectedSection() { return section.name(); }

    private void select(Section page) {
        section = page;
        if (telemetry != null) telemetry.setVisibility(page == Section.OVERVIEW || page == Section.CONTROL
                ? View.VISIBLE : View.GONE);
        search.setVisibility(page == Section.RECIPES ? View.VISIBLE : View.GONE);
        if (page != Section.RECIPES && search.hasFocus()) {
            getContext().getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(search.getWindowToken(), 0);
            search.clearFocus();
        }
        tabs.forEach((key, button) -> {
            boolean selected = key == page;
            button.setSelected(selected);
            button.setTextColor(selected ? theme.background() : theme.text());
            button.setBackground(dashboard.ripple(selected ? theme.accent() : theme.raised(), theme.border(), 10));
        });
        revealSection();
        refresh();
        list.setSelection(0);
    }

    private void revealSection() {
        var tab = tabs.get(section);
        if (tab != null && tab.getWidth() > 0) {
            tab.requestRectangleOnScreen(new Rect(0, 0, tab.getWidth(), tab.getHeight()));
        }
    }

    void refresh() {
        Machine machine = MachineRegistry.instanceById(machineId);
        if (machine == null) {
            dismiss();
            return;
        }
        rows.clear();
        actions.clear();
        var controlTab = tabs.get(Section.CONTROL);
        if (controlTab != null) {
            int visibility = machine.hasPerfectOverclocking() ? View.VISIBLE : View.GONE;
            if (controlTab.getVisibility() != visibility) controlTab.setVisibility(visibility);
            if (section == Section.CONTROL && visibility == View.GONE) {
                select(Section.OVERVIEW);
                return;
            }
        }
        var jobs = currentJobs(machine);
        if (telemetry != null && (section == Section.OVERVIEW || section == Section.CONTROL)) {
            if (machine.getDefinition() == Machines.NANOCHIP_ASSEMBLY_COMPLEX) {
                var data = machine.nanochip().telemetry();
                telemetry.show(machine, data.active(), data.progress());
            } else {
                telemetry.show(machine, jobs.size(), jobs.stream().mapToInt(Job::progress).max().orElse(0));
            }
        }
        var status = status(machine, jobs.size());
        GameDashboard.showText(title, machine.displayName());
        GameDashboard.showText(summary, description(machine) + " · " + status.label());
        switch (section) {
            case OVERVIEW -> overview(machine, jobs);
            case NANOCHIP -> nanochip(machine);
            case CONTROL -> developmentConsole(machine, jobs);
            case RECIPES -> recipes(machine);
            case FLUIDS -> fluids(machine);
            case STRUCTURE -> structure(machine);
            case UPGRADES -> upgrades(machine);
        }
        adapter.update(rows);
    }

    private void overview(Machine machine, List<Job> jobs) {
        if (!machine.getDescription().isBlank()) info(machine.getDefinition().displayName(), machine.getDescription());
        action("Rename machine", "Give this instance a name. Leave blank to restore its default name.",
                "", Tone.NORMAL, () -> rename(machine));
        String group = de.stevee.greggame.domain.machine.MachineGroups.groupFor(machine.id());
        String groupDetail = group == null ? "Ungrouped" : group;
        if (activity.canManageMachineGroups()) {
            action("Machine group", groupDetail, "", Tone.NORMAL, () -> activity.chooseMachineGroup(machine));
        } else info("Machine group", groupDetail);
        if (machine.getRole() == MachineRole.PRODUCTION) {
            var profile = MachineDevelopment.forMachine(machine);
            if (profile != null) {
                int level = machine.getDevelopmentTier();
                action("Development tier " + level + " of 4",
                        machine.hasPerfectOverclocking() ? profile.title() : profile.operation(),
                        machine.hasPerfectOverclocking() ? "Control" : "Upgrades", Tone.NORMAL,
                        () -> select(machine.hasPerfectOverclocking() ? Section.CONTROL : Section.UPGRADES));
            }
            info("Operating limits", machine.getMaxParallel() + " base parallel · " + machine.getMaximumOperatingTier()
                    + " voltage ceiling · " + "%,d A per %s · Overclocking %s".formatted(machine.getPortAmperage(),
                    machine.isMultiblock() ? "hatch" : "port", machine.isOverclockingEnabled() ? "enabled" : "disabled"));
            info("Native process economics", "%.2f× time per craft · %.2f× EU per craft"
                    .formatted(machine.getProcessTimeMultiplier(), machine.getProcessEnergyMultiplier()));
            action(machine.isProductionPaused() ? "Resume production" : "Pause production",
                    "Applies to this machine only", "", Tone.NORMAL,
                    () -> command(() -> PlayerActions.setProductionPaused(machine, !machine.isProductionPaused())));
            if (machine.getDefinition() != Machines.NANOCHIP_ASSEMBLY_COMPLEX) repeatControls(machine, jobs.isEmpty());
            else action("Nanochip console", "Configure modules, routing, and calibration", "Open", Tone.NORMAL,
                    () -> select(Section.NANOCHIP));
        }
        if (machine.isMultiblock() && !machine.isFormed()) {
            String diagnostic = String.join("\n", machine.getAssembly().getLastResult().diagnostics());
            action("Structure incomplete", diagnostic, "Fix", Tone.BLOCKED, () -> select(Section.STRUCTURE));
        }
        if (machine.isGenerator()) generatorInfo(machine);
        if (machine.isEnergyStorage()) {
            String capacity = machine.isUnlimitedEnergyStorage() ? "Unlimited"
                    : "%,d EU".formatted(machine.getEnergyStorageCapacity());
            info("Energy storage", "%s capacity · %,d A at %s".formatted(
                    capacity, machine.getPortAmperage(), machine.getStorageVoltageTier()));
        }
        for (Job job : jobs) {
            add(job.name(), job.diagnostic(), label(job.state()) + " · " + job.progress() + "%",
                    job.state() == ProcessState.RUNNING ? Tone.READY : Tone.WAITING, job.progress(),
                    () -> activity.showJob(job.name(), job.diagnostic(), job.cancel()));
        }
        if (machine.getRole() == MachineRole.PRODUCTION && jobs.isEmpty()
                && machine.getDefinition() != Machines.NANOCHIP_ASSEMBLY_COMPLEX) info("Production queue", "No active jobs");
    }

    private void developmentConsole(Machine machine, List<Job> jobs) {
        var profile = MachineDevelopment.forMachine(machine);
        action(profile.title(), profile.operation(), "Tier IV", Tone.READY, null);
        info("Production limits", "%s hatch · %,d A per hatch · 4× batch capacity".formatted(
                machine.getEffectiveVoltageTier(), machine.getPortAmperage()));
        action("Perfect overclocking", "Uses voltage or amperage headroom without increasing total EU.",
                machine.isOverclockingEnabled() ? "On" : "Off", Tone.NORMAL, () -> select(Section.UPGRADES));
        repeatControls(machine, jobs.isEmpty());
        for (Recipe program : developmentPrograms) {
            action(program.displayName(), program.voltage() + " program", "Craft", Tone.NORMAL,
                    () -> activity.inspect(program, machine));
        }
        for (Job job : jobs) {
            add(job.name(), job.diagnostic(), label(job.state()) + " · " + job.progress() + "%",
                    job.state() == ProcessState.RUNNING ? Tone.READY : Tone.WAITING, job.progress(),
                    () -> activity.showJob(job.name(), job.diagnostic(), job.cancel()));
        }
    }

    private void nanochip(Machine machine) {
        var complex = machine.nanochip();
        var summary = complex.overview();
        info(summary.get(0), summary.get(1) + "\n" + summary.get(3) + "\n" + summary.get(4));
        boolean running = complex.running();
        action(running ? "Pause all modules" : "Start configured modules", summary.get(2), "",
                running ? Tone.READY : Tone.NORMAL,
                () -> applyNanochip(machine, new Choice("", Command.TOGGLE_ALL, "", running ? 0 : 1)));
        action("Circuit program", summary.get(1), "", Tone.NORMAL,
                () -> chooseNanochip(machine, "Circuit program", NanochipControls.programs()));
        action("Matrix power share", summary.get(2), "", Tone.NORMAL, () -> {
            var field = dashboard.searchField("1 to 99 percent");
            field.setInputType(InputType.TYPE_CLASS_NUMBER);
            field.setText(Integer.toString(complex.matrixShare()));
            activity.showDialog(new AlertDialog.Builder(activity).setTitle("Matrix power share").setView(field)
                    .setNegativeButton("Cancel", null).setPositiveButton("Apply", (dialog, button) -> command(() ->
                            PlayerActions.configureNanochip(machine, Command.POWER, "",
                                    Integer.parseInt(field.getText().toString())))).create());
        });
        action("Vacuum channels", summary.get(5), "", Tone.NORMAL, () -> {
            var channels = complex.vacuumLines();
            var dialog = new AlertDialog.Builder(activity).setTitle("Vacuum channels").setNegativeButton("Close", null);
            if (channels.isEmpty()) dialog.setMessage("No buffered packets.");
            else dialog.setItems(channels.toArray(String[]::new), null);
            activity.showDialog(dialog.create());
        });
        for (var slot : complex.slots()) {
            String name = "Slot " + (slot.number() + 1);
            if (slot.type() == null) action(name, "Install a module", "Empty", Tone.NORMAL,
                    () -> chooseNanochip(machine, name, NanochipControls.installation(slot.number())));
            else action(name + " · " + slot.type().title(),
                    NanochipComplex.COLORS.get(slot.input()) + " → " + NanochipComplex.COLORS.get(slot.output())
                            + " · " + slot.routing() + "\n" + slot.status(), "", Tone.NORMAL,
                    () -> configureNanochipSlot(machine, slot));
        }
    }

    private void configureNanochipSlot(Machine machine, NanochipComplex.ModuleView slot) {
        int number = slot.number();
        var labels = new ArrayList<String>();
        var options = new ArrayList<Runnable>();
        labels.add(slot.enabled() ? "Pause module" : "Enable module");
        options.add(() -> applyNanochip(machine, new Choice("", Command.TOGGLE_SLOT, Boolean.toString(!slot.enabled()), number)));
        labels.add("Input · " + NanochipComplex.COLORS.get(slot.input()));
        options.add(() -> chooseNanochip(machine, "Input channel", NanochipControls.channels(number, Command.INPUT)));
        labels.add((slot.type() == NanochipModule.SPLITTER ? "Set route · " + slot.filter() + " → " : "Output · ")
                + NanochipComplex.COLORS.get(slot.output()));
        options.add(() -> chooseNanochip(machine, "Output channel", NanochipControls.channels(number, Command.OUTPUT)));
        if (slot.type() == NanochipModule.SPLITTER) {
            labels.add("Filter · " + slot.filter());
            options.add(() -> chooseNanochip(machine, "Packet filter", NanochipControls.filters(number)));
            labels.add("Remove " + slot.filter() + " route");
            options.add(() -> applyNanochip(machine, new Choice("", Command.REMOVE_RULE, "", number)));
        }
        if (slot.matrixTier() != null && slot.matrixTier() != Tier.MAX) {
            Tier next = Tier.values()[slot.matrixTier().ordinal() + 1];
            labels.add("Upgrade matrix casings to " + next.getVoltage() + " · 8 casings");
            options.add(() -> applyNanochip(machine, new Choice("", Command.UPGRADE_MATRIX, "", number)));
        }
        labels.add("Remove module");
        options.add(() -> applyNanochip(machine, new Choice("", Command.REMOVE, "", number)));
        activity.showDialog(new AlertDialog.Builder(activity).setTitle(slot.type().title()).setNegativeButton("Close", null)
                .setItems(labels.toArray(String[]::new), (dialog, index) -> options.get(index).run()).create());
    }

    private void chooseNanochip(Machine machine, String title, List<Choice> options) {
        activity.showDialog(new AlertDialog.Builder(activity).setTitle(title).setNegativeButton("Cancel", null)
                .setItems(options.stream().map(Choice::label).toArray(String[]::new),
                        (dialog, index) -> applyNanochip(machine, options.get(index))).create());
    }

    private void applyNanochip(Machine machine, Choice choice) {
        command(() -> PlayerActions.configureNanochip(machine, choice.command(), choice.argument(), choice.value()));
    }

    private void repeatControls(Machine machine, boolean idle) {
        Recipe repeat = RecipeRegistry.get(machine.getRepeatRecipeId());
        String detail = repeat == null ? "Select one recipe for this machine to run continuously." : repeat.displayName();
        if (repeat != null && idle) {
            var plan = repeat.getRepeatPlan(machine);
            detail += plan.craftable() ? " · ×%,d per batch".formatted(plan.parallel()) : " · " + plan.reason();
        }
        action("Repeat recipe", detail, repeat == null ? "Off" : "On", Tone.NORMAL,
                () -> chooseRepeatRecipe(machine, repeat != null));
    }

    private void chooseRepeatRecipe(Machine machine, boolean enabled) {
        var recipes = MachineCatalog.supportedRecipes(machine).stream()
                .filter(AutomationVisibility::showsRecipe)
                .filter(recipe -> PassiveProcessing.supports(machine, recipe)).toList();
        var dialog = new AlertDialog.Builder(getContext()).setTitle("Repeat recipe")
                .setNegativeButton("Close", null);
        if (enabled) dialog.setNeutralButton("Disable", (window, index) ->
                command(() -> PlayerActions.repeatRecipe(machine, null)));
        if (recipes.isEmpty()) dialog.setMessage("No repeatable recipes at this machine's operating voltage.");
        else dialog.setItems(recipes.stream().map(Recipe::displayName).toArray(String[]::new),
                (window, index) -> command(() -> PlayerActions.repeatRecipe(machine, recipes.get(index))));
        activity.showDialog(dialog.create());
    }

    private void generatorInfo(Machine machine) {
        long maxOutput = machine.getMaximumGenerationPerTick();
        info("Generation", "%,d EU/t maximum · %,d ticks per fuel burn".formatted(
                maxOutput, machine.getGeneratorBurnTicks()));
        Fluid fluid = machine.getGeneratorFuelFluid();
        boolean fueled = false;
        if (fluid != null) {
            long available = machine.getFluidTank().available(fluid);
            fueled = available >= machine.getGeneratorFluidConsumption();
            action(fluid.displayName(), "%,d / %,d mB for one burn".formatted(
                            available, machine.getGeneratorFluidConsumption()),
                    "Fluids", Tone.NORMAL, () -> select(Section.FLUIDS));
        } else if (machine.getGeneratorFuel() != null) {
            var fuel = machine.getGeneratorFuel();
            int available = fuel.getAvailableQuantity();
            fueled = available > 0;
            info(fuel.displayName(), "%,d available in inventory · 1 per burn".formatted(available));
        }
        if (!machine.isFormed()) return;
        int burnTicks = Energy.snapshotGeneratorTicks().getOrDefault(machine.id(), 0);
        String detail;
        if (machine.getVoltageTier().ordinal() > Energy.getAvailableTier().ordinal()) {
            detail = "Install an energy buffer rated for " + machine.getVoltageTier() + ".";
        } else if (maxOutput > Math.min(Energy.getFreeCapacity(), Energy.getMaxDrawPerTick())) {
            detail = "The grid needs more free capacity or input throughput.";
        } else if (burnTicks > 0) {
            detail = "%,d fuel burn ticks remaining".formatted(burnTicks);
        } else {
            detail = fueled ? "Fuel is available." : "Waiting for fuel.";
        }
        info("Grid and fuel", detail);
    }

    private void recipes(Machine machine) {
        boolean discovered = AutomationVisibility.isDiscovered();
        if (recipeTier != machine.getEffectiveVoltageTier() || automationVisible != discovered) {
            recipeTier = machine.getEffectiveVoltageTier();
            automationVisible = discovered;
            var next = new ArrayList<RecipeCard>();
            for (Recipe recipe : MachineCatalog.supportedRecipes(machine)) {
                if (!AutomationVisibility.showsRecipe(recipe)) continue;
                String title = recipe.displayName();
                String detail = recipe.category() + " · " + recipe.voltage()
                        + (recipe.requiredDevelopmentTier() > 1 ? " · Machine tier " + recipe.requiredDevelopmentTier() : "");
                var card = new Row(title, detail, "Max —", Tone.NORMAL, -1, null, true,
                        () -> CatalogRows.recipeStatus(detail, recipe.getPlan(MachineRegistry.instanceById(machineId)), true));
                Runnable inspect = () -> {
                    Machine current = MachineRegistry.instanceById(machineId);
                    if (current != null) activity.inspect(recipe, current);
                };
                next.add(new RecipeCard(CatalogRows.normalize(title + " " + detail), card, inspect));
            }
            recipeCards = List.copyOf(next);
        }
        String query = CatalogRows.normalize(search.getText().toString());
        for (RecipeCard recipe : recipeCards) {
            if (recipe.search().contains(query)) {
                rows.add(recipe.row());
                actions.add(recipe.inspect());
            }
        }
        if (rows.isEmpty()) info(query.isEmpty() ? "No supported recipes" : "No matches",
                query.isEmpty() ? "This machine has no recipes at its current voltage." : "Try a different name or category.");
    }

    private void fluids(Machine machine) {
        if (SteamSupply.accepts(machine)) {
            action("Steam pipe", SteamSupply.status(machine),
                    machine.getSteamSourceId().isEmpty() ? "Connect" : "Change", Tone.NORMAL,
                    () -> chooseSteamSource(machine));
        }
        boolean automatic = machine.isFluidLogisticsEnabled();
        action("Automatic fluid supply", "Supplies repeat recipes and fuel from other switched-on machines. Collects natural inputs on demand.",
                automatic ? "On" : "Off", automatic ? Tone.READY : Tone.NORMAL,
                () -> command(() -> PlayerActions.setFluidLogistics(machine, !automatic)));
        var tank = machine.getFluidTank();
        long stored = tank.snapshot().values().stream().mapToLong(Long::longValue).sum();
        add("Tank", "%,d / %,d mB stored · %,d mB free".formatted(stored, tank.capacity(), tank.availableCapacity()),
                "", Tone.NORMAL, GameDashboard.percent(stored, tank.capacity()), null);
        tank.snapshot().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            Fluid fluid = FluidRegistry.get(entry.getKey());
            if (fluid == null) return;
            long available = tank.available(fluid);
            action(fluid.displayName(), "%,d mB stored · %,d mB transferable".formatted(entry.getValue(), available),
                    available > 0 ? "Transfer" : "Reserved", Tone.NORMAL,
                    available > 0 ? () -> chooseDestination(machine, fluid) : null);
        });
        action("Receive from another tank", "Choose a source and fluid", "", Tone.NORMAL,
                tank.availableCapacity() > 0 ? () -> chooseSource(machine) : null);
        for (Fluid fluid : List.of(Fluids.WATER, Fluids.AIR, Fluids.CRUDE_OIL)) {
            long amount = fluid == Fluids.AIR ? 10_000 : 1_000;
            action("Collect " + fluid.displayName(), "%,d mB per tap".formatted(amount), "", Tone.NORMAL,
                    tank.availableCapacity() > 0 ? () -> command(() -> PlayerActions.collectFluid(machine, fluid, amount)) : null);
        }
    }

    private void chooseSteamSource(Machine machine) {
        var sources = SteamSupply.sources();
        var options = new ArrayList<String>();
        options.add("Disconnect");
        sources.forEach(source -> options.add(source.displayName()));
        activity.showDialog(new AlertDialog.Builder(activity).setTitle("Steam supply")
                .setItems(options.toArray(String[]::new), (dialog, index) ->
                        command(() -> PlayerActions.connectSteam(machine, index == 0 ? null : sources.get(index - 1))))
                .setNegativeButton("Cancel", null).create());
    }

    private void structure(Machine machine) {
        var assembly = machine.getAssembly();
        var definition = assembly.getDefinition();
        var parts = assembly.getParts();
        if (machine.isFormed()) info("Structure formed", "Required parts and abilities are installed.");
        else info("Formation checklist", String.join("\n", assembly.getLastResult().diagnostics()));
        action("Configure standard assembly", "Restore the standard casing and part layout. Installed coils are kept.",
                "", Tone.NORMAL, () -> {
                    activity.showDialog(new AlertDialog.Builder(activity).setTitle("Configure standard assembly")
                            .setMessage("Replace the current layout with this machine's standard parts?")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Configure", (dialog, button) ->
                                    command(() -> PlayerActions.configureStandardAssembly(machine))).create());
                });
        action("Validate structure", "Check the installed parts and update the formation checklist.", "", Tone.NORMAL,
                () -> machineAction(machine, MachineAction.VALIDATE_ASSEMBLY, "", 0, machine::validateAssembly));
        if (definition.requiredCasing() != null) {
            String casing = definition.requiredCasing();
            int maximum = Math.max(definition.requiredCasingCount(), definition.maximumCount(MachinePart.CASING));
            action(casing, "%d installed · %d required".formatted(assembly.getCasingCount(), definition.requiredCasingCount()),
                    "Edit", Tone.NORMAL, () -> amount(casing, 1, maximum,
                            Math.max(assembly.getCasingCount(), definition.requiredCasingCount()),
                            count -> machineAction(machine, MachineAction.SET_CASING, casing, count,
                                    () -> machine.setCasing(casing, (int) count))));
        }
        for (MachinePart part : MachinePart.values()) {
            int max = definition.maximumCount(part);
            if (max == 0 || part == MachinePart.CASING && definition.requiredCasing() != null) continue;
            int count = parts.getOrDefault(part, 0);
            int minimum = definition.minimumCounts().getOrDefault(part, 0);
            boolean coil = part == MachinePart.HEATING_COIL;
            action(label(part), "%d installed · %d required · %d maximum".formatted(count, minimum, max),
                    coil ? "Upgrades" : "Edit", count < minimum ? Tone.WAITING : Tone.NORMAL,
                    coil ? () -> select(Section.UPGRADES)
                            : () -> amount(label(part), 0, max, count,
                                    next -> machineAction(machine, MachineAction.SET_PART_COUNT, part.name(), next,
                                            () -> machine.setPartCount(part, (int) next))));
        }
    }

    private void upgrades(Machine machine) {
        var options = MultiblockUpgrades.availableUpgrades(machine);
        for (var option : options) {
            boolean ready = option.blocker().isEmpty();
            String stock = "%d × %s · %d available".formatted(option.quantity(), option.part().displayName(),
                    option.part().getAvailableQuantity());
            action(option.description(), ready ? stock : stock + "\n" + option.blocker(),
                    ready ? "Install" : "Blocked", ready ? Tone.READY : Tone.WAITING,
                    ready ? () -> confirmInstall(option.description(), stock,
                            () -> command(() -> MultiblockUpgrades.install(machine, option))) : null);
        }
        if (machine.hasHeatingCoils()) {
            var current = machine.getHeatingCoil();
            info("Heating coils", current == null ? "No coils installed"
                    : "%s · %,d K".formatted(current.displayName(), machine.getHeatingCoilTemperature()));
            for (var coil : HeatingCoil.values()) {
                if (current != null && coil.tier() <= current.tier()) continue;
                int count = HeatingCoil.BLOCKS_PER_SET;
                String stock = "%d × %s · %d available · %,d K base".formatted(count, coil.item().displayName(),
                        coil.item().getAvailableQuantity(), coil.temperature());
                boolean ready = coil.item().getAvailableQuantity() >= count
                        && (current == null || current.item().getAvailableOutputCapacity() >= count);
                action(coil.displayName(), stock + (current == null ? "" : "\nInstalled coils are returned to inventory"),
                        ready ? "Install" : "Blocked", ready ? Tone.READY : Tone.WAITING,
                        ready ? () -> confirmInstall(coil.displayName(), stock,
                                () -> machineAction(machine, MachineAction.UPGRADE_COIL, coil.name(), 0,
                                        () -> HeatingCoilService.upgrade(machine, coil))) : null);
            }
        } else if (options.isEmpty()) {
            info("No further upgrades", "This multiblock has reached its available upgrade limits.");
        }
    }

    private void rename(Machine machine) {
        var field = dashboard.searchField("Machine name");
        field.setText(machine.getCustomName());
        activity.showDialog(new AlertDialog.Builder(activity).setTitle("Rename machine").setView(field)
                .setNegativeButton("Cancel", null).setPositiveButton("Save", (dialog, button) -> {
                    String name = field.getText().toString().strip();
                    machineAction(machine, MachineAction.RENAME, name, 0, () -> machine.setCustomName(name));
                }).create());
    }

    private void confirmInstall(String title, String cost, Runnable install) {
        activity.showDialog(new AlertDialog.Builder(activity).setTitle(title).setMessage(cost)
                .setNegativeButton("Cancel", null).setPositiveButton("Install", (dialog, button) -> install.run()).create());
    }

    private void chooseDestination(Machine source, Fluid fluid) {
        var destinations = MachineRegistry.allInstances().stream().filter(machine -> machine != source)
                .filter(machine -> machine.getFluidTank().availableCapacity() > 0)
                .sorted(Comparator.comparing(Machine::displayName))
                .collect(de.stevee.greggame.shared.util.StreamLists.toReadOnlyList());
        var dialog = new AlertDialog.Builder(activity).setTitle("Transfer " + fluid.displayName())
                .setNegativeButton("Cancel", null);
        if (destinations.isEmpty()) dialog.setMessage("No other machine tank has free space.");
        else dialog.setItems(destinations.stream().map(machine -> "%s · %,d mB free".formatted(
                        machine.displayName(), machine.getFluidTank().availableCapacity())).toArray(String[]::new),
                (window, index) -> transfer(source, destinations.get(index), fluid));
        activity.showDialog(dialog.create());
    }

    private void chooseSource(Machine destination) {
        record Supply(Machine machine, Fluid fluid, long available) {}
        var supplies = new ArrayList<Supply>();
        for (Machine machine : MachineRegistry.allInstances()) {
            if (machine == destination) continue;
            for (String id : machine.getFluidTank().snapshot().keySet()) {
                Fluid fluid = FluidRegistry.get(id);
                if (fluid == null) continue;
                long available = machine.getFluidTank().available(fluid);
                if (available > 0) supplies.add(new Supply(machine, fluid, available));
            }
        }
        supplies.sort(Comparator.comparing((Supply supply) -> supply.fluid().displayName())
                .thenComparing(supply -> supply.machine().displayName()));
        var dialog = new AlertDialog.Builder(activity).setTitle("Receive fluid").setNegativeButton("Cancel", null);
        if (supplies.isEmpty()) dialog.setMessage("No other machine has fluid available to transfer.");
        else dialog.setItems(supplies.stream().map(supply -> "%s · %,d mB from %s".formatted(
                        supply.fluid().displayName(), supply.available(), supply.machine().displayName())).toArray(String[]::new),
                (window, index) -> {
                    Supply supply = supplies.get(index);
                    transfer(supply.machine(), destination, supply.fluid());
                });
        activity.showDialog(dialog.create());
    }

    private void transfer(Machine source, Machine destination, Fluid fluid) {
        long limit = Math.min(MAX_FLUID_TRANSFER, Math.min(source.getFluidTank().available(fluid),
                destination.getFluidTank().availableCapacity()));
        if (limit < 1) {
            activity.message("The source has no available fluid or the destination is full.");
            return;
        }
        amount("Transfer " + fluid.displayName() + " (mB)", 1, limit, limit,
                count -> command(() -> PlayerActions.transferFluid(source, destination, fluid, count)));
    }

    private void amount(String title, long min, long max, long initial, LongConsumer apply) {
        var field = dashboard.searchField("Amount");
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setText(Long.toString(Math.min(initial, max)));
        field.setSelectAllOnFocus(true);
        var dialog = new AlertDialog.Builder(activity).setTitle(title)
                .setMessage("Enter an amount from %,d to %,d".formatted(min, max)).setView(field)
                .setNegativeButton("Cancel", null).setPositiveButton("Apply", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            long value;
            try {
                value = Long.parseLong(field.getText().toString());
                if (value < min || value > max) throw new NumberFormatException();
            } catch (NumberFormatException invalid) {
                field.setError("Enter a value from " + min + " to " + max);
                return;
            }
            apply.accept(value);
            dialog.dismiss();
        }));
        activity.showDialog(dialog);
    }

    private void machineAction(Machine machine, MachineAction action, String argument, long amount, Runnable local) {
        command(() -> {
            if (!multiplayer.requestMachineAction(machine, action, argument, "", amount)) local.run();
        });
    }

    private void command(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException error) {
            activity.message(error.getMessage());
        }
        activity.refresh();
    }

    static String description(Machine machine) {
        String role = label(machine.getRole());
        return machine.isMultiblock() ? machine.getEffectiveVoltageTier() + " · Multiblock " + role.toLowerCase(Locale.ROOT)
                : machine.getEffectiveVoltageTier() + " · " + role;
    }

    static MachineStatus status(Machine machine, int jobs) {
        if (!machine.isFormed()) return new MachineStatus("Incomplete", Tone.BLOCKED);
        if (machine.isProductionPaused()) return new MachineStatus("Paused", Tone.WAITING);
        if (jobs > 0) return new MachineStatus(jobs == 1 ? "1 active job" : jobs + " active jobs", Tone.READY);
        return new MachineStatus(machine.getRole() == MachineRole.PRODUCTION ? "Idle" : "Installed", Tone.NORMAL);
    }

    private List<Job> currentJobs(Machine machine) {
        var jobs = new ArrayList<Job>();
        if (multiplayer.isClient()) {
            for (var process : multiplayer.getRemoteProcesses()) {
                if (!machineId.equals(process.machineId()) || terminal(process.state())) continue;
                jobs.add(new Job(process.recipeName(), process.diagnostic(), process.state(),
                        GameDashboard.percent(process.elapsedTicks(), process.durationTicks()),
                        process.isPendingConfirmation() ? null : () -> multiplayer.requestCancelProcess(process.id())));
            }
        } else {
            for (var process : ProcessManager.getInstance().getActive()) {
                if (!machine.id().equals(process.getMachine().id())) continue;
                jobs.add(new Job(process.getRecipeName(), process.getDiagnostic(), process.getState(),
                        process.getProgressPercent(), () -> ProcessManager.getInstance().cancel(process)));
            }
        }
        return jobs;
    }

    static boolean terminal(ProcessState state) {
        return state.isTerminal();
    }

    private static String label(Enum<?> value) {
        String name = value.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private void info(String title, String detail) {
        action(title, detail, "", Tone.NORMAL, null);
    }

    private void action(String title, String detail, String badge, Tone tone, Runnable action) {
        add(title, detail, badge, tone, -1, action);
    }

    private void add(String title, String detail, String badge, Tone tone, int progress, Runnable action) {
        rows.add(new Row(title, detail, badge, tone, progress, null, action != null));
        actions.add(action);
    }

    record MachineStatus(String label, Tone tone) {}
    private record Job(String name, String diagnostic, ProcessState state, int progress, Runnable cancel) {}
    private record RecipeCard(String search, Row row, Runnable inspect) {}
}
