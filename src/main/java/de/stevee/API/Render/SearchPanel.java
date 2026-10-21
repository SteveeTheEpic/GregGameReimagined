package de.stevee.API.Render;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import de.stevee.API.Render.UI.Component.HoverActionListBox;

import java.util.*;
import java.util.function.BiConsumer;

import static de.stevee.Utils.InventoryUtils.getMatches;

public class SearchPanel<T> {
    private final Panel root;
    private final Panel footer = new Panel(new LinearLayout(Direction.VERTICAL));
    private final TextBox search;
    private final HoverActionListBox results;
    private Component resultsArea;
    private final List<BiConsumer<Integer, String>> listeners = new ArrayList<>();

    private ArrayList<T> all = new ArrayList<>();
    private ArrayList<String> filtered = new ArrayList<>();

    public SearchPanel(String title, List<T> labels) {
        root = new Panel(new BorderLayout());

        search = new TextBox(new TerminalSize(30, 1));
        search.setTextChangeListener((newText, changedByUser) -> applyFilter(newText));

        results = new HoverActionListBox();

        all.addAll(labels);
        all.forEach((s) -> {
            filtered.add(s.toString());
        });

        root.addComponent(search.withBorder(Borders.singleLine("Search — Tab to focus")), BorderLayout.Location.TOP);
        resultsArea = results.withBorder(Borders.singleLine(title));
        root.addComponent(resultsArea, BorderLayout.Location.CENTER);
        root.addComponent(footer, BorderLayout.Location.BOTTOM);

        recalculateResult();
    }

    public void focusSearch() {
        search.takeFocus();
    }

    public void focusResults() {
        results.takeFocus();
    }

    public void focusDefault(){
        results.takeFocus();
    }

    public boolean isSearchFocused() {
        return search.isFocused();
    }

    public Panel getRoot() {
        return root;
    }

    protected final void replaceResultsArea(Component replacement) {
        root.removeComponent(resultsArea);
        resultsArea = Objects.requireNonNull(replacement);
        root.addComponent(resultsArea, BorderLayout.Location.CENTER);
    }

    private void applyFilter(String string) {
        String selected = getSelectedLabel();
        filtered.clear();
        if (string == null || string.isBlank()) {
            filtered.addAll(all.stream().map(Object::toString).toList());
        } else {
            ArrayList<String> matches = getMatches(all, string);
            filtered.addAll(matches);
        }
        recalculateResult(selected);
    }

    public HoverActionListBox getResults() {
        return results;
    }

    public TextBox getSearchBox() { return search; }

    public void addFooterComponent(Component component) {
        footer.addComponent(component);
    }

    public void setItems(List<T> labels) {
        all.clear();
        all.addAll(labels);
        applyFilter(search.getText());
    }

    public void recalculateResult() {
        recalculateResult(getSelectedLabel());
    }

    private void recalculateResult(String selected) {
        results.clearItems();
        List<String> r = filtered.stream().toList();

        for (String l : r) {
            addResult(l);
        }
        int selectedIndex = selected == null ? -1 : filtered.indexOf(selected);
        if (selectedIndex >= 0) results.setSelectedIndex(selectedIndex);
        notifyListeners();
    }

    protected String getSelectedLabel() {
        int index = results.getSelectedIndex();
        return index >= 0 && index < filtered.size() ? filtered.get(index) : null;
    }

    protected void selectLabel(String label) {
        int index = label == null ? -1 : filtered.indexOf(label);
        if (index >= 0) results.setSelectedIndex(index);
    }

    public void addListener(BiConsumer<Integer, String> listener) {
        listeners.add(listener);
        results.addListener(index -> listener.accept(index,
                index >= 0 && index < filtered.size() ? filtered.get(index) : null));
    }

    private void notifyListeners() {
        int index = results.getSelectedIndex();
        String label = index >= 0 && index < filtered.size() ? filtered.get(index) : null;
        listeners.forEach(listener -> listener.accept(index, label));
    }

    public void addResult(String t) {
        results.addItem(t, () -> {});
    }
}
