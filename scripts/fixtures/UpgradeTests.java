package dev.bapp;

import java.nio.file.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.*;

/** Compiled only by upgrade_fixture.py, against both actual revisions. */
@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class UpgradeTests {
    @GameTest(template = "empty")
    public static void persistentWorld(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var file = level.getServer().getWorldPath(LevelResource.ROOT).resolve("upgrade.nbt");
        var registries = level.registryAccess();
        var actor = h.makeMockPlayer(GameType.SURVIVAL);
        var receiver = h.makeMockPlayer(GameType.SURVIVAL);
        var ledger = CompanionLedger.get(level);
        var pos = new BlockPos(129, -55, 129);
        var phase = System.getProperty("bapp.phase");
        if ("before".equals(phase)) {
            h.assertTrue(!Files.exists(file), "not a fresh fixture");
            var root = new CompoundTag();
            var old = new ItemStack(Bapp.PLUSHIES.get("ayane-ii").get());
            old.set(DataComponents.CUSTOM_NAME, Component.literal("keepsake"));
            Companions.sewn(actor, old);
            Companions.event(actor, old, "hug");
            level.setBlockAndUpdate(
                    pos, ((BlockItem) old.getItem()).getBlock().defaultBlockState());
            ((PlushEntity) level.getBlockEntity(pos)).store(old);
            root.put("placed", old.save(registries));
            var gift = new ItemStack(old.getItem());
            Companions.sewn(actor, gift);
            actor.setItemInHand(InteractionHand.OFF_HAND, gift);
            actor.getInventory().setItem(2, new ItemStack(Bapp.GIFT.get()));
            root.putUUID("receiver", receiver.getUUID());
            root.putUUID("gift", Companions.id(gift));
            h.assertTrue(
                    ledger.desk.send(actor, receiver, "archive", 0, ServiceDesk.key(gift)), "send");
            var kept = new ItemStack(Bapp.PLUSHIES.get("hina").get());
            Companions.sewn(actor, kept);
            actor.setItemInHand(InteractionHand.OFF_HAND, kept);
            root.putUUID("kept", Companions.id(kept));
            var linked = new ItemStack(kept.getItem());
            Companions.sewn(actor, linked);
            actor.setItemInHand(InteractionHand.OFF_HAND, linked);
            root.put("prior", linked.save(registries));
            h.assertTrue(Companions.release(actor, Companions.id(linked)), "physical unlink");
            actor.getInventory().setItem(5, actor.getOffhandItem());
            actor.setItemInHand(InteractionHand.OFF_HAND, kept);
            root.putUUID("actor", actor.getUUID());
            Patterns.learn(actor, "koyuki-ice");
            VariantUnlocks.visit(
                    actor,
                    "hoshino-wandering",
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace("forest"));
            root.put("data", actor.getPersistentData().copy());
            root.put("inventory", actor.getInventory().save(new ListTag()));
            NbtIo.writeCompressed(root, file);
        } else {
            var root = NbtIo.readCompressed(file, NbtAccounter.create(1024 * 1024));
            actor.setUUID(root.getUUID("actor"));
            receiver.setUUID(root.getUUID("receiver"));
            actor.getPersistentData().merge(root.getCompound("data"));
            h.assertTrue(
                    Patterns.known(actor, "koyuki-ice")
                            && !Patterns.known(actor, "hoshino-wandering")
                            && Patterns.data(actor)
                                    .getCompound("biomes/hoshino-wandering")
                                    .getBoolean("minecraft:forest"),
                    "lost learned pattern or partial exploration");
            if (VariantUnlocks.listens("ride")) {
                var test = h.makeMockPlayer(GameType.SURVIVAL);
                test.setItemInHand(
                        InteractionHand.OFF_HAND, new ItemStack(Bapp.PLUSHIES.get("yuuka").get()));
                VariantUnlocks.tick(test);
                h.assertTrue(!Patterns.known(test, "yuuka-motors"), "missing minecart");
                test.startRiding(
                        net.minecraft.world.entity.EntityType.MINECART.create(level), true);
                VariantUnlocks.tick(test);
                test.stopRiding();
                h.assertTrue(Patterns.known(test, "yuuka-motors"), "v3 ride");
                test.setItemInHand(
                        InteractionHand.OFF_HAND,
                        new ItemStack(Bapp.PLUSHIES.get("mutsuki").get()));
                VariantUnlocks.signal(test, "craft", "minecraft:paper");
                h.assertTrue(!Patterns.known(test, "mutsuki-ii"), "wrong recipe");
                VariantUnlocks.signal(test, "craft", "minecraft:map");
                h.assertTrue(Patterns.known(test, "mutsuki-ii"), "v3 craft");
            }
            actor.getInventory().load(root.getList("inventory", Tag.TAG_COMPOUND));
            ledger.journal.login(actor);
            h.assertTrue(
                    root.getUUID("kept").equals(Companions.id(actor.getOffhandItem())),
                    "updated model item");
            var expected = ItemStack.parseOptional(registries, root.getCompound("placed"));
            var prior = ItemStack.parseOptional(registries, root.getCompound("prior"));
            h.assertTrue(
                    DollKind.standard(actor.getInventory().getItem(5))
                            && !ledger.registry.active(ServiceDesk.key(prior))
                            && !ledger.registry.matches(prior)
                            && ledger.journal.evidence(ServiceDesk.key(prior)).isEmpty(),
                    "unlink revived on restart");
            var stored = ((PlushEntity) level.getBlockEntity(pos)).takeCopy();
            h.assertTrue(
                    !stored.isEmpty()
                            && ItemStack.matches(stored, expected)
                            && ledger.registry.matches(stored)
                            && Companions.snapshot(actor).stream()
                                    .anyMatch(
                                            row ->
                                                    row.getString("fullSerial")
                                                                    .equals(ServiceDesk.key(stored))
                                                            && row.getCompound("total")
                                                                            .getLong("hug")
                                                                    == 1),
                    "lost legacy block or history");
            var serial = root.getUUID("gift").toString();
            var evidence = ledger.journal.evidence(serial);
            var receipt =
                    ledger.save(new CompoundTag(), registries)
                            .getCompound("receipts")
                            .getCompound(serial);
            h.assertTrue(
                    !ledger.safety.blocked(serial)
                            && evidence.contains("token")
                            && evidence.getString("token").equals(receipt.getString("token")),
                    "journal");
            if (!"after".equals(phase)) {
                h.assertTrue(
                        !evidence.contains("item")
                                && !evidence.contains("after")
                                && "accept".equals(evidence.getString("action")),
                        "unexpected payload or transition");
            }
            if ("after".equals(phase)) {
                var ticket = ledger.desk.snapshot(receiver).getFirst().getString("ticket");
                h.assertTrue(
                        ledger.desk.handle(receiver, ticket, "claim")
                                && !ledger.desk.handle(receiver, ticket, "claim"),
                        "legacy gift claim");
                root.put(
                        "plain",
                        new ItemStack(Bapp.PLUSHIES.get("hina").get(), 16).save(registries));
                root.put("received", receiver.getInventory().save(new ListTag()));
                root.put("player", receiver.getPersistentData().copy());
                NbtIo.writeCompressed(root, file);
            } else {
                var plain = ItemStack.parseOptional(registries, root.getCompound("plain"));
                h.assertTrue(
                        plain.getCount() == 16
                                && plain.getMaxStackSize() == 16
                                && Companions.id(plain) == null,
                        "ordinary stack changed after restart or retirement");
                receiver.getPersistentData().merge(root.getCompound("player"));
                ledger.journal.login(receiver);
                receiver.getInventory().load(root.getList("received", Tag.TAG_COMPOUND));
                h.assertTrue(
                        ledger.desk.snapshot(receiver).isEmpty()
                                && !ledger.safety.blocked(serial)
                                && serial.equals(
                                        ServiceDesk.key(receiver.getInventory().getItem(0))),
                        "replay after restart");
            }
            var list = new SewingMenu(0, actor.getInventory()).designs;
            if ("next".equals(phase)) {
                h.assertTrue(
                        !list.contains("hina") && ledger.registry.matches(actor.getOffhandItem()),
                        "retired existing doll");
            }
            if (Bapp.PLUSHIES.containsKey("fixture_new")) {
                h.assertTrue(
                        list.contains("hina") == "restart".equals(phase)
                                && list.contains("beena")
                                && RoleLifecycle.interactive("hina")
                                && ledger.registry.matches(actor.getOffhandItem()),
                        "hidden/restored/retired identity or independent paper");
                h.assertTrue(
                        !RoleLifecycle.interactive("ayane-ii") && RoleLifecycle.legacy("ayane-ii"),
                        "archived block still interactive");
                h.assertTrue(
                        !list.contains("ayane-ii") && list.contains("fixture_new"), "catalogue");
            } else {
                h.assertTrue(
                        list.contains("ayane-ii") && list.contains("hina"), "current catalogue");
            }
        }
        h.succeed();
    }
}
