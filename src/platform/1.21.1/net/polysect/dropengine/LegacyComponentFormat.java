package net.polysect.dropengine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;

public final class LegacyComponentFormat {
    private LegacyComponentFormat() {
    }

    public static JsonObject components(JsonObject input) {
        JsonObject output = input.deepCopy();
        for (String key : input.keySet()) {
            String name = key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key;
            JsonElement value = input.get(key);
            if (name.equals("custom_name") || name.equals("item_name")) {
                output.add(key, new JsonPrimitive(text(value)));
            } else if (name.equals("lore") && value.isJsonArray()) {
                JsonArray lore = new JsonArray();
                value.getAsJsonArray().forEach(line -> lore.add(text(line)));
                output.add(key, lore);
            }
        }
        return output;
    }

    public static CompoundTag components(CompoundTag input) {
        CompoundTag output = input.copy();
        for (String key : input.getAllKeys()) {
            output.put(key, component(key, input.get(key)));
        }
        return output;
    }

    public static String itemArgument(String input) throws CommandSyntaxException {
        int start = input.indexOf('[');
        if (start < 0) {
            return input;
        }
        StringReader reader = new StringReader(input);
        reader.setCursor(start + 1);
        StringBuilder output = new StringBuilder(input.substring(0, start + 1));
        while (reader.canRead() && reader.peek() != ']') {
            reader.skipWhitespace();
            int keyStart = reader.getCursor();
            while (reader.canRead() && reader.peek() != '=' && reader.peek() != ',' && reader.peek() != ']') {
                reader.skip();
            }
            String key = input.substring(keyStart, reader.getCursor()).trim();
            output.append(key);
            if (reader.canRead() && reader.peek() == '=') {
                reader.skip();
                reader.skipWhitespace();
                int valueStart = reader.getCursor();
                Tag value = new TagParser(reader).readValue();
                Tag converted = component(key, value);
                output.append('=').append(converted == value ? input.substring(valueStart, reader.getCursor()) : converted.toString());
            }
            reader.skipWhitespace();
            if (reader.canRead() && reader.peek() == ',') {
                output.append(',');
                reader.skip();
            } else if (reader.canRead() && reader.peek() != ']') {
                throw new IllegalArgumentException("Expected ',' or ']' in item components at index " + reader.getCursor());
            }
        }
        return output.append(input.substring(reader.getCursor())).toString();
    }

    private static Tag component(String key, Tag value) {
        String name = key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key;
        if (name.equals("custom_name") || name.equals("item_name")) {
            return StringTag.valueOf(text(textJson(value)));
        }
        if (name.equals("lore") && value instanceof ListTag lines) {
            ListTag lore = new ListTag();
            for (Tag line : lines) {
                lore.add(StringTag.valueOf(text(textJson(line))));
            }
            return lore;
        }
        if ((name.equals("enchantments") || name.equals("stored_enchantments"))
                && value instanceof CompoundTag enchantments && !enchantments.contains("levels")) {
            CompoundTag wrapped = new CompoundTag();
            wrapped.put("levels", enchantments);
            return wrapped;
        }
        return value;
    }

    private static JsonElement textJson(Tag value) {
        JsonElement json = NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, value);
        normalizeStyleBooleans(json);
        return json;
    }

    private static void normalizeStyleBooleans(JsonElement value) {
        if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(LegacyComponentFormat::normalizeStyleBooleans);
        } else if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            for (String key : object.keySet()) {
                JsonElement child = object.get(key);
                if ((key.equals("bold") || key.equals("italic") || key.equals("underlined")
                        || key.equals("strikethrough") || key.equals("obfuscated"))
                        && child.isJsonPrimitive() && child.getAsJsonPrimitive().isNumber()) {
                    object.addProperty(key, child.getAsInt() != 0);
                } else {
                    normalizeStyleBooleans(child);
                }
            }
        }
    }

    private static String text(JsonElement value) {
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            String content = value.getAsString();
            String trimmed = content.trim();
            if (trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.startsWith("\"")) {
                try {
                    return JsonParser.parseString(content).toString();
                } catch (RuntimeException ignored) {
                    return value.toString();
                }
            }
        }
        return value.toString();
    }
}
