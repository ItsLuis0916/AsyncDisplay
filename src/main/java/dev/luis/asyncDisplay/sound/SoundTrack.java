package dev.luis.asyncDisplay.sound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public record SoundTrack(List<Timed> cues) {

    public record Timed(int at, SoundCue cue) {
    }

    public static final SoundTrack EMPTY = new SoundTrack(List.of());

    public static SoundTrack read(List<Map<?, ?>> raw) {
        if (raw == null || raw.isEmpty()) return EMPTY;
        List<Timed> cues = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            if (!(entry.get("at") instanceof Number at) || at.intValue() < 0) continue;
            SoundCue cue = SoundCue.of(entry);
            if (cue != null) cues.add(new Timed(at.intValue(), cue));
        }
        cues.sort(Comparator.comparingInt(Timed::at));
        return cues.isEmpty() ? EMPTY : new SoundTrack(List.copyOf(cues));
    }

    public boolean isEmpty() {
        return cues.isEmpty();
    }

    public List<SoundCue> due(long after, long upTo, int length, boolean loop) {
        if (cues.isEmpty() || upTo <= after) return List.of();
        List<SoundCue> due = new ArrayList<>(2);
        long span = Math.max(1, length);
        long from = Math.max(after, upTo - span);
        for (Timed timed : cues) {
            if (!loop) {
                if (timed.at() > after && timed.at() <= upTo) due.add(timed.cue());
                continue;
            }
            long cycle = Math.floorDiv(from, span);
            for (long base = cycle * span; base <= upTo; base += span) {
                long at = base + timed.at();
                if (at > after && at <= upTo) due.add(timed.cue());
            }
        }
        return due;
    }
}
