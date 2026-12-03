package dev.luis.asyncDisplay.interact;

import dev.luis.asyncDisplay.animation.Direction;
import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.animation.SoundSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class InteractSettings {

    private static final String HOVER_SOUND_KEY = "minecraft:entity.chicken.egg";
    private static final String CLICK_SOUND_KEY = "minecraft:entity.chicken.egg";
    private static final float HOVER_VOLUME = 0.3F;
    private static final float HOVER_PITCH = 1.5F;
    private static final float CLICK_VOLUME = 0.5F;
    private static final float CLICK_PITCH = 1.2F;

    private boolean enabled = false;

    private double hoverScale = 1.3D;
    private long hoverMillis = 120L;
    private double hoverHalfWidth = 0.9D;
    private double hoverHalfHeight = 0.5D;
    private double maxDistance = 8.0D;
    private boolean onlyClickable = true;

    private long switchMillis = 150L;
    private double switchDistance = 0.8D;
    private Easing switchEasing = Easing.EASE_IN_OUT_CUBIC;
    private Easing switchOutEasing = Easing.EASE_IN_CUBIC;
    private Easing switchInEasing = Easing.EASE_OUT_CUBIC;
    private long switchRowDelayMillis = 0L;
    private Direction switchOutDirection = Direction.RIGHT;
    private Direction switchInDirection = Direction.LEFT;

    private ClickButton button = ClickButton.ANY;
    private long clickCooldownMillis = 300L;
    private boolean cancelClick = true;

    private final SoundSettings hoverSound = new SoundSettings();
    private final SoundSettings clickSound = new SoundSettings();

    private final List<HoloPage> pages = new ArrayList<>();

    public InteractSettings() {
        hoverSound.setKey(HOVER_SOUND_KEY);
        hoverSound.setVolume(HOVER_VOLUME);
        hoverSound.setPitchMin(HOVER_PITCH);
        hoverSound.setPitchMax(HOVER_PITCH);

        clickSound.setKey(CLICK_SOUND_KEY);
        clickSound.setVolume(CLICK_VOLUME);
        clickSound.setPitchMin(CLICK_PITCH);
        clickSound.setPitchMax(CLICK_PITCH);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public double hoverScale() {
        return hoverScale;
    }

    public void setHoverScale(double hoverScale) {
        this.hoverScale = Math.max(0.01D, hoverScale);
    }

    public long hoverMillis() {
        return hoverMillis;
    }

    public void setHoverMillis(long hoverMillis) {
        this.hoverMillis = Math.max(0L, hoverMillis);
    }

    public double hoverHalfWidth() {
        return hoverHalfWidth;
    }

    public void setHoverHalfWidth(double hoverHalfWidth) {
        this.hoverHalfWidth = Math.max(0.01D, hoverHalfWidth);
    }

    public double hoverHalfHeight() {
        return hoverHalfHeight;
    }

    public void setHoverHalfHeight(double hoverHalfHeight) {
        this.hoverHalfHeight = Math.max(0.01D, hoverHalfHeight);
    }

    public double maxDistance() {
        return maxDistance;
    }

    public void setMaxDistance(double maxDistance) {
        this.maxDistance = Math.max(0.5D, maxDistance);
    }

    public boolean onlyClickable() {
        return onlyClickable;
    }

    public void setOnlyClickable(boolean onlyClickable) {
        this.onlyClickable = onlyClickable;
    }

    public long switchMillis() {
        return switchMillis;
    }

    public void setSwitchMillis(long switchMillis) {
        this.switchMillis = Math.max(0L, switchMillis);
    }

    public double switchDistance() {
        return switchDistance;
    }

    public void setSwitchDistance(double switchDistance) {
        this.switchDistance = Math.max(0.0D, switchDistance);
    }

    public Easing switchEasing() {
        return switchEasing;
    }

    public void setSwitchEasing(Easing switchEasing) {
        this.switchEasing = switchEasing == null ? Easing.EASE_IN_OUT_CUBIC : switchEasing;
    }

    public Easing switchOutEasing() {
        return switchOutEasing;
    }

    public void setSwitchOutEasing(Easing switchOutEasing) {
        this.switchOutEasing = switchOutEasing == null ? Easing.EASE_IN_CUBIC : switchOutEasing;
    }

    public Easing switchInEasing() {
        return switchInEasing;
    }

    public void setSwitchInEasing(Easing switchInEasing) {
        this.switchInEasing = switchInEasing == null ? Easing.EASE_OUT_CUBIC : switchInEasing;
    }

    public Direction switchOutDirection() {
        return switchOutDirection;
    }

    public void setSwitchOutDirection(Direction switchOutDirection) {
        this.switchOutDirection = switchOutDirection == null ? Direction.RIGHT : switchOutDirection;
    }

    public Direction switchInDirection() {
        return switchInDirection;
    }

    public void setSwitchInDirection(Direction switchInDirection) {
        this.switchInDirection = switchInDirection == null ? Direction.LEFT : switchInDirection;
    }

    public double switchOutSign() {
        return switchOutDirection == Direction.LEFT ? -1.0D : 1.0D;
    }

    public double switchInSign() {
        return switchInDirection == Direction.LEFT ? -1.0D : 1.0D;
    }

    public long switchRowDelayMillis() {
        return switchRowDelayMillis;
    }

    public void setSwitchRowDelayMillis(long switchRowDelayMillis) {
        this.switchRowDelayMillis = Math.max(0L, switchRowDelayMillis);
    }

    public int lastAnimatedLine() {
        int last = 0;
        for (HoloPage page : pages) {
            for (PageLine line : page.lines()) {
                if (line.fixed()) continue;
                last = Math.max(last, line.line());
            }
        }
        return last;
    }

    public ClickButton button() {
        return button;
    }

    public void setButton(ClickButton button) {
        this.button = button == null ? ClickButton.ANY : button;
    }

    public long clickCooldownMillis() {
        return clickCooldownMillis;
    }

    public void setClickCooldownMillis(long clickCooldownMillis) {
        this.clickCooldownMillis = Math.max(0L, clickCooldownMillis);
    }

    public boolean cancelClick() {
        return cancelClick;
    }

    public void setCancelClick(boolean cancelClick) {
        this.cancelClick = cancelClick;
    }

    public SoundSettings hoverSound() {
        return hoverSound;
    }

    public SoundSettings clickSound() {
        return clickSound;
    }

    public List<HoloPage> pages() {
        return pages;
    }

    public boolean hasPages() {
        return !pages.isEmpty();
    }

    public int rowCount() {
        int rows = 0;
        for (HoloPage page : pages) rows = Math.max(rows, page.rowCount());
        return rows;
    }

    public HoloPage page(int index) {
        if (pages.isEmpty()) return null;
        return pages.get(Math.floorMod(index, pages.size()));
    }

    public int nextPage(int index) {
        return pages.isEmpty() ? 0 : Math.floorMod(index + 1, pages.size());
    }

    public int previousPage(int index) {
        return pages.isEmpty() ? 0 : Math.floorMod(index - 1, pages.size());
    }

    public int indexOf(String name) {
        if (name == null) return -1;
        String wanted = name.trim().toLowerCase(Locale.ROOT);
        for (int index = 0; index < pages.size(); index++) {
            if (pages.get(index).name().toLowerCase(Locale.ROOT).equals(wanted)) return index;
        }
        return -1;
    }

    public boolean isHoverable(PageLine line) {
        if (line == null) return false;
        if (line.hoverable() != null) return line.hoverable();
        return !onlyClickable || line.hasClick();
    }

    public double hoverScaleOf(PageLine line) {
        if (line != null && line.hoverScale() > 0.0D) return line.hoverScale();
        return hoverScale;
    }

    public double halfWidthOf(PageLine line) {
        if (line != null && line.halfWidth() > 0.0D) return line.halfWidth();
        return hoverHalfWidth;
    }

    public record Zone(double center, double halfHeight) {
    }

    public Zone zone(PageLine line, double rowStartOffset, double rowSpacing, double textCenter) {
        double own = line.ownScale();
        double center = rowStartOffset - line.line() * rowSpacing + line.offsetY()
                + (textCenter + line.hitOffsetY()) * own;
        double half = (line.hitHalfHeight() > 0.0D ? line.hitHalfHeight() : rowSpacing * hoverHalfHeight) * own;
        return new Zone(center, half);
    }

    public Zone blockZone(PageLine line, BlockLayout layout, double rowStartOffset, double lineHeight) {
        int span = layout.span(line.line());
        double center = rowStartOffset + lineHeight - (layout.top(line.line()) + span / 2.0D) * lineHeight
                + line.hitOffsetY();
        double half = line.hitHalfHeight() > 0.0D ? line.hitHalfHeight() : span * lineHeight / 2.0D;
        return new Zone(center, half);
    }
}
