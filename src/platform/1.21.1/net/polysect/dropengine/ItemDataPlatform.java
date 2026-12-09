package net.polysect.dropengine;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;

final class ItemDataPlatform {
    private ItemDataPlatform() {
    }

    static String itemArgument(String value) throws CommandSyntaxException {
        return LegacyComponentFormat.itemArgument(value);
    }

    static ItemStack parseItem(RegistryAccess registries, StringReader reader) throws CommandSyntaxException {
        ItemParser.ItemResult parsed = new ItemParser(registries).parse(reader);
        return new ItemInput(parsed.item(), parsed.components()).createItemStack(1, false);
    }

    static CompoundTag parseTag(String value) throws CommandSyntaxException {
        return TagParser.parseTag(value);
    }

    static Tag components(Tag value) {
        return value instanceof CompoundTag data ? LegacyComponentFormat.components(data) : value;
    }

    static void validate(ItemStack stack) {
        ItemStack.validateComponents(stack.getComponents())
                .getOrThrow(error -> new IllegalArgumentException("Invalid item stack: " + error));
        if (stack.getCount() > stack.getMaxStackSize()) {
            throw new IllegalArgumentException("Item count exceeds its maximum stack size");
        }
    }
}
