package com.touhoumod.skill.fx;

import com.touhoumod.team.Relations;
import com.touhoumod.team.Teams;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

/**
 * 궁극기 효과음, 이펙트를 멀리까지 알리는 공통 기능. 모든 캐릭터의 궁극기에 자동으로 적용된다.
 *
 * <p>궁극기 사용({@code SkillItem}에서 {@code .ultimate(...)}로 등록한 스킬)과, 그 안에서 등록한
 * 후속 작업({@code SkillTasks}, 돌진의 이동, 도착 동작)은 "궁극기 범위" 안에서 실행된다.
 * 이 범위 안에서는 기존 코드를 그대로 써도 아래처럼 바뀐다:
 * <ul>
 *   <li>소리({@link SoundFx#play}): 블루 팀, 레드 팀 플레이어는 거리와 상관없이 모두 듣는다.
 *       소리가 난 방향은 그대로 느껴지도록, 멀리 있는 사람에게는 소리 위치를 실제 방향 그대로
 *       {@link #SOUND_DISTANCE} 블록 앞으로 당겨서 보낸다. 팀이 없는 플레이어는 기존처럼 가까이 있을 때만 듣는다.</li>
 *   <li>렌더링 이펙트 패킷({@code ModNetworking#sendAround}: 마법진, 레이저, 검기 등): 같은 월드의 모든 플레이어에게 보낸다.
 *       클라이언트는 거리 제한 없이 그리고, 깊이 검사를 하므로 벽이나 블록에 가려지면 보이지 않는다.</li>
 *   <li>파티클({@code FxShapes} 등): 같은 월드의 모든 플레이어에게 거리 제한 없이 보낸다.</li>
 * </ul>
 * 서버 스레드에서만 쓴다.
 */
public final class UltimateFx {
	/** 멀리 있는 팀 플레이어에게 소리를 보낼 때, 듣는 사람에서 소리 위치까지의 거리 (블록). 가까울수록 크게 들린다. */
	public static final double SOUND_DISTANCE = 6.0;

	private static int depth;

	private UltimateFx() {
	}

	/** 지금 궁극기 범위 안인지. */
	public static boolean active() {
		return depth > 0;
	}

	/** action을 궁극기 범위 안에서 실행한다. */
	public static <T> T call(Supplier<T> action) {
		depth++;
		try {
			return action.get();
		} finally {
			depth--;
		}
	}

	/** action을 궁극기 범위 안에서 실행한다. */
	public static void run(Runnable action) {
		depth++;
		try {
			action.run();
		} finally {
			depth--;
		}
	}

	/** scoped가 true면 궁극기 범위 안에서, 아니면 그냥 실행한다 (후속 작업이 등록될 때의 범위를 이어 갈 때). */
	public static <T> T call(boolean scoped, Supplier<T> action) {
		return scoped ? call(action) : action.get();
	}

	/** 궁극기 소리. 팀 플레이어는 거리와 상관없이 방향이 느껴지게, 팀이 없는 플레이어는 가까울 때만. */
	static void sound(ServerLevel level, Holder<SoundEvent> sound, float volume, float pitch, Vec3 pos) {
		long seed = level.getRandom().nextLong();
		float range = sound.value().getRange(volume);
		for (ServerPlayer player : level.players()) {
			Vec3 at = pos;
			if (Relations.isPlaying(player)) {
				Vec3 ear = player.getEyePosition();
				double distance = ear.distanceTo(pos);
				if (distance > SOUND_DISTANCE) {
					at = ear.add(pos.subtract(ear).scale(SOUND_DISTANCE / distance));
				}
			} else if (player.distanceToSqr(pos) > (double) range * range) {
				continue;
			}
			player.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS, at.x, at.y, at.z,
					volume, pitch, seed));
		}
	}

	/**
	 * 파티클을 보낸다. 궁극기 범위 안이면 같은 월드의 모든 플레이어에게 거리 제한 없이,
	 * 아니면 바닐라 방식(far면 512블록, 아니면 32블록 안)으로.
	 * 인자 순서는 {@link ServerLevel#sendParticles(ParticleOptions, boolean, boolean, double, double, double, int, double, double, double, double)}와 같다.
	 */
	public static void particles(ServerLevel level, ParticleOptions particle, boolean far, double x, double y,
			double z, int count, double dx, double dy, double dz, double speed) {
		if (!active()) {
			level.sendParticles(particle, far, true, x, y, z, count, dx, dy, dz, speed);
			return;
		}
		ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(particle, true, true, x, y, z,
				(float) dx, (float) dy, (float) dz, (float) speed, count);
		for (ServerPlayer player : level.players()) {
			player.connection.send(packet);
		}
	}
}
