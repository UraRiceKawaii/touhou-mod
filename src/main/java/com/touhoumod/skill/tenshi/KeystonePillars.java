package com.touhoumod.skill.tenshi;

import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.network.PillarPayload;
import com.touhoumod.util.Ticks;
import com.touhoumod.skill.fx.SoundLayers;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 잠깐 솟아 있는 돌기둥 (텐시 "요석"). 월드 블록은 바꾸지 않고, 벽과 같은 것으로 다룬다.
 *
 * <ul>
 *   <li>이동: 움직임 충돌 계산에 단단한 상자로 끼워 넣는다 ({@code SpawnAreaWallMixin}, 서버와 클라이언트 양쪽). 돌진도 멈춘다.
 *       솟을 때 그 자리에 있던 사람은 끼이지 않도록 빠져나올 때까지 통과한다.</li>
 *   <li>공격: 벽에 막히는 공격은 {@code level.clip} 대신 {@link #clip}을 써서 기둥에도 막힌다 (총알, 투사체, 공복의 분노,
 *       비상천). 벽을 뚫는 공격(마스터 스파크, 검기 등)은 기둥도 뚫는다. 편은 가리지 않는다.</li>
 * </ul>
 */
public final class KeystonePillars {
	/** 솟아 있는 기둥 하나의 충돌 상자. */
	public record Pillar(AABB box) {
		public static Pillar at(Vec3 base, double diameter, double height) {
			double half = diameter / 2.0;
			return new Pillar(new AABB(base.x - half, base.y, base.z - half, base.x + half, base.y + height,
					base.z + half));
		}
	}

	private record Standing(int castId, UUID owner, ServerLevel level, Vec3 base, Pillar pillar, int endTick,
			SoundLayers crumble) {
	}

	/** 솟을 때와 무너질 때 이는 흙먼지. */
	static final ParticleOptions DUST = new DustParticleOptions(0xA39682, 1.7f);

	private static final List<Standing> STANDING = new ArrayList<>();
	/** 클라이언트 쪽 기둥 목록 (클라이언트가 이펙트에서 만들어 준다). */
	private static volatile Function<Level, List<Pillar>> clientPillars = level -> List.of();

	private KeystonePillars() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> STANDING.removeIf(standing -> {
			if (server.getTickCount() < standing.endTick) {
				return false;
			}
			crumble(standing); // 부서지는 모습은 클라이언트가 같은 시간 뒤에 스스로 그린다
			return true;
		}));
		MatchEvents.STARTED.register(server -> removeIf(standing -> true));
		MatchEvents.ENDED.register((server, winner, forced) -> removeIf(standing -> true));
		ServerLifecycleEvents.SERVER_STOPPED.register(KeystonePillars::clear);
	}

	private static void crumble(Standing standing) {
		Vec3 middle = standing.pillar.box.getCenter();
		standing.crumble.play(standing.level, middle);
		standing.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
				middle.x, middle.y - 0.3, middle.z, 50, 0.35, 0.5, 0.35, 0.05);
		standing.level.sendParticles(DUST, middle.x, standing.base.y + 0.4, middle.z, 36, 0.55, 0.3, 0.55, 0.0);
	}

	private static void clear(MinecraftServer server) {
		STANDING.clear();
	}

	public static void setClientSource(Function<Level, List<Pillar>> source) {
		clientPillars = source;
	}

	/** 기둥을 세우고 모두에게 알린다. crumble = 시간이 다 되어 부서질 때의 소리 */
	static Pillar add(ServerPlayer owner, Vec3 base, double diameter, double height, double seconds,
			SoundLayers crumble) {
		ServerLevel level = owner.level();
		int ticks = Ticks.fromSecondsAtLeastOne(seconds);
		Pillar pillar = Pillar.at(base, diameter, height);
		int castId = ModNetworking.nextCastId();
		STANDING.add(new Standing(castId, owner.getUUID(), level, base, pillar,
				level.getServer().getTickCount() + ticks, crumble));
		ModNetworking.sendAround(level, base, new PillarPayload(castId, base, diameter, height, ticks));
		return pillar;
	}

	static void removeOf(ServerPlayer owner) {
		removeIf(standing -> standing.owner.equals(owner.getUUID()));
	}

	private static void removeIf(Predicate<Standing> test) {
		STANDING.removeIf(standing -> {
			if (!test.test(standing)) {
				return false;
			}
			ModNetworking.sendAround(standing.level, standing.base, new FxCancelPayload(standing.castId));
			return true;
		});
	}

	/** 이 월드 쪽(서버 / 클라이언트)에 지금 서 있는 기둥들. */
	public static List<Pillar> all(Level level) {
		if (level.isClientSide()) {
			return clientPillars.apply(level);
		}
		if (STANDING.isEmpty()) {
			return List.of();
		}
		List<Pillar> pillars = new ArrayList<>();
		for (Standing standing : STANDING) {
			if (standing.level == level) {
				pillars.add(standing.pillar);
			}
		}
		return pillars;
	}

	// ===================== 이동 =====================

	/** 움직임 충돌 계산에 넣을 기둥들. 이미 겹쳐 있는 기둥은 빼서 빠져나올 수 있게 한다. */
	public static List<VoxelShape> walls(Entity entity, AABB searchBox) {
		List<VoxelShape> shapes = null;
		for (Pillar pillar : all(entity.level())) {
			if (solidFor(entity, pillar) && pillar.box.intersects(searchBox)) {
				if (shapes == null) {
					shapes = new ArrayList<>();
				}
				shapes.add(Shapes.create(pillar.box));
			}
		}
		return shapes == null ? List.of() : shapes;
	}

	/** 이 엔티티가 box 자리로 가면 기둥에 막히는지 (돌진 경로 검사). */
	public static boolean blocks(Entity entity, AABB box) {
		for (Pillar pillar : all(entity.level())) {
			if (solidFor(entity, pillar) && pillar.box.intersects(box)) {
				return true;
			}
		}
		return false;
	}

	private static boolean solidFor(Entity entity, Pillar pillar) {
		return entity instanceof LivingEntity && !entity.isSpectator()
				&& !pillar.box.intersects(entity.getBoundingBox().deflate(1.0E-4));
	}

	// ===================== 공격 =====================

	/**
	 * from → to가 블록과 기둥에 막히는 곳 ({@link #clip(Level, ClipContext)}).
	 *
	 * @param by 쏜 엔티티. 클라이언트에서는 너무 멀어 불러오지 않은 엔티티일 수 있으므로 null이어도 된다
	 *           (바닐라 {@link ClipContext}에 null 엔티티를 그대로 넘기면 오류가 난다)
	 */
	public static BlockHitResult clip(Level level, Vec3 from, Vec3 to, Entity by) {
		return clip(level, new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				by == null ? CollisionContext.empty() : CollisionContext.of(by)));
	}

	/** 블록과 기둥에 막히는 광선: {@code level.clip}에 기둥을 더한 것. 기둥 안에서 시작하면 그 기둥은 막지 않는다. */
	public static BlockHitResult clip(Level level, ClipContext context) {
		BlockHitResult hit = level.clip(context);
		Vec3 from = context.getFrom();
		for (Pillar pillar : all(level)) {
			if (pillar.box.contains(from)) {
				continue;
			}
			Vec3 to = hit.getType() == HitResult.Type.MISS ? context.getTo() : hit.getLocation();
			Optional<Vec3> entry = pillar.box.clip(from, to);
			if (entry.isPresent()) {
				Vec3 at = entry.get();
				hit = new BlockHitResult(at, Direction.UP, BlockPos.containing(at), false);
			}
		}
		return hit;
	}
}
