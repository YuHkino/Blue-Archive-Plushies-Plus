package dev.bapp;

import dev.bapp.core.Bond;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class AdoptionTests {
    @GameTest(template = "empty")
    public static void sewnPlushCreatesPersonalRecord(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        var invalid = stack.copy();
        invalid.setCount(2);
        h.assertTrue(
                !Companions.adopt(p, invalid) && Companions.id(invalid) == null,
                "stacked plush was enrolled");
        Companions.sewn(p, stack);
        var serial = Companions.id(stack);
        var restored =
                ItemStack.parseOptional(
                        p.registryAccess(), (CompoundTag) stack.save(p.registryAccess()));
        var data = restored.get(DataComponents.CUSTOM_DATA).copyTag();
        h.assertTrue(
                data.getString(Bapp.ID + ":maker").equals(p.getGameProfile().getName())
                        && !data.getString(Bapp.ID + ":made").isEmpty(),
                "missing portable provenance");
        Companions.acquire(p, stack);
        Companions.event(p, stack, "hug");
        Companions.second(p, stack, Bond.Mode.HELD, 1);
        var total = CompanionLedger.get(h.getLevel()).view(serial.toString());
        h.assertTrue(
                Companions.registered(p, serial)
                        && p.getUUID().equals(Companions.holder(stack))
                        && total.getString("maker").equals(p.getGameProfile().getName())
                        && !total.getString("date").isEmpty(),
                "sewing did not create the maker's personal record");
        h.assertTrue(
                !Companions.adopt(p, stack) && Companions.snapshot(p).size() == 1,
                "sewn plush could be adopted twice or duplicated its personal record");
        Companions.event(p, stack, "hug");
        var row = Companions.snapshot(p).getFirst();
        h.assertTrue(
                row.getLong("hug") == 2 && row.getInt("bond") > 0,
                "sewn plush did not record both interactions");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void creativeIdentityBeforeAdoption(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.CREATIVE);
        var stack = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        h.assertTrue(Companions.id(stack) == null, "fresh creative stack already had identity");
        stack.getItem().inventoryTick(stack, h.getLevel(), p, 0, true);
        h.assertTrue(
                Companions.id(stack) == null && Companions.snapshot(p).isEmpty(),
                "creative stack auto enrolled");
        h.assertTrue(
                Companions.adopt(p, stack)
                        && Companions.registered(p, Companions.id(stack))
                        && p.getUUID().equals(Companions.holder(stack)),
                "identity could not be manually adopted");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void starredPartnersPersistAndOrder(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        var first = new ItemStack(Bapp.PLUSHIES.get("hina").get());
        var second = new ItemStack(Bapp.PLUSHIES.get("shiroko").get());
        Companions.adopt(p, first);
        Companions.adopt(p, second);
        var a = Companions.id(first);
        var b = Companions.id(second);
        h.assertTrue(Companions.toggleStar(p, a) && Companions.starred(p, a), "star toggle failed");
        h.assertTrue(
                Companions.toggleStar(p, b) && Companions.starred(p, b),
                "second star toggle failed");
        var rows = Companions.query(p, 0, Companions.Query.DEFAULT).rows();
        h.assertTrue(
                rows.stream().allMatch(r -> r.getBoolean("starred"))
                        && rows.stream().noneMatch(r -> r.contains("chief")),
                "starred state was not the single profile marker");
        h.assertTrue(
                !Companions.toggleStar(p, b) && !Companions.starred(p, b),
                "star could not be cleared");
        h.succeed();
    }
}
