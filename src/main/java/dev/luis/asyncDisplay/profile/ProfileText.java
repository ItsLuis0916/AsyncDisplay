package dev.luis.asyncDisplay.profile;

import dev.luis.asyncDisplay.util.TextFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ProfileText {

    private static final Pattern TOKEN = Pattern.compile("%[^%\\s]+%");
    private static final String NAME = "{name}";

    private ProfileText() {
    }

    public static String line(String raw, String name, UnaryOperator<String> resolver, String empty) {
        Matcher token = TOKEN.matcher(raw.replace(NAME, name));
        StringBuilder out = new StringBuilder();
        while (token.find()) {
            String value;
            try {
                value = resolver.apply(token.group());
            } catch (RuntimeException exception) {
                value = null;
            }
            boolean missing = value == null || value.isBlank() || value.equals(token.group())
                    || value.equalsIgnoreCase("null");
            token.appendReplacement(out, Matcher.quoteReplacement(missing ? empty : TextFormat.placed(raw, value)));
        }
        token.appendTail(out);
        String line = out.toString();
        return raw.indexOf('<') < 0 ? TextFormat.placed(line, line) : line;
    }

    public static List<String> lines(List<String> raw, String name, UnaryOperator<String> resolver, String empty) {
        List<String> out = new ArrayList<>(raw.size());
        for (String line : raw) out.add(line(line, name, resolver, empty));
        return out;
    }

    public static boolean usable(String name, List<String> unusable) {
        if (name == null) return false;
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.indexOf('%') >= 0 || !trimmed.matches("[A-Za-z0-9_.]{1,16}")) return false;
        String lower = trimmed.toLowerCase(Locale.ROOT);
        return unusable.stream().noneMatch(entry -> entry.equalsIgnoreCase(lower));
    }
}
