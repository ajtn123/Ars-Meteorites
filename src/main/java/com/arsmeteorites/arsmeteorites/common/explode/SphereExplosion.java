package com.arsmeteorites.arsmeteorites.common.explode;

import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class SphereExplosion {

    private final BlockPos center;
    private final ServerLevel level;
    private final int radius;
    private int nextLayer;

    private SphereExplosion(BlockPos center, ServerLevel level, int radius) {
        this.center = center;
        this.level = level;
        this.radius = radius;
        this.nextLayer = Math.min(radius, 20);
        int x = center.getX();
        int y = center.getY();
        int z = center.getZ();

        float soundPitch = (1.0f + (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.2f) * 0.7f;
        level.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 4.0f, soundPitch);

        this.level.gameEvent(null, GameEvent.EXPLODE, new Vec3(x, y, z));
        float f2 = this.radius * 2.0f;
        List<Entity> entities = this.level.getEntities(null, new AABB(
                Mth.floor(x - f2 - 1.0),
                Mth.floor(y - f2 - 1.0),
                Mth.floor(z - f2 - 1.0),
                Mth.floor(x + f2 + 1.0),
                Mth.floor(y + f2 + 1.0),
                Mth.floor(z + f2 + 1.0)));
        Vec3 explosionPosition = new Vec3(x, y, z);

        double f2Squared = f2 * f2;
        double f2Inverse = 1.0 / f2;

        for (Entity entity : entities) {
            double distanceToSqr = entity.distanceToSqr(explosionPosition);
            if (distanceToSqr > f2Squared) {
                continue;
            }

            double knockbackFactor = 1.0 - Math.sqrt(distanceToSqr) * f2Inverse;
            int damage = (int) ((knockbackFactor * knockbackFactor + knockbackFactor) / 2.0 * 7.0 * f2 + 1.0);
            entity.hurtServer(level, entity.damageSources().genericKill(), damage);
            Vec3 direction = new Vec3(
                    (entity.getX() - x),
                    (entity.getY() - y),
                    (entity.getZ() - z)).normalize().scale(knockbackFactor);

            entity.setDeltaMovement(entity.getDeltaMovement().add(direction));
        }
    }

    public boolean advance() {
        if (nextLayer > radius) return true;
        int currentLayer = nextLayer++;
        int surfaceLayerEnd = currentLayer + 1;
        int surfaceLayerEndSquared = surfaceLayerEnd * surfaceLayerEnd;
        int surfaceLayerStartSquared = currentLayer > 20 ? (currentLayer - 1) * (currentLayer - 1) : 0;

        for (int x = -surfaceLayerEnd; x <= surfaceLayerEnd; x++) {
            int xSquared = x * x;
            for (int y = -surfaceLayerEnd; y <= surfaceLayerEnd; y++) {
                int ySquared = y * y;
                for (int z = -surfaceLayerEnd; z <= surfaceLayerEnd; z++) {
                    int zSquared = z * z;
                    int distanceSquared = xSquared + ySquared + zSquared;
                    if (distanceSquared < surfaceLayerStartSquared || distanceSquared > surfaceLayerEndSquared)
                        continue;
                    BlockPos pos = center.offset(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || state.is(Blocks.BEDROCK) || state.is(Blocks.REINFORCED_DEEPSLATE)
                            || state.is(Blocks.END_PORTAL_FRAME) || state.is(BlockRegistry.RITUAL_BLOCK.get())) continue;
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                }
            }
        }
        return nextLayer > radius;
    }

    public static SphereExplosion explosion(BlockPos center, ServerLevel level, int radius) {
        return new SphereExplosion(center, level, radius);
    }
}
