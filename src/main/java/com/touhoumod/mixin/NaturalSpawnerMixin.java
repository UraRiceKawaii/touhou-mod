package com.touhoumod.mixin;

import com.touhoumod.settings.TouhouSettings;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 몹 자연 스폰 설정이 꺼져 있으면({@link TouhouSettings#mobSpawn()}) 자연 스폰을 막는다.
 * - 매 틱 주변 청크에 몹이 생기는 것 (동물, 몬스터, 물고기 등 모든 종류)
 * - 새 청크가 만들어질 때 함께 생기는 동물
 * 스폰알, /summon, 스포너 블록은 이 경로를 쓰지 않으므로 그대로 된다.
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
	@Inject(method = "spawnForChunk", at = @At("HEAD"), cancellable = true)
	private static void touhoumod$noNaturalSpawn(ServerLevel level, LevelChunk chunk,
			NaturalSpawner.SpawnState state, List<MobCategory> categories, CallbackInfo ci) {
		if (!TouhouSettings.mobSpawn()) {
			ci.cancel();
		}
	}

	@Inject(method = "spawnMobsForChunkGeneration", at = @At("HEAD"), cancellable = true)
	private static void touhoumod$noChunkGenerationSpawn(ServerLevelAccessor level, BlockPos pos, ChunkPos chunkPos,
			RandomSource random, CallbackInfo ci) {
		if (!TouhouSettings.mobSpawn()) {
			ci.cancel();
		}
	}
}
