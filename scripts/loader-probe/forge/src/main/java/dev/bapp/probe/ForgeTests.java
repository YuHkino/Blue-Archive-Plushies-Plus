package dev.bapp.probe;

import net.minecraft.gametest.framework.*;
import net.minecraftforge.gametest.GameTestDontPrefix;
import net.minecraftforge.gametest.GameTestHolder;

@GameTestHolder(value = DollProbe.ID, namespace = DollProbe.ID)
@GameTestDontPrefix
public final class ForgeTests {
    @GameTest(template = "empty")
    public static void sample(GameTestHelper h) throws Exception {
        DollProbe.verify(h);
    }
}
