package dev.luis.asyncDisplay.life;

import com.github.retrooper.packetevents.util.Vector3f;
import dev.luis.asyncDisplay.animation.Direction;
import dev.luis.asyncDisplay.animation.Fold;
import dev.luis.asyncDisplay.animation.TransitionType;

public record Turn(TransitionType type, int sign, boolean exit, float factor, double distance) {

    private static final double QUARTER = Math.PI / 2.0D;

    public static TransitionType played(TransitionType type) {
        return type.folds() ? type : TransitionType.FLIP;
    }

    public Direction direction() {
        boolean next = sign >= 0;
        return switch (type) {
            case ROLL -> next ? Direction.UP : Direction.DOWN;
            case CUBE -> next ? Direction.LEFT : Direction.RIGHT;
            default -> next ? Direction.RIGHT : Direction.LEFT;
        };
    }

    public Fold.Pose pose(Vector3f rest, Vector3f size, double height, double width) {
        return pose(0, rest, size, height, width);
    }

    public Fold.Pose pose(int index, Vector3f rest, Vector3f size, double height, double width) {
        if (type == TransitionType.FLIP) {
            double angle = (exit ? -sign : sign) * (1.0D - factor) * QUARTER;
            return new Fold.Pose(rest, Fold.quaternionY(angle), size);
        }
        float bottom = rest.y;
        float top = (float) (rest.y + height);
        float middle = (bottom + top) / 2.0F;
        boolean up = direction() != Direction.DOWN;
        float out = type == TransitionType.ROLL ? (up ? top : bottom) : middle;
        float in = type == TransitionType.ROLL ? (up ? bottom : top) : middle;
        if (type.fromTop()) out = in = top;
        if (type.fromBottom()) out = in = bottom;
        Fold.Part part = new Fold.Part(index, rest, size, new Vector3f(0.0F, out, 0.0F), new Vector3f(0.0F, in, 0.0F), 0L);
        return Fold.pose(type, direction(), distance, part, exit, factor, width);
    }
}
