package dev.rstexturs.bake;

import dev.rstexturs.model.BbCube;
import dev.rstexturs.model.BbFace;
import dev.rstexturs.model.BbModel;
import dev.rstexturs.model.BbTexture;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.imageio.ImageIO;

public final class CubeSkinBaker {
    private CubeSkinBaker() {
    }

    public static CubeSkinBaker.BakedCubeTexture bake(BbModel model, BbCube cube) {
        BufferedImage canvas = new BufferedImage(64, 64, 2);
        List<CubeSkinBaker.FacePixels> sampledFaces = new ArrayList<>();
        boolean anyVisiblePixel = false;
        Integer firstOpaqueRgb = null;
        boolean uniformSolid = true;

        for (BbFace.Direction dir : BbFace.Direction.values()) {
            BbFace face = cube.getFace(dir);
            if (face != null && face.textureRef() != null) {
                BbTexture texture = model.resolveTexture(face.textureRef());
                if (texture != null && texture.getImage() != null) {
                    int[] dstOrigin = destinationOrigin(dir);
                    int dstX0 = dstOrigin[0];
                    int dstY0 = dstOrigin[1];
                    BufferedImage srcImg = texture.getImage();
                    int imgW = srcImg.getWidth();
                    int imgH = srcImg.getHeight();
                    float scaleU = (float)imgW / texture.getUvWidth();
                    float scaleV = (float)imgH / texture.getUvHeight();
                    int[] pixels = new int[64];

                    for (int dy = 0; dy < 8; dy++) {
                        for (int dx = 0; dx < 8; dx++) {
                            float tx = (dx + 0.5F) / 8.0F;
                            float ty = (dy + 0.5F) / 8.0F;
                            if (dir == BbFace.Direction.DOWN) {
                                ty = 1.0F - ty;
                            }

                            int rot = (face.rotationDegrees() % 360 + 360) % 360;
                            float sx;
                            float sy;
                            switch (rot) {
                                case 90:
                                    sx = ty;
                                    sy = 1.0F - tx;
                                    break;
                                case 180:
                                    sx = 1.0F - tx;
                                    sy = 1.0F - ty;
                                    break;
                                case 270:
                                    sx = 1.0F - ty;
                                    sy = tx;
                                    break;
                                default:
                                    sx = tx;
                                    sy = ty;
                            }

                            float u = face.u1() + sx * (face.u2() - face.u1());
                            float v = face.v1() + sy * (face.v2() - face.v1());
                            int px = clamp((int)Math.floor(u * scaleU), 0, imgW - 1);
                            int py = clamp((int)Math.floor(v * scaleV), 0, imgH - 1);
                            int argb = srcImg.getRGB(px, py);
                            int alpha = argb >>> 24 & 0xFF;
                            pixels[dy * 8 + dx] = argb;
                            if (alpha > 0) {
                                anyVisiblePixel = true;
                                int rgb = argb & 16777215;
                                if (alpha < 255) {
                                    uniformSolid = false;
                                }

                                if (alpha >= 250 && firstOpaqueRgb == null) {
                                    firstOpaqueRgb = rgb;
                                } else if (alpha >= 250 && firstOpaqueRgb != null && !colorsClose(firstOpaqueRgb, rgb)) {
                                    uniformSolid = false;
                                }
                            } else {
                                uniformSolid = false;
                            }
                        }
                    }

                    sampledFaces.add(new CubeSkinBaker.FacePixels(dstX0, dstY0, pixels));
                } else {
                    uniformSolid = false;
                }
            } else {
                uniformSolid = false;
            }
        }

        for (CubeSkinBaker.FacePixels face : sampledFaces) {
            for (int i = 0; i < face.pixels().length; i++) {
                int source = face.pixels()[i];
                int alpha = source >>> 24 & 0xFF;
                int rgb = source & 16777215;
                if (alpha < 255) {
                    Integer underColor = nearestOpaqueColor(face.pixels(), i);
                    if (underColor == null) {
                        underColor = firstOpaqueRgb;
                    }

                    if (underColor == null) {
                        continue;
                    }

                    rgb = alpha == 0 ? underColor : compositeOver(rgb, alpha, underColor);
                }

                canvas.setRGB(face.x() + i % 8, face.y() + i / 8, 0xFF000000 | rgb);
            }
        }

        if (!anyVisiblePixel || firstOpaqueRgb == null || sampledFaces.size() != BbFace.Direction.values().length) {
            uniformSolid = false;
        }

        String sha256 = hashCanvasRgba(canvas);
        byte[] pngBytes = encodePng(canvas);
        return new CubeSkinBaker.BakedCubeTexture(sha256, canvas, pngBytes, !anyVisiblePixel, uniformSolid ? firstOpaqueRgb : null);
    }

    private static Integer nearestOpaqueColor(int[] pixels, int targetIndex) {
        int targetX = targetIndex % 8;
        int targetY = targetIndex / 8;
        int nearestDistance = Integer.MAX_VALUE;
        Integer nearest = null;

        for (int i = 0; i < pixels.length; i++) {
            int candidate = pixels[i];
            if ((candidate >>> 24 & 0xFF) >= 250) {
                int dx = targetX - i % 8;
                int dy = targetY - i / 8;
                int distance = dx * dx + dy * dy;
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearest = candidate & 16777215;
                }
            }
        }

        return nearest;
    }

    private static int compositeOver(int foregroundRgb, int alpha, int backgroundRgb) {
        int inverseAlpha = 255 - alpha;
        int red = ((foregroundRgb >> 16 & 0xFF) * alpha + (backgroundRgb >> 16 & 0xFF) * inverseAlpha) / 255;
        int green = ((foregroundRgb >> 8 & 0xFF) * alpha + (backgroundRgb >> 8 & 0xFF) * inverseAlpha) / 255;
        int blue = ((foregroundRgb & 0xFF) * alpha + (backgroundRgb & 0xFF) * inverseAlpha) / 255;
        return red << 16 | green << 8 | blue;
    }

    public static int[] destinationOrigin(BbFace.Direction dir) {
        return switch (dir) {
            case SOUTH -> new int[]{8, 8};
            case NORTH -> new int[]{24, 8};
            case WEST -> new int[]{0, 8};
            case EAST -> new int[]{16, 8};
            case UP -> new int[]{8, 0};
            case DOWN -> new int[]{16, 0};
        };
    }

    private static boolean colorsClose(int rgbA, int rgbB) {
        int dr = Math.abs((rgbA >> 16 & 0xFF) - (rgbB >> 16 & 0xFF));
        int dg = Math.abs((rgbA >> 8 & 0xFF) - (rgbB >> 8 & 0xFF));
        int db = Math.abs((rgbA & 0xFF) - (rgbB & 0xFF));
        return dr <= 2 && dg <= 2 && db <= 2;
    }

    private static String hashCanvasRgba(BufferedImage img) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            ByteBuffer buf = ByteBuffer.allocate(16384);

            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    buf.putInt(img.getRGB(x, y));
                }
            }

            md.update(buf.array());
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static byte[] encodePng(BufferedImage img) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(1024)) {
            ImageIO.write(img, "PNG", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode baked head PNG", e);
        }
    }

    private static int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    public record BakedCubeTexture(String sha256, BufferedImage skinImage, byte[] pngBytes, boolean empty, Integer uniformRgb) {
    }

    private record FacePixels(int x, int y, int[] pixels) {
    }
}
