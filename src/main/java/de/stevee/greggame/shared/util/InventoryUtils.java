package de.stevee.greggame.shared.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

public final class InventoryUtils {
    private InventoryUtils() { }

    public static List<String> getMatches(List<?> items, String query) {
        String search = query == null ? "" : query;
        StringBuilder regex = new StringBuilder();
        for (char character : search.toCharArray()) {
            regex.append(Pattern.quote(Character.toString(character))).append(".*");
        }
        Pattern pattern = Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        ArrayList<String> matches = new ArrayList<>();
        for (Object item : items) {
            String label = item.toString();
            if (label.equalsIgnoreCase(search)) {
                return List.of(label);
            }
            if (pattern.matcher(label).find()) matches.add(label);
        }
        matches.sort(Comparator.comparingInt(String::length).thenComparing(String.CASE_INSENSITIVE_ORDER));
        return matches;
    }
}
