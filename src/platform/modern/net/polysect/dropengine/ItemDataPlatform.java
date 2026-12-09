package net.polysect.dropengine;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;

final class ItemDataPlatform {
    private ItemDataPlatform() {
    }

    static String itemArgument(String value) {
        return value;
    }

    static ItemStack parseItem(RegistryAccess registries, StringReader reader) throws CommandSyntaxException {
        return new ItemParser(registries).parse(reader).createItemStack(1);
    }

    static CompoundTag parseTag(String value) throws CommandSyntaxException {
        return TagParser.parseCompoundFully(value);
    }

    static Tag components(Tag value) {
        return value;
    }

    static void validate(ItemStack stack) {
        ItemStack.validateStrict(stack).getOrThrow(error -> new IllegalArgumentException("Invalid item stack: " + error));
    }
}
