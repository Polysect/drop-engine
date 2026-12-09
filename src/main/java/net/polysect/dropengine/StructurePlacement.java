package net.polysect.dropengine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;

public final class StructurePlacement {
    private StructurePlacement() {
    }

    public static BlockPos centerOffset(JsonObject structure, Vec3i size) {
        int centerX = size.getX() / 2;
        int centerY = 0;
        int centerZ = size.getZ() / 2;

        if (structure.has("centerOffset")) {
            var offset = structure.get("centerOffset");
            if (offset.isJsonArray()) {
                var axes = offset.getAsJsonArray();
                if (axes.size() != 3) {
                    throw new IllegalArgumentException("centerOffset must contain three coordinates");
                }
                return new BlockPos(pivotAxis(axes.get(0)), pivotAxis(axes.get(1)), pivotAxis(axes.get(2)));
            }
            String[] parts = offset.getAsString().split(",");
            if (parts.length > 0) {
                centerX = (int) Math.floor(Double.parseDouble(parts[0].trim()));
            }
            if (parts.length > 1) {
                centerY = (int) Math.floor(Double.parseDouble(parts[1].trim()));
            }
            if (parts.length > 2) {
                centerZ = (int) Math.floor(Double.parseDouble(parts[2].trim()));
            }
        }

        if (structure.has("centerX")) {
            centerX = structure.get("centerX").getAsInt();
        }
        if (structure.has("centerY")) {
            centerY = structure.get("centerY").getAsInt();
        }
        if (structure.has("centerZ")) {
            centerZ = structure.get("centerZ").getAsInt();
        }

        return new BlockPos(centerX, centerY, centerZ);
    }

    private static int pivotAxis(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("centerOffset must contain numbers");
        }
        double coordinate = value.getAsDouble();
        if (!Double.isFinite(coordinate) || coordinate != Math.floor(coordinate)
                || coordinate < Integer.MIN_VALUE || coordinate > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("centerOffset must contain whole block coordinates");
        }
        return (int) coordinate;
    }
}
