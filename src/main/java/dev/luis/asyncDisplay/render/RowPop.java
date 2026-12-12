package dev.luis.asyncDisplay.render;

import com.github.retrooper.packetevents.util.Vector3f;

final class RowPop {

    final PacketDisplay display;
    final PacketBoard paper;
    final int page;
    final int row;
    final Vector3f restAt;
    final Vector3f restSize;
    final Vector3f grownAt;
    final Vector3f grownSize;
    boolean grown;
    boolean restored;
    long leftAt;

    RowPop(PacketDisplay display, PacketBoard paper, int page, int row, Vector3f restAt, Vector3f restSize,
           Vector3f grownAt, Vector3f grownSize) {
        this.display = display;
        this.paper = paper;
        this.page = page;
        this.row = row;
        this.restAt = restAt;
        this.restSize = restSize;
        this.grownAt = grownAt;
        this.grownSize = grownSize;
    }
}
