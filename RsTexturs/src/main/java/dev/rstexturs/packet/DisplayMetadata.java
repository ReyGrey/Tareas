package dev.rstexturs.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.util.Quaternion4f;
import dev.rstexturs.anim.DisplayTransform;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.ItemDisplay.ItemDisplayTransform;
import org.bukkit.entity.TextDisplay.TextAlignment;
import org.bukkit.inventory.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class DisplayMetadata {
    private DisplayMetadata() {
    }

    public static int displayOffset() {
        try {
            ServerVersion ver = PacketEvents.getAPI().getServerManager().getVersion();
            return ver.isOlderThan(ServerVersion.V_1_20_2) ? -1 : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static boolean supportsPosRotInterpolation() {
        return displayOffset() == 0;
    }

    public static List<EntityData<?>> buildTransformDelta(DisplayTransform transform, int interpolationDurationTicks) {
        int off = displayOffset();
        List<EntityData<?>> list = new ArrayList<>(7);
        int startIndex = supportsPosRotInterpolation() ? 8 : 8;
        list.add(new EntityData(startIndex, EntityDataTypes.INT, 0));
        list.add(new EntityData(9, EntityDataTypes.INT, Math.max(0, interpolationDurationTicks)));
        if (supportsPosRotInterpolation()) {
            list.add(new EntityData(10, EntityDataTypes.INT, Math.max(0, interpolationDurationTicks)));
        }

        Vector3f t = transform.getTranslation();
        Vector3f s = transform.getScale();
        Quaternionf l = transform.getLeftRotation();
        Quaternionf r = transform.getRightRotation();
        list.add(new EntityData(11 + off, EntityDataTypes.VECTOR3F, new com.github.retrooper.packetevents.util.Vector3f(t.x, t.y, t.z)));
        list.add(new EntityData(12 + off, EntityDataTypes.VECTOR3F, new com.github.retrooper.packetevents.util.Vector3f(s.x, s.y, s.z)));
        list.add(new EntityData(13 + off, EntityDataTypes.QUATERNION, new Quaternion4f(l.x, l.y, l.z, l.w)));
        list.add(new EntityData(14 + off, EntityDataTypes.QUATERNION, new Quaternion4f(r.x, r.y, r.z, r.w)));
        return list;
    }

    public static List<EntityData<?>> buildPartSpawnMetadata(
        DisplayTransform transform,
        boolean blockDisplay,
        ItemStack item,
        BlockData blockData,
        boolean invisible,
        boolean onFire,
        boolean glowing,
        int glowColorRgb,
        float viewRange,
        float shadowRadius,
        float shadowStrength
    ) {
        int off = displayOffset();
        List<EntityData<?>> list = new ArrayList<>(14);
        byte flags = 0;
        if (onFire) {
            flags = (byte)(flags | 1);
        }

        if (invisible) {
            flags = (byte)(flags | 32);
        }

        if (glowing) {
            flags = (byte)(flags | 64);
        }

        list.add(new EntityData(0, EntityDataTypes.BYTE, flags));
        list.addAll(buildTransformDelta(transform, 0));
        list.add(new EntityData(15 + off, EntityDataTypes.BYTE, (byte)0));
        list.add(new EntityData(17 + off, EntityDataTypes.FLOAT, viewRange));
        list.add(new EntityData(18 + off, EntityDataTypes.FLOAT, shadowRadius));
        list.add(new EntityData(19 + off, EntityDataTypes.FLOAT, shadowStrength));
        list.add(new EntityData(22 + off, EntityDataTypes.INT, glowing ? glowColorRgb : -1));
        if (blockDisplay && blockData != null) {
            int stateId = SpigotConversionUtil.fromBukkitBlockData(blockData).getGlobalId();
            list.add(new EntityData(23 + off, EntityDataTypes.BLOCK_STATE, stateId));
        } else if (item != null) {
            list.add(new EntityData(23 + off, EntityDataTypes.ITEMSTACK, SpigotConversionUtil.fromBukkitItemStack(item)));
            list.add(new EntityData(24 + off, EntityDataTypes.BYTE, toItemTransformByte(ItemDisplayTransform.FIXED)));
        }

        return list;
    }

    public static List<EntityData<?>> buildGlowMetadata(boolean glowing, int glowColorRgb, boolean invisible, boolean onFire) {
        int off = displayOffset();
        List<EntityData<?>> list = new ArrayList<>(2);
        byte flags = 0;
        if (onFire) {
            flags = (byte)(flags | 1);
        }

        if (invisible) {
            flags = (byte)(flags | 32);
        }

        if (glowing) {
            flags = (byte)(flags | 64);
        }

        list.add(new EntityData(0, EntityDataTypes.BYTE, flags));
        list.add(new EntityData(22 + off, EntityDataTypes.INT, glowing ? glowColorRgb : -1));
        return list;
    }

    public static List<EntityData<?>> buildItemOnlyMetadata(ItemStack item) {
        int off = displayOffset();
        List<EntityData<?>> list = new ArrayList<>(2);
        list.add(new EntityData(23 + off, EntityDataTypes.ITEMSTACK, SpigotConversionUtil.fromBukkitItemStack(item)));
        list.add(new EntityData(24 + off, EntityDataTypes.BYTE, toItemTransformByte(ItemDisplayTransform.FIXED)));
        return list;
    }

    public static List<EntityData<?>> buildTextSpawnMetadata(
        Component text,
        float scale,
        Billboard billboard,
        int backgroundColorArgb,
        int lineWidth,
        boolean shadow,
        boolean seeThrough,
        TextAlignment alignment,
        float viewRange
    ) {
        int off = displayOffset();
        List<EntityData<?>> list = new ArrayList<>(10);
        list.add(new EntityData(12 + off, EntityDataTypes.VECTOR3F, new com.github.retrooper.packetevents.util.Vector3f(scale, scale, scale)));
        list.add(new EntityData(15 + off, EntityDataTypes.BYTE, toBillboardByte(billboard)));
        list.add(new EntityData(17 + off, EntityDataTypes.FLOAT, viewRange));
        list.add(new EntityData(23 + off, EntityDataTypes.ADV_COMPONENT, text != null ? text : Component.empty()));
        list.add(new EntityData(24 + off, EntityDataTypes.INT, Math.max(20, lineWidth)));
        list.add(new EntityData(25 + off, EntityDataTypes.INT, backgroundColorArgb));
        list.add(new EntityData(26 + off, EntityDataTypes.BYTE, (byte)-1));
        byte styleFlags = 0;
        if (shadow) {
            styleFlags = (byte)(styleFlags | 1);
        }

        if (seeThrough) {
            styleFlags = (byte)(styleFlags | 2);
        }

        if (alignment == TextAlignment.LEFT) {
            styleFlags = (byte)(styleFlags | 8);
        } else if (alignment == TextAlignment.RIGHT) {
            styleFlags = (byte)(styleFlags | 16);
        }

        list.add(new EntityData(27 + off, EntityDataTypes.BYTE, styleFlags));
        return list;
    }

    public static List<EntityData<?>> buildTextOnlyMetadata(Component text) {
        int off = displayOffset();
        return List.of(new EntityData(23 + off, EntityDataTypes.ADV_COMPONENT, text != null ? text : Component.empty()));
    }

    public static List<EntityData<?>> buildInteractionMetadata(float width, float height, boolean response) {
        List<EntityData<?>> list = new ArrayList<>(3);
        list.add(new EntityData(8, EntityDataTypes.FLOAT, Math.max(0.1F, width)));
        list.add(new EntityData(9, EntityDataTypes.FLOAT, Math.max(0.1F, height)));
        list.add(new EntityData(10, EntityDataTypes.BOOLEAN, response));
        return list;
    }

    public static byte toBillboardByte(Billboard billboard) {
        if (billboard == null) {
            return 3;
        }

        return switch (billboard) {
            case FIXED -> 0;
            case VERTICAL -> 1;
            case HORIZONTAL -> 2;
            case CENTER -> 3;
            default -> throw new MatchException(null, null);
        };
    }

    public static byte toItemTransformByte(ItemDisplayTransform transform) {
        if (transform == null) {
            return 0;
        }

        return switch (transform) {
            case NONE -> 0;
            case THIRDPERSON_LEFTHAND -> 1;
            case THIRDPERSON_RIGHTHAND -> 2;
            case FIRSTPERSON_LEFTHAND -> 3;
            case FIRSTPERSON_RIGHTHAND -> 4;
            case HEAD -> 5;
            case GUI -> 6;
            case GROUND -> 7;
            case FIXED -> 8;
            default -> throw new MatchException(null, null);
        };
    }
}
