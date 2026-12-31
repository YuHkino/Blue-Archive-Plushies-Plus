package dev.bapp;

import dev.bapp.core.Bond;
import dev.bapp.core.Press;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraftforge.gametest.GameTestDontPrefix;
import net.minecraftforge.gametest.GameTestHolder;

/** Compiled only for the isolated Forge test server. */
@GameTestHolder(value = Bapp.ID, namespace = Bapp.ID)
@GameTestDontPrefix
public final class ForgeSmokeTests {
    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(Bapp.ID, name);
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void registration(GameTestHelper test) {
        var doll = BuiltInRegistries.BLOCK.get(id("hina"));
        var tablet = new ItemStack(BuiltInRegistries.ITEM.get(id("schale_tablet")));
        test.assertTrue(!tablet.isEmpty() && tablet.getMaxStackSize() == 1, "tablet registration");
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, doll);
        test.assertTrue(
                !test.getBlockState(pos).isAir()
                        && test.getBlockState(pos).is(doll)
                        && doll.asItem() == BuiltInRegistries.ITEM.get(id("hina")),
                "placed doll");
        test.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void identityRoundTrip(GameTestHelper test) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(id("hina")));
        var serial = UUID.randomUUID();
        var owner = UUID.randomUUID();
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                tag -> {
                    tag.putUUID(CompanionIdentity.SERIAL, serial);
                    tag.putUUID(CompanionIdentity.HOLDER, owner);
                });
        CompanionIdentity.protect(stack);
        var lookup = test.getLevel().registryAccess();
        var restored = ItemStack.parse(lookup, stack.save(lookup)).orElseThrow();
        test.assertTrue(
                serial.equals(CompanionIdentity.read(restored, CompanionIdentity.SERIAL))
                        && owner.equals(CompanionIdentity.read(restored, CompanionIdentity.HOLDER))
                        && restored.getMaxStackSize() == 1
                        && restored.has(DataComponents.FIRE_RESISTANT),
                "component round trip");
        var row = CompanionIdentity.entry(owner, "hina");
        test.assertTrue(
                CompanionIdentity.matches(row, owner, "hina")
                        && !CompanionIdentity.matches(row, serial, "hina"),
                "owner mismatch");
        test.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void sharedRules(GameTestHelper test) {
        test.assertTrue(Bond.add(Bond.MAX, 1) == Bond.MAX && Bond.add(1, -2) == 0, "bond limits");
        var pressed = new Press(0, -1);
        test.assertTrue(pressed.holding() && pressed.squash(10, 0).height() < 1, "press");
        var released = pressed.stopping(10);
        test.assertTrue(
                !released.holding()
                        && released.squash(11 + Press.RELEASE_TICKS, 0).equals(Press.REST),
                "release");
        test.succeed();
    }

    @GameTest(template = "empty", batch = Bapp.ID)
    public static void profile(GameTestHelper test) throws Exception {
        try (var stream =
                Bapp.class.getResourceAsStream("/assets/" + Bapp.ID + "/profiles/hina.json")) {
            var profile =
                    StudentCatalog.profile(
                            StudentCatalog.read(stream), StudentCatalog.Profile.EMPTY);
            test.assertTrue(
                    profile.fields().stream().anyMatch(field -> field.id().equals("club")),
                    "student club");
        }
        test.succeed();
    }
}
