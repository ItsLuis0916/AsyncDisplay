package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.util.TextFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class Tooltips {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z]+)}");

    private Tooltips() {
    }

    public static List<String> lines(List<String> template, Map<String, String> values) {
        List<String> lines = new ArrayList<>(template.size());
        for (String raw : template) {
            Matcher matcher = PLACEHOLDER.matcher(raw);
            StringBuilder line = new StringBuilder();
            boolean complete = true;
            while (matcher.find()) {
                String value = values.get(matcher.group(1));
                complete &= value != null && !value.isEmpty();
                matcher.appendReplacement(line, Matcher.quoteReplacement(complete ? StateLine.escape(value) : ""));
            }
            if (complete) lines.add(matcher.appendTail(line).toString());
        }
        return lines;
    }

    public static String grouped(List<?> groups, Function<String, String> part) {
        return groups.stream()
                .map(group -> ((List<?>) group).stream().map(key -> part.apply(String.valueOf(key)))
                        .filter(Objects::nonNull).collect(Collectors.joining(" \u00b7 ")))
                .filter(line -> !line.isEmpty())
                .collect(Collectors.joining("\n"));
    }

    public static Component build(List<String> template, Map<String, String> values) {
        List<String> lines = lines(template, values);
        return lines.isEmpty() ? null
                : Component.join(JoinConfiguration.newlines(), lines.stream().map(TextFormat::parse).toList());
    }
}
