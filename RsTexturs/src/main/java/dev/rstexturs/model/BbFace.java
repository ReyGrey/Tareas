package dev.rstexturs.model;

public record BbFace(BbFace.Direction direction, float u1, float v1, float u2, float v2, int rotationDegrees, String textureRef) {
    public enum Direction {
        NORTH,
        SOUTH,
        EAST,
        WEST,
        UP,
        DOWN;
    }
}
