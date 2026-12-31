package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.SewingCosts.*;
import dev.bapp.TabletItem.Progress;
import io.netty.buffer.Unpooled;
import java.io.*;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class ExpansionTests {
    private static final String CUSTOM =
            """
        {"version":1,"default":[{"tag":"minecraft:wool","count":2},{"item":"minecraft:string","count":4}],
        "overrides":{"hoshino":[{"tag":"minecraft:wool","count":2},{"item":"minecraft:white_wool","count":1}]}}
        """;

    @GameTest(template = "empty")
    public static void materialAllocation(GameTestHelper h) {
        for (int a = 1; a <= 3; a++) {
            for (int b = 1; b <= 3; b++) {
                for (int x = 0; x <= 3; x++) {
                    for (int y = 0; y <= 3; y++) {
                        for (int z = 0; z <= 3; z++) {
                            var cost =
                                    new Cost(
                                            new Need(List.of(Items.RED_WOOL, Items.WHITE_WOOL), a),
                                            new Need(
                                                    List.of(Items.BLUE_WOOL, Items.WHITE_WOOL), b));
                            boolean possible = x + z >= a && y + z >= b && x + y + z >= a + b;
                            for (boolean reverse : List.of(false, true)) {
                                var slots =
                                        new ArrayList<>(
                                                List.of(
                                                        new ItemStack(Items.RED_WOOL, x),
                                                        new ItemStack(Items.WHITE_WOOL, z),
                                                        new ItemStack(Items.BLUE_WOOL, y),
                                                        new ItemStack(Items.STICK, 7)));
                                if (reverse) {
                                    Collections.reverse(slots);
                                }
                                h.assertTrue(
                                        cost.pay(slots, false) == possible
                                                && slots.stream()
                                                                .mapToInt(ItemStack::getCount)
                                                                .sum()
                                                        == x + y + z + 7,
                                        "allocation preview mutated inventory");
                                h.assertTrue(
                                        cost.pay(slots, true) == possible
                                                && slots.stream()
                                                                .mapToInt(ItemStack::getCount)
                                                                .sum()
                                                        == x + y + z + 7 - (possible ? a + b : 0),
                                        "allocation conservation");
                            }
                        }
                    }
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void reloadFallback(GameTestHelper h) throws Exception {
        var field = CostSync.class.getDeclaredField("server");
        field.setAccessible(true);
        var reload = CostSync.class.getDeclaredMethod("reload", ResourceProvider.class);
        reload.setAccessible(true);
        var saved = field.get(null);
        Function<String, ResourceProvider> provider =
                json ->
                        key ->
                                Optional.of(
                                        new Resource(
                                                null,
                                                () ->
                                                        new ByteArrayInputStream(
                                                                json.getBytes(
                                                                        java.nio.charset
                                                                                .StandardCharsets
                                                                                .UTF_8))));
        try {
            field.set(null, null);
            boolean rejected = false;
            try {
                reload.invoke(null, provider.apply("{}"));
            } catch (InvocationTargetException e) {
                rejected = e.getCause() instanceof IllegalStateException;
            }
            h.assertTrue(rejected && field.get(null) == null, "invalid startup accepted");
            reload.invoke(null, provider.apply(CUSTOM));
            var valid = (CostSync) field.get(null);
            h.assertTrue(
                    valid.revision() == 1 && valid.book().forId("hoshino").second().count() == 1,
                    "valid reload");
            reload.invoke(null, provider.apply("{}"));
            h.assertTrue(field.get(null) == valid, "invalid reload replaced snapshot");
            reload.invoke(null, ResourceProvider.EMPTY);
            var fallback = (CostSync) field.get(null);
            h.assertTrue(
                    fallback.revision() == 2 && fallback.book().equals(CostSync.defaults()),
                    "missing config fallback");
        } finally {
            field.set(null, saved);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void overlappingMaterials(GameTestHelper h) throws IOException {
        var book = SewingCosts.read(new StringReader(CUSTOM));
        var cost = book.forId("hoshino");
        h.assertTrue(
                book.forId("hoshino-classic").equals(CostSync.defaults().standard()),
                "variant inherited cost");
        var items = List.of(new ItemStack(Items.WHITE_WOOL), new ItemStack(Items.RED_WOOL));
        h.assertTrue(
                !cost.pay(items, true) && items.stream().allMatch(i -> i.getCount() == 1),
                "double spend");
        items.getLast().grow(1);
        h.assertTrue(cost.pay(items, false) && items.getLast().getCount() == 2, "dry run");
        h.assertTrue(
                cost.pay(items, true) && items.stream().allMatch(ItemStack::isEmpty), "allocation");
        var packet = new CostSync(31, book);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            CostSync.CODEC.encode(buf, packet);
            h.assertTrue(
                    packet.equals(CostSync.CODEC.decode(buf)) && !buf.isReadable(), "cost sync");
        } finally {
            buf.release();
        }
        for (String bad :
                List.of(
                        CUSTOM.replace("hoshino", "missing"),
                        CUSTOM.replace("minecraft:white_wool", Bapp.ID + ":hoshino"),
                        CUSTOM.replace("minecraft:wool", Bapp.ID + ":plushies"),
                        CUSTOM.replace("minecraft:wool", "minecraft:air"),
                        CUSTOM.replace("minecraft:string", "minecraft:unknown"),
                        CUSTOM.replace(":4}", ":0}"),
                        CUSTOM.replace(":2}", ":65}"),
                        CUSTOM.replace(":1,", ":2,"),
                        CUSTOM.replace("\"version\":1", "\"version\":1,\"version\":1"))) {
            boolean rejected = false;
            try {
                SewingCosts.read(new StringReader(bad));
            } catch (RuntimeException | IOException ex) {
                rejected = true;
            }
            h.assertTrue(rejected, "accepted " + bad);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void archivePages(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var serials = new HashSet<String>();
        var first = new ItemStack(Bapp.PLUSHIES.get("hoshino").get());
        for (int n = 1; n <= 1000; n++) {
            var stack = n == 1 ? first : new ItemStack(first.getItem());
            Companions.adopt(p, stack);
            var id = Companions.id(stack);
            if (n <= 129) {
                serials.add(id.toString());
                var drop = new ItemEntity(level, 0, 0, 0, stack);
                drop.lifespan = 1;
                drop.tick();
            }
            if (n == 100 || n == 500 || n == 1000) {
                long start = System.nanoTime();
                var page = Progress.snapshot(p, Progress.Reply.PARTNERS, n - 1);
                var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
                try {
                    Progress.CODEC.encode(buf, page);
                    System.out.println(
                            "BAPP snapshot n="
                                    + n
                                    + " ns="
                                    + (System.nanoTime() - start)
                                    + " bytes="
                                    + buf.readableBytes());
                    h.assertTrue(
                            page.cursor().partners() == n
                                    && page.companions().size() == (n - 1) % 64 + 1
                                    && page.equals(Progress.CODEC.decode(buf)),
                            "partner page " + n);
                } finally {
                    buf.release();
                }
            }
            if (n == 64 || n == 65) {
                var boundary = Progress.snapshot(p, Progress.Reply.PARTNERS, Integer.MAX_VALUE);
                h.assertTrue(
                        boundary.cursor().partners() == n
                                && boundary.companions().size() == (n == 64 ? 64 : 1),
                        "partner boundary");
            }
        }
        h.assertTrue(
                Progress.snapshot(p, Progress.Reply.PARTNERS, -1).cursor().partner() == 0,
                "negative partner index");
        var partnerIds = new HashSet<String>();
        for (int i = 0; i < 1000; i += 64) {
            for (var row : Progress.snapshot(p, Progress.Reply.PARTNERS, i).companions()) {
                h.assertTrue(partnerIds.add(row.getString("serial")), "duplicate partner page");
            }
        }
        h.assertTrue(partnerIds.size() == 1000, "incomplete partner pages");
        var stranger = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(
                Progress.snapshot(stranger, Progress.Reply.MAIL, 128).desk().isEmpty(),
                "mail privacy");
        var page = Progress.snapshot(p, Progress.Reply.MAIL, Integer.MAX_VALUE);
        h.assertTrue(page.cursor().mail() == 128 && page.desk().size() == 1, "last page");
        var partners = Progress.snapshot(p, Progress.Reply.PARTNERS, 64);
        h.assertTrue(
                partners.desk().isEmpty()
                        && page.companions().isEmpty()
                        && page.mergePage(partners).companions().equals(partners.companions())
                        && partners.mergePage(page).desk().equals(page.desk()),
                "partial snapshot merge");
        var rows = new ArrayList<>(ServiceDesk.of(p).snapshot(p));
        rows.addAll(page.desk());
        h.assertTrue(
                rows.size() == 129
                        && rows.stream().allMatch(r -> serials.remove(r.getString("id")))
                        && serials.isEmpty(),
                "desk overlap");
        var ticket = page.desk().getFirst().getString("ticket");
        var saved = CompanionLedger.get(level).save(new CompoundTag(), level.registryAccess());
        var restored = new CompanionLedger(saved).desk;
        for (int i = 0; i < 36; i++) {
            p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        }
        h.assertTrue(!restored.handle(p, ticket, "claim"), "full inventory consumed parcel");
        p.getInventory().setItem(0, ItemStack.EMPTY);
        h.assertTrue(
                restored.handle(p, ticket, "claim") && !restored.handle(p, ticket, "claim"),
                "restored last page replay");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void customStation(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(pos, Bapp.STATION.get().defaultBlockState());
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5);
        var inv = p.getInventory();
        var access = ContainerLevelAccess.create(level, pos);
        var oldMenu = new SewingMenu(10, inv, access);
        try (var stream =
                ExpansionTests.class.getResourceAsStream("/data/" + Bapp.ID + "/sewing.json")) {
            if (stream != null) {
                var bundled =
                        SewingCosts.read(new InputStreamReader(stream, StandardCharsets.UTF_8));
                for (int i = 0; i < oldMenu.designs.size(); i++) {
                    h.assertTrue(
                            oldMenu.cost(i).equals(bundled.forId(oldMenu.designs.get(i))),
                            "server did not load bundled costs");
                }
            }
        }
        int ix = oldMenu.designs.indexOf("hoshino");
        inv.setItem(0, new ItemStack(Bapp.PATTERN.get()));
        h.assertTrue(oldMenu.clickMenuButton(p, SewingMenu.LEARN + ix), "learn");
        // Synchronous GameTest only: swap a resolved snapshot without touching any world files.
        var field = CostSync.class.getDeclaredField("server");
        field.setAccessible(true);
        var old = field.get(null);
        try {
            field.set(null, new CostSync(42, SewingCosts.read(new StringReader(CUSTOM))));
            inv.setItem(1, new ItemStack(Items.WHITE_WOOL));
            inv.setItem(2, new ItemStack(Items.RED_WOOL, 2));
            int action = SewingMenu.MAKE + ix;
            h.assertTrue(!oldMenu.clickMenuButton(p, action), "stale menu");
            var menu = new SewingMenu(11, inv, access);
            menu.setCarried(new ItemStack(Items.STICK));
            h.assertTrue(!menu.clickMenuButton(p, action), "cursor");
            menu.setCarried(ItemStack.EMPTY);
            h.assertTrue(
                    menu.canPay(action)
                            && menu.clickMenuButton(p, action)
                            && menu.doll().is(Bapp.PLUSHIES.get("hoshino").get())
                            && inv.getItem(1).isEmpty()
                            && inv.getItem(2).isEmpty(),
                    "custom station cost");
            h.assertTrue(!menu.clickMenuButton(p, action), "duplicate");
        } finally {
            field.set(null, old);
        }
        h.succeed();
    }
}
