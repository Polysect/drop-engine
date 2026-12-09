package net.polysect.dropengine;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public interface EngineContext<C extends EngineContext<C>> {
    Identifier id();
    ServerLevel level();
    BlockPos defaultPos();
    @Nullable Player player();
    RandomSource random();
    String path();
    int repeatIndex();
    C child(String suffix);
    C withRepeatIndex(int index);
}
