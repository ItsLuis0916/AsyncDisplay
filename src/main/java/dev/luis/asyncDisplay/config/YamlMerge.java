package dev.luis.asyncDisplay.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.CollectionNode;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.representer.Representer;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class YamlMerge {

    private YamlMerge() {
    }

    public static final class Broken extends IOException {
        private final int line;
        private final String problem;

        Broken(int line, String problem) {
            super("line " + line + ": " + problem);
            this.line = line;
            this.problem = problem;
        }

        public int line() {
            return line;
        }

        public String problem() {
            return problem;
        }
    }

    public static int apply(Path file, Reader defaults) throws IOException {
        return apply(file, defaults, null);
    }

    public static int apply(Path file, Reader defaults, Path shipped) throws IOException {
        if (!Files.exists(file)) return 0;
        YamlConfiguration live = new YamlConfiguration();
        try {
            live.loadFromString(Files.readString(file));
        } catch (InvalidConfigurationException | CharacterCodingException exception) {
            throw broken(exception);
        }
        String template = text(defaults);
        YamlConfiguration fresh = YamlConfiguration.loadConfiguration(new StringReader(template));
        YamlConfiguration before = shipped == null || !Files.exists(shipped) ? null : read(shipped);
        int changed = merge(live, fresh, before);
        if (changed > 0) write(file, styled(live.saveToString(), template));
        if (shipped != null) {
            String text = fresh.saveToString();
            if (!Files.exists(shipped) || !text.equals(Files.readString(shipped))) {
                Files.createDirectories(shipped.getParent());
                write(shipped, text);
            }
        }
        return changed;
    }

    public static int merge(ConfigurationSection live, ConfigurationSection defaults) {
        return merge(live, defaults, null);
    }

    public static int merge(ConfigurationSection live, ConfigurationSection defaults, ConfigurationSection before) {
        int changed = 0;
        for (String path : defaults.getKeys(true)) {
            Object value = defaults.get(path);
            if (value instanceof ConfigurationSection || blocked(live, path) || deleted(live, before, path)) continue;
            if (!live.contains(path, true)) {
                live.set(path, value);
                changed++;
            } else if (untouched(live, before, path) && !Objects.equals(live.get(path), value)) {
                live.set(path, value);
                changed++;
            }
        }
        if (before == null) return changed;
        for (String path : before.getKeys(true)) {
            if (before.get(path) instanceof ConfigurationSection || defaults.contains(path, true)) continue;
            if (untouched(live, before, path) && live.contains(path, true)) {
                live.set(path, null);
                changed++;
            }
        }
        return changed;
    }

    private static boolean deleted(ConfigurationSection live, ConfigurationSection before, String path) {
        if (before == null) return false;
        for (int dot = path.indexOf('.'); ; dot = path.indexOf('.', dot + 1)) {
            String part = dot < 0 ? path : path.substring(0, dot);
            if (before.contains(part, true) && !live.contains(part, true)) return true;
            if (dot < 0) return false;
        }
    }

    private static boolean untouched(ConfigurationSection live, ConfigurationSection before, String path) {
        return before != null && before.contains(path, true) && !(before.get(path) instanceof ConfigurationSection)
                && Objects.equals(live.get(path), before.get(path));
    }

    static String styled(String text, String template) {
        LoaderOptions loader = new LoaderOptions();
        loader.setProcessComments(true);
        DumperOptions dumper = new DumperOptions();
        dumper.setProcessComments(true);
        dumper.setIndent(2);
        dumper.setSplitLines(false);
        dumper.setWidth(Integer.MAX_VALUE);
        dumper.setAllowUnicode(true);
        dumper.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        Yaml yaml = new Yaml(new SafeConstructor(loader), new Representer(dumper), dumper, loader);
        try {
            Node root = yaml.compose(new StringReader(text));
            if (root == null) return text;
            flow(root, yaml.compose(new StringReader(template)));
            StringWriter out = new StringWriter();
            yaml.serialize(root, out);
            YamlConfiguration check = new YamlConfiguration();
            check.loadFromString(out.toString());
            return check.saveToString().equals(text) ? out.toString() : text;
        } catch (YAMLException | InvalidConfigurationException exception) {
            return text;
        }
    }

    private static void flow(Node node, Node template) {
        if (!(node instanceof CollectionNode<?> collection) || !(template instanceof CollectionNode<?> shape)
                || node.getNodeId() != template.getNodeId()) return;
        collection.setFlowStyle(shape.getFlowStyle());
        if (node instanceof MappingNode map && template instanceof MappingNode model) {
            Map<String, Node> byKey = new HashMap<>();
            for (NodeTuple tuple : model.getValue()) {
                if (tuple.getKeyNode() instanceof ScalarNode key) byKey.put(key.getValue(), tuple.getValueNode());
            }
            for (NodeTuple tuple : map.getValue()) {
                if (tuple.getKeyNode() instanceof ScalarNode key) flow(tuple.getValueNode(), byKey.get(key.getValue()));
            }
        } else if (node instanceof SequenceNode list && template instanceof SequenceNode model && !model.getValue().isEmpty()) {
            List<Node> items = model.getValue();
            for (int i = 0; i < list.getValue().size(); i++) {
                flow(list.getValue().get(i), items.get(Math.min(i, items.size() - 1)));
            }
        }
    }

    private static Broken broken(Exception exception) {
        Throwable cause = exception.getCause();
        if (cause instanceof MarkedYAMLException marked && marked.getProblemMark() != null) {
            return new Broken(marked.getProblemMark().getLine() + 1, Objects.requireNonNullElse(marked.getProblem(), ""));
        }
        return new Broken(0, "");
    }

    private static String text(Reader reader) throws IOException {
        StringWriter out = new StringWriter();
        reader.transferTo(out);
        return out.toString();
    }

    private static YamlConfiguration read(Path file) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file));
            return yaml;
        } catch (InvalidConfigurationException | CharacterCodingException exception) {
            return null;
        }
    }

    private static void write(Path file, String content) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, content);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static boolean blocked(ConfigurationSection live, String path) {
        for (int dot = path.indexOf('.'); dot >= 0; dot = path.indexOf('.', dot + 1)) {
            String parent = path.substring(0, dot);
            if (live.contains(parent, true) && !live.isConfigurationSection(parent)) return true;
        }
        return false;
    }
}
