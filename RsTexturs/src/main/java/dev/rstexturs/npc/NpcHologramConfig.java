package dev.rstexturs.npc;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.TextDisplay.TextAlignment;

public final class NpcHologramConfig {
    private final List<String> lines = new ArrayList<>();
    private double offsetX = 0.0;
    private double offsetY = 0.35;
    private double offsetZ = 0.0;
    private float scale = 1.0F;
    private Billboard billboard = Billboard.CENTER;
    private int backgroundColorArgb = 1073741824;
    private int lineWidth = 220;
    private boolean shadow = true;
    private boolean seeThrough = false;
    private TextAlignment alignment = TextAlignment.CENTER;

    public List<String> getLines() {
        return this.lines;
    }

    public void setLines(List<String> newLines) {
        this.lines.clear();
        if (newLines != null) {
            this.lines.addAll(newLines);
        }
    }

    public boolean isEnabled() {
        return !this.lines.isEmpty();
    }

    public double getOffsetX() {
        return this.offsetX;
    }

    public double getOffsetY() {
        return this.offsetY;
    }

    public double getOffsetZ() {
        return this.offsetZ;
    }

    public void setOffset(double offsetX, double offsetY, double offsetZ) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
    }

    public float getScale() {
        return this.scale;
    }

    public void setScale(float scale) {
        this.scale = Math.max(0.1F, scale);
    }

    public Billboard getBillboard() {
        return this.billboard;
    }

    public void setBillboard(Billboard billboard) {
        this.billboard = billboard != null ? billboard : Billboard.CENTER;
    }

    public int getBackgroundColorArgb() {
        return this.backgroundColorArgb;
    }

    public void setBackgroundColorArgb(int backgroundColorArgb) {
        this.backgroundColorArgb = backgroundColorArgb;
    }

    public int getLineWidth() {
        return this.lineWidth;
    }

    public void setLineWidth(int lineWidth) {
        this.lineWidth = Math.max(20, lineWidth);
    }

    public boolean isShadow() {
        return this.shadow;
    }

    public void setShadow(boolean shadow) {
        this.shadow = shadow;
    }

    public boolean isSeeThrough() {
        return this.seeThrough;
    }

    public void setSeeThrough(boolean seeThrough) {
        this.seeThrough = seeThrough;
    }

    public TextAlignment getAlignment() {
        return this.alignment;
    }

    public void setAlignment(TextAlignment alignment) {
        this.alignment = alignment != null ? alignment : TextAlignment.CENTER;
    }

    public String joinedRawText() {
        return String.join("\n", this.lines);
    }
}
