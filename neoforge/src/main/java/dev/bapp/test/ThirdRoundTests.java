package dev.bapp;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class ThirdRoundTests {
    @GameTest(template = "empty")
    public static void interruptedDelivery(GameTestHelper h) throws Exception {
        var dir = Files.createTempDirectory(Path.of(".").toAbsolutePath(), "bapp-async-");
        var ledger = new CompanionLedger();
        ledger.journal.open(dir);
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(p, stack);
        ledger.registry.assign(stack);
        var id = ServiceDesk.key(stack);
        var drop = new ItemEntity(h.getLevel(), 0, 0, 0, stack);
        h.assertTrue(ledger.recover(drop, p.getUUID(), "returned"), "enqueue");
        var original = ledger.journal.evidence(id);
        for (int phase = 0; phase < 4; phase++) {
            ledger.returns.schedule(p);
            ledger.returns.advance(uuid -> p);
            var write = Objects.requireNonNull(ledger.journal.delivery());
            var serial = UUID.fromString(id);
            var other =
                    new UUID(
                            serial.getMostSignificantBits(),
                            serial.getLeastSignificantBits() ^ 1024L);
            h.assertTrue(
                    !ledger.journal.begin(other.toString(), "send", p.getUUID()),
                    "shard collision");
            write.work().get(10, TimeUnit.SECONDS);
            h.assertTrue(
                    original.equals(new JournalStore(dir).read(id))
                            && ledger.returns.count() == 1
                            && p.getInventory().isEmpty(),
                    "premature publish");
            if (phase == 0) {
                ledger.journal.finish();
            }
            if (phase == 1) {
                ledger.returns.advance(uuid -> null);
            }
            if (phase == 2) {
                for (int i = 0; i < 36; i++) {
                    p.getInventory().setItem(i, new ItemStack(Items.STONE));
                }
                ledger.returns.advance(uuid -> p);
                p.getInventory().clearContent();
            }
            if (phase == 3) {
                ledger.returns.advance(uuid -> p);
            }
        }
        h.assertTrue(
                ledger.returns.count() == 0
                        && id.equals(ServiceDesk.key(p.getInventory().getItem(0)))
                        && ledger.journal.applied(id, new JournalStore(dir).read(id)),
                "no durable delivery");
        Files.delete(dir.resolve("pack-" + JournalFiles.shard(id) + ".nbt"));
        Files.delete(dir);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void priorSenderRollback(GameTestHelper h) {
        var ledger = new CompanionLedger();
        var a = h.makeMockPlayer(GameType.SURVIVAL);
        var b = h.makeMockPlayer(GameType.SURVIVAL);
        var c = h.makeMockPlayer(GameType.SURVIVAL);
        String id = UUID.randomUUID().toString();
        for (var actor : List.of(a, b, b, c)) {
            boolean receive =
                    actor != a && !Patterns.data(actor).getCompound("custodyReceipts").contains(id);
            h.assertTrue(
                    ledger.journal.begin(id, receive ? "accept" : "send", actor.getUUID()),
                    "intent");
            ledger.journal.commit(id, actor, receive);
        }
        var recovered =
                new CompanionLedger(ledger.save(new CompoundTag(), h.getLevel().registryAccess()));
        for (var p : List.of(a, b, c)) {
            recovered.journal.login(p);
        }
        h.assertTrue(!recovered.safety.blocked(id), "false rollback");
        Patterns.data(a).getCompound("custodyReceipts").remove(id);
        recovered.journal.login(a);
        h.assertTrue(recovered.safety.blocked(id), "forgot first sender");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void staleGroundCopy(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var ledger = CompanionLedger.get(h.getLevel());
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(p, stack);
        var drop = new ItemEntity(h.getLevel(), 0, 0, 0, stack);
        var stale = new ItemEntity(h.getLevel(), 0, 0, 0, stack.copy());
        stale.setUUID(drop.getUUID());
        h.assertTrue(ledger.desk.deposit(drop, p.getUUID()), "deposit");
        var ticket = ledger.desk.snapshot(p).getFirst().getString("ticket");
        h.assertTrue(ledger.desk.handle(p, ticket, "claim"), "claim");
        ledger.desk.drops.watch(stale, stale.getItem(), p.getUUID());
        h.assertTrue(
                ledger.safety.blocked(ServiceDesk.key(stack)) && !stale.isRemoved(),
                "rollback not isolated");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void disabledRegistration(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var partner = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(p, partner);
        var plain = new ItemStack(partner.getItem());
        p.setItemInHand(InteractionHand.OFF_HAND, plain);
        var token = Registration.preview(p);
        boolean previous = CompanionEvents.registrationAllowed();
        try {
            CompanionEvents.REGISTER.set(false);
            h.assertTrue(
                    !Registration.confirm(p, token)
                            && !Companions.adopt(p, plain)
                            && DollKind.standard(plain)
                            && Registration.preview(p).isEmpty(),
                    "disabled registration");
            var home = TabletItem.Progress.home(p);
            h.assertTrue(
                    home.cursor().partners() == 1
                            && home.cursor().featured().equals("hina")
                            && home.companions().isEmpty()
                            && home.desk().isEmpty()
                            && Companions.registered(p, Companions.id(partner)),
                    "homepage or existing partner");
        } finally {
            CompanionEvents.REGISTER.set(previous);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void compactHistory(GameTestHelper h) {
        var a = h.makeMockPlayer(GameType.SURVIVAL);
        var b = h.makeMockPlayer(GameType.SURVIVAL);
        var desk = ServiceDesk.of(a);
        var s = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(a, s);
        a.setItemInHand(InteractionHand.OFF_HAND, s);
        a.getInventory().setItem(7, new ItemStack(Bapp.GIFT.get()));
        var id = ServiceDesk.key(s);
        var ledger = CompanionLedger.get(h.getLevel());
        boolean previous = CompanionEvents.history();
        try {
            CompanionEvents.HISTORY.set(false);
            h.assertTrue(desk.send(a, b, "private", 0, id), "send");
            var ticket = desk.snapshot(b).getFirst().getString("ticket");
            h.assertTrue(desk.handle(b, ticket, "claim"), "claim");
            h.assertTrue(
                    !ledger.view(id).contains("gifts")
                            && Companions.snapshot(b)
                                            .getFirst()
                                            .getCompound("total")
                                            .getInt("giftCount")
                                    == 1
                            && ledger.registry.matches(b.getMainHandItem()),
                    "compact gift lost custody or stored letter");
        } finally {
            CompanionEvents.HISTORY.set(previous);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void malformedQueue(GameTestHelper h) {
        var data = new CompanionLedger().save(new CompoundTag(), h.getLevel().registryAccess());
        var pending = new CompoundTag();
        data.put("pending", pending);
        pending.putString(UUID.randomUUID().toString(), "unreadable");
        var before = data.copy();
        boolean refused = false;
        try {
            new CompanionLedger(data);
        } catch (IllegalStateException expected) {
            refused = true;
        }
        h.assertTrue(refused && before.equals(data), "unreadable queue overwritten");
        h.succeed();
    }
}
