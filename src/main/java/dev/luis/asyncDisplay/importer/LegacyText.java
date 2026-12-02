package dev.luis.asyncDisplay.importer;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class LegacyText {

    private static final Pattern CODE =
            Pattern.compile("&(#[0-9a-fA-F]{6}|[xX](?:&[0-9a-fA-F]){6}|[0-9a-fk-orA-FK-OR])");
    private static final Pattern TAG = Pattern.compile("<[#!/]?[a-zA-Z0-9_]+[^<>]*>");
    private static final String COLORS = "0123456789abcdef";
    private static final String[] NAMES = {"black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple",
            "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"};
    private static final String DECORATIONS = "klmno";
    private static final String[] DECORATION_NAMES = {"obfuscated", "bold", "strikethrough", "underlined", "italic"};

    private LegacyText() {
    }

    static String convert(String raw) {
        String text = raw.replace('§', '&');
        if (!TAG.matcher(text).find() || !CODE.matcher(text).find()) return text;
        Matcher matcher = CODE.matcher(text);
        StringBuilder result = new StringBuilder();
        Set<String> active = new LinkedHashSet<>();
        while (matcher.find()) {
            matcher.appendReplacement(result, Matcher.quoteReplacement(tag(matcher.group(1), active)));
        }
        return matcher.appendTail(result).toString();
    }

    private static String tag(String code, Set<String> active) {
        if (code.charAt(0) == '#') return color("<" + code + ">", active);
        char first = Character.toLowerCase(code.charAt(0));
        if (first == 'x') return color("<#" + code.substring(1).replace("&", "") + ">", active);
        int color = COLORS.indexOf(first);
        if (color >= 0) return color("<" + NAMES[color] + ">", active);
        int decoration = DECORATIONS.indexOf(first);
        if (decoration >= 0) {
            active.add(DECORATION_NAMES[decoration]);
            return "<" + DECORATION_NAMES[decoration] + ">";
        }
        active.clear();
        return "<reset>";
    }

    private static String color(String tag, Set<String> active) {
        StringBuilder result = new StringBuilder();
        for (String decoration : active) result.append("<!").append(decoration).append('>');
        active.clear();
        return result.append(tag).toString();
    }
}
