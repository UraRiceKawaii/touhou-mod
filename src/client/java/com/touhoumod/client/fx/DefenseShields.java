package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.fx.shape.ShieldShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.DefenseStanceSkill;
import com.touhoumod.skill.fx.ShieldVisual;
import com.touhoumod.util.Ticks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 방어 태세({@link ModEffects#DEFENSE_STANCE}) 중인 엔티티 주변을 도는 방패 ({@link ShieldVisual}, 모미지 "익스펠리즈 가나안").
 *
 * <ul>
 *   <li>모두에게 보인다 (누가 방어 태세인지는 {@code StatusMarkers}가 알려 준다). 방어 태세가 끝나면 바로 사라진다.</li>
 *   <li>방패 여러 개가 몸 중심 둘레에 같은 간격으로 서서 (2개면 서로 반대편) 일정한 속도로 돈다.
 *       단풍잎이 있는 앞면은 항상 바깥쪽(몸 반대쪽)을 향한다.</li>
 *   <li>데미지를 받을 때마다 살짝 흔들린다: 피격 애니메이션 시간({@code hurtTime})을 그대로 써서, 맞는 순간 크게
 *       옆으로 흔들리며 기울었다가 잦아든다.</li>
 *   <li>시전자 화면에서는 시야를 가리지 않게 반투명 (카메라가 몸 밖에 있는 연출 중에는 선명, {@link ClientEffect}와 같은 규칙).
 *       반투명일 때 뒤 방패가 앞 방패를 덮지 않게 카메라에 가까운 방패부터 그린다.</li>
 * </ul>
 */
public final class DefenseShields {
	/** 맞았을 때 흔들리는 횟수 (반 왕복 수). */
	private static final double SHAKE_HALF_SWINGS = 3.0;

	/** 방패 한 장의 이번 프레임 위치와 방향 (카메라 기준 좌표). */
	private record Placed(Vec3 center, Vec3 right, Vec3 up, Vec3 front) {
	}

	private DefenseShields() {
	}

	public static void register() {
		FxRender.register(DefenseShields::render);
	}

	private static void render(FxFrame frame) {
		ShieldVisual visual = DefenseStanceSkill.shieldVisual();
		List<Integer> holders = StatusMarkersClient.holders(ModEffects.DEFENSE_STANCE);
		if (visual == null || holders.isEmpty() || visual.count() <= 0) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		float pt = frame.partialTick();
		double time = level.getGameTime() + pt;
		double periodTicks = Math.max(1.0, visual.periodSeconds() * Ticks.PER_SECOND);
		double spin = (time / periodTicks) * Math.PI * 2.0;

		for (int id : holders) {
			Entity entity = level.getEntity(id);
			if (entity == null || entity.isRemoved() || entity.isInvisibleTo(mc.player)) {
				continue;
			}
			// 맞았을 때 흔들림: 1 → 0으로 잦아드는 크기 × 좌우 진동
			double shake = 0.0;
			if (entity instanceof LivingEntity living && living.hurtTime > 0 && living.hurtDuration > 0) {
				double k = Mth.clamp((living.hurtTime - pt) / living.hurtDuration, 0.0, 1.0);
				shake = Math.sin((1.0 - k) * Math.PI * SHAKE_HALF_SWINGS) * k;
			}
			double roll = Math.toRadians(visual.shakeDegrees() * shake);
			Vec3 up = new Vec3(0.0, 1.0, 0.0);
			Vec3 body = entity.getPosition(pt).add(0.0, visual.centerHeight(), 0.0).subtract(frame.camera());

			List<Placed> shields = new ArrayList<>();
			for (int i = 0; i < visual.count(); i++) {
				double angle = spin + Math.PI * 2.0 * i / visual.count();
				Vec3 front = new Vec3(Math.cos(angle), 0.0, Math.sin(angle)); // 바깥쪽 = 앞면
				Vec3 right = new Vec3(-front.z, 0.0, front.x); // 도는 방향 (원의 접선)
				Vec3 tiltedRight = right.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
				Vec3 tiltedUp = up.scale(Math.cos(roll)).subtract(right.scale(Math.sin(roll)));
				Vec3 center = body.add(front.scale(visual.radius())).add(right.scale(visual.shakeDistance() * shake));
				shields.add(new Placed(center, tiltedRight, tiltedUp, front));
			}
			shields.sort(Comparator.comparingDouble(s -> s.center().lengthSqr())); // 카메라(원점)에 가까운 것부터

			boolean caster = entity == mc.player && !CameraControl.isDetached();
			float alpha = caster ? visual.casterAlpha() : 1.0f;
			frame.draw(FxLayer.SOLID, canvas -> {
				for (Placed s : shields) {
					ShieldShape.draw(canvas, s.center(), s.right(), s.up(), s.front(), visual.width(),
							visual.height(), visual.border(), visual.emblemSize(), visual.plateColor(),
							visual.borderColor(), visual.emblemColor(), alpha);
				}
			});
		}
	}
}
