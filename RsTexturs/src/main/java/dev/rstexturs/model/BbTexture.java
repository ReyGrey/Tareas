package dev.rstexturs.model;

import java.awt.image.BufferedImage;

public final class BbTexture {
    private final String id;
    private final String name;
    private final int uvWidth;
    private final int uvHeight;
    private final BufferedImage image;

    public BbTexture(String id, String name, int uvWidth, int uvHeight, BufferedImage image) {
        this.id = id;
        this.name = name;
        this.uvWidth = Math.max(1, uvWidth);
        this.uvHeight = Math.max(1, uvHeight);
        this.image = image;
    }

    public String getId() {
        return this.id;
    }

    public String getName() {
        return this.name;
    }

    public int getUvWidth() {
        return this.uvWidth;
    }

    public int getUvHeight() {
        return this.uvHeight;
    }

    public BufferedImage getImage() {
        return this.image;
    }
}
