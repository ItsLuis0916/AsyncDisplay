package dev.luis.asyncDisplay.store;

import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.DisplayObject;
import org.bukkit.configuration.InvalidConfigurationException;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class ObjectStore {

    public enum Result {
        OK,
        CONFLICT,
        INVALID,
        MISSING,
        REJECTED,
        FAILED
    }

    public record Change(String name, boolean broken) {
    }

    public enum Kind {
        CHANGE,
        CREATE,
        DELETE,
        IMPORT,
        GROUP
    }

    public record Undone(String name, Result result, Kind kind, List<String> removed, List<String> kept,
                         List<String> changed) {
    }

    private record Seen(String content, long modified, long size) {
    }

    private static final String SUFFIX = ".yml";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS", Locale.ROOT);

    private final Path objectsDir;
    private final Path trashDir;
    private final Path backupDir;
    private final Path historyFile;
    private final String brokenHistory;
    private final UndoStack undo;
    private final Map<String, DisplayObject> objects = new ConcurrentHashMap<>();
    private final Map<String, Seen> seen = new ConcurrentHashMap<>();
    private final Set<String> broken = ConcurrentHashMap.newKeySet();
    private final Set<String> temporary = ConcurrentHashMap.newKeySet();
    private volatile BiConsumer<DisplayObject, DisplayObject> listener = (before, after) -> {
    };
    private volatile Consumer<String> created = name -> {
    };

    public ObjectStore(Path root, int undoLimit) throws IOException {
        this.objectsDir = root.resolve("objects");
        this.trashDir = root.resolve("trash");
        this.backupDir = root.resolve("backups");
        this.historyFile = root.resolve("history.yml");
        this.undo = new UndoStack(undoLimit);
        Files.createDirectories(objectsDir);
        this.brokenHistory = loadHistory();
    }

    public void undoLimit(int limit) {
        undo.limit(limit);
    }

    public String brokenHistory() {
        return brokenHistory;
    }

    private String loadHistory() throws IOException {
        if (!Files.exists(historyFile)) return null;
        try {
            if (undo.load(Files.readString(historyFile, StandardCharsets.UTF_8))) return null;
        } catch (CharacterCodingException ignored) {
        }
        String kept = "history-broken-" + System.currentTimeMillis() + ".yml";
        Files.move(historyFile, historyFile.resolveSibling(kept));
        return kept;
    }

    public DisplayObject get(String name) {
        return name == null ? null : objects.get(name.toLowerCase(Locale.ROOT));
    }

    public Collection<DisplayObject> all() {
        return objects.values();
    }

    public boolean broken(String name) {
        return broken.contains(name);
    }

    public boolean temporary(String name) {
        return name != null && temporary.contains(name);
    }

    public void listen(BiConsumer<DisplayObject, DisplayObject> listener) {
        this.listener = listener == null ? (before, after) -> {
        } : listener;
    }

    public synchronized Result putTemporary(String name, String content) {
        if (!DisplayObject.validName(name)) return Result.INVALID;
        if (!temporary.contains(name) && (objects.containsKey(name) || seen.containsKey(name)
                || broken.contains(name) || Files.exists(objectsDir.resolve(name + SUFFIX)))) return Result.CONFLICT;
        DisplayObject parsed;
        try {
            parsed = DisplayObject.parse(name, OldKeys.migrate(content));
        } catch (InvalidConfigurationException exception) {
            return Result.INVALID;
        }
        temporary.add(name);
        changed(objects.put(name, parsed), parsed);
        return Result.OK;
    }

    public synchronized Result removeTemporary(String name) {
        if (name == null || !temporary.remove(name)) return Result.MISSING;
        changed(objects.remove(name), null);
        return Result.OK;
    }

    private void changed(DisplayObject before, DisplayObject after) {
        if (before == null && after == null) return;
        try {
            listener.accept(before, after);
        } catch (RuntimeException ignored) {
        }
    }

    public void onCreate(Consumer<String> hook) {
        created = hook == null ? name -> {
        } : hook;
    }

    public synchronized int undoSize() {
        return undo.size();
    }

    public synchronized int undoSize(String source) {
        return undo.size(source);
    }

    public synchronized List<Change> scan() throws IOException {
        List<Change> changes = new ArrayList<>();
        Set<String> present = new HashSet<>();
        Path backup = null;

        try (DirectoryStream<Path> files = Files.newDirectoryStream(objectsDir, "*" + SUFFIX)) {
            for (Path file : files) {
                String fileName = file.getFileName().toString();
                String name = fileName.substring(0, fileName.length() - SUFFIX.length());
                if (!DisplayObject.validName(name) || temporary.contains(name)) continue;
                present.add(name);
                try {
                    BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
                    long modified = attributes.lastModifiedTime().toMillis();
                    long size = attributes.size();
                    Seen known = seen.get(name);
                    if (known != null && known.modified() == modified && known.size() == size) continue;

                    String content;
                    try {
                        content = Files.readString(file, StandardCharsets.UTF_8);
                    } catch (CharacterCodingException exception) {
                        String lossy = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                        if (known == null || !lossy.equals(known.content())) changes.add(new Change(name, true));
                        seen.put(name, new Seen(lossy, modified, size));
                        broken.add(name);
                        continue;
                    }
                    String migrated = OldKeys.migrate(content);
                    if (!migrated.equals(content)) {
                        try {
                            if (backup == null) backup = backupDir.resolve("migrate-" + LocalDateTime.now().format(STAMP));
                            Files.createDirectories(backup);
                            Files.writeString(backup.resolve(name + SUFFIX), content, StandardCharsets.UTF_8);
                            write(file, migrated);
                            content = migrated;
                            modified = Files.getLastModifiedTime(file).toMillis();
                            size = Files.size(file);
                        } catch (IOException ignored) {
                        }
                    }
                    seen.put(name, new Seen(content, modified, size));
                    if (known != null && known.content().equals(content)) continue;

                    try {
                        DisplayObject parsed = DisplayObject.parse(name, OldKeys.migrate(content));
                        changed(objects.put(name, parsed), parsed);
                        broken.remove(name);
                        changes.add(new Change(name, false));
                    } catch (InvalidConfigurationException exception) {
                        broken.add(name);
                        changes.add(new Change(name, true));
                    }
                } catch (IOException exception) {
                    changes.add(new Change(name, true));
                }
            }
        }

        for (String name : new ArrayList<>(seen.keySet())) {
            if (present.contains(name)) continue;
            seen.remove(name);
            broken.remove(name);
            DisplayObject gone = objects.remove(name);
            if (gone == null) continue;
            changed(gone, null);
            changes.add(new Change(name, false));
        }

        return changes;
    }

    public synchronized Result put(String name, String content) {
        return put(UndoStack.API, name, content);
    }

    public synchronized Result put(String source, String name, String content) {
        if (!DisplayObject.validName(name)) return Result.INVALID;
        String before = knownContent(name);
        Result result = apply(name, content);
        if (result == Result.OK && before == null && content != null) created.accept(name);
        if (result == Result.OK && !Objects.equals(before, content)) {
            undo.push(new UndoStack.Entry(name, before, content).by(source));
            saveHistory();
        }
        return result;
    }

    public synchronized Result putAll(Map<String, String> contents) {
        return putAll(UndoStack.API, contents);
    }

    public synchronized Result putAll(String source, Map<String, String> contents) {
        List<UndoStack.Entry> done = new ArrayList<>();
        Result result = Result.OK;
        for (Map.Entry<String, String> entry : contents.entrySet()) {
            String name = entry.getKey();
            if (!DisplayObject.validName(name)) {
                result = Result.INVALID;
                break;
            }
            String before = knownContent(name);
            if (Objects.equals(before, entry.getValue())) continue;
            result = apply(name, entry.getValue());
            if (result != Result.OK) break;
            if (before == null && entry.getValue() != null) created.accept(name);
            done.add(new UndoStack.Entry(name, before, entry.getValue()));
        }
        if (!done.isEmpty()) {
            undo.push(UndoStack.Entry.group(source, done));
            saveHistory();
        }
        return result;
    }

    public synchronized Result delete(String name) {
        return delete(UndoStack.API, name);
    }

    public synchronized Map<String, String> freed(String gone) {
        Map<String, String> freed = Attach.freed(objects.values(), Set.of(gone), this::get);
        freed.keySet().removeIf(name -> broken.contains(name) || temporary.contains(name));
        return freed;
    }

    public synchronized Result delete(String source, String name) {
        String before = knownContent(name);
        if (before == null) return Result.MISSING;
        Map<String, String> freed = freed(name);
        if (!freed.isEmpty()) {
            Map<String, String> contents = new LinkedHashMap<>();
            contents.put(name, null);
            contents.putAll(freed);
            return putAll(source, contents);
        }
        Result result = apply(name, null);
        if (result == Result.OK) {
            undo.push(new UndoStack.Entry(name, before, null).by(source));
            saveHistory();
        }
        return result;
    }

    public synchronized Undone undo() {
        return undone(undo.pop());
    }

    public synchronized Undone undo(String source) {
        while (true) {
            UndoStack.Entry entry = undo.pop(source);
            if (entry == null) return null;
            Undone done = undone(entry);
            if (!hollow(done)) return done;
        }
    }

    private static boolean hollow(Undone done) {
        return (done.kind() == Kind.GROUP || done.kind() == Kind.IMPORT) && done.removed().isEmpty()
                && done.kept().isEmpty();
    }

    private Undone undone(UndoStack.Entry entry) {
        if (entry == null) return null;
        Undone result = entry.group().isEmpty()
                ? step(entry, entry.after(), entry.before(), () -> undo.undone(entry), () -> undo.redone(entry))
                : group(entry, true);
        saveHistory();
        return result;
    }

    public synchronized Undone redo() {
        return redone(undo.popRedo());
    }

    public synchronized Undone redo(String source) {
        while (true) {
            UndoStack.Entry entry = undo.popRedo(source);
            if (entry == null) return null;
            Undone done = redone(entry);
            if (!hollow(done)) return done;
        }
    }

    private Undone redone(UndoStack.Entry entry) {
        if (entry == null) return null;
        Undone result = entry.group().isEmpty()
                ? step(entry, entry.before(), entry.after(), () -> undo.redone(entry), () -> undo.undone(entry))
                : group(entry, false);
        saveHistory();
        return result;
    }

    private Undone step(UndoStack.Entry entry, String expected, String target, Runnable done, Runnable retry) {
        Kind kind = entry.before() == null ? Kind.CREATE : entry.after() == null ? Kind.DELETE : Kind.CHANGE;
        Result result = settle(entry.name(), expected, target);
        if (result == Result.OK) done.run();
        else if (retryable(entry.name(), result)) retry.run();
        return new Undone(entry.name(), result, kind, List.of(), List.of(),
                Versions.parts(Versions.changed(entry.before(), entry.after())));
    }

    private boolean retryable(String name, Result result) {
        return result == Result.FAILED || broken.contains(name);
    }

    private Result settle(String name, String expected, String target) {
        String now = knownContent(name);
        if (Objects.equals(now, expected)) return apply(name, target);
        String merged = Versions.patch(now, expected, target);
        return merged == null ? Result.CONFLICT : apply(name, merged);
    }

    private Undone group(UndoStack.Entry entry, boolean back) {
        List<UndoStack.Entry> changes = entry.group();
        List<String> moved = new ArrayList<>();
        List<String> kept = new ArrayList<>();
        List<UndoStack.Entry> done = new ArrayList<>();
        List<UndoStack.Entry> left = new ArrayList<>();
        for (UndoStack.Entry change : changes) {
            String expected = back ? change.after() : change.before();
            String target = back ? change.before() : change.after();
            String now = knownContent(change.name());
            if (now == null && target == null) continue;
            Result result = settle(change.name(), expected, target);
            if (result == Result.OK) {
                moved.add(change.name());
                done.add(change);
            } else {
                kept.add(change.name());
                if (retryable(change.name(), result)) left.add(change);
            }
        }
        if (!done.isEmpty()) {
            if (back) undo.undone(UndoStack.Entry.group(entry.source(), done));
            else undo.redone(UndoStack.Entry.group(entry.source(), done));
        }
        if (!left.isEmpty()) {
            UndoStack.Entry rest = new UndoStack.Entry(null, null, null, List.copyOf(left), entry.at(), entry.source());
            if (back) undo.redone(rest);
            else undo.undone(rest);
        }
        Kind kind = changes.stream().allMatch(change -> change.before() == null) ? Kind.IMPORT : Kind.GROUP;
        return new Undone("", Result.OK, kind, moved, kept, List.of());
    }

    public synchronized List<UndoStack.Entry> history() {
        return undo.history();
    }

    public synchronized String content(String name) {
        return knownContent(name);
    }

    private String knownContent(String name) {
        Seen known = seen.get(name);
        return known == null ? null : known.content();
    }

    private Result apply(String name, String raw) {
        String content = OldKeys.migrate(raw);
        Path file = objectsDir.resolve(name + SUFFIX);
        DisplayObject parsed = null;
        if (content != null) {
            try {
                parsed = DisplayObject.parse(name, content);
            } catch (InvalidConfigurationException exception) {
                return Result.INVALID;
            }
        }
        if (broken.contains(name) || temporary.contains(name)) return Result.CONFLICT;
        try {
            String disk = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
            if (!Objects.equals(disk, knownContent(name))) return Result.CONFLICT;

            if (content == null) {
                if (disk != null) {
                    Path target = trashDir.resolve(LocalDateTime.now().format(STAMP));
                    Files.createDirectories(target);
                    Files.move(file, target.resolve(name + SUFFIX), StandardCopyOption.REPLACE_EXISTING);
                }
                seen.remove(name);
                changed(objects.remove(name), null);
                return Result.OK;
            }

            write(file, content);
            seen.put(name, new Seen(content, Files.getLastModifiedTime(file).toMillis(), Files.size(file)));
            changed(objects.put(name, parsed), parsed);
            return Result.OK;
        } catch (IOException exception) {
            return Result.FAILED;
        }
    }

    private void saveHistory() {
        try {
            write(historyFile, undo.serialize());
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    private static void write(Path file, String content) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
