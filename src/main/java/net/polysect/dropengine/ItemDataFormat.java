package net.polysect.dropengine;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class ItemDataFormat {
    private ItemDataFormat() {
    }

    public static ItemStack parseItem(RegistryAccess registries, String argument) throws CommandSyntaxException {
        StringReader reader = new StringReader(ItemDataPlatform.itemArgument(argument));
        ItemStack stack = ItemDataPlatform.parseItem(registries, reader);
        reader.skipWhitespace();
        if (reader.canRead()) {
            throw new IllegalArgumentException("Unexpected trailing item input at index " + reader.getCursor());
        }
        return stack;
    }

    public static void applyItemData(ItemStack stack, String value, RegistryAccess registries) throws CommandSyntaxException {
        CompoundTag data = ItemDataPlatform.parseTag(value);
        Tag components = data.get("components");
        if (components != null) {
            applyComponents(stack, components, registries);
            data.remove("components");
        }
        if (!data.isEmpty()) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, existing -> existing.merge(data));
        }
    }

    static void applyComponents(ItemStack stack, String components, RegistryAccess registries) throws CommandSyntaxException {
        applyComponents(stack, ItemDataPlatform.parseTag(components), registries);
    }

    private static void applyComponents(ItemStack stack, Tag components, RegistryAccess registries) {
        DataComponentPatch patch = DataComponentPatch.CODEC
                .parse(RegistryOps.create(NbtOps.INSTANCE, registries), ItemDataPlatform.components(components))
                .getOrThrow(error -> new IllegalArgumentException("Invalid item components: " + error));
        stack.applyComponents(patch);
        ItemDataPlatform.validate(stack);
    }
}
