package dev.bapp;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class LifecycleSafetyTests {
    @GameTest(template = "empty")
    public static void quarantineBadBlock(GameTestHelper h) {
        var item = Bapp.PLUSHIES.get("hina").get();
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var registries = p.registryAccess();
        var stack = new ItemStack(item);
        Companions.sewn(p, stack);
        var root = new CompoundTag();
        var data = (CompoundTag) stack.save(registries);
        data.putString("id", Bapp.ID + ":shiroko");
        data.putString("foreign", "preserve");
        root.put("plush", data);
        var doll = new PlushEntity(BlockPos.ZERO, item.getBlock().defaultBlockState());
        doll.loadWithComponents(root, registries);
        h.assertTrue(
                doll.unreadable()
                        && doll.takeCopy().isEmpty()
                        && !doll.allowed(p)
                        && Companions.id(stack).equals(doll.serial()),
                "mismatch minted a new stack");
        h.assertTrue(
                data.equals(doll.saveWithFullMetadata(registries).get("plush"))
                        && !doll.getUpdateTag(registries).contains("plush"),
                "lost or broadcast raw contents");
        root.putString("plush", "wrong type");
        doll.loadWithComponents(root, registries);
        h.assertTrue(
                doll.unreadable()
                        && "wrong type"
                                .equals(doll.saveWithFullMetadata(registries).getString("plush")),
                "bad tag silently erased");
        root.put("plush", stack.save(registries));
        doll.loadWithComponents(root, registries);
        h.assertTrue(
                !doll.unreadable() && ItemStack.matches(stack, doll.takeCopy()), "could not retry");
        h.succeed();
    }

    private static void expectRefusal(GameTestHelper h, CompoundTag data, String fault) {
        var before = data.copy();
        try {
            new CompanionLedger(data);
        } catch (IllegalStateException expected) {
            h.assertTrue(before.equals(data), "mutated rejected ledger: " + fault);
            return;
        }
        h.fail("loaded unsafe schema: " + fault);
    }

    @GameTest(template = "empty")
    public static void requiredLedgerFields(GameTestHelper h) {
        var data = new CompanionLedger().save(new CompoundTag(), h.getLevel().registryAccess());
        SaveFormat.check(data);
        for (String key : data.getAllKeys()) {
            var broken = data.copy();
            broken.remove(key);
            expectRefusal(h, broken, key);
        }
        for (String key : List.of("identities", "desk", "receipts", "holds")) {
            var broken = data.copy();
            broken.getCompound(key).putInt("bad", 1);
            expectRefusal(h, broken, key);
        }
        expectRefusal(h, new CompoundTag(), "unstamped");
        data.putInt("storage_schema", 2);
        expectRefusal(h, data, "unsupported test schema");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void fixedSchemaThreeLedger(GameTestHelper h) {
        // Independent of the current writer: a format change must confront this fixture.
        var old = new CompoundTag();
        old.putInt("storage_schema", 3);
        old.putInt("minimum_reader", 3);
        old.putString("migration_state", "complete");
        old.putString("last_writer", "0.4.0-beta.5-dev.1");
        for (String branch :
                List.of(
                        "roles",
                        "holds",
                        "receipts",
                        "identities",
                        "anchors",
                        "totals",
                        "desk",
                        "pending",
                        "quarantine")) old.put(branch, new CompoundTag());
        var role = Companions.child(old.getCompound("roles"), "hina");
        role.putString("state", "ACTIVE");
        role.putInt("revision", 1);
        String serial = "debd9226-aba6-4b71-aadc-658de505be72";
        var identity = Companions.child(old.getCompound("identities"), serial);
        identity.putString("role", "hina");
        identity.putUUID("owner", UUID.fromString("299ac24c-47ae-4b91-b897-a61750232bc2"));
        old.getCompound("holds").putString(serial, "duplicate_inventory");
        var before = old.copy();
        var access = h.getLevel().registryAccess();
        var saved = new CompanionLedger(old).save(new CompoundTag(), access);
        SaveFormat.check(saved);
        h.assertTrue(
                before.equals(old)
                        && saved.getInt("storage_schema") == 3
                        && saved.getInt("minimum_reader") == 3
                        && saved.getCompound("roles").contains("hina")
                        && saved.getCompound("identities").equals(before.getCompound("identities"))
                        && saved.getCompound("holds").equals(before.getCompound("holds")),
                "schema 3 changed identity or lost custody protection");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void schemaThreeCompatibility(GameTestHelper h) {
        var access = h.getLevel().registryAccess();
        var prior = new CompanionLedger().save(new CompoundTag(), access);
        prior.putString("last_writer", "0.4.0-beta.3-dev.3");
        var before = prior.copy();
        var updated = new CompanionLedger(prior).save(new CompoundTag(), access);
        h.assertTrue(
                before.equals(prior)
                        && updated.getString("last_writer")
                                .equals(System.getProperty("bapp.expectedVersion")),
                "writer does not match Gradle or old input mutated");
        updated.putString("last_writer", before.getString("last_writer"));
        h.assertTrue(before.equals(updated), "schema 3 round trip");
        var future = prior.copy();
        future.putInt("minimum_reader", 4);
        expectRefusal(h, future, "requires future reader");
        var broken = prior.copy();
        broken.getCompound("roles").getCompound("hina").putString("state", "typo");
        expectRefusal(h, broken, "invalid role");
        var unknown = prior.copy();
        var row = Companions.child(unknown.getCompound("identities"), UUID.randomUUID().toString());
        row.putUUID("owner", UUID.randomUUID());
        row.putString("role", "missing_role");
        expectRefusal(h, unknown, "unregistered role");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void rejectFutureOrReusedRole(GameTestHelper h) {
        for (String fault :
                List.of("future", "truncated", "pending", "legacy", "missing", "type")) {
            var data = new CompanionLedger().save(new CompoundTag(), h.getLevel().registryAccess());
            switch (fault) {
                case "future" -> data.putInt("storage_schema", 999);
                case "truncated" -> data.remove("storage_schema");
                case "pending" -> data.putString("migration_state", "in_progress");
                case "legacy" ->
                        data.getCompound("roles").getCompound("hina").putString("state", "LEGACY");
                case "missing" ->
                        data.getCompound("roles")
                                .put(
                                        "absent_future_role",
                                        data.getCompound("roles").getCompound("hina"));
                case "type" -> data.putInt("receipts", 1);
            }
            expectRefusal(h, data, fault);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void deliveryBudget(GameTestHelper h) {
        var ledger = new CompanionLedger();
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var q = h.makeMockPlayer(GameType.SURVIVAL);
        var online = Map.of(p.getUUID(), p, q.getUUID(), q);
        for (var player : List.of(p, p, q)) {
            var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
            Companions.sewn(player, stack);
            ledger.registry.assign(stack);
            var drop = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), 0, 0, 0, stack);
            h.assertTrue(ledger.recover(drop, player.getUUID(), "returned"), "queue setup");
            ledger.returns.schedule(player);
        }
        ledger.returns.advance(online::get);
        h.assertTrue(ledger.returns.count() == 2 && !p.getInventory().isEmpty(), "batch delivery");
        ledger.returns.schedule(p);
        ledger.returns.advance(online::get);
        h.assertTrue(
                ledger.returns.count() == 1 && !q.getInventory().isEmpty(),
                "starved second player");
        ledger.returns.advance(id -> null);
        h.assertTrue(ledger.returns.count() == 1, "disconnected player lost parcel");
        ledger.returns.schedule(p);
        ledger.returns.advance(online::get);
        h.assertTrue(ledger.returns.count() == 0, "relogin retry");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void uncertainStorage(GameTestHelper h) throws Exception {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var ledger = CompanionLedger.get(h.getLevel());
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(p, stack);
        String id = ServiceDesk.key(stack);
        var drop =
                new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), 0, 0, 0, stack.copy());
        h.assertTrue(ledger.desk.deposit(drop, p.getUUID()), "test deposit");
        String ticket = ledger.desk.snapshot(p).getFirst().getString("ticket");
        var aux = new net.neoforged.neoforge.items.ItemStackHandler(1);
        var box = new ItemStack(Items.SHULKER_BOX);
        box.set(
                net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(
                        List.of(new ItemStack(Items.STONE))));
        p.getInventory().setItem(4, box);
        aux.setStackInSlot(0, stack);
        var chest =
                new net.minecraft.world.level.block.entity.ChestBlockEntity(
                        BlockPos.ZERO,
                        net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        var adapter =
                new StorageAdapters.Adapter() {
                    @Override
                    public net.neoforged.neoforge.items.IItemHandler block(
                            net.minecraft.world.level.block.entity.BlockEntity target) {
                        return target == chest ? aux : null;
                    }

                    @Override
                    public net.neoforged.neoforge.items.IItemHandler item(ItemStack target) {
                        if (target != box) return null;
                        if (aux.getStackInSlot(0).isEmpty())
                            throw new IllegalStateException("test unavailable");
                        return aux;
                    }
                };
        try (var registration = StorageAdapters.register(adapter)) {
            var search = new CompanionSearch(h.getLevel(), Companions.id(stack));
            h.assertTrue(
                    search.find((net.minecraft.world.level.block.entity.BlockEntity) chest)
                            == stack,
                    "ignored auxiliary slot attached to a vanilla container");
            h.assertTrue(
                    CompanionSearch.custody(p, Companions.id(stack), false)
                                    == StorageProbe.Result.FOUND
                            && !ledger.desk.handle(p, ticket, "claim"),
                    "ignored auxiliary slot");
            aux.setStackInSlot(0, ItemStack.EMPTY);
            h.assertTrue(
                    CompanionSearch.custody(p, Companions.id(stack), false)
                                    == StorageProbe.Result.UNKNOWN
                            && !ledger.desk.handle(p, ticket, "claim"),
                    "incomplete probe allowed release");
            CompanionPresence.logout(
                    new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(
                            p));
            h.assertTrue(
                    !ledger.save(new CompoundTag(), p.registryAccess()).contains("offline"),
                    "offline index");
        }
        h.assertTrue(
                ledger.desk.handle(p, ticket, "claim") && !ledger.desk.handle(p, ticket, "claim"),
                "retry failed");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void rollbackAfterGift(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var q = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var ledger = CompanionLedger.get(level);
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        Companions.sewn(p, stack);
        var serial = Companions.id(stack);
        String id = serial.toString();
        p.setItemInHand(InteractionHand.OFF_HAND, stack);
        p.getInventory().setItem(1, new ItemStack(Bapp.GIFT.get()));
        h.assertTrue(ledger.desk.send(p, q, "rollback", 0, id), "send");
        var ticket = ledger.desk.snapshot(q).getFirst().getString("ticket");
        h.assertTrue(ledger.desk.handle(q, ticket, "claim"), "claim");
        var evidence = ledger.journal.evidence(id);
        h.assertTrue(
                p.getUUID().equals(evidence.getUUID("registered"))
                        && q.getUUID().equals(evidence.getUUID("owner"))
                        && !evidence.contains("item")
                        && !evidence.contains("after"),
                "wrong participants or duplicated payload");
        var copy = new CompanionLedger(ledger.save(new CompoundTag(), level.registryAccess()));
        Patterns.data(p).getCompound("custodyReceipts").remove(id);
        copy.journal.login(p);
        h.assertTrue(copy.safety.reason(id).equals("sender_rollback"), "sender rollback missed");
        Patterns.data(q).getCompound("custodyReceipts").remove(id);
        ledger.journal.login(q);
        h.assertTrue(
                ledger.safety.blocked(id) && !CustodyRepair.reconcile(p, serial),
                "sender reclaimed receipt");
        q.getInventory().removeItemNoUpdate(0);
        h.assertTrue(
                !CustodyRepair.reconcile(q, serial)
                        && ledger.safety.blocked(id)
                        && !ledger.reserved(id),
                "receipt minted a new item");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void shardIsolationAndOverflow(GameTestHelper h) throws IOException {
        var dir = Files.createTempDirectory("bapp-isolated-");
        String a = new UUID(0, 17).toString(), b = new UUID(0, 23).toString();
        var intent = new CompoundTag();
        intent.putString("token", UUID.randomUUID().toString());
        intent.putString("id", b);
        var writer = new JournalStore(dir, JournalFiles.NORMAL, 1);
        writer.write(b, intent);
        var broken = dir.resolve("pack-17.nbt");
        JournalFiles.write(broken, new CompoundTag());
        var reader = new JournalStore(dir);
        reader.check((id, token) -> h.assertTrue(id.equals(b), "unexpected record"));
        h.assertTrue(
                reader.damaged() == 1
                        && reader.blocked(a)
                        && !reader.blocked(b)
                        && reader.read(b).equals(intent),
                "corruption spread");
        reader.write(b, intent);
        Files.delete(broken);
        Files.delete(dir.resolve("pack-" + JournalFiles.overflow(b) + ".nbt"));
        Files.delete(dir);
        h.succeed();
    }
}
