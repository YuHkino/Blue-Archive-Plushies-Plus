package dev.bapp.test;

import dev.bapp.*;
import dev.bapp.TabletItem.Progress;
import dev.bapp.TabletRoster.Filter;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class TabletTests {
    @GameTest(template = "empty")
    public static void tabletRecipe(GameTestHelper h) {
        var level = h.getLevel();
        var grid =
                CraftingInput.of(
                        2,
                        1,
                        List.of(new ItemStack(Bapp.PATTERN.get()), new ItemStack(Items.BOOK)));
        var recipe =
                level.getRecipeManager()
                        .getRecipeFor(RecipeType.CRAFTING, grid, level)
                        .orElseThrow();
        var id =
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                        Bapp.ID, "schale_tablet");
        h.assertTrue(
                id.equals(recipe.id())
                        && id.equals(
                                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(
                                        Bapp.TABLET.get())),
                "tablet registry and recipe IDs");
        var goal =
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                        Bapp.ID, "recipes/misc/schale_tablet");
        h.assertTrue(
                level.getServer().getAdvancements().get(goal) != null, "tablet recipe advancement");
        var tablet = recipe.value().assemble(grid, level.registryAccess());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.OFF_HAND, tablet);
        var result = tablet.use(level, player, InteractionHand.OFF_HAND);
        h.assertTrue(
                tablet.is(Bapp.TABLET.get())
                        && result.getResult().consumesAction()
                        && tablet.getCount() == 1
                        && tablet.getMaxStackSize() == 1,
                "tablet use");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void partnerQueryAndNoticeCodecs(GameTestHelper h) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        var query =
                new TabletAction.PartnerQuery(
                        "Hina",
                        java.util.stream.IntStream.range(0, Bapp.MAX_DESIGNS).boxed().toList(),
                        Companions.Order.TIME.ordinal(),
                        true,
                        false,
                        64,
                        17);
        var notice = new CompanionNotice("a".repeat(128), 3);
        try {
            TabletAction.PartnerQuery.CODEC.encode(buffer, query);
            h.assertTrue(buffer.readableBytes() < 4096, "oversized role hints");
            CompanionNotice.CODEC.encode(buffer, notice);
            h.assertTrue(
                    query.equals(TabletAction.PartnerQuery.CODEC.decode(buffer))
                            && notice.equals(CompanionNotice.CODEC.decode(buffer))
                            && buffer.readableBytes() == 0,
                    "partner payload codec");
        } finally {
            buffer.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void tabletHistory(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var old = h.makeMockPlayer(GameType.SURVIVAL);
        var gift = new ItemStack(Bapp.PLUSHIES.get("koyuki-ice").get());
        player.getInventory().setItem(7, gift);
        player.getInventory().tick();
        player.getInventory().tick();
        player.getInventory().removeItemNoUpdate(7);
        h.assertTrue(
                Progress.snapshot(player).collected().isEmpty(),
                "pickup automatically enrolled a gift");
        Companions.adopt(player, gift);
        var progress = Progress.snapshot(player);
        h.assertTrue(
                progress.collected().equals(List.of("koyuki-ice")) && progress.learned().isEmpty(),
                "gift must count once and not grant a pattern");
        h.assertTrue(Progress.snapshot(old).collected().isEmpty(), "shared progress");
        // Simulate loading the death-persistent tag from a dev.12/13 save.
        var root = old.getPersistentData();
        var key = net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG;
        var legacy = new net.minecraft.nbt.CompoundTag();
        legacy.putBoolean("doll/hoshino", true);
        legacy.putBoolean("claimed", true);
        root.put(key, new net.minecraft.nbt.CompoundTag());
        root.getCompound(key).put(Bapp.ID + ":patterns", legacy);
        var before = Progress.snapshot(old);
        h.assertTrue(
                before.learned().equals(List.of("hoshino")) && before.collected().isEmpty(),
                "old paper is not ownership");
        root.put(key, player.getPersistentData().getCompound(key).copy());
        var migrated = Progress.snapshot(old);
        var expected = progress.companions().getFirst().copy();
        expected.putBoolean("managed", false);
        expected.putBoolean("canRetire", false);
        h.assertTrue(
                migrated.equals(
                        new Progress(
                                progress.collected(),
                                progress.learned(),
                                List.of(expected),
                                progress.desk(),
                                progress.offhand(),
                                progress.cursor())),
                "persisted history must not grant authority");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            Progress.CODEC.encode(buffer, progress);
            Progress.CODEC.encode(buffer, before);
            h.assertTrue(
                    progress.equals(Progress.CODEC.decode(buffer))
                            && before.equals(Progress.CODEC.decode(buffer))
                            && buffer.readableBytes() == 0,
                    "snapshot codec");
        } finally {
            buffer.release();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void tabletUnknownPartners(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var partners = new net.minecraft.nbt.CompoundTag();
        for (String role : List.of("retired-partner", "", " ")) {
            var row = new net.minecraft.nbt.CompoundTag();
            if (!role.isEmpty()) row.putString("role", role);
            row.putInt("bond", 123);
            row.putLong("time", 456);
            var item = new ItemStack(Bapp.PLUSHIES.get("hina").get());
            Companions.adopt(player, item);
            partners.put(Companions.id(item).toString(), row);
            var name = TabletRoster.name(role, null);
            h.assertTrue(
                    role.isBlank()
                            ? name.equals(
                                    net.minecraft.network.chat.Component.translatable(
                                            Bapp.ID + ".album.unknownPartner"))
                            : name.getString().equals(role),
                    "unknown partner label");
            h.assertTrue(
                    name.equals(TabletRoster.name(role, ItemStack.EMPTY)),
                    "empty preview fallback");
        }
        h.assertTrue(
                TabletRoster.name(null, null).equals(TabletRoster.name("", null)),
                "null role label");
        var data = new net.minecraft.nbt.CompoundTag();
        data.put("partners", partners);
        var kept = new net.minecraft.nbt.CompoundTag();
        kept.put(Bapp.ID + ":patterns", data);
        player.getPersistentData()
                .put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, kept);
        var before = partners.copy();
        var progress = Progress.snapshot(player);
        h.assertTrue(
                progress.companions().size() == 3 && progress.cursor().partners() == 3,
                "keep historical partners");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            Progress.CODEC.encode(buffer, progress);
            var decoded = Progress.CODEC.decode(buffer);
            h.assertTrue(
                    decoded.equals(progress) && buffer.readableBytes() == 0,
                    "unknown partner snapshot codec");
            for (var row : decoded.companions()) {
                h.assertTrue(
                        !TabletRoster.name(row.getString("role"), null).getString().isBlank()
                                && row.getInt("bond") == 123
                                && row.getLong("time") == 456,
                        "historical partner display data");
            }
        } finally {
            buffer.release();
        }
        h.assertTrue(partners.equals(before), "display must preserve stored records");
        for (var item : Bapp.PLUSHIES.entrySet()) {
            var stack = new ItemStack(item.getValue().get());
            String full = stack.getHoverName().getString();
            String suffix =
                    net.minecraft.network.chat.Component.translatable(Bapp.ID + ".album.suffix")
                            .getString();
            String expected =
                    !suffix.isBlank() && full.endsWith(suffix)
                            ? full.substring(0, full.length() - suffix.length()).strip()
                            : full;
            h.assertTrue(
                    TabletRoster.name(item.getKey(), stack).getString().equals(expected),
                    "known partner name");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void tabletNavigation(GameTestHelper h) {
        var roster = new TabletRoster(new Progress(List.of("hoshino"), List.of("shiroko")));
        var seen = new LinkedHashSet<String>();
        for (int i = 0; i < roster.pages(); i++) {
            h.assertTrue(
                    roster.cards().size() <= TabletRoster.PAGE && roster.page() == i, "bad page");
            seen.addAll(roster.cards());
            roster.turn(1);
        }
        h.assertTrue(seen.equals(Bapp.PLUSHIES.keySet()), "incomplete catalogue");
        roster.filter(Filter.OWNED);
        var catalogue = ExpectedCatalogue.read();
        h.assertTrue(
                roster.cards().equals(List.of("hoshino"))
                        && roster.related().equals(catalogue.family("hoshino"))
                        && roster.related()
                                .containsAll(List.of("hoshino-classic", "hoshino-wandering")),
                "family");
        roster.filter(Filter.MISSING);
        h.assertTrue(!roster.cards().contains("hoshino"), "owned filter");
        roster.filter(Filter.VARIANT);
        var variants = new ArrayList<String>();
        for (int page = 0; page < roster.pages(); page++) {
            variants.addAll(roster.cards());
            roster.turn(1);
        }
        h.assertTrue(
                variants.equals(
                                catalogue.ids().stream()
                                        .filter(catalogue.students()::containsKey)
                                        .toList())
                        && catalogue.parents().equals(HeldBuffs.variants()),
                "variant filter");
        for (String id : catalogue.ids()) {
            roster.jump(id);
            h.assertTrue(roster.related().equals(catalogue.family(id)), "family mismatch " + id);
            h.assertTrue(
                    roster.academy(id) == roster.academy(roster.base(id)), "school mismatch " + id);
        }
        for (var pair : HeldBuffs.variants().entrySet()) {
            roster.jump(pair.getKey());
            h.assertTrue(roster.related().contains(pair.getValue()), "missing base");
            roster.jump(pair.getValue());
            h.assertTrue(
                    roster.related().contains(pair.getKey())
                            && roster.cards().contains(roster.selected()),
                    "back link");
        }
        var empty = new TabletRoster(new Progress(List.of(), List.of()));
        empty.filter(Filter.OWNED);
        empty.turn(1);
        empty.select(0);
        h.assertTrue(
                empty.cards().isEmpty() && empty.related().isEmpty() && empty.selected() == null,
                "empty");
        empty.filter(Filter.ALL);
        h.assertTrue(empty.selected() != null, "empty recovery");
        var stars = Set.of("koyuki-ice", "hoshino");
        roster.refine(TabletRoster.School.MILLENNIUM, id -> id.contains("koyuki"), stars);
        roster.filter(Filter.FAVORITES);
        h.assertTrue(roster.cards().equals(List.of("koyuki-ice")), "school and stars");
        roster.jump("hoshino");
        h.assertTrue("hoshino".equals(roster.selected()), "jump clears active search");
        h.succeed();
    }
}
