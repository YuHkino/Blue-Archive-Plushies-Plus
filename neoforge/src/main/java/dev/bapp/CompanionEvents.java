package dev.bapp;

import dev.bapp.core.Bond;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class CompanionEvents {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.Builder DEBUG_BUILDER = new ModConfigSpec.Builder();
    static final ModConfigSpec.BooleanValue REGISTER =
            BUILDER.define("allowCompanionRegistration", true);
    static final ModConfigSpec.BooleanValue HISTORY =
            BUILDER.define("detailedCompanionHistory", true);

    public static boolean registrationAllowed() {
        return REGISTER.get();
    }

    static boolean history() {
        return HISTORY.get();
    }

    static final ModConfigSpec.BooleanValue KEEP =
            BUILDER.comment("Return level 5 companions after death").define("keepMaxBond", true);
    public static final ModConfigSpec.BooleanValue BIND =
            BUILDER.comment(
                            "Restrict dropped plush pickup, use and removal to the holder. Formal gifts transfer ownership.")
                    .define("bindOwner", false);
    public static final ModConfigSpec.BooleanValue AUTO =
            BUILDER.comment(
                            "Automatically deliver expired drops instead of storing them at the desk")
                    .define("autoReturnExpired", false);
    public static final ModConfigSpec.BooleanValue DEBUG_BOND =
            DEBUG_BUILDER
                    .comment("Enable bond test stamps. Disabled by default.")
                    .define("enableBondTools", false);
    public static final ModConfigSpec.BooleanValue DEBUG_OP =
            DEBUG_BUILDER
                    .comment("Require permission level 2 for bond test stamps.")
                    .define("bondToolsRequireOp", true);
    static final ModConfigSpec SPEC = BUILDER.build();
    static final ModConfigSpec DEBUG_SPEC = DEBUG_BUILDER.build();

    private record Sample(Vec3 position, String world, long tick, Set<UUID> active) {}

    private static final Map<Player, Sample> samples = new WeakHashMap<>();

    private static final class Group {
        long tick;
        final Set<UUID> nearby = new HashSet<>();
        final Map<UUID, ItemStack> music = new LinkedHashMap<>();
    }

    private static final Map<Player, Group> groups = new WeakHashMap<>();

    private static void equipped(Player p, Consumer<ItemStack> action) {
        for (var stack :
                List.of(
                        p.getMainHandItem(),
                        p.getOffhandItem(),
                        p.getItemBySlot(EquipmentSlot.HEAD))) {
            if (stack.getItem() instanceof PlushItem && Companions.id(stack) != null) {
                action.accept(stack);
            }
        }
    }

    public static void tick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer server) {
            TabletAction.poll(server);
            CompanionLocate.tick(server);
        }
        var p = e.getEntity();
        if (!(p.level() instanceof ServerLevel level)
                || p.isSpectator()
                || !p.isAlive()
                || p.tickCount % 20 != 0) {
            return;
        }
        var ledger = CompanionLedger.get(level);
        ledger.returns.schedule(p);
        VariantUnlocks.tick(p);
        if (history()
                && level.dimension() == Level.END
                && (Companions.id(p.getMainHandItem()) != null
                        || Companions.id(p.getOffhandItem()) != null
                        || Companions.id(p.getItemBySlot(EquipmentSlot.HEAD)) != null)
                && level.hasChunkAt(p.blockPosition())
                && level.structureManager()
                        .getStructureWithPieceAt(
                                p.blockPosition(),
                                entry ->
                                        entry.is(
                                                net.minecraft.world.level.levelgen.structure
                                                        .BuiltinStructures.END_CITY))
                        .isValid()) {
            equipped(p, s -> Companions.adventure(p, s, "end_city"));
        }
        var inventory = p.getInventory();
        var seen = ledger.copies.begin(p);
        var active = new HashSet<UUID>();
        String world = level.dimension().location().toString();
        var now = new Sample(p.position(), world, level.getGameTime(), active);
        var last = samples.put(p, now);
        double distance =
                last != null && world.equals(last.world) && now.tick - last.tick == 20
                        ? last.position.distanceTo(now.position)
                        : 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (!(stack.getItem() instanceof PlushItem)) {
                continue;
            }
            UUID serial = ledger.copies.inspect(p, stack, seen);
            if (serial == null || !ServiceDesk.permitted(p, stack)) {
                continue;
            }
            if (ledger.presence.confirmedAnchor(level, serial)) {
                ledger.safety.hold(serial.toString(), "inventory_and_anchor");
                continue;
            }
            ledger.desk.acquired(stack);
            Companions.acquire(p, stack);
            if (!p.getUUID().equals(Companions.holder(stack))
                    || !Companions.registered(p, serial)) {
                continue;
            }
            Bond.Mode mode =
                    stack == p.getItemBySlot(EquipmentSlot.HEAD)
                            ? Bond.Mode.WORN
                            : stack == p.getMainHandItem() || stack == p.getOffhandItem()
                                    ? Bond.Mode.HELD
                                    : i < 9 ? Bond.Mode.HOTBAR : null;
            if (mode == null) {
                continue;
            }
            active.add(serial);
            Companions.second(
                    p, stack, mode, last != null && last.active.contains(serial) ? distance : 0);
        }
    }

    public static void nearby(ServerLevel level, PlushEntity doll, ItemStack stack) {
        UUID owner = Companions.holder(stack);
        if (owner == null) {
            return;
        }
        var p = level.getPlayerByUUID(owner);
        if (p == null
                || !p.isAlive()
                || p.isSpectator()
                || !doll.getBlockPos().closerToCenterThan(p.position(), 8)) {
            return;
        }
        // Passive proximity and music must never recreate an erased personal record.
        UUID serial = Companions.id(stack);
        if (!Companions.registered(p, serial)) {
            return;
        }
        var group = groups.computeIfAbsent(p, k -> new Group());
        if (group.tick != level.getGameTime()) {
            group.tick = level.getGameTime();
            group.nearby.clear();
            group.music.clear();
        }
        if (group.nearby.size() < 8 && group.nearby.add(serial)) {
            Companions.second(p, stack, Bond.Mode.NEARBY, 0);
        }
        if (!doll.pinned() && doll.clock().beat() > 0 && doll.clock().stop() < 0) {
            dancing(p, stack, serial, group);
        }
    }

    private static void dancing(Player p, ItemStack stack, UUID serial, Group group) {
        if (group.music.putIfAbsent(serial, stack) != null) {
            return;
        }
        Companions.event(p, stack, "music");
        if (group.music.size() == 5) {
            for (var member : group.music.values()) {
                Companions.event(p, member, "party");
            }
        } else if (group.music.size() > 5) {
            Companions.event(p, stack, "party");
        }
    }

    static void forgetActive(Player player, UUID serial) {
        var group = groups.get(player);
        if (group != null) {
            group.nearby.remove(serial);
            group.music.remove(serial);
        }
        var sample = samples.get(player);
        if (sample != null) {
            sample.active.remove(serial);
        }
    }

    public static void drops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof Player p)
                || !(p.level() instanceof ServerLevel level)
                || e.isCanceled()
                || level.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            return;
        }
        if (!KEEP.get()) {
            return;
        }
        e.getDrops()
                .removeIf(
                        drop ->
                                drop.getItem().getItem() instanceof PlushItem
                                        && Companions.id(drop.getItem()) != null
                                        && ServiceDesk.permitted(p, drop.getItem())
                                        && Companions.level(p, drop.getItem()) == 5
                                        && CompanionLedger.get(level)
                                                .recover(drop, p.getUUID(), "death"));
    }

    static void craft(PlayerEvent.ItemCraftedEvent e) {
        if (e.getCrafting().is(Bapp.MACHINE.get())) {
            Companions.award(e.getEntity(), "station");
        }
    }

    static void trade(TradeWithVillagerEvent e) {
        equipped(
                e.getEntity(),
                s -> {
                    if (Companions.role(s).startsWith("yuuka")) {
                        Companions.event(e.getEntity(), s, "trade");
                    }
                });
    }

    static void tame(AnimalTameEvent e) {
        if (!e.isCanceled() && e.getTamer() != null && e.getAnimal() instanceof Wolf) {
            equipped(
                    e.getTamer(),
                    s -> {
                        if (Companions.role(s).equals("shiroko")) {
                            Companions.event(e.getTamer(), s, "wolf");
                        }
                    });
        }
    }

    static void bed(PlayerInteractEvent.RightClickBlock e) {
        if (!e.isCanceled()
                && !e.getLevel().isClientSide
                && e.getLevel().isDay()
                && e.getLevel().dimensionType().bedWorks()
                && e.getLevel().getBlockState(e.getPos()).is(BlockTags.BEDS)) {
            equipped(
                    e.getEntity(),
                    s -> {
                        if (Companions.role(s).startsWith("hoshino")) {
                            Companions.event(e.getEntity(), s, "nap");
                        }
                    });
        }
    }

    public static void boss(LivingDeathEvent e) {
        if (!e.isCanceled()
                && e.getEntity() instanceof WitherBoss
                && e.getSource().getEntity() instanceof Player killer
                && killer.isAlive()) {
            equipped(killer, s -> Companions.adventure(killer, s, "wither"));
        }
        if (!e.isCanceled() && e.getEntity() instanceof EnderDragon dragon) {
            for (Player p : dragon.level().players()) {
                if (p.distanceToSqr(dragon) < 128 * 128 && p.isAlive()) {
                    equipped(p, s -> Companions.event(p, s, "dragon"));
                }
            }
        }
    }
}
