package dev.luis.asyncDisplay.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class Snbt {

    public record Array(char type, List<Object> values) {
    }

    private static final int MAX_DEPTH = 64;
    private static final Pattern INTEGER = Pattern.compile("[-+]?\\d+[bBsSlL]?");
    private static final Pattern DECIMAL = Pattern.compile(
            "[-+]?(\\d+\\.?\\d*|\\.\\d+)([eE][-+]?\\d+)?[fFdD]|[-+]?(\\d+\\.\\d*|\\.\\d+)([eE][-+]?\\d+)?|[-+]?\\d+[eE][-+]?\\d+");

    private final String input;
    private int at;

    private Snbt(String input) {
        this.input = input;
    }

    public static Object parse(String input) {
        Snbt reader = new Snbt(input);
        Object value = reader.value(0);
        reader.skip();
        if (reader.at < input.length()) throw reader.error();
        return value;
    }

    public static List<Object> parseSequence(String input) {
        Snbt reader = new Snbt(input);
        List<Object> values = new ArrayList<>();
        reader.skip();
        while (reader.at < input.length()) {
            values.add(reader.value(0));
            reader.skip();
            if (reader.at >= input.length()) break;
            reader.expect(',');
            reader.skip();
        }
        return values;
    }

    private Object value(int depth) {
        if (depth > MAX_DEPTH) throw error();
        skip();
        char next = peek();
        if (next == '{') return compound(depth);
        if (next == '[') return list(depth);
        if (next == '"' || next == '\'') return quoted();
        return typed(word());
    }

    private Map<String, Object> compound(int depth) {
        Map<String, Object> map = new LinkedHashMap<>();
        expect('{');
        skip();
        while (peek() != '}') {
            String key = peek() == '"' || peek() == '\'' ? quoted() : word();
            skip();
            expect(':');
            map.put(key, value(depth + 1));
            skip();
            if (peek() != ',') break;
            at++;
            skip();
        }
        expect('}');
        return map;
    }

    private Object list(int depth) {
        expect('[');
        skip();
        char type = 0;
        if (at + 1 < input.length() && input.charAt(at + 1) == ';' && "BIL".indexOf(input.charAt(at)) >= 0) {
            type = input.charAt(at);
            at += 2;
            skip();
        }
        List<Object> values = new ArrayList<>();
        while (peek() != ']') {
            values.add(value(depth + 1));
            skip();
            if (peek() != ',') break;
            at++;
            skip();
        }
        expect(']');
        return type == 0 ? values : new Array(type, values);
    }

    private String quoted() {
        char quote = input.charAt(at++);
        StringBuilder text = new StringBuilder();
        while (at < input.length()) {
            char c = input.charAt(at++);
            if (c == quote) return text.toString();
            if (c != '\\') {
                text.append(c);
                continue;
            }
            if (at >= input.length()) break;
            char escaped = input.charAt(at++);
            switch (escaped) {
                case 'n' -> text.append('\n');
                case 't' -> text.append('\t');
                case 'r' -> text.append('\r');
                case 'u' -> {
                    if (at + 4 > input.length()) throw error();
                    text.append((char) Integer.parseInt(input.substring(at, at + 4), 16));
                    at += 4;
                }
                default -> text.append(escaped);
            }
        }
        throw error();
    }

    private String word() {
        int start = at;
        while (at < input.length() && bare(input.charAt(at))) at++;
        if (start == at) throw error();
        return input.substring(start, at);
    }

    private static boolean bare(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '.' || c == '+' || c == '-';
    }

    private static Object typed(String word) {
        if (word.equals("true")) return Boolean.TRUE;
        if (word.equals("false")) return Boolean.FALSE;
        char suffix = Character.toLowerCase(word.charAt(word.length() - 1));
        try {
            if (INTEGER.matcher(word).matches()) {
                String digits = Character.isDigit(suffix) ? word : word.substring(0, word.length() - 1);
                return switch (suffix) {
                    case 'b' -> Byte.parseByte(digits);
                    case 's' -> Short.parseShort(digits);
                    case 'l' -> Long.parseLong(digits);
                    default -> (Object) Integer.parseInt(digits);
                };
            }
            if (DECIMAL.matcher(word).matches()) {
                if (suffix == 'f') return Float.parseFloat(word.substring(0, word.length() - 1));
                return Double.parseDouble(suffix == 'd' ? word.substring(0, word.length() - 1) : word);
            }
        } catch (NumberFormatException exception) {
            return word;
        }
        return word;
    }

    private void skip() {
        while (at < input.length() && Character.isWhitespace(input.charAt(at))) at++;
    }

    private char peek() {
        if (at >= input.length()) throw error();
        return input.charAt(at);
    }

    private void expect(char c) {
        if (peek() != c) throw error();
        at++;
    }

    private IllegalArgumentException error() {
        return new IllegalArgumentException("SNBT " + at);
    }

    public static String write(Object value) {
        StringBuilder out = new StringBuilder();
        write(value, out);
        return out.toString();
    }

    private static void write(Object value, StringBuilder out) {
        switch (value) {
            case Map<?, ?> map -> {
                out.append('{');
                boolean first = true;
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    if (!first) out.append(',');
                    first = false;
                    String key = String.valueOf(entry.getKey());
                    if (!key.isEmpty() && key.chars().allMatch(c -> bare((char) c))) out.append(key);
                    else quote(key, out);
                    out.append(':');
                    write(entry.getValue(), out);
                }
                out.append('}');
            }
            case Array array -> {
                out.append('[').append(array.type()).append(';');
                join(array.values(), out);
            }
            case List<?> list -> {
                out.append('[');
                join(list, out);
            }
            case String text -> quote(text, out);
            case Float number -> out.append(number.floatValue()).append('f');
            case Double number -> out.append(number.doubleValue()).append('d');
            case Long number -> out.append(number.longValue()).append('L');
            case Byte number -> out.append(number.byteValue()).append('b');
            case Short number -> out.append(number.shortValue()).append('s');
            default -> out.append(value);
        }
    }

    private static void join(List<?> values, StringBuilder out) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) out.append(',');
            write(values.get(i), out);
        }
        out.append(']');
    }

    private static void quote(String text, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') out.append("\\n");
            else if (c == '"' || c == '\\') out.append('\\').append(c);
            else out.append(c);
        }
        out.append('"');
    }
}
