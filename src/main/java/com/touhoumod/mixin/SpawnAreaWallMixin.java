package com.touhoumod.mixin;

import com.touhoumod.ffa.FfaWalls;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.touhoumod.respawn.SpawnAreas;
import com.touhoumod.skill.tenshi.KeystonePillars;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/**
 * 상대 팀 부활 지역, 개인전 경계 = 보이지 않는 벽, 텐시의 돌기둥 = 잠깐 서 있는 벽. 엔티티가 움직일 때 충돌 계산(엔티티 충돌 목록)에 벽 모양을 더한다.
 * 플레이어 이동은 클라이언트가 계산하고 서버가 같은 계산으로 확인하므로, 양쪽에 같은 벽이 있어야 끊기지 않는다
 * (이 믹스인은 공용이라 양쪽에 적용된다). 벽은 블록과 똑같이 막고, 벽을 따라 옆으로는 자연스럽게 움직인다.
 */
@Mixin(Entity.class)
public abstract class SpawnAreaWallMixin {
	@WrapOperation(method = "collide", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
	private List<VoxelShape> touhoumod$spawnAreaWalls(Level level, Entity entity, AABB searchBox,
			Operation<List<VoxelShape>> original) {
		List<VoxelShape> shapes = original.call(level, entity, searchBox);
		List<VoxelShape> walls = SpawnAreas.walls(entity, searchBox);
		List<VoxelShape> ffa = FfaWalls.walls(entity, searchBox);
		if (!ffa.isEmpty()) {
			walls = walls.isEmpty() ? ffa : new ArrayList<>(walls);
			if (walls != ffa) {
				walls.addAll(ffa);
			}
		}
		List<VoxelShape> pillars = KeystonePillars.walls(entity, searchBox);
		if (walls.isEmpty() && pillars.isEmpty()) {
			return shapes;
		}
		List<VoxelShape> merged = new ArrayList<>(shapes.size() + walls.size() + pillars.size());
		merged.addAll(shapes);
		merged.addAll(walls);
		merged.addAll(pillars);
		return merged;
	}
}
