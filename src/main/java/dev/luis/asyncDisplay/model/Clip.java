package dev.luis.asyncDisplay.model;

import org.joml.Matrix4f;

import java.util.List;
import java.util.NavigableMap;

public record Clip(String key, String name, int length, NavigableMap<Integer, Step> steps) {

    public record Change(String tag, Matrix4f matrix, Integer duration, Integer delay) {
    }

    public record Sound(String key, float volume, float pitch) {
    }

    public record Step(List<Change> changes, List<Sound> sounds) {
    }
}
