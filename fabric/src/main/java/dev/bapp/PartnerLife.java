package dev.bapp;

import dev.bapp.core.Bond;
import dev.bapp.core.Memories;
import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** World-owned profiles indexed by serial and player, never by display name. */
final class PartnerLife {
    private PartnerLife() {}

    private static final Map<Player, Sample> samples = new WeakHashMap<>();

    private static final class Sample {
        long tick = -1;
        Vec3 last;
        long moved = -1;
        int nearby;
        final List<ItemStack> dancers = new ArrayList<>();
    }

    static void milestone(Player p, String key) {
        if (p == null || p.level().isClientSide || !p.isAlive() || p.isSpectator()) {
            return;
        }
        for (var stack :
                List.of(
                        p.getMainHandItem(),
                        p.getOffhandItem(),
                        p.getItemBySlot(EquipmentSlot.HEAD))) {
            if (!FabricPartners.numbered(stack)) {
                continue;
            }
            String role = FabricPartners.role(stack);
            if (switch (key) {
                case "trade" -> role.startsWith("yuuka");
                case "wolf" -> role.equals("shiroko");
                case "nap" -> role.startsWith("hoshino");
                case "dragon", "wither", "end_city" -> true;
                default -> false;
            }) {
                if (key.equals("wither") || key.equals("end_city")) {
                    if (owned(p, stack) && history()) {
                        var ledger = FabricLedger.get((ServerLevel) p.level());
                        var personal = profile(p, stack);
                        if (personal == null) {
                            continue;
                        }
                        var dates = child(personal, "adventures");
                        if (!dates.contains(key)) {
                            dates.putLong(key, day(p));
                            ledger.setDirty();
                        }
                    }
                } else {
                    event(p, stack, key);
                }
            }
        }
    }

    static boolean history() {
        return PartnerSettings.enabled("detailedCompanionHistory", true);
    }

    static void init() {
        PayloadTypeRegistry.playS2C().register(BondNotice.TYPE, BondNotice.CODEC);
        UseBlockCallback.EVENT.register(
                (p, level, hand, hit) -> {
                    if (!level.isClientSide
                            && level.isDay()
                            && level.dimensionType().bedWorks()
                            && level.getBlockState(hit.getBlockPos()).is(BlockTags.BEDS)) {
                        milestone(p, "nap");
                    }
                    return InteractionResult.PASS;
                });
        ServerLivingEntityEvents.AFTER_DEATH.register(
                (victim, source) -> {
                    if (victim instanceof WitherBoss
                            && source.getEntity() instanceof Player killer) {
                        milestone(killer, "wither");
                    }
                    if (victim instanceof EnderDragon) {
                        for (Player p : victim.level().players()) {
                            if (p.distanceToSqr(victim) < 128 * 128) {
                                milestone(p, "dragon");
                            }
                        }
                    }
                });
        ServerTickEvents.END_WORLD_TICK.register(
                world -> {
                    if (world.getGameTime() % 20 == 0) {
                        for (var p : world.players()) {
                            sample(p);
                        }
                    }
                });
    }

    static void check(CompoundTag row) {
        if (row.contains("erasedFor") && !row.hasUUID("erasedFor")) {
            throw new IllegalStateException("Invalid erased profile owner");
        }
        if (row.getLong("totalTime") < 0
                || !Double.isFinite(row.getDouble("totalMeters"))
                || row.getDouble("totalMeters") < 0) {
            throw new IllegalStateException("Invalid companion totals");
        }
        if (!row.contains("profiles")) {
            return;
        }
        if (!row.contains("profiles", Tag.TAG_COMPOUND)) {
            throw new IllegalStateException("Invalid profiles");
        }
        var profiles = row.getCompound("profiles");
        for (String key : profiles.getAllKeys()) {
            var r = profiles.getCompound(key);
            if (!UUID.fromString(key).toString().equals(key)
                    || !profiles.contains(key, Tag.TAG_COMPOUND)
                    || !r.contains("bond", Tag.TAG_INT)
                    || r.getInt("bond") < 0
                    || r.getInt("bond") > Bond.MAX
                    || !r.contains("memories", Tag.TAG_COMPOUND)
                    || r.getLong("time") < 0
                    || !Double.isFinite(r.getDouble("meters"))
                    || r.getDouble("meters") < 0) {
                throw new IllegalStateException("Invalid Fabric companion profile");
            }
        }
    }

    static boolean owned(Player p, ItemStack stack) {
        return p.level() instanceof ServerLevel world
                && !p.isSpectator()
                && FabricPartners.numbered(stack)
                && p.getUUID().equals(CompanionIdentity.read(stack, CompanionIdentity.HOLDER))
                && RoleLifecycle.interactive(FabricPartners.role(stack))
                && FabricLedger.get(world).matches(stack);
    }

    private static CompoundTag child(CompoundTag row, String key) {
        if (!row.contains(key)) {
            row.put(key, new CompoundTag());
        }
        return row.getCompound(key);
    }

    static boolean erasedFor(CompoundTag row, UUID player) {
        return row.hasUUID("erasedFor") && player.equals(row.getUUID("erasedFor"));
    }

    static CompoundTag profile(Player p, ItemStack stack) {
        if (!owned(p, stack)) {
            return null;
        }
        var ledger = FabricLedger.get((ServerLevel) p.level());
        var row = ledger.identity(FabricPartners.id(stack));
        if (erasedFor(row, p.getUUID())) {
            return null;
        }
        var profiles = child(row, "profiles");
        var r = child(profiles, p.getUUID().toString());
        if (!r.contains("bond")) {
            r.putInt("bond", 0);
            remember(p, stack, r, "met", 0);
            ledger.setDirty();
        }
        return r;
    }

    private static void resume(Player p, ItemStack stack) {
        if (!owned(p, stack)) {
            return;
        }
        var row = FabricLedger.get((ServerLevel) p.level()).identity(FabricPartners.id(stack));
        if (erasedFor(row, p.getUUID())) {
            row.remove("erasedFor");
        }
    }

    private static void updateName(CompoundTag profile, ItemStack stack) {
        var name = stack.get(DataComponents.CUSTOM_NAME);
        if (name == null) {
            profile.remove("name");
        } else {
            profile.putString("name", name.getString(64));
        }
    }

    static void met(Player p, ItemStack stack) {
        resume(p, stack);
        var r = profile(p, stack);
        if (r != null) {
            updateName(r, stack);
            var row = FabricLedger.get((ServerLevel) p.level()).identity(FabricPartners.id(stack));
            var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
            for (String key : List.of("maker", "made")) {
                String value = tag.getString(CompanionIdentity.PREFIX + key);
                if (!value.isEmpty() && value.length() <= 32) {
                    row.putString(key, value);
                }
            }
        }
        if (r != null && Patterns.special(FabricPartners.role(stack))) {
            remember(p, stack, r, "variant", 5);
        }
    }

    static int level(Player p, ItemStack stack) {
        var r = profile(p, stack);
        return Bond.level(r == null ? 0 : r.getInt("bond"));
    }

    private static long day(Player p) {
        return 1 + p.getServer().overworld().getDayTime() / 24000;
    }

    private static void gain(Player p, ItemStack stack, CompoundTag r, int units) {
        int next = Bond.add(r.getInt("bond"), units);
        if (Bond.level(next) > Bond.level(r.getInt("bond"))) {
            BondNotice.send(p, stack, Bond.level(next), false);
        }
        r.putInt("bond", next);
        if (next == Bond.MAX) {
            remember(p, stack, r, "close", 0);
        }
    }

    static int adjustTestBond(Player p, ItemStack stack, int points) {
        if (!BondTester.allowed(p)
                || !owned(p, stack)
                || !p.isAlive()
                || !FabricPartners.canPlace((ServerLevel) p.level(), p, stack)) {
            return -1;
        }
        resume(p, stack);
        var r = profile(p, stack);
        if (r == null) {
            return -1;
        }
        gain(p, stack, r, Math.clamp((long) points * Bond.UNIT, -Bond.MAX, Bond.MAX));
        FabricLedger.get((ServerLevel) p.level()).setDirty();
        return r.getInt("bond");
    }

    static void award(Player p, String key) {
        if (!(p instanceof ServerPlayer player) || player.connection == null) {
            return;
        }
        var advancement = player.getServer().getAdvancements().get(Bapp.id("companions/" + key));
        if (advancement != null) {
            player.getAdvancements().award(advancement, "event");
        }
    }

    private static void remember(Player p, ItemStack stack, CompoundTag r, String key, int points) {
        var memories = child(r, "memories");
        if (memories.contains(key)) {
            return;
        }
        memories.putLong(key, day(p));
        award(p, key);
        if (points > 0) {
            gain(p, stack, r, points * Bond.UNIT);
        }
    }

    static void event(Player p, ItemStack stack, String key) {
        if (!key.equals("music") && !key.equals("party")) {
            resume(p, stack);
        }
        var r = profile(p, stack);
        if (r == null) {
            return;
        }
        var ledger = FabricLedger.get((ServerLevel) p.level());
        ledger.setDirty();
        long now = p.level().getGameTime();
        if (key.equals("gift")) {
            var row = ledger.identity(FabricPartners.id(stack));
            row.putLong("gifts", row.getLong("gifts") + 1);
        }
        if (key.equals("hug") || key.equals("music") || key.equals("rescue")) {
            boolean hug = key.equals("hug"), rescue = key.equals("rescue");
            String last = "last_" + key;
            boolean waiting =
                    !rescue && r.contains(last) && now - r.getLong(last) < (hug ? 1200 : 6000);
            if (!waiting || hug) {
                r.putLong(key, r.getLong(key) + 1);
                var total = ledger.identity(FabricPartners.id(stack));
                if (history()) {
                    total.putLong(key, total.getLong(key) + 1);
                }
            }
            if (waiting) {
                return;
            }
            r.putLong(last, now);
            gain(p, stack, r, (rescue ? 50 : hug ? 2 : 3) * Bond.UNIT);
            if (rescue && r.getLong(key) >= 5) {
                remember(p, stack, r, "five", 20);
            }
            if (rescue && r.getCompound("memories").getLong("met") == day(p)) {
                remember(p, stack, r, "same_day", 10);
            }
        }
        remember(p, stack, r, key, key.equals("reunion") ? 10 : 5);
    }

    static void second(Player p, ItemStack stack, Bond.Mode mode, double distance) {
        var r = profile(p, stack);
        if (r == null) {
            return;
        }
        long now = p.level().getGameTime();
        if (r.contains("second") && now - r.getLong("second") < 20) {
            return;
        }
        FabricLedger.get((ServerLevel) p.level()).setDirty();
        var total = FabricLedger.get((ServerLevel) p.level()).identity(FabricPartners.id(stack));
        if (!total.contains("totalTime")) {
            var profiles = total.getCompound("profiles");
            for (String id : profiles.getAllKeys()) {
                var old = profiles.getCompound(id);
                total.putLong("totalTime", total.getLong("totalTime") + old.getLong("time"));
                total.putDouble(
                        "totalMeters", total.getDouble("totalMeters") + old.getDouble("meters"));
            }
        }
        updateName(r, stack);
        boolean detailed = history();
        if (detailed) {
            total.putLong("totalTime", total.getLong("totalTime") + 1);
        }
        long today = day(p);
        if (today > r.getLong("checkedDay")) {
            r.putLong("checkedDay", today);
            var dates = Memories.anniversaries(r.getCompound("memories").getLong("met"), today);
            if (!dates.isEmpty() && dates.getLast() > r.getInt("anniversary")) {
                r.putInt("anniversary", dates.getLast());
                BondNotice.send(p, stack, dates.getLast(), true);
            }
        }
        r.putLong("second", now);
        r.putLong("time", r.getLong("time") + 1);
        gain(p, stack, r, mode.units);
        if (mode == Bond.Mode.WORN) {
            remember(p, stack, r, "wear", 5);
        }
        for (int h = 1; h <= 100; h *= 10) {
            if (r.getLong("time") >= h * 3600) {
                remember(p, stack, r, "hour" + h, 10);
            }
        }
        if (mode == Bond.Mode.NEARBY) {
            return;
        }
        double meters = r.getDouble("meters") + Bond.distance(distance);
        if (detailed) {
            total.putDouble(
                    "totalMeters", total.getDouble("totalMeters") + Bond.distance(distance));
        }
        r.putDouble("meters", meters);
        for (int km = 1; km <= 100; km *= 10) {
            if (meters >= km * 1000) {
                remember(p, stack, r, "km" + km, 10);
            }
        }
        var dim = p.level().dimension();
        var worlds = child(r, "worlds");
        String key = dim.location().toString();
        if (!worlds.contains(key)) {
            worlds.putBoolean(key, true);
            if (dim != Level.OVERWORLD) {
                gain(p, stack, r, 30 * Bond.UNIT);
            }
        }
        if (dim == Level.NETHER) {
            remember(p, stack, r, "nether", 10);
        }
        if (dim == Level.END) {
            remember(p, stack, r, "end", 10);
        }
        if (p.isFallFlying()) {
            remember(p, stack, r, "flight", 10);
        }
        if (p.isInPowderSnow && FabricPartners.role(stack).equals("koyuki-ice")) {
            remember(p, stack, r, "snow", 15);
        }
    }

    private static void sample(Player p) {
        if (!p.isAlive() || p.isSpectator()) {
            return;
        }
        var s = samples.computeIfAbsent(p, k -> new Sample());
        long now = p.level().getGameTime();
        if (p.level() instanceof ServerLevel level
                && level.dimension() == Level.END
                && history()
                && (FabricPartners.numbered(p.getMainHandItem())
                        || FabricPartners.numbered(p.getOffhandItem())
                        || FabricPartners.numbered(p.getItemBySlot(EquipmentSlot.HEAD)))
                && level.hasChunkAt(p.blockPosition())
                && level.structureManager()
                        .getStructureWithPieceAt(
                                p.blockPosition(),
                                entry ->
                                        entry.is(
                                                net.minecraft.world.level.levelgen.structure
                                                        .BuiltinStructures.END_CITY))
                        .isValid()) {
            milestone(p, "end_city");
        }
        double d = s.last != null && now - s.moved == 20 ? p.position().distanceTo(s.last) : 0;
        s.moved = now;
        s.last = p.position();
        second(p, p.getMainHandItem(), Bond.Mode.HELD, d);
        second(p, p.getOffhandItem(), Bond.Mode.HELD, d);
        second(p, p.getItemBySlot(EquipmentSlot.HEAD), Bond.Mode.WORN, d);
        for (int i = 0; i < 9; i++) {
            if (i != p.getInventory().selected) {
                second(p, p.getInventory().getItem(i), Bond.Mode.HOTBAR, d);
            }
        }
    }

    static void nearby(ServerLevel world, PlushEntity doll, ItemStack stack) {
        var p = world.getPlayerByUUID(CompanionIdentity.read(stack, CompanionIdentity.HOLDER));
        if (p == null || !p.isAlive() || !doll.getBlockPos().closerToCenterThan(p.position(), 8)) {
            return;
        }
        var s = samples.computeIfAbsent(p, k -> new Sample());
        if (s.tick != world.getGameTime()) {
            s.tick = world.getGameTime();
            s.nearby = 0;
            s.dancers.clear();
        }
        if (s.nearby++ < 8) {
            second(p, stack, Bond.Mode.NEARBY, 0);
        }
        if (doll.clock.beat() > 0 && doll.clock.stop() < 0) {
            event(p, stack, "music");
            if (s.dancers.size() < 5) {
                s.dancers.add(stack);
                if (s.dancers.size() == 5) {
                    for (var member : s.dancers) {
                        event(p, member, "party");
                    }
                }
            } else {
                event(p, stack, "party");
            }
        }
    }
}
