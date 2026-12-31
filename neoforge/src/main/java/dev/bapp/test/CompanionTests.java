package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.core.Bond;
import dev.bapp.core.Memories;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class CompanionTests {
    private static ItemStack doll() {
        return new ItemStack(Bapp.PLUSHIES.get("hina").get());
    }

    @GameTest(template = "empty")
    public static void eraseOnePartner(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var other = h.makeMockPlayer(GameType.SURVIVAL);
        var a = doll();
        var b = doll();
        Companions.adopt(p, a);
        Companions.second(p, a, Bond.Mode.HELD, 1);
        Companions.event(p, a, "hug");
        Companions.adopt(other, a);
        Companions.adopt(p, b);
        var serial = Companions.id(a);
        var original = a.copy();
        var foreign = Companions.snapshot(other);
        p.getInventory().setItem(40, a);
        p.containerMenu.setCarried(a);
        h.assertTrue(
                Companions.erasePersonal(p, serial) && !Companions.erasePersonal(p, serial),
                "erase once");
        var remaining = Companions.snapshot(p);
        h.assertTrue(
                remaining.size() == 1
                        && remaining
                                .getFirst()
                                .getString("fullSerial")
                                .equals(Companions.id(b).toString())
                        && foreign.equals(Companions.snapshot(other))
                        && a.getItem() == original.getItem()
                        && a.getCount() == original.getCount()
                        && Companions.id(a).equals(Companions.id(original))
                        && a.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA)
                                .copyTag()
                                .getUUID("blue_archive_plushies_plus:erased_for")
                                .equals(p.getUUID()),
                "erase scope and retained item");
        Companions.acquire(p, a);
        h.assertTrue(
                Companions.snapshot(p).size() == 1, "in-inventory record immediately returned");
        Companions.reactivate(p, a);
        h.assertTrue(!Companions.adopt(p, a), "re-enrolled while serial also present on cursor");
        p.containerMenu.setCarried(ItemStack.EMPTY);
        h.assertTrue(Companions.adopt(p, a), "re-enrollment after clearing cursor");
        h.assertTrue(
                Companions.query(
                                        p,
                                        0,
                                        new Companions.Query(
                                                Companions.shortId(serial),
                                                Set.of(),
                                                Companions.Order.RECENT,
                                                false,
                                                false))
                                .total()
                        == 1,
                "short serial search");
        var fresh =
                Companions.query(
                                p,
                                0,
                                new Companions.Query(
                                        serial.toString(),
                                        Set.of(),
                                        Companions.Order.RECENT,
                                        false,
                                        false))
                        .rows()
                        .getFirst();
        h.assertTrue(fresh.getInt("bond") == 0, "personal bond was not cleared");
        h.assertTrue(!fresh.contains("time"), "personal time was not cleared");
        h.assertTrue(
                !fresh.getCompound("memories").contains("hug"), "personal memory was not cleared");
        h.assertTrue(
                fresh.getCompound("total").getLong("hug") == 1, "shared history was not retained");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void physicalRelease(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var s = doll();
        p.getInventory().setItem(0, s);
        Companions.adopt(p, s);
        UUID id = Companions.id(s);
        h.assertTrue(!Companions.release(p, id), "remote release");
        p.getInventory().removeItemNoUpdate(0);
        s.set(
                net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal("Named"));
        var copy = s.copy();
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, s);
        h.assertTrue(Companions.release(p, id), "release failed");
        var plain = p.getOffhandItem();
        h.assertTrue(
                DollKind.standard(plain)
                        && plain.getMaxStackSize() == 16
                        && plain.getHoverName().getString().equals("Named")
                        && !plain.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT)
                        && Companions.snapshot(p).isEmpty(),
                "plain result");
        Companions.acquire(p, copy);
        h.assertTrue(
                !Companions.adopt(p, copy)
                        && copy.getCount() == 1
                        && Companions.snapshot(p).isEmpty(),
                "orphan revived");
        h.assertTrue(
                Companions.adopt(p, plain) && !id.equals(Companions.id(plain)), "reused serial");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void protectedRelease(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var s = doll();
        Companions.adopt(p, s);
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, s);
        var id = Companions.id(s);
        var clean = s.copy();
        HeldBuffs.select(s, null);
        h.assertTrue(!Companions.release(p, id), "paid upgrade lost");
        net.minecraft.world.item.component.CustomData.update(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                clean,
                t -> t.putBoolean(Bapp.ID + ":charged", true));
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, clean);
        h.assertTrue(!Companions.release(p, id), "charge lost");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void personalMilestones(GameTestHelper h) {
        h.assertTrue(
                Memories.anniversaries(0, 200).isEmpty()
                        && Memories.anniversaries(10, 9).isEmpty()
                        && Memories.anniversaries(10, 15).isEmpty()
                        && Memories.anniversaries(10, 16).equals(List.of(7))
                        && Memories.anniversaries(10, 39).equals(List.of(7, 30))
                        && Memories.anniversaries(10, 109).equals(List.of(7, 30, 100)),
                "anniversary boundaries");
        h.assertTrue(
                Memories.group("reunion") == Memories.Group.GIFT
                        && Memories.group("end_city") == Memories.Group.ADVENTURE
                        && Memories.group("future") == Memories.Group.OTHER,
                "memory categories");
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var s = doll();
        Companions.adopt(p, s);
        p.getInventory().setItem(0, s);
        var before = Companions.snapshot(p).getFirst();
        var boss =
                new net.minecraft.world.entity.boss.wither.WitherBoss(
                        net.minecraft.world.entity.EntityType.WITHER, h.getLevel());
        var event =
                new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(
                        boss, p.damageSources().playerAttack(p));
        event.setCanceled(true);
        CompanionEvents.boss(event);
        h.assertTrue(!Companions.snapshot(p).getFirst().contains("adventures"), "canceled boss");
        event.setCanceled(false);
        CompanionEvents.boss(event);
        CompanionEvents.boss(event);
        var after = Companions.snapshot(p).getFirst();
        h.assertTrue(
                after.getCompound("adventures").getLong("wither") > 0
                        && after.getCompound("adventures").size() == 1
                        && before.getInt("bond") == after.getInt("bond")
                        && before.getCompound("memories").equals(after.getCompound("memories")),
                "boss history changed rewards");
        var next = h.makeMockPlayer(GameType.SURVIVAL);
        Companions.adopt(next, p.getInventory().removeItemNoUpdate(0));
        h.assertTrue(
                !Companions.snapshot(next).getFirst().contains("adventures"),
                "shared personal adventure");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void partnerQuery(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var special = doll();
        Companions.adopt(p, special);
        Companions.second(p, special, Bond.Mode.HELD, 1);
        for (int i = 0; i < 70; i++) Companions.adopt(p, doll());
        p.getInventory().setItem(10, special);
        var name = net.minecraft.core.component.DataComponents.CUSTOM_NAME;
        special.set(name, net.minecraft.network.chat.Component.literal("Hina 夜"));
        String id = Companions.id(special).toString();
        var filter =
                new Companions.Query(" HINA 夜 ", Set.of(), Companions.Order.RECENT, true, false);
        var result = Companions.query(p, 100, filter);
        h.assertTrue(
                result.total() == 1
                        && result.index() == 0
                        && result.rows().getFirst().getBoolean("carried")
                        && id.equals(result.rows().getFirst().getString("fullSerial")),
                "renamed carried plush");
        special.remove(name);
        h.assertTrue(Companions.query(p, 0, filter).total() == 0, "removed name persisted");
        var byId =
                new Companions.Query(
                        id.toUpperCase(Locale.ROOT), Set.of(), Companions.Order.MET, false, false);
        h.assertTrue(Companions.query(p, 0, byId).total() == 1, "UUID search");
        for (var order : List.of(Companions.Order.TIME, Companions.Order.BOND)) {
            var q = new Companions.Query("日奈", Set.of("hina"), order, false, false);
            var first = Companions.query(p, 0, q);
            var last = Companions.query(p, 64, q);
            h.assertTrue(
                    first.total() == 71
                            && first.rows().size() == 64
                            && last.rows().size() == 7
                            && id.equals(first.rows().getFirst().getString("fullSerial"))
                            && Collections.disjoint(first.rows(), last.rows()),
                    "global order " + order);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void companionship(GameTestHelper h) {
        var a = h.makeMockPlayer(GameType.SURVIVAL);
        var b = h.makeMockPlayer(GameType.SURVIVAL);
        var first = doll();
        var second = doll();
        Companions.adopt(a, first);
        Companions.adopt(a, second);
        var id = Companions.id(first);
        h.assertTrue(id != null && !id.equals(Companions.id(second)), "shared serial");
        Companions.event(a, first, "hug");
        Companions.event(a, first, "hug");
        Companions.second(a, first, Bond.Mode.HELD, 12);
        Companions.second(a, first, Bond.Mode.HOTBAR, 25);
        var entries = Companions.snapshot(a);
        var r = entries.stream().filter(t -> t.contains("hug")).findFirst().orElseThrow();
        h.assertTrue(
                entries.size() == 2
                        && r.getLong("hug") == 2
                        && r.getInt("bond") == 7 * Bond.UNIT + 4
                        && r.getLong("time") == 1
                        && r.getDouble("meters") == 12,
                "duplicate rewards");
        Companions.acquire(b, first);
        h.assertTrue(
                Companions.snapshot(b).isEmpty(), "carrying a plush automatically enrolled it");
        Companions.adopt(b, first);
        Companions.second(b, first, Bond.Mode.NEARBY, 100);
        var next = Companions.snapshot(b).getFirst();
        h.assertTrue(
                Companions.id(first).equals(id)
                        && next.getInt("bond") == 1
                        && !next.contains("hug")
                        && next.getCompound("total").getLong("hug") == 2
                        && next.getLong("time") == 1
                        && !next.getCompound("total").contains("time")
                        && !next.getCompound("total").contains("meters"),
                "personal bond and lifetime history mixed");
        h.assertTrue(
                Bond.distance(256) == 0
                        && Bond.distance(Double.NaN) == 0
                        && Bond.add(Bond.MAX, 1) == Bond.MAX,
                "bounds");
        for (int i = 0; i < 5; i++)
            h.assertTrue(
                    Bond.level(new int[] {0, 100, 350, 900, 2000}[i] * Bond.UNIT) == i + 1,
                    "level");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void safeReturn(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var stack = doll();
        Companions.adopt(p, stack);
        Rescue.charge(p, stack, new ItemStack(Items.TOTEM_OF_UNDYING));
        var copy = stack.copy();
        var drop = new ItemEntity(level, 0, 0, 0, stack);
        var sources = level.damageSources();
        h.assertTrue(
                drop.fireImmune()
                        && !stack.canBeHurtBy(sources.cactus())
                        && !stack.canBeHurtBy(sources.explosion(null, null)),
                "environment protection");
        drop.lifespan = 2;
        drop.tick();
        h.assertTrue(!drop.isRemoved(), "early recovery");
        drop.tick();
        h.assertTrue(drop.isRemoved() && drop.getItem().isEmpty(), "expired drop not detached");
        var data = CompanionLedger.get(level);
        h.assertTrue(!data.recover(drop, p.getUUID(), "returned"), "queued twice");
        var saved = data.save(new CompoundTag(), level.registryAccess());
        var reloaded = new CompanionLedger(saved);
        var inv = p.getInventory();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.DIRT));
        String ticket = reloaded.desk.snapshot(p).getFirst().getString("ticket");
        h.assertTrue(!reloaded.desk.handle(p, ticket, "claim"), "full inventory accepted");
        h.assertTrue(!inv.contains(copy), "full inventory overwritten");
        inv.setItem(3, ItemStack.EMPTY);
        inv.setItem(4, ItemStack.EMPTY);
        h.assertTrue(
                reloaded.desk.handle(p, ticket, "claim")
                        && !reloaded.desk.handle(p, ticket, "claim"),
                "ticket not single-use");
        h.assertTrue(
                ItemStack.matches(copy, inv.getItem(3)) && inv.getItem(4).isEmpty(),
                "return after reload");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void voidAndRescue(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var stack = doll();
        Companions.adopt(p, stack);
        var drop = new ItemEntity(level, 0, level.getMinBuildHeight() - 40, 0, stack);
        drop.tick();
        CompanionLedger.get(level).deliver(p);
        h.assertTrue(
                drop.isRemoved() && p.getMainHandItem().getItem() instanceof PlushItem,
                "void loss");
        var saved = p.getMainHandItem();
        for (int i = 0; i < 40; i++) Companions.event(p, saved, "rescue");
        var r = Companions.snapshot(p).getFirst();
        h.assertTrue(
                r.getInt("bond") == Bond.MAX
                        && r.getCompound("memories").contains("close")
                        && r.getCompound("memories").contains("void")
                        && r.getCompound("memories").contains("five"),
                "milestones");
        var drops = new ArrayList<ItemEntity>();
        drops.add(new ItemEntity(level, 0, 0, 0, p.getInventory().removeItemNoUpdate(0)));
        drops.add(new ItemEntity(level, 0, 0, 0, doll()));
        CompanionEvents.drops(new LivingDropsEvent(p, level.damageSources().fall(), drops, false));
        h.assertTrue(
                drops.size() == 1 && Companions.id(drops.getFirst().getItem()) == null,
                "death retention");
        CompanionLedger.get(level).deliver(p);
        h.assertTrue(ItemStack.matches(saved, p.getMainHandItem()), "death lost data");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void activeSlots(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.tickCount = 20;
        var inv = p.getInventory();
        var main = doll();
        Companions.adopt(p, main);
        inv.setItem(0, main);
        inv.setItem(1, doll());
        Companions.adopt(p, inv.getItem(1));
        inv.setItem(9, doll());
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, doll());
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, doll());
        Companions.adopt(p, inv.getItem(9));
        Companions.adopt(p, p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
        Companions.adopt(p, p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND));
        CompanionEvents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        var rows = Companions.snapshot(p);
        h.assertTrue(
                rows.size() == 5 && !Companions.id(main).equals(Companions.id(inv.getItem(1))),
                "distinct active slots");
        var scores = rows.stream().map(t -> t.getInt("bond")).sorted().toList();
        h.assertTrue(scores.equals(List.of(0, 2, 4, 4, 604)), "slot rates " + scores);
        h.assertTrue(
                rows.stream().filter(t -> t.contains("time")).count() == 4,
                "inactive slot ticking");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void memoryCooldown(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = doll();
        Companions.adopt(p, stack);
        for (int i = 0; i < 30; i++) Companions.event(p, stack, "music");
        var r = Companions.snapshot(p).getFirst();
        h.assertTrue(r.getLong("music") == 1 && r.getInt("bond") == 8 * Bond.UNIT, "music spam");
        for (int i = 0; i < 68; i++) Companions.adopt(p, doll());
        p.getInventory().setItem(3, stack);
        var snapshot = TabletItem.Progress.snapshot(p).companions();
        h.assertTrue(
                snapshot.size() == 64 && snapshot.getFirst().contains("music"),
                "held record not prioritized");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void festival(GameTestHelper h) {
        var level = h.getLevel();
        var p = h.makeMockServerPlayerInLevel();
        try {
            var pos = h.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1));
            p.setPos(pos.getCenter());
            var model =
                    new PlushEntity(
                            pos, Bapp.PLUSHIES.get("hina").get().getBlock().defaultBlockState());
            var tag = new CompoundTag();
            tag.putLong("start", level.getGameTime());
            tag.putInt("beat", 8);
            tag.putLong("stop", -1);
            model.loadWithComponents(tag, level.registryAccess());
            h.assertTrue(model.clock().beat() == 8, "mock music clock");
            var erased = doll();
            Companions.adopt(p, erased);
            CompanionEvents.nearby(level, model, erased);
            h.assertTrue(Companions.erasePersonal(p, Companions.id(erased)), "erase idle record");
            CompanionEvents.nearby(level, model, erased);
            h.assertTrue(
                    Companions.snapshot(p).isEmpty(),
                    "passive proximity or dancing restored erased record");
            var first = doll();
            Companions.adopt(p, first);
            for (int i = 0; i < 5; i++) CompanionEvents.nearby(level, model, first);
            var party =
                    level.getServer()
                            .getAdvancements()
                            .get(
                                    ResourceLocation.fromNamespaceAndPath(
                                            Bapp.ID, "companions/party"));
            h.assertTrue(
                    !p.getAdvancements().getOrStartProgress(party).isDone(),
                    "one doll counted five times");
            for (int i = 0; i < 4; i++) {
                var stack = doll();
                Companions.adopt(p, stack);
                CompanionEvents.nearby(level, model, stack);
            }
            h.assertTrue(
                    p.getAdvancements().getOrStartProgress(party).isDone(),
                    "missing player advancement");
            h.assertTrue(
                    Companions.snapshot(p).stream()
                                    .filter(t -> t.getCompound("memories").contains("party"))
                                    .count()
                            == 5,
                    "missing group memories");
            h.assertTrue(Companions.snapshot(p).size() == 5, "party revived a cleared record");
        } finally {
            level.getServer().getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void advancementTree(GameTestHelper h) {
        var manager = h.getLevel().getServer().getAdvancements();
        for (String key :
                "gift reunion met station sewn buff charge schale_tablet variant hug wear music party pin close nether end flight dragon rescue five same_day returned void snow nap trade wolf set5 set15 set34 hour1 km1 hour10 km10 hour100 km100"
                        .split(" ")) {
            var a =
                    manager.get(
                            ResourceLocation.fromNamespaceAndPath(Bapp.ID, "companions/" + key));
            h.assertTrue(
                    a != null && a.value().criteria().containsKey("event"),
                    "missing advancement " + key);
        }
        h.succeed();
    }
}
