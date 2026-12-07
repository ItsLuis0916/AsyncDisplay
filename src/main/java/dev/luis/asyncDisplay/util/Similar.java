package dev.luis.asyncDisplay.util;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;

public final class Similar {

    private Similar() {
    }

    public static List<String> closest(String input, Collection<String> names, int count) {
        String wanted = input.toLowerCase(java.util.Locale.ROOT);
        return names.stream()
                .sorted(Comparator.comparingInt((String name) -> distance(wanted, name)).thenComparing(name -> name))
                .limit(count)
                .toList();
    }

    static int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) previous[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int swap = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + swap);
            }
            int[] keep = previous;
            previous = current;
            current = keep;
        }
        return previous[b.length()];
    }
}
