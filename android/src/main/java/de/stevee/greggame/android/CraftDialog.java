package de.stevee.greggame.android;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import de.stevee.greggame.domain.crafting.CraftMultiplier;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.android.GameDashboard.Row;
import de.stevee.greggame.android.GameDashboard.Tone;

import java.util.LinkedHashMap;
import java.util.Map;

import static de.stevee.greggame.android.GameDashboard.showText;

final class CraftDialog {
    final AlertDialog window;
    private final Recipe recipe;
    private final Machine machine;
    private final EditText amount;
    private final TextView maximum;
    private final TextView preview;
    private final TextView inputs;
    private final TextView materials;
    private final Map<Item, GameDashboard.Tile> itemRows = new LinkedHashMap<>();
    private final Map<Fluid, GameDashboard.Tile> fluidRows = new LinkedHashMap<>();

    CraftDialog(GameActivity activity, GameDashboard dashboard, Recipe recipe, Machine machine) {
        this.recipe = recipe;
        this.machine = machine;
        var theme = dashboard.theme;
        var scroll = new ScrollView(activity);
        var body = dashboard.column();
        body.setPadding(dashboard.dp(20), dashboard.dp(8), dashboard.dp(20), dashboard.dp(8));
        scroll.addView(body);

        var label = dashboard.text("Batch amount", 15, theme.text(), "sans-serif-medium");
        body.addView(label);
        amount = dashboard.searchField("Number of crafts");
        amount.setInputType(InputType.TYPE_CLASS_NUMBER);
        amount.setId(android.view.View.generateViewId());
        label.setLabelFor(amount.getId());
        amount.setText("1");
        amount.setSelectAllOnFocus(true);
        body.addView(amount, new android.widget.LinearLayout.LayoutParams(-1, dashboard.dp(48)));
        maximum = dashboard.text("", 14, theme.accent(), "sans-serif-medium");
        maximum.setPadding(0, dashboard.dp(8), 0, 0);
        body.addView(maximum);
        preview = dashboard.text("", 14, theme.text(), "sans-serif");
        preview.setPadding(0, dashboard.dp(5), 0, dashboard.dp(10));
        body.addView(preview);
        inputs = dashboard.text("", 15, theme.text(), "sans-serif-medium");
        body.addView(inputs);
        recipe.itemInputs().keySet().forEach(item -> itemRows.put(item, ingredientTile(dashboard, body,
                () -> activity.inspectIngredient(this, item))));
        recipe.fluidInputs().keySet().forEach(fluid -> fluidRows.put(fluid, ingredientTile(dashboard, body,
                () -> activity.inspectIngredient(this, fluid))));
        materials = dashboard.text("", 14, theme.muted(), "sans-serif");
        materials.setPadding(0, dashboard.dp(12), 0, 0);
        body.addView(materials);

        window = new AlertDialog.Builder(activity).setTitle(recipe.displayName()).setView(scroll)
                .setNegativeButton("Close", null)
                .setNeutralButton("Craft max", null)
                .setPositiveButton("Craft amount", null)
                .create();
        window.setCanceledOnTouchOutside(false);
        window.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        window.setOnShowListener(ignored -> {
            window.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
                if (activity.acceptsCraftInput(this)
                        && activity.craft(recipe, machine, CraftMultiplier.MAXIMUM, true)) window.dismiss();
            });
            window.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                if (!activity.acceptsCraftInput(this)) return;
                long requested = requestedAmount();
                if (requested > 0 && activity.craft(recipe, machine, requested, false)) window.dismiss();
            });
            refresh();
        });
        amount.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { refresh(); }
            @Override public void afterTextChanged(Editable text) {}
        });
    }

    void refresh() {
        if (!window.isShowing()) return;
        Recipe.Plan maxPlan = plan(CraftMultiplier.MAXIMUM);
        long requested = requestedAmount();
        showText(maximum, "Maximum batch · ×%,d".formatted(maxPlan.parallel()));
        window.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(maxPlan.craftable());
        Recipe.Plan selected = requested <= 0 || requested > maxPlan.parallel() ? null : plan(requested);
        boolean exact = selected != null && selected.craftable() && selected.parallel() == requested;
        window.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(exact);

        String detail;
        if (!maxPlan.craftable()) detail = maxPlan.reason();
        else if (requested < 1) detail = "Enter a positive whole number of crafts.";
        else if (selected == null) detail = maxPlan.limitingCondition().isBlank()
                ? "The requested amount exceeds the current maximum." : maxPlan.limitingCondition();
        else if (!selected.craftable()) detail = selected.reason();
        else if (!exact) detail = selected.limitingCondition();
        else {
            detail = "%s · %,d EU · %,d ticks".formatted(
                    selected.machine().displayName(), selected.totalEnergy(), selected.durationTicks());
            if (selected.requiredAmperage() > 0) {
                detail += " · %,d A at %s".formatted(selected.requiredAmperage(), selected.operatingVoltage());
            }
            if (selected.overclockLevels() > 0) detail += " · " + selected.overclockLevels() + " overclocks";
            if (selected.subTickParallelBonus() > 0) {
                detail += " · sub-tick capacity +%,d".formatted(selected.subTickParallelBonus());
            }
        }
        showText(preview, detail);
        showText(inputs, exact ? "Inputs for ×%,d".formatted(requested) : "Inputs per craft");
        var requiredItems = exact ? selected.inputs() : recipe.itemInputs();
        itemRows.forEach((item, row) -> showIngredient(row, item.displayName(),
                requiredItems.get(item), CatalogRows.quantity(item.getQuantity()), ""));
        if (!fluidRows.isEmpty()) {
            var requiredFluids = exact ? selected.fluidInputs() : recipe.fluidInputs();
            Machine tankMachine = machine != null ? machine
                    : exact ? selected.machine()
                    : maxPlan.machine() != null ? maxPlan.machine() : recipe.getPlanningMachine();
            fluidRows.forEach((fluid, row) -> showIngredient(row, fluid.displayName(),
                    requiredFluids.get(fluid), "%,d mB".formatted(tankMachine.getFluidTank().quantity(fluid)), " mB"));
        }
        var quantities = new StringBuilder(exact ? "Outputs for ×%,d".formatted(requested) : "Outputs per craft");
        append(quantities, exact ? selected.outputs() : recipe.itemOutputs(),
                exact ? selected.fluidOutputs() : recipe.fluidOutputs());
        showText(materials, quantities.toString());
    }

    Recipe recipe() { return recipe; }

    private static GameDashboard.Tile ingredientTile(GameDashboard dashboard, LinearLayout body, Runnable open) {
        var row = dashboard.new Tile();
        row.setForeground(dashboard.selectionRipple(12));
        row.setOnClickListener(view -> open.run());
        var params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dashboard.dp(5);
        body.addView(row, params);
        return row;
    }

    private static void showIngredient(GameDashboard.Tile row, String name, Number required, String owned, String unit) {
        row.setVisibility(required == null ? View.GONE : View.VISIBLE);
        if (required != null) {
            row.bind(new Row(name, "Requires %,d%s".formatted(required.longValue(), unit),
                    owned, Tone.NORMAL, -1, null, true), null, false);
        }
    }

    private Recipe.Plan plan(long limit) {
        return machine == null ? recipe.getPlan(limit) : recipe.getPlan(machine, limit);
    }

    private long requestedAmount() {
        try {
            return Long.parseLong(amount.getText().toString());
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }

    private static void append(StringBuilder target, Map<Item, Integer> items, Map<Fluid, Long> fluids) {
        items.forEach((item, count) -> target.append("\n%,d × %s".formatted(count, item.displayName())));
        fluids.forEach((fluid, count) -> target.append("\n%,d mB %s".formatted(count, fluid.displayName())));
    }
}
