package dev.luis.asyncDisplay.model;

import org.joml.Quaternionf;
import org.joml.Vector3f;

public record Pose(Vector3f translation, Quaternionf left, Vector3f scale, Quaternionf right) {
}
