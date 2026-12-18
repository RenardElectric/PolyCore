package polycube.polycore.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import polycube.polycore.NpcCreator;

import java.util.UUID;

public final class NpcGameTests {
    private static final Identifier TYPE = Identifier.fromNamespaceAndPath("polycore_test", "ticking");
    private static final NpcCreator.NpcFactory FACTORY = _ -> new Counter();

    private static final class Counter implements NpcCreator.NpcCallback {
        int ticks;
        int updates;

        @Override
        public boolean onTick(MinecraftServer server) {
            ticks++;
            return ticks == 1;
        }

        @Override
        public void update(Display.TextDisplay label, Mannequin mannequin) {
            updates++;
        }
    }

    @GameTest
    public void updatesOnlyWhenRequestedAndStopsAfterRemoval(GameTestHelper helper) {
        NpcCreator.registerNpcType(TYPE, FACTORY);
        var npc = (Counter) NpcCreator.summonNpc(helper.getLevel(), TYPE, ResolvableProfile.createUnresolved(UUID.randomUUID()),
                helper.absoluteVec(new Vec3(1.5, 1, 1.5)), Vec2.ZERO, Pose.STANDING).getOrThrow();
        int initial = npc.updates;
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(npc.ticks >= 2 && npc.updates == initial + 1, "Only the requested refresh should run");
            helper.assertEntitiesPresent(EntityTypes.MANNEQUIN, 1);
            helper.assertEntitiesPresent(EntityTypes.TEXT_DISPLAY, 1);
            helper.getEntities(EntityTypes.MANNEQUIN).getFirst().discard();
            int stopped = npc.ticks;
            helper.runAfterDelay(3, () -> {
                helper.assertEntitiesPresent(EntityTypes.TEXT_DISPLAY, 0);
                helper.assertTrue(npc.ticks == stopped, "Destroyed NPCs must stop receiving ticks");
                helper.succeed();
            });
        });
    }

    @GameTest
    public void unknownTypeLeavesNoEntities(GameTestHelper helper) {
        var result = NpcCreator.summonNpc(helper.getLevel(), Identifier.fromNamespaceAndPath("polycore_test", "unknown"),
                ResolvableProfile.createUnresolved(UUID.randomUUID()), helper.absoluteVec(new Vec3(1.5, 1, 1.5)), Vec2.ZERO, Pose.STANDING);
        helper.assertTrue(result.error().isPresent(), "Unregistered NPC types must be rejected");
        helper.assertEntitiesPresent(EntityTypes.MANNEQUIN, 0);
        helper.assertEntitiesPresent(EntityTypes.TEXT_DISPLAY, 0);
        helper.succeed();
    }
}
