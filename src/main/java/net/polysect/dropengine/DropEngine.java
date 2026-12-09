package net.polysect.dropengine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Executes the JSON shared by action files and selected lucky drops. */
public abstract class DropEngine<C extends EngineContext<C>> {
    private final List<Operation> operationOrder;

    protected DropEngine(List<Operation> operationOrder) {
        this.operationOrder = List.copyOf(operationOrder);
    }

    public final List<String> operationNames() {
        return operationOrder.stream().map(Operation::key).toList();
    }

    public final void dispatch(JsonObject action, C context) {
        for (Operation operation : operationOrder) {
            String key = operation.key();
            if (action.has(key)) {
                C child = context.child("." + key);
                runAction(key, child, () -> executeOperation(operation, action, context, child));
            }
        }
    }

    private void executeOperation(Operation operation, JsonObject action, C context, C child) {
        switch (operation) {
            case COMMAND -> runCommand(action, commandContext(context, child));
            case ITEM -> dropItem(action.getAsJsonObject("item"), child);
            case BLOCK -> setBlock(action.getAsJsonObject("block"), child);
            case ENTITY -> summonEntity(action.getAsJsonObject("entity"), child);
            case REPEAT -> repeat(action.getAsJsonObject("repeat"), child);
            case RANDOM -> random(action.getAsJsonObject("random"), child);
            case FILL -> fill(action.getAsJsonObject("fill"), child);
            case EXPLOSION -> explosion(action.getAsJsonObject("explosion"), child);
            case SOUND -> sound(action.getAsJsonObject("sound"), child);
            case PARTICLE -> particle(action.getAsJsonObject("particle"), child);
            case STRUCTURE -> structure(action.getAsJsonObject("structure"), child);
            case EFFECT -> applyEffect(action.getAsJsonObject("effect"), child);
            case IMPULSE -> applyImpulse(action.getAsJsonObject("impulse"), child);
            case MESSAGE -> sendMessage(action, child);
            case TIME -> setTime(action, child);
            case DIFFICULTY -> setDifficulty(action, child);
        }
    }

    public enum Operation {
        COMMAND, ITEM, BLOCK, ENTITY, REPEAT, RANDOM, FILL, EXPLOSION, SOUND, PARTICLE,
        STRUCTURE, EFFECT, IMPULSE, MESSAGE, TIME, DIFFICULTY;

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    protected C commandContext(C context, C child) {
        return child;
    }

    protected abstract void explosion(JsonObject explosion, C context);
    protected abstract void sendMessage(JsonObject action, C context);
    protected abstract void setTime(JsonObject action, C context);
    protected abstract void setDifficulty(JsonObject action, C context);

    protected abstract void schedule(ServerLevel level, long time, Runnable action);
    protected abstract void logFailure(String action, C context, RuntimeException failure);
    protected abstract String dimensionId(ServerLevel level);
    protected abstract CommandSourceStack commandSource(C context);
    protected abstract Logger logger();
    protected abstract String sourceLabel();
    protected abstract Optional<BlockPos> actionOrigin(JsonObject action, C context);
    protected abstract List<Entity> resolveTargets(JsonObject operation, C context);
    protected abstract void syncVelocity(Entity target);
    protected abstract boolean validEffectId(JsonObject effect, String rawId);
    protected abstract void placeStructure(JsonObject placement, C context, BlockPos worldCenter);
    protected abstract String replaceLookVector(String value, C context);
    protected abstract String leverFacing(Player player);

    protected String replaceCustomTemplates(String value, C context) { return value; }
    protected abstract String textComponent(String raw, C context);
    protected abstract String convertTextComponentJson(String raw, C context);
    protected abstract int[] parsePlayerOffset(String value, @Nullable Player player);
    protected abstract String evaluateVector(String resolved, String originalBody, C context);

    protected String normalizeNbt(String value, C context) { return value; }
    protected @Nullable int[] customOffset(String offset, C context) { return null; }
    protected boolean fillCustomVolume(JsonObject fill, C context, BlockPos origin, String id,
                                       int xSize, int ySize, int zSize) { return false; }

    private static final String[] NEGATIVE_POTION_EFFECTS = {
            "minecraft:slowness",
            "minecraft:instant_damage",
            "minecraft:blindness",
            "minecraft:hunger",
            "minecraft:weakness",
            "minecraft:poison",
            "minecraft:wither",
            "minecraft:unluck"
    };

    private static final String[] POSITIVE_POTION_EFFECTS = {
            "minecraft:speed",
            "minecraft:haste",
            "minecraft:strength",
            "minecraft:instant_health",
            "minecraft:jump_boost",
            "minecraft:regeneration",
            "minecraft:resistance",
            "minecraft:fire_resistance",
            "minecraft:water_breathing",
            "minecraft:invisibility",
            "minecraft:night_vision",
            "minecraft:absorption",
            "minecraft:saturation",
            "minecraft:glowing"
    };

    private static final RandomEnchantment[] RANDOM_ENCHANTMENTS = {
            new RandomEnchantment("minecraft:aqua_affinity", 1),
            new RandomEnchantment("minecraft:bane_of_arthropods", 5),
            new RandomEnchantment("minecraft:binding_curse", 1),
            new RandomEnchantment("minecraft:blast_protection", 4),
            new RandomEnchantment("minecraft:breach", 4),
            new RandomEnchantment("minecraft:channeling", 1),
            new RandomEnchantment("minecraft:density", 5),
            new RandomEnchantment("minecraft:depth_strider", 3),
            new RandomEnchantment("minecraft:efficiency", 5),
            new RandomEnchantment("minecraft:feather_falling", 4),
            new RandomEnchantment("minecraft:fire_aspect", 2),
            new RandomEnchantment("minecraft:fire_protection", 4),
            new RandomEnchantment("minecraft:flame", 1),
            new RandomEnchantment("minecraft:fortune", 3),
            new RandomEnchantment("minecraft:frost_walker", 2),
            new RandomEnchantment("minecraft:impaling", 5),
            new RandomEnchantment("minecraft:infinity", 1),
            new RandomEnchantment("minecraft:knockback", 2),
            new RandomEnchantment("minecraft:looting", 3),
            new RandomEnchantment("minecraft:loyalty", 3),
            new RandomEnchantment("minecraft:luck_of_the_sea", 3),
            new RandomEnchantment("minecraft:lure", 3),
            new RandomEnchantment("minecraft:mending", 1),
            new RandomEnchantment("minecraft:multishot", 1),
            new RandomEnchantment("minecraft:piercing", 4),
            new RandomEnchantment("minecraft:power", 5),
            new RandomEnchantment("minecraft:projectile_protection", 4),
            new RandomEnchantment("minecraft:protection", 4),
            new RandomEnchantment("minecraft:punch", 2),
            new RandomEnchantment("minecraft:quick_charge", 3),
            new RandomEnchantment("minecraft:respiration", 3),
            new RandomEnchantment("minecraft:riptide", 3),
            new RandomEnchantment("minecraft:sharpness", 5),
            new RandomEnchantment("minecraft:silk_touch", 1),
            new RandomEnchantment("minecraft:smite", 5),
            new RandomEnchantment("minecraft:soul_speed", 3),
            new RandomEnchantment("minecraft:sweeping_edge", 3),
            new RandomEnchantment("minecraft:swift_sneak", 3),
            new RandomEnchantment("minecraft:thorns", 3),
            new RandomEnchantment("minecraft:unbreaking", 3),
            new RandomEnchantment("minecraft:vanishing_curse", 1),
            new RandomEnchantment("minecraft:wind_burst", 3)
    };

    protected String replaceCalc(String value, C context) {
        int start = value.indexOf("#calc(");
        while (start >= 0) {
            int open = start + "#calc(".length() - 1;
            int close = findMatchingParen(value, open);
            if (close < 0) {
                break;
            }

            String body = value.substring(open + 1, close);
            if (body.contains("#calc(")) {
                start = value.indexOf("#calc(", start + 1);
                continue;
            }

            String resolved = applyTemplatesForCalc(body, context);
            String replacement = resolved.contains("[") || resolved.contains("#pLookVector")
                    ? evaluateVector(resolved, body, context)
                    : formatNumber(evaluateArithmeticExpression(resolved));
            value = value.substring(0, start) + replacement + value.substring(close + 1);
            start = value.indexOf("#calc(");
        }

        return value;
    }

    protected String replaceLegacyTemplates(String value, C context) {
        value = replaceRandom(value, context.random());
        value = replaceRandomList(value, context);
        if (context.repeatIndex() >= 0) {
            value = value.replace("#index", Integer.toString(context.repeatIndex()));
        }
        value = replaceCalc(value, context);
        value = replaceLookVector(value, context);
        value = replaceLaunchMotion(value, context);
        value = replaceFireworksRocket(value, context.random());
        value = replacePotionEffectTemplates(value, context);
        value = value.replace("#bPosX", Integer.toString(context.defaultPos().getX()));
        value = value.replace("#bPosY", Integer.toString(context.defaultPos().getY()));
        value = value.replace("#bPosZ", Integer.toString(context.defaultPos().getZ()));
        value = replaceCustomTemplates(value, context);
        if (context.player() != null) {
            value = value.replace("#pName", context.player().getName().getString());
            value = value.replace("#pUUID", context.player().getUUID().toString());
            value = value.replace("#pYaw+180f", formatNumber(context.player().getYRot() + 180.0) + "f");
            value = value.replace("#pYaw", formatNumber(context.player().getYRot()) + "f");
            value = value.replace("#pPitch", formatNumber(context.player().getXRot()) + "f");
            value = value.replace("#pSignRotation", Integer.toString(playerSignRotation(context.player())));
            value = value.replace("#pLeverFacing", leverFacing(context.player()));
        }
        return value;
    }

    private static final Pattern RANDOM_PATTERN = Pattern.compile("#(?:random|rand)\\(\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)\\s*\\)");

    protected void executeElement(JsonElement element, C context) {
        if (element == null || element.isJsonNull()) {
            return;
        }

        if (element.isJsonArray()) {
            JsonArray children = element.getAsJsonArray();
            for (int i = 0; i < children.size(); i++) {
                executeElement(children.get(i), context.child("[" + i + "]"));
            }
            return;
        }

        if (!element.isJsonObject()) {
            throw new IllegalArgumentException(sourceLabel() + " must be an object or array");
        }

        JsonObject action = element.getAsJsonObject();

        if (action.has("delay")) {
            int delay = Math.max(0, getInt(action, "delay", 0, context));
            if (delay > 0) {
                scheduleDelayed(context, delay, () -> dispatch(action, context));
                return;
            }
        }

        dispatch(action, context);
    }

    protected void scheduleDelayed(C context, int ticks, Runnable runnable) {
        long executeAt = context.level().getGameTime() + ticks;
        schedule(context.level(), executeAt, () -> {
            try {
                runnable.run();
            } catch (RuntimeException exception) {
                logFailure("delayed action", context, exception);
            }
        });
    }

    protected void runAction(String action, C context, Runnable runnable) {
        try {
            runnable.run();
        } catch (RuntimeException exception) {
            logFailure(action, context, exception);
        }
    }

    protected void runCommand(JsonObject action, C context) {
        Optional<BlockPos> origin = actionOrigin(action, context);
        if (origin.isEmpty()) {
            return;
        }

        String command = evaluateString(action.get("command"), context);
        runAtBlock(command, context, origin.get());
    }

    protected Vec3 resolveOffset(JsonObject action, C context) {
        Vec3 offset = Vec3.ZERO;
        if (action.has("posOffset")) {
            JsonElement value = action.get("posOffset");
            if (value.isJsonArray()) {
                offset = readVector(value.getAsJsonArray(), context.child(".posOffset"));
            } else {
                String expression = evaluateString(value, context.child(".posOffset"));
                if (expression.startsWith("#pOffset(") && expression.endsWith(")")) {
                    int[] rotated = parsePlayerOffset(expression, context.player());
                    offset = new Vec3(rotated[0], 0, rotated[1]);
                } else {
                    int[] custom = customOffset(expression, context);
                    offset = custom == null ? parseVectorString(expression, context)
                            : new Vec3(custom[0], custom[1], custom[2]);
                }
            }
        }
        return offset.add(axisOffset(action, context));
    }

    private Vec3 axisOffset(JsonObject action, C context) {
        return new Vec3(getDouble(action, "x", 0, context), getDouble(action, "y", 0, context),
                getDouble(action, "z", 0, context));
    }

    private Vec3 impulseVector(JsonObject action, C context) {
        if (!action.has("vector")) {
            return axisOffset(action, context);
        }
        JsonElement value = action.get("vector");
        C vectorContext = context.child(".vector");
        if (value.isJsonArray()) {
            return readVector(value.getAsJsonArray(), vectorContext);
        }
        return parseVectorString(evaluateString(value, vectorContext), vectorContext);
    }

    private Vec3 readVector(JsonArray values, C context) {
        if (values.size() != 3) {
            throw new IllegalArgumentException("Expected three vector components at " + context.path());
        }
        for (JsonElement value : values) {
            if (!value.isJsonPrimitive() || value.getAsJsonPrimitive().isBoolean()) {
                throw new IllegalArgumentException("Expected a number or expression at " + context.path());
            }
        }
        return new Vec3(evaluateNumberOrFallback(values.get(0), 0, context.child("[0]")),
                evaluateNumberOrFallback(values.get(1), 0, context.child("[1]")),
                evaluateNumberOrFallback(values.get(2), 0, context.child("[2]")));
    }

    private Vec3 parseVectorString(String value, C context) {
        value = value.trim();
        if (value.startsWith("#circleOffset(") && value.endsWith(")")) {
            double[] offset = randomCircleOffset(value, context.random());
            return new Vec3(offset[0], offset[1], offset[2]);
        }
        boolean bracketed = value.startsWith("[") && value.endsWith("]");
        if (bracketed || (value.startsWith("(") && value.endsWith(")"))) {
            value = value.substring(1, value.length() - 1);
        }
        List<String> parts = splitTopLevel(value, ',');
        return new Vec3(legacyAxis(parts, 0, bracketed, context), legacyAxis(parts, 1, bracketed, context),
                legacyAxis(parts, 2, bracketed, context));
    }

    private double legacyAxis(List<String> parts, int index, boolean bracketed, C context) {
        if (index >= parts.size()) {
            return 0;
        }
        String part = parts.get(index);
        if (bracketed && (part.endsWith("d") || part.endsWith("f"))) {
            part = part.substring(0, part.length() - 1);
        }
        return parseLegacyNumber(part, context);
    }

    private BlockPos gridOffset(JsonObject action, C context) {
        Vec3 offset = resolveOffset(action, context);
        return new BlockPos((int) Math.round(offset.x), (int) Math.round(offset.y), (int) Math.round(offset.z));
    }

    private void dropItem(JsonObject item, C context) {
        Optional<BlockPos> origin = actionOrigin(item, context);
        if (origin.isEmpty()) {
            return;
        }
        String id = resolveItemId(getString(item, "type", getString(item, "id", "minecraft:air", context.random()), context.random()), context);
        int amount = Math.max(1, getInt(item, "amount", 1, context));
        JsonElement components = item.get("components");
        String suffix = components == null || components.isJsonObject() ? ""
                : toItemComponents(evaluateString(components, context.random()), context);
        String patch = components != null && components.isJsonObject() ? rawData(components, context) : null;
        String nbt = item.has("nbt") ? rawData(item.get("nbt"), context) : null;
        spawnParsedItem(id + suffix, patch, nbt, amount, item, context, origin.get());
    }

    private void spawnParsedItem(String itemString, String patch, String nbt, int amount, JsonObject item,
                                 C context, BlockPos origin) {
        try {
            Vec3 position = pointOrigin(item, context, origin, true).add(resolveOffset(item, context));
            var registries = context.level().registryAccess();
            ItemStack baseStack = ItemDataFormat.parseItem(registries, itemString);
            if (patch != null) {
                ItemDataFormat.applyComponents(baseStack, patch, registries);
            }
            if (nbt != null && !nbt.isBlank()) {
                ItemDataFormat.applyItemData(baseStack, nbt, registries);
            }
            if (baseStack.isEmpty()) {
                return;
            }
            int maxStackSize = baseStack.getMaxStackSize();
            if (maxStackSize < 1) {
                throw new IllegalArgumentException("Item max stack size must be positive");
            }
            int remaining = amount;
            while (remaining > 0) {
                int stackSize = Math.min(remaining, maxStackSize);
                ItemStack stack = baseStack.copyWithCount(stackSize);
                double[] motion = randomItemMotionValues(context);
                ItemEntity entity = new ItemEntity(context.level(), position.x, position.y, position.z, stack, motion[0], motion[1], motion[2]);
                context.level().addFreshEntity(entity);
                remaining -= stackSize;
            }
        } catch (CommandSyntaxException | RuntimeException exception) {
            logFailure("parse item '" + itemString + "'", context, exception instanceof RuntimeException runtimeException ? runtimeException : new IllegalArgumentException(exception));
        }
    }

    private void setBlock(JsonObject block, C context) {
        Optional<BlockPos> origin = actionOrigin(block, context);
        if (origin.isEmpty()) {
            return;
        }
        String id = getString(block, "type", getString(block, "id", "minecraft:air", context.random()), context.random());
        String state = block.has("state") ? evaluateString(block.get("state"), context) : "";
        String nbt = block.has("nbt") ? rawCommandValue(block.get("nbt"), context) : "";
        BlockPos target = origin.get().offset(gridOffset(block, context));
        Runnable placed = afterBlockPlacement(block, context, origin.get(), target, id);
        if (placed != null) {
            nbt = "";
        }
        String mode = getString(block, "mode", "replace", context.random());
        String command = String.format(Locale.ROOT, "setblock ~ ~ ~ %s%s%s %s", id, state, nbt, mode);
        runAtBlock(command, context, target);

        if (placed != null) {
            placed.run();
        }
        if (block.has("lootTable")) {
            runAtBlock("loot replace block ~ ~ ~ container.0 loot " + evaluateString(block.get("lootTable"), context), context, target);
        }
    }

    /** A mod-specific placement payload takes precedence over raw block-entity NBT. */
    protected @Nullable Runnable afterBlockPlacement(JsonObject block, C context, BlockPos origin, BlockPos target, String id) {
        return null;
    }

    protected void summonEntity(JsonObject entity, C context) {
        Optional<BlockPos> origin = actionOrigin(entity, context);
        if (origin.isEmpty()) {
            return;
        }

        String type = namespaced(resolveTemplate(getString(entity, "type", "minecraft:pig", context.random()), context));
        int amount = Math.max(0, getInt(entity, "amount", 1, context));

        for (int i = 0; i < amount; i++) {
            C entityContext = context.child("#" + i);
            Vec3 pos = pointOrigin(entity, entityContext, origin.get(), false).add(resolveOffset(entity, entityContext));
            String nbt = entity.has("nbt") ? " " + rawCommandValue(entity.get("nbt"), entityContext) : "";
            if (type.equals("minecraft:falling_block") && nbt.contains("BlockState")
                    && !nbt.contains("Time:") && !nbt.contains("\"Time\":")) {
                nbt = nbt.substring(0, nbt.length() - 1) + ",Time:1}";
            }
            runAtPosition("summon " + type + " ~ ~ ~" + nbt, entityContext, pos);
        }
    }

    protected void fill(JsonObject fill, C context) {
        Optional<BlockPos> origin = actionOrigin(fill, context);
        if (origin.isEmpty()) {
            return;
        }
        String id = getString(fill, "type", getString(fill, "id", "minecraft:air", context.random()), context.random());
        int xSize = Math.max(1, getInt(fill, "xSize", 1, context));
        int ySize = Math.max(1, getInt(fill, "ySize", 1, context));
        int zSize = Math.max(1, getInt(fill, "zSize", 1, context));

        if (fillCustomVolume(fill, context, origin.get(), id, xSize, ySize, zSize)) {
            return;
        }

        BlockPos start = origin.get().offset(gridOffset(fill, context));
        String end = formatRelative(xSize - 1) + " " + formatRelative(ySize - 1) + " " + formatRelative(zSize - 1);
        runAtBlock("fill ~ ~ ~ " + end + " " + id + " replace", context, start);
    }

    protected float parseExplosionPower(JsonObject explosion, C context) {
        String key = explosion.has("size") ? "size" : "power";
        float power = (float) getDouble(explosion, key, 4.0, context);
        if (power <= 0.0F) {
            throw new IllegalArgumentException("explosion " + key + " must be greater than 0");
        }
        return power;
    }

    protected void triggerExplosion(C context, Vec3 position, int fuse, float power) {
        ServerLevel level = context.level();
        if (fuse == 0) {
            runExplosion(level, context, position, power);
        } else if (Math.abs(power - 4.0F) < 0.001F) {
            PrimedTnt tnt = new PrimedTnt(level, position.x(), position.y(), position.z(), context.player());
            tnt.setFuse(fuse);
            level.addFreshEntity(tnt);
        } else {
            scheduleDelayed(context, fuse, () -> runExplosion(level, context, position, power));
        }
    }

    private void runExplosion(ServerLevel level, C context, Vec3 position, float power) {
        level.explode(
                context.player(),
                Explosion.getDefaultDamageSource(level, context.player()),
                null,
                position.x(),
                position.y(),
                position.z(),
                power,
                false,
                Level.ExplosionInteraction.TNT
        );
    }

    protected void applyEffect(JsonObject effect, C context) {
        MobEffectInstance instance = parseEffect(effect, context);
        for (Entity target : resolveTargets(effect, context)) {
            if (target instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(instance));
            }
        }
    }

    protected MobEffectInstance parseEffect(JsonObject effect, C context) {
        String rawId = getString(effect, "id", getString(effect, "type", "", context.random()), context.random());
        if (!validEffectId(effect, rawId)) {
            throw new IllegalArgumentException("effect requires id");
        }
        String id = namespaced(resolveTemplate(rawId, context));
        MobEffect mobEffect = BuiltInRegistries.MOB_EFFECT.getOptional(Identifier.parse(id))
                .orElseThrow(() -> new IllegalArgumentException("Unknown effect '" + id + "'"));
        int duration = Math.max(0, getInt(effect, "duration", 100, context));
        int amplifier = Math.max(0, getInt(effect, "amplifier", 0, context));
        boolean particles = !effect.has("particles") || effect.get("particles").getAsBoolean();
        var holder = BuiltInRegistries.MOB_EFFECT.wrapAsHolder(mobEffect);
        return new MobEffectInstance(holder, duration, amplifier, false, particles, true);
    }

    protected void applyImpulse(JsonObject impulse, C context) {
        Vec3 velocity = impulseVector(impulse, context);
        for (Entity target : resolveTargets(impulse, context)) {
            target.setDeltaMovement(target.getDeltaMovement().add(velocity));
            syncVelocity(target);
        }
    }

    protected void sound(JsonObject sound, C context) {
        Optional<BlockPos> origin = actionOrigin(sound, context);
        if (origin.isEmpty()) {
            return;
        }

        String id = getString(sound, "type", getString(sound, "id", "minecraft:block.note_block.pling", context.random()), context.random());
        Vec3 position = pointOrigin(sound, context, origin.get(), true).add(resolveOffset(sound, context));
        runAtPosition("playsound " + id + " master @a ~ ~ ~", context, position);
    }

    protected void particle(JsonObject particle, C context) {
        Optional<BlockPos> origin = actionOrigin(particle, context);
        if (origin.isEmpty()) {
            return;
        }

        String id = getString(particle, "type", getString(particle, "id", "minecraft:happy_villager", context.random()), context.random());
        int amount = Math.max(1, getInt(particle, "amount", getInt(particle, "particleAmount", 1, context), context));
        Vec3 position = pointOrigin(particle, context, origin.get(), true).add(resolveOffset(particle, context));
        runAtPosition("particle " + id + " ~ ~ ~ 0 0 0 0 " + amount, context, position);
    }

    protected void structure(JsonObject structure, C context) {
        JsonObject placement = structure.deepCopy();
        if (placement.has("rotation")) {
            placement.addProperty("rotation", evaluateString(placement.get("rotation"), context));
        }

        Optional<BlockPos> origin = actionOrigin(placement, context);
        if (origin.isPresent()) {
            placeStructure(placement, context, origin.get().offset(gridOffset(placement, context)));
        }
    }

    protected void repeat(JsonObject repeat, C context) {
        if (!repeat.has("drops")) {
            return;
        }

        JsonElement drops = repeat.get("drops");
        if (drops == null || drops.isJsonNull()) {
            return;
        }

        int amount = Math.max(0, getInt(repeat, "amount", 1, context));
        for (int i = 0; i < amount; i++) {
            executeElement(drops, context.withRepeatIndex(i).child("[" + i + "]").child(".drops"));
        }
    }

    protected void random(JsonObject random, C context) {
        JsonArray drops = random.getAsJsonArray("drops");
        if (drops == null || drops.isEmpty()) {
            return;
        }

        int amount = random.has("amount") ? Math.min(drops.size(), Math.max(0, getInt(random, "amount", 1, context))) : 1;
        List<Integer> remaining = new ArrayList<>();
        for (int i = 0; i < drops.size(); i++) {
            remaining.add(i);
        }

        for (int i = 0; i < amount; i++) {
            int remainingIndex = context.random().nextInt(remaining.size());
            int dropIndex = remaining.remove(remainingIndex);
            executeElement(drops.get(dropIndex), context.child(".drops[" + dropIndex + "]"));
        }
    }

    protected void runAtBlock(String command, C context) {
        runAtBlock(command, context, context.defaultPos());
    }

    protected void runAtBlock(String command, C context, BlockPos origin) {
        runAtPosition(command, context, Vec3.atBottomCenterOf(origin));
    }

    protected void runAtPosition(String command, C context, Vec3 origin) {
        String dimension = dimensionId(context.level());
        // toPlainString also handles fractional coordinates small enough to use exponent notation.
        String fullCommand = "execute in " + dimension + " positioned "
                + coordinate(origin.x) + " " + coordinate(origin.y) + " " + coordinate(origin.z) + " run " + command;

        try {
            context.level().getServer().getCommands().performPrefixedCommand(commandSource(context), fullCommand);
        } catch (RuntimeException exception) {
            logFailure("run command '" + fullCommand + "'", context, exception);
        }
    }

    private static String coordinate(double value) {
        return java.math.BigDecimal.valueOf(value).toPlainString();
    }

    protected Optional<Vec3> resolveActionPosition(JsonObject action, C context) {
        return actionOrigin(action, context)
                .map(origin -> pointOrigin(action, context, origin, true).add(resolveOffset(action, context)));
    }

    private Vec3 pointOrigin(JsonObject action, C context, BlockPos origin, boolean centerBlock) {
        Player player = context.player();
        Vec3 playerPosition = player == null ? null : new Vec3(player.getX(), player.getY(), player.getZ());
        return pointOrigin(action, origin, playerPosition, centerBlock);
    }

    static Vec3 pointOrigin(JsonObject action, BlockPos origin, @Nullable Vec3 playerPosition, boolean centerBlock) {
        if (playerPosition != null && usesPlayerAnchor(action)) {
            return playerPosition;
        }
        return centerBlock ? Vec3.atCenterOf(origin)
                : Vec3.atBottomCenterOf(origin);
    }

    private static boolean usesPlayerAnchor(JsonObject action) {
        JsonElement anchor = action.has("pos") ? action.get("pos") : action.get("anchor");
        if (anchor == null) {
            return false;
        }
        String name = anchor.getAsString().trim();
        return name.equalsIgnoreCase("player") || name.equalsIgnoreCase("#pPos");
    }

    protected String rawCommandValue(JsonElement element, C context) {
        return normalizeNbt(rawData(element, context), context);
    }

    private String rawData(JsonElement element, C context) {
        String raw = element.isJsonObject() ? element.toString() : evaluateString(element, context.random());
        return legacyNbtBody(raw, context);
    }

    protected String toItemComponents(String rawComponents, C context) {
        rawComponents = rawComponents.trim();
        if (rawComponents.isEmpty() || rawComponents.equals("{}")) {
            return "";
        }
        if (rawComponents.startsWith("[") && rawComponents.endsWith("]")) {
            return rawComponents;
        }

        if (rawComponents.startsWith("{") && rawComponents.endsWith("}")) {
            rawComponents = rawComponents.substring(1, rawComponents.length() - 1);
        }
        if (rawComponents.startsWith("(") && rawComponents.endsWith(")")) {
            rawComponents = rawComponents.substring(1, rawComponents.length() - 1);
        }

        List<String> components = new ArrayList<>();
        Map<String, String> props = parseLegacyProps(rawComponents);

        if (props.containsKey("custom_name")) {
            components.add("minecraft:custom_name=" + textComponent(props.get("custom_name"), context));
        }
        if (props.containsKey("item_name")) {
            components.add("minecraft:item_name=" + textComponent(props.get("item_name"), context));
        }
        if (props.containsKey("enchantments")) {
            components.add("minecraft:enchantments=" + enchantmentComponent(props.get("enchantments"), context));
        }
        if (props.containsKey("stored_enchantments")) {
            components.add("minecraft:stored_enchantments=" + enchantmentComponent(props.get("stored_enchantments"), context));
        }
        if (props.containsKey("potion_contents")) {
            components.add("minecraft:potion_contents=" + potionContentsComponent(props.get("potion_contents"), context));
        }

        if (components.isEmpty()) {
            logger().warn(sourceLabel() + " {} has unsupported item components '{}' at {}; dropping components", context.id(), rawComponents, context.path());
            return "";
        }

        return "[" + String.join(",", components) + "]";
    }

    protected String enchantmentComponent(String rawEnchantments, C context) {
        rawEnchantments = rawEnchantments.trim();
        if (rawEnchantments.startsWith("#")) {
            return switch (rawEnchantments) {
                case "#randEnchantment" -> randomEnchantmentComponent(context);
                case "#luckyBowEnchantments" -> "{\"minecraft:power\":5,\"minecraft:punch\":2,\"minecraft:flame\":1,\"minecraft:infinity\":1}";
                case "#luckyCrossbowEnchantments" -> "{\"minecraft:quick_charge\":3,\"minecraft:multishot\":1,\"minecraft:unbreaking\":3}";
                case "#luckyTridentEnchantments" -> "{\"minecraft:loyalty\":3,\"minecraft:impaling\":5,\"minecraft:unbreaking\":3}";
                case "#luckySwordEnchantments" -> "{\"minecraft:sharpness\":5,\"minecraft:looting\":3,\"minecraft:unbreaking\":3}";
                case "#luckyToolEnchantments", "#luckyAxeEnchantments" -> "{\"minecraft:efficiency\":5,\"minecraft:fortune\":3,\"minecraft:unbreaking\":3}";
                case "#luckyFishingRodEnchantments" -> "{\"minecraft:luck_of_the_sea\":3,\"minecraft:lure\":3,\"minecraft:unbreaking\":3}";
                case "#luckyHelmetEnchantments", "#luckyChestplateEnchantments", "#luckyLeggingsEnchantments", "#luckyBootsEnchantments" -> "{\"minecraft:protection\":4,\"minecraft:unbreaking\":3}";
                default -> {
                    logger().warn(sourceLabel() + " {} uses unsupported enchantment template '{}' at {}; using empty enchantments", context.id(), rawEnchantments, context.path());
                    yield "{}";
                }
            };
        }

        return legacyNbtBody(evaluateString(new JsonPrimitive(rawEnchantments), context.random()), context);
    }

    protected String randomEnchantmentComponent(C context) {
        RandomEnchantment enchantment = RANDOM_ENCHANTMENTS[context.random().nextInt(RANDOM_ENCHANTMENTS.length)];
        int level = 1 + context.random().nextInt(enchantment.maxLevel());

        return "{\"" + enchantment.id() + "\":" + level + "}";
    }

    protected static String stripParens(String value) {
        value = value.trim();
        if (value.startsWith("(") && value.endsWith(")")) {
            return value.substring(1, value.length() - 1);
        }

        return value;
    }

    protected static Map<String, String> parseLegacyProps(String legacyDrop) {
        Map<String, String> props = new HashMap<>();
        for (String prop : splitTopLevel(legacyDrop, ',')) {
            int equalsIndex = prop.indexOf('=');
            if (equalsIndex > 0) {
                props.put(prop.substring(0, equalsIndex).trim(), prop.substring(equalsIndex + 1).trim());
            }
        }

        return props;
    }

    protected static List<String> splitTopLevel(String value, char delimiter) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        boolean quoted = false;
        int start = 0;

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"' && (i == 0 || value.charAt(i - 1) != '\\')) {
                quoted = !quoted;
            } else if (!quoted && (c == '(' || c == '[' || c == '{')) {
                depth++;
            } else if (!quoted && (c == ')' || c == ']' || c == '}')) {
                depth--;
            } else if (!quoted && depth == 0 && c == delimiter) {
                parts.add(value.substring(start, i).trim());
                start = i + 1;
            }
        }

        parts.add(value.substring(start).trim());
        parts.removeIf(String::isEmpty);
        return parts;
    }

    protected double parseLegacyNumber(String value, C context) {
        return evaluateArithmeticExpression(replaceLegacyTemplates(value, context).trim());
    }

    protected String applyTemplatesForCalc(String value, C context) {
        value = replaceRandom(value, context.random());
        if (context.repeatIndex() >= 0) {
            value = value.replace("#index", Integer.toString(context.repeatIndex()));
        }
        return value.trim();
    }

    protected double[] randomCircleOffset(String value, C context) {
        return randomCircleOffset(value, context.random());
    }

    protected static double[] randomCircleOffset(String value, RandomSource random) {
        String body = value.substring("#circleOffset(".length(), value.length() - 1);
        List<String> parts = splitTopLevel(body, ',');
        double minRadius = 0.0;
        double maxRadius = parts.isEmpty() ? 0.0 : Double.parseDouble(replaceRandom(parts.get(0), random));

        if (parts.size() > 1) {
            minRadius = maxRadius;
            maxRadius = Double.parseDouble(replaceRandom(parts.get(1), random));
        }

        double radius = minRadius + random.nextDouble() * (maxRadius - minRadius);
        double angle = random.nextDouble() * Math.PI * 2.0;
        return new double[] {Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius};
    }

    protected static String replaceFireworksRocket(String value, RandomSource random) {
        String marker = "#randFireworksRocket";
        if (!value.contains(marker)) {
            return value;
        }

        String[] shapes = {"small_ball", "large_ball", "star", "creeper", "burst"};
        String shape = shapes[random.nextInt(shapes.length)];
        int colors = random.nextInt(0x1000000);
        boolean trail = random.nextBoolean();
        boolean twinkle = random.nextBoolean();
        int flight = 1 + random.nextInt(2);
        String replacement = "{fireworks:{explosions:[{shape:\"" + shape + "\",colors:[" + colors + "],has_trail:" + trail + "b,has_twinkle:" + twinkle + "b}],flight_duration:" + flight + "b}}";

        return value.replace(marker, replacement);
    }

    protected static int playerSignRotation(Player player) {
        return Math.floorMod((int) Math.round((player.getYRot() + 180.0) / 22.5), 16);
    }

    protected String replaceLaunchMotion(String value, C context) {
        String marker = "#randLaunchMotion";
        int start = value.indexOf(marker);
        while (start >= 0) {
            int end = start + marker.length();
            double power = 0.7;
            double upwardBoost = 0.6;

            if (end < value.length() && value.charAt(end) == '(') {
                int close = value.indexOf(')', end);
                if (close > end) {
                    List<String> args = splitTopLevel(value.substring(end + 1, close), ',');
                    if (!args.isEmpty()) {
                        power = Double.parseDouble(replaceRandom(args.get(0), context.random()));
                    }
                    if (args.size() > 1) {
                        upwardBoost = Double.parseDouble(replaceRandom(args.get(1), context.random())) / 20.0;
                    }
                    end = close + 1;
                }
            }

            String replacement = randomLaunchMotion(context, power, upwardBoost);
            value = value.substring(0, start) + replacement + value.substring(end);
            start = value.indexOf(marker, start + replacement.length());
        }

        return value;
    }

    protected String randomLaunchMotion(C context, double power, double upwardBoost) {
        RandomSource random = context.random();
        double x;
        double y;
        double z;
        double length;

        do {
            x = random.nextDouble() * 2.0 - 1.0;
            z = random.nextDouble() * 2.0 - 1.0;
            y = random.nextDouble();
            length = Math.sqrt(x * x + y * y + z * z);
        } while (length < 1e-6);

        x /= length;
        y /= length;
        z /= length;

        double magnitude = power * random.nextDouble() * (1.0 + upwardBoost);
        x *= magnitude;
        y *= magnitude;
        z *= magnitude;

        return "[" + formatNumber(x) + "d," + formatNumber(y) + "d," + formatNumber(z) + "d]";
    }

    private String legacyNbtBody(String value, C context) {
        value = replaceLegacyTemplates(value, context).trim();
        if (value.startsWith("{") && value.endsWith("}")) {
            return convertJsonCustomNames(value, context);
        }
        if (value.startsWith("(") && value.endsWith(")")) {
            value = value.substring(1, value.length() - 1);
        }
        value = convertLegacyComponents(value, context);
        value = convertLegacyCustomName(value, context);
        value = convertLegacyBlockStateNames(value);
        value = convertLegacyResourceFields(value);
        return "{" + toSnbt(value) + "}";
    }

    protected double[] randomItemMotionValues(C context) {
        double x = (context.random().nextDouble() - context.random().nextDouble()) * 0.1;
        double y = context.random().nextDouble() * 0.05 + 0.2;
        double z = (context.random().nextDouble() - context.random().nextDouble()) * 0.1;
        return new double[] {x, y, z};
    }

    protected static String namespaced(String id) {
        if (id == null || id.isBlank()) {
            return "minecraft:air";
        }
        if (id.startsWith("#randList(") && id.endsWith(")")) {
            String body = id.substring("#randList(".length(), id.length() - 1);
            List<String> values = splitTopLevel(body, ',');
            return namespaced(values.get(new java.util.Random().nextInt(values.size())));
        }
        return id.contains(":") ? id : "minecraft:" + id;
    }

    protected String resolveItemId(String id, C context) {
        id = resolveTemplate(id, context);
        if (id.equals("#randSpawnEgg")) {
            String[] eggs = {
                    "minecraft:zombie_spawn_egg",
                    "minecraft:skeleton_spawn_egg",
                    "minecraft:creeper_spawn_egg",
                    "minecraft:spider_spawn_egg",
                    "minecraft:cow_spawn_egg",
                    "minecraft:pig_spawn_egg",
                    "minecraft:sheep_spawn_egg",
                    "minecraft:chicken_spawn_egg",
                    "minecraft:villager_spawn_egg",
                    "minecraft:slime_spawn_egg"
            };
            return eggs[context.random().nextInt(eggs.length)];
        }
        if (id.equals("#randColor_wool")) {
            return "minecraft:" + randomColor(context) + "_wool";
        }
        if (id.equals("#randColor_terracotta")) {
            return "minecraft:" + randomColor(context) + "_terracotta";
        }
        if (id.equals("#randColor_dye")) {
            return "minecraft:" + randomColor(context) + "_dye";
        }

        return namespaced(id);
    }

    protected String randomColor(C context) {
        String[] colors = {
                "white",
                "orange",
                "magenta",
                "light_blue",
                "yellow",
                "lime",
                "pink",
                "gray",
                "light_gray",
                "cyan",
                "purple",
                "blue",
                "brown",
                "green",
                "red",
                "black"
        };
        return colors[context.random().nextInt(colors.length)];
    }

    protected String resolveTemplate(String value, C context) {
        return replaceRandomList(value, context);
    }

    protected String replaceRandomList(String value, C context) {
        String marker = "#randList(";
        int start = value.indexOf(marker);
        while (start >= 0) {
            int bodyStart = start + marker.length();
            int depth = 1;
            int end = bodyStart;
            while (end < value.length() && depth > 0) {
                char c = value.charAt(end);
                if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    depth--;
                }
                end++;
            }
            if (depth != 0) {
                return value;
            }

            String body = value.substring(bodyStart, end - 1);
            List<String> values = splitTopLevel(body, ',');
            String replacement = values.isEmpty() ? "" : unquote(values.get(context.random().nextInt(values.size())).trim());
            value = value.substring(0, start) + replacement + value.substring(end);
            start = value.indexOf(marker, start + replacement.length());
        }

        return value;
    }

    protected String convertLegacyCustomName(String value, C context) {
        Matcher matcher = Pattern.compile("CustomName=\\((text=[^)]*)\\)").matcher(value);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            matcher.appendReplacement(result, Matcher.quoteReplacement("CustomName=" + textComponent("(" + matcher.group(1) + ")", context)));
        }

        matcher.appendTail(result);
        return result.toString();
    }

    protected String convertJsonCustomNames(String value, C context) {
        value = convertJsonCustomNameField(value, "CustomName", context);
        value = convertJsonCustomNameField(value, "\"minecraft:custom_name\"", context);
        return value;
    }

    protected String convertJsonCustomNameField(String value, String fieldName, C context) {
        String marker = fieldName + ":";
        int searchFrom = 0;

        while (true) {
            int start = value.indexOf(marker, searchFrom);
            if (start < 0) {
                return value;
            }

            int jsonStart = start + marker.length();
            if (jsonStart >= value.length()) {
                return value;
            }

            char first = value.charAt(jsonStart);
            if (first == '{') {
                int close = findMatchingBrace(value, jsonStart);
                if (close < 0) {
                    return value;
                }

                String jsonObject = value.substring(jsonStart, close + 1);
                String converted = convertTextComponentJson(jsonObject, context);
                if (!converted.equals(jsonObject)) {
                    value = value.substring(0, jsonStart) + converted + value.substring(close + 1);
                }

                searchFrom = jsonStart + converted.length();
                continue;
            }

            searchFrom = start + marker.length();
        }
    }

    protected static String unescapeJsonString(String value) {
        return value
                .replace("\\\"", "\"")
                .replace("\\\\", "\\");
    }

    protected static int findMatchingBrace(String value, int openIndex) {
        int depth = 0;
        boolean quoted = false;

        for (int index = openIndex; index < value.length(); index++) {
            char current = value.charAt(index);
            if (current == '"' && (index == 0 || value.charAt(index - 1) != '\\')) {
                quoted = !quoted;
            } else if (!quoted && current == '{') {
                depth++;
            } else if (!quoted && current == '}') {
                depth--;
                if (depth == 0) {
                    return index;
                }
            }
        }

        return -1;
    }

    protected String convertLegacyComponents(String value, C context) {
        String marker = "components=(";
        int start = value.indexOf(marker);
        while (start >= 0) {
            int open = start + "components=".length();
            int close = findMatchingParen(value, open);
            if (close < 0) {
                return value;
            }

            String body = value.substring(open + 1, close);
            String replacement = "components=(" + legacyComponentsBody(body, context) + ")";
            value = value.substring(0, start) + replacement + value.substring(close + 1);
            start = value.indexOf(marker, start + replacement.length());
        }

        return value;
    }

    private String potionContentsComponent(String rawPotionContents, C context) {
        String value = replacePotionEffectTemplates(replaceLegacyTemplates(stripParens(rawPotionContents), context), context);
        return "{" + toSnbt(namespacePotionIds(value)) + "}";
    }

    protected String legacyComponentsBody(String body, C context) {
        Map<String, String> props = parseLegacyProps(body);
        List<String> components = new ArrayList<>();

        String name = props.getOrDefault("custom_name", props.get("display"));
        if (name != null) {
            components.add("\"minecraft:custom_name\"=" + textComponent(name, context));
        }
        if (props.containsKey("item_name")) {
            components.add("\"minecraft:item_name\"=" + textComponent(props.get("item_name"), context));
        }
        if (props.containsKey("enchantments")) {
            components.add("\"minecraft:enchantments\"=" + enchantmentComponent(props.get("enchantments"), context));
        }
        if (props.containsKey("stored_enchantments")) {
            components.add("\"minecraft:stored_enchantments\"=" + enchantmentComponent(props.get("stored_enchantments"), context));
        }
        if (props.containsKey("potion_contents")) {
            components.add("\"minecraft:potion_contents\"=" + potionContentsComponent(props.get("potion_contents"), context));
        }

        return String.join(",", components);
    }

    protected String replacePotionEffectTemplates(String value, C context) {
        if (value.contains("#randPotion")) {
            String[] potions = {
                    "minecraft:fire_resistance",
                    "minecraft:harming",
                    "minecraft:healing",
                    "minecraft:invisibility",
                    "minecraft:leaping",
                    "minecraft:night_vision",
                    "minecraft:poison",
                    "minecraft:regeneration",
                    "minecraft:slow_falling",
                    "minecraft:slowness",
                    "minecraft:strength",
                    "minecraft:swiftness",
                    "minecraft:water_breathing",
                    "minecraft:weakness"
            };
            value = value.replace("#randPotion", "\"" + potions[context.random().nextInt(potions.length)] + "\"");
        }

        if (value.contains("#luckyPotionEffects")) {
            value = value.replace("#luckyPotionEffects", randomPotionEffects(true, context.random()));
        }

        if (value.contains("#unluckyPotionEffects")) {
            value = value.replace("#unluckyPotionEffects", randomPotionEffects(false, context.random()));
        }

        return value;
    }

    protected static String randomPotionEffects(boolean positive, RandomSource random) {
        String[] pool = positive ? POSITIVE_POTION_EFFECTS : NEGATIVE_POTION_EFFECTS;
        int count = positive ? 7 + random.nextInt(4) : 5 + random.nextInt(3);
        List<Integer> remaining = new ArrayList<>();
        for (int index = 0; index < pool.length; index++) {
            remaining.add(index);
        }

        StringBuilder effects = new StringBuilder("[");
        int chosen = 0;

        while (chosen < count && !remaining.isEmpty()) {
            int pick = random.nextInt(remaining.size());
            String effectId = pool[remaining.remove(pick)];

            if (chosen > 0) {
                effects.append(',');
            }
            effects.append(randomPotionEffectInstance(effectId, random));
            chosen++;
        }

        effects.append(']');
        return effects.toString();
    }

    protected static String randomPotionEffectInstance(String effectId, RandomSource random) {
        int amplifier = random.nextInt(4);
        boolean instant = effectId.contains("instant");
        int duration = 0;

        if (!instant) {
            int minDuration = 3200;
            int maxDuration = 9600;
            duration = minDuration + random.nextInt(maxDuration - minDuration + 1);
        }

        return "{id:\"" + effectId + "\",amplifier:" + amplifier + "b,duration:" + duration + ",ambient:0b,show_particles:1b,show_icon:1b}";
    }

    protected static String namespacePotionIds(String value) {
        Matcher matcher = Pattern.compile("(?<![A-Za-z0-9_])potion=(?:\"([a-z0-9_./:-]+)\"|([a-z0-9_./:-]+))").matcher(value);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            String id = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            if (!id.contains(":")) {
                id = "minecraft:" + id;
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement("potion=\"" + id + "\""));
        }

        matcher.appendTail(result);
        return result.toString();
    }

    protected static String convertLegacyResourceFields(String value) {
        value = replaceResourceField(value, "id");
        value = replaceResourceField(value, "Name");
        value = replaceResourceField(value, "profession");
        value = replaceResourceField(value, "type");
        return value;
    }

    protected static String replaceResourceField(String value, String field) {
        Matcher matcher = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(field) + "=([a-z0-9_./:-]+)").matcher(value);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            String id = matcher.group(1);
            if (!id.contains(":")) {
                id = "minecraft:" + id;
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(field + "=\"" + id + "\""));
        }

        matcher.appendTail(result);
        return result.toString();
    }

    protected static String convertLegacyBlockStateNames(String value) {
        Matcher matcher = Pattern.compile("BlockState=\\(Name=([a-z0-9_:.\\-/]+)\\)").matcher(value);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            String id = matcher.group(1);
            if (!id.contains(":")) {
                id = "minecraft:" + id;
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement("BlockState=(Name=\"" + id + "\")"));
        }

        matcher.appendTail(result);
        return result.toString();
    }

    protected static String toSnbt(String value) {
        StringBuilder builder = new StringBuilder();
        boolean quoted = false;

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"' && (i == 0 || value.charAt(i - 1) != '\\')) {
                quoted = !quoted;
                builder.append(c);
            } else if (!quoted && c == '=') {
                builder.append(':');
            } else if (!quoted && c == '(') {
                builder.append('{');
            } else if (!quoted && c == ')') {
                builder.append('}');
            } else {
                builder.append(c);
            }
        }

        return builder.toString();
    }

    protected static int findMatchingParen(String value, int openIndex) {
        int depth = 0;
        boolean quoted = false;

        for (int i = openIndex; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"' && (i == 0 || value.charAt(i - 1) != '\\')) {
                quoted = !quoted;
            } else if (!quoted && c == '(') {
                depth++;
            } else if (!quoted && c == ')') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }

        return -1;
    }

    protected static String unquote(String value) {
        if (value != null && value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    protected static String formatRelative(double value) {
        if (value == 0.0) {
            return "~";
        }

        return "~" + formatNumber(value);
    }

    protected int getInt(JsonObject object, String key, int fallback, C context) {
        if (!object.has(key)) {
            return fallback;
        }

        return (int) Math.round(evaluateNumberOrFallback(object.get(key), fallback, context.child("." + key)));
    }

    protected double getDouble(JsonObject object, String key, double fallback, C context) {
        if (!object.has(key)) {
            return fallback;
        }

        return evaluateNumberOrFallback(object.get(key), fallback, context.child("." + key));
    }

    protected static String getString(JsonObject object, String key, String fallback, RandomSource random) {
        return object.has(key) ? evaluateString(object.get(key), random) : fallback;
    }

    protected double evaluateNumberOrFallback(JsonElement element, double fallback, C context) {
        if (element == null || element.isJsonNull()) {
            return fallback;
        }

        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            return element.getAsDouble();
        }

        String value = evaluateString(element, context).trim();
        if (value.isEmpty()) {
            logger().warn(sourceLabel() + " {} had empty number at {}; using fallback {}", context.id(), context.path(), fallback);
            return fallback;
        }

        try {
            return evaluateArithmeticExpression(value);
        } catch (NumberFormatException exception) {
            logger().warn(sourceLabel() + " {} had invalid number '{}' at {}; using fallback {}", context.id(), value, context.path(), fallback);
            return fallback;
        }
    }

    protected String evaluateString(JsonElement element, C context) {
        return replaceLegacyTemplates(replaceRandom(element.getAsString(), context.random()), context);
    }

    protected static String evaluateString(JsonElement element, RandomSource random) {
        return replaceRandom(element.getAsString(), random);
    }

    protected static String replaceRandom(String value, RandomSource random) {
        Matcher matcher = RANDOM_PATTERN.matcher(value);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            double min = Double.parseDouble(matcher.group(1));
            double max = Double.parseDouble(matcher.group(2));
            double rolled = min + random.nextDouble() * (max - min);
            matcher.appendReplacement(result, Matcher.quoteReplacement(formatNumber(rolled)));
        }

        matcher.appendTail(result);
        return result.toString();
    }

    protected static String formatNumber(double value) {
        if (value == Math.rint(value)) {
            return Long.toString(Math.round(value));
        }

        return Double.toString(value);
    }

    protected static double evaluateArithmeticExpression(String expression) {
        return ArithmeticExpression.evaluate(expression);
    }

    private record RandomEnchantment(String id, int maxLevel) {
    }
}
