# Polysect Drop Engine

The shared JSON action runtime for Additions and LuckyBlock. Each mod compiles
the engine into a private Java package using its own Minecraft mappings.
Players install the mod they want. There is one engine source tree and no
separate runtime mod.

## Local development

Keep the three Git checkouts side by side.

```text
polysect/
  additions/
  luckyblock/
  drop-engine/
```

Run `./gradlew buildAll` from either mod. Gradle uses the sibling engine checkout
by default. Set `-PdropEngineCheckout=/path/to/drop-engine` to use a different
working copy. Run `./gradlew check` here for the engine's standalone arithmetic
tests. The consumer builds compile the Minecraft-facing engine and exercise it
through each mod.

## Published builds

Run `./gradlew check publish` here to produce a Maven repository in
`build/maven/`. The pinned artifact is
`net.polysect:drop-engine-sources:0.3.0@zip`. It contains Java sources and the
license. A build with either of the following can use the artifact from a
filesystem path or a public Maven URL.

```sh
./gradlew buildAll -PdropEngineRepository=/path/to/drop-engine/build/maven
DROP_ENGINE_REPOSITORY=https://example.org/maven ./gradlew buildAll
```

For GitHub CI, set the `DROP_ENGINE_REPOSITORY` repository variable in both mod
repos after making the Maven directory available at a public URL. The version
is pinned in each consumer's `gradle/shared-sources.gradle`. Publish each new
engine version under a new coordinate before updating the consumers.

## Integration

`DropEngine` handles operation dispatch, scheduling, action traversal, common
operations, number evaluation, and legacy template expansion. `EngineContext`
carries the position, player, random source, and diagnostic path. The host
provides operation order and adapters for event anchors, targets, structure
placement, Minecraft APIs, and any historical format differences.

Additions owns item and projectile triggers. LuckyBlock owns luck-weighted drop
selection and custom drop data on placed blocks. Both continue to consume their
existing JSON formats.
