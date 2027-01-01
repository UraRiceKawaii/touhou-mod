package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.render.FxCanvas;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.skill.FiringFrenzySkill;
import com.touhoumod.skill.fx.ShardWingVisual;
import com.touhoumod.util.Ticks;
import com.touhoumod.skill.lemuen.MemorialSkill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 발포 중독증({@link ModEffects#FIRING_FRENZY}) 중인 플레이어 등 뒤의 파편 폭발 날개 ({@link ShardWingVisual}, 엑시아 궁극기).
 * 르무엔 궁극기의 하얀 날개({@link ModEffects#MEMORIAL_WINGS})도 색과 모양 설정만 다른 같은 날개다 ({@link #WINGS}).
 *
 * <ul>
 *   <li>등 뒤 금빛 광원에서 붉은 결정 파편이 양옆으로 터져 나온 날개. 분홍 잔상, 가시 돋은 붉은 호, 일렁이는 금빛 번개가
 *       함께 있다. 모양은 날개 면(2D: x = 바깥, y = 위) 위에서 만들고 3D로 옮긴다.</li>
 *   <li>모두에게 보인다 (누가 효과 중인지는 {@code StatusMarkers}). 도중에 가까이 온 플레이어에게도 보인다.</li>
 *   <li>효과가 걸리면 접힌 채 나타나 바깥으로 촤악 펼쳐진다: 광원이 켜지고, 큰 파편이 조금씩 어긋난 순서로 튀어나오고,
 *       호가 그려지고, 잔파편과 잔상, 번개가 이어서 나타난다. 펼쳐진 동안 파편마다 천천히 떠다니고 광원이 숨 쉬듯 커졌다
 *       작아지며, 총을 쏘는 동안에는 파편 가운데 줄과 끝, 광원, 번개가 밝아지고 번개가 더 빨리 일렁인다.</li>
 *   <li>효과가 사라지면(끝남, 사망) 그 자리에서 파편과 호가 작은 조각으로 부서져 흩어지고 광원이 꺼지며 사라진다.
 *       죽어서 부활 위치로 옮겨진 경우에도 죽은 자리에서 부서진다.</li>
 *   <li>날개 주인의 1인칭 화면에서는 그리지 않는다. 모두 빛(GLOW: 반투명, 깊이 검사)으로 그려 벽 너머로는 보이지 않고
 *       뒤에 있는 플레이어가 비쳐 보이며, 면끼리 겹쳐도 깜빡이지 않는다. 판정은 없다.</li>
 * </ul>
 */
public final class FrenzyWings {
	private static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
	/** 접혀 있을 때 날개 면이 뒤로 젖혀진 각도 (도). */
	private static final double FOLDED_SWEEP = 72.0;
	/** 접혀 있을 때 파편이 향하는 각도 (도, 아래로 모임). */
	private static final double FOLDED_ANGLE = -100.0;
	/** 접혀 있을 때 파편 길이, 폭, 시작 거리 비율. */
	private static final double FOLDED_LENGTH = 0.25;
	private static final double FOLDED_WIDTH = 0.5;
	private static final double FOLDED_START = 1.0; // 고리 안쪽을 비워 두기 위해 시작점은 접혀 있을 때도 그대로
	/** 큰 파편이 펼쳐지기 시작하는 시간이 어긋나는 최대 정도 (펼쳐지는 시간 비율). */
	private static final double OPEN_STAGGER = 0.35;
	/** 파편 폭은 길이의 이 비율을 넘지 않는다 (가늘고 날카로운 칼날 모양 유지). */
	private static final double MAX_WIDTH_RATIO = 0.16;
	/** 이만큼 최근(틱)에 쐈으면 "총을 쏘는 중"으로 본다. */
	private static final int FIRING_TICKS = 4;
	/** 한 프레임 사이에 이보다 멀리(블록²) 움직이면 순간이동으로 본다 (부활 이동 등). */
	private static final double TELEPORT_DISTANCE_SQR = 16.0;
	/** 순간이동 뒤 이 시간(틱) 동안은 날개를 숨긴다 (그사이 효과가 끝나면 이동 전 자리에서 부서진다). */
	private static final double TELEPORT_HIDE_TICKS = 10.0;

	/** 큰 파편 단면 (길이 비율 t, 위쪽 반폭, 아래쪽 반폭): 가운데가 굵고 양 끝이 날카로운 방추형, 위아래가 어긋나 각져 보임. */
	private static final double[] BLADE_T = {0.0, 0.06, 0.16, 0.3, 0.45, 0.6, 0.74, 0.87, 1.0};
	private static final double[] BLADE_UP = {0.0, 0.4, 0.5, 0.44, 0.34, 0.24, 0.15, 0.07, 0.0};
	private static final double[] BLADE_DOWN = {0.0, 0.3, 0.46, 0.5, 0.36, 0.26, 0.12, 0.05, 0.0};
	/** 갈라지는 파편의 줄기 단면: 불꽃처럼 뿌리는 가늘고 갈라지는 곳까지 점점 넓어진다 (그 끝을 갈래들이 덮으며 V자 파임이 생김). */
	private static final double[] TRUNK_T = {0.0, 0.1, 0.25, 0.45, 0.65, 0.85, 1.0};
	private static final double[] TRUNK_UP = {0.05, 0.17, 0.27, 0.36, 0.43, 0.47, 0.48};
	private static final double[] TRUNK_DOWN = {0.04, 0.15, 0.25, 0.34, 0.41, 0.46, 0.47};
	/** 갈래 단면 (갈래 반폭 비율): 뿌리에서 살짝 부풀었다가 끝으로 날카롭게. */
	private static final double[] PRONG_T = {0.0, 0.15, 0.35, 0.55, 0.75, 0.9, 1.0};
	private static final double[] PRONG_UP = {1.0, 0.9, 0.7, 0.48, 0.28, 0.11, 0.0};
	private static final double[] PRONG_DOWN = {0.95, 0.86, 0.66, 0.45, 0.25, 0.1, 0.0};
	/** 불꽃 가시 단면 (가시 반폭 비율). */
	private static final double[] SPARK_T = {0.0, 0.3, 0.65, 1.0};
	private static final double[] SPARK_UP = {1.0, 0.8, 0.4, 0.0};
	private static final double[] SPARK_DOWN = {0.9, 0.7, 0.35, 0.0};
	/** 갈래가 줄기 끝보다 이만큼(파편 길이 비율) 앞에서 시작해 이음새를 덮는다. */
	private static final double PRONG_OVERLAP = 0.05;
	/** 휜 선을 따라 점을 구할 때 나누는 수. */
	private static final int CURVE_STEPS = 8;
	/** 가운데 뜨거운 줄: 파편 반폭에 대한 비율과 끝나는 위치 (길이 비율). */
	private static final double CORE_HALF = 0.34;
	private static final double CORE_END = 0.82;
	/** 가장자리 바깥으로 번지는 빛 폭 (파편 반폭 비율). */
	private static final double EDGE_GLOW = 0.9;
	/** 원·호를 나누는 조각 수. */
	private static final int SUN_SEGMENTS = 32;
	private static final int ARC_SEGMENTS = 32;
	private static final int RING_SEGMENTS = 48;
	/** 앞뒤 순서 (등 쪽이 +): 광원이 가장 뒤, 번개가 가장 앞. */
	private static final double DEPTH_SUN = 0.1;
	private static final double DEPTH_RING = 0.07;
	private static final double DEPTH_GHOST = 0.05;
	private static final double DEPTH_ARC = 0.025;
	private static final double DEPTH_LIGHTNING = -0.03;
	/** 번개가 들어가지 않는 머리 뒤 영역 (날개 중심 기준: 좌우 이 거리 안, 이 높이 위). */
	private static final double HEAD_CLEAR_X = 0.9;
	private static final double HEAD_CLEAR_Y = 0.2;

	/** 2D 점 (날개 면 위: x = 바깥, y = 위). */
	private record P(double x, double y) {
		P add(double dx, double dy) {
			return new P(x + dx, y + dy);
		}
	}

	/**
	 * 갈래 하나 (줄기가 갈라진 뒤의 끝).
	 *
	 * @param angle  줄기 방향에서 벌어진 각도 (도)
	 * @param length 길이 (갈라진 뒤 남은 길이에 대한 비율)
	 * @param width  폭 (파편 폭 비율)
	 * @param offset 줄기 끝에서 옆으로 어긋난 위치 (줄기 반폭 비율, -1 ~ 1)
	 * @param bend   휘는 각도 (도)
	 * @param phase  일렁임 위상
	 */
	private record Prong(double angle, double length, double width, double offset, double bend, double phase) {
	}

	/**
	 * 줄기 가장자리에서 튀어나온 불꽃 가시.
	 *
	 * @param at     위치 (줄기 길이 비율)
	 * @param side   +1 = 위쪽 가장자리, -1 = 아래쪽
	 * @param angle  줄기 방향에서 벌어진 각도 (도)
	 * @param length 길이 (파편 길이 비율)
	 * @param width  폭 (파편 폭 비율)
	 * @param phase  일렁임 위상
	 */
	private record Spark(double at, int side, double angle, double length, double width, double phase) {
	}

	/**
	 * 큰 파편, 잔파편, 잔상 하나: 원점(origin 거리, originAngle 방향)에서 angle 방향으로 start부터 length만큼.
	 * 갈래가 있으면 길이의 split 위치까지가 줄기이고 그 뒤로 갈래들이 뻗는다. t·up·down = 줄기 단면.
	 */
	private record Blade(double angle, double origin, double originAngle, double start, double length,
			double width, double[] t, double[] up, double[] down, double split, List<Prong> prongs,
			List<Spark> sparks, double bend, double phase, double depth, double delay, double heat) {
		boolean forked() {
			return !prongs.isEmpty();
		}
	}

	/** 날을 그리는 색 묶음. */
	private record Look(int edge, int body, int tip, int core, float alpha, float tipAlpha, float coreAlpha,
			float glowAlpha, boolean boostable) {
	}

	/** 호의 가시: 호 위 위치(0~1), 기울기(도), 길이 비율. */
	private record Spike(double at, double tilt, double length) {
	}

	/** 한쪽 날개의 고정된 모양. */
	private record Design(List<Blade> shards, List<Blade> flecks, List<Blade> ghosts, List<Spike> spikes) {
	}

	/** 그릴 면 하나 (카메라 기준 좌표, 꼭짓점 색). */
	private record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
	}

	/** 날개가 놓인 자리 (발 위치, 몸 방향, 키). */
	private record Anchor(Vec3 feet, double yawDeg, double height) {
	}

	/** 엔티티 하나의 날개 상태. */
	private static final class Anim {
		final double openStart;
		/** 부서지기 시작한 시간 (아직이면 NaN). */
		double shatterStart = Double.NaN;
		/** 부서지는 자리 (부서지는 중에는 엔티티를 따라가지 않는다). */
		Anchor frozen;
		Anchor last;
		/** 순간이동 직전 자리와 그 시간. */
		Anchor beforeJump;
		double jumpTime = Double.NEGATIVE_INFINITY;

		Anim(double time) {
			this.openStart = time;
		}

		boolean shattering() {
			return !Double.isNaN(shatterStart);
		}
	}

	/** 한 프레임에 한쪽 날개를 그릴 때 쓰는 값. */
	private static final class Side {
		final ShardWingVisual v;
		final Vec3 center;
		final Vec3 out;
		final Vec3 back;
		final int sign;
		final double time;
		final double fade;
		final float boost;
		/** 부서진 정도 (0~1, 음수면 부서지지 않음). */
		final double shatter;
		final List<Quad> quads;

		Side(ShardWingVisual v, Vec3 center, Vec3 out, Vec3 back, int sign, double time, double fade, float boost,
				double shatter, List<Quad> quads) {
			this.v = v;
			this.center = center;
			this.out = out;
			this.back = back;
			this.sign = sign;
			this.time = time;
			this.fade = fade;
			this.boost = boost;
			this.shatter = shatter;
			this.quads = quads;
		}

		Vec3 at(P p, double depth) {
			return center.add(out.scale(p.x())).add(UP.scale(p.y())).add(back.scale(depth));
		}

		void quad(P a, P b, P c, P d, double depth, int ca, int cb, int cc, int cd) {
			quads.add(new Quad(at(a, depth), at(b, depth), at(c, depth), at(d, depth), ca, cb, cc, cd));
		}
	}

	/** 부서지는 중인 조각 하나의 움직임: 중심 기준으로 줄어들고 옮겨진다. */
	private record Frag(P pivot, double shrink, double dx, double dy, double depth) {
		static final Frag NONE = new Frag(new P(0, 0), 1.0, 0.0, 0.0, 0.0);

		P apply(P p) {
			return new P(pivot.x() + (p.x() - pivot.x()) * shrink + dx, pivot.y() + (p.y() - pivot.y()) * shrink + dy);
		}
	}

	/** 날개가 달리는 상태 효과 하나와 그 모습, 진행 중인 날개들. */
	private record Wings(Holder<MobEffect> effect, Supplier<ShardWingVisual> visual, Map<Integer, Anim> anims) {
		Wings(Holder<MobEffect> effect, Supplier<ShardWingVisual> visual) {
			this(effect, visual, new HashMap<>());
		}
	}

	private static final List<Wings> WINGS = List.of(
			new Wings(ModEffects.FIRING_FRENZY, FiringFrenzySkill::wingVisual),
			new Wings(ModEffects.MEMORIAL_WINGS, MemorialSkill::wingVisual));
	private static final Map<ShardWingVisual, Design[]> DESIGNS = new HashMap<>();

	private FrenzyWings() {
	}

	public static void register() {
		WINGS.forEach(wings -> FxRender.register(frame -> render(frame, wings)));
	}

	private static void render(FxFrame frame, Wings kind) {
		Map<Integer, Anim> anims = kind.anims();
		ShardWingVisual visual = kind.visual().get();
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (visual == null || level == null) {
			anims.clear();
			return;
		}
		List<Integer> holders = StatusMarkersClient.holders(kind.effect());
		if (holders.isEmpty() && anims.isEmpty()) {
			return;
		}
		float pt = frame.partialTick();
		double time = level.getGameTime() + pt;
		double shatterTicks = Math.max(1.0, visual.motion().shatterSeconds() * Ticks.PER_SECOND);

		Set<Integer> wanted = new HashSet<>(holders);
		for (int id : wanted) {
			Anim anim = anims.get(id);
			if (anim == null || anim.shattering()) {
				anims.put(id, new Anim(time)); // 새로 걸림 (부서지는 중에 다시 걸리면 처음부터 펼친다)
			}
		}

		List<List<Quad>> wings = new ArrayList<>();
		Iterator<Map.Entry<Integer, Anim>> it = anims.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, Anim> entry = it.next();
			int id = entry.getKey();
			Anim anim = entry.getValue();
			Entity entity = level.getEntity(id);
			boolean on = wanted.contains(id);

			if (entity != null && !entity.isRemoved()) {
				Anchor now = anchor(entity, pt);
				if (anim.last != null && now.feet().distanceToSqr(anim.last.feet()) > TELEPORT_DISTANCE_SQR) {
					anim.beforeJump = anim.last;
					anim.jumpTime = time;
				}
				anim.last = now;
			}
			if (!on && !anim.shattering()) {
				anim.shatterStart = time;
				boolean recentJump = time - anim.jumpTime <= TELEPORT_HIDE_TICKS && anim.beforeJump != null;
				anim.frozen = recentJump ? anim.beforeJump : anim.last; // 죽어서 옮겨졌으면 죽은 자리에서 부서진다
			}
			if (anim.shattering()) {
				double s = (time - anim.shatterStart) / shatterTicks;
				if (s >= 1.0 || anim.frozen == null) {
					it.remove();
					continue;
				}
				wings.add(build(visual, id, anim.frozen, 1.0, s, time, false, frame.camera()));
				continue;
			}
			if (entity == null || entity.isRemoved() || anim.last == null) {
				continue; // 아직 보이지 않음 (멀리 있음 등): 효과가 끝나면 지운다
			}
			if (time - anim.jumpTime <= TELEPORT_HIDE_TICKS || entity.isInvisibleTo(mc.player)) {
				continue;
			}
			boolean ownFirstPerson = entity == mc.player && mc.options.getCameraType().isFirstPerson()
					&& !CameraControl.isDetached();
			if (ownFirstPerson) {
				continue;
			}
			double openTicks = Math.max(1.0, visual.motion().openSeconds() * Ticks.PER_SECOND);
			double open = (time - anim.openStart) / openTicks;
			boolean firing = GunEffects.firedRecently(id, level.getGameTime(), FIRING_TICKS);
			wings.add(build(visual, id, anim.last, open, -1.0, time, firing, frame.camera()));
		}

		if (wings.isEmpty()) {
			return;
		}
		// 날개끼리는 먼 것부터 (반투명 섞기), 한 날개 안에서는 만든 순서(뒤 → 앞)대로
		wings.sort(Comparator.comparingDouble((List<Quad> w) -> w.isEmpty() ? 0.0 : -w.get(0).a().lengthSqr()));
		frame.draw(FxLayer.GLOW, canvas -> {
			for (List<Quad> wing : wings) {
				for (Quad q : wing) {
					canvas.quad(q.a(), q.b(), q.c(), q.d(), q.ca(), q.cb(), q.cc(), q.cd());
				}
			}
		});
	}

	private static Anchor anchor(Entity entity, float pt) {
		float bodyYaw = entity instanceof LivingEntity living
				? Mth.rotLerp(pt, living.yBodyRotO, living.yBodyRot) : entity.getYRot(pt);
		return new Anchor(entity.getPosition(pt), bodyYaw, entity.getBbHeight());
	}

	/**
	 * 날개 한 쌍의 면을 뒤에서 앞 순서로 만든다.
	 *
	 * @param open    펼쳐진 정도 (0 = 막 나타남, 1 이상 = 다 펼쳐짐)
	 * @param shatter 부서진 정도 (0~1, 음수면 부서지지 않음)
	 */
	private static List<Quad> build(ShardWingVisual v, int entityId, Anchor anchor, double open, double shatter,
			double time, boolean firing, Vec3 camera) {
		ShardWingVisual.Layout layout = v.layout();
		double yaw = Math.toRadians(anchor.yawDeg());
		Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
		Vec3 back = forward.scale(-1.0);
		Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
		Vec3 center = anchor.feet().add(0.0, anchor.height() * layout.centerHeight(), 0.0)
				.add(back.scale(layout.backOffset())).subtract(camera);

		double planeOpen = easeOut(Math.min(1.0, open));
		double fade = Math.min(1.0, open * 3.0); // 나타날 때 빠르게 선명해짐
		double sweep = Math.toRadians(Mth.lerp(planeOpen, FOLDED_SWEEP, layout.sweepDegrees()));
		float boost = firing ? v.motion().firingBoost() : 0f;

		List<Quad> quads = new ArrayList<>();
		sun(v, center, right, back, planeOpen, fade, boost, shatter, time, quads);
		ring(v, center, right, back, planeOpen, fade, boost, shatter, time, quads);

		Design[] design = designs(v);
		List<Side> sides = new ArrayList<>(2);
		for (int sign = -1; sign <= 1; sign += 2) {
			Vec3 out = right.scale(sign * Math.cos(sweep)).add(back.scale(Math.sin(sweep)));
			sides.add(new Side(v, center, out, back, sign, time, fade, boost, shatter, quads));
		}
		// 뒤에서 앞 순서: 잔상 → 호 → 잔파편 → 큰 파편 → 번개 (양쪽 날개를 같은 층끼리 함께)
		for (Side side : sides) {
			Design d = design[side.sign < 0 ? 0 : 1];
			double ghostOpen = Mth.clamp((open - 0.45) / 0.55, 0.0, 1.0);
			for (int i = 0; i < d.ghosts().size(); i++) {
				ghostBlade(side, d.ghosts().get(i), ghostOpen, planeOpen, 200 + i);
			}
		}
		for (Side side : sides) {
			arc(side, design[side.sign < 0 ? 0 : 1], Mth.clamp((open - 0.15) / 0.85, 0.0, 1.0));
		}
		for (Side side : sides) {
			Design d = design[side.sign < 0 ? 0 : 1];
			double fleckOpen = Mth.clamp((open - 0.3) / 0.7, 0.0, 1.0);
			for (int i = 0; i < d.flecks().size(); i++) {
				shardBlade(side, d.flecks().get(i), easeOut(fleckOpen), planeOpen, 100 + i, false);
			}
		}
		for (Side side : sides) {
			Design d = design[side.sign < 0 ? 0 : 1];
			for (int i = 0; i < d.shards().size(); i++) {
				Blade blade = d.shards().get(i);
				double local = Mth.clamp((open - blade.delay() * OPEN_STAGGER) / (1.0 - OPEN_STAGGER), 0.0, 1.0);
				shardBlade(side, blade, easeOutBack(local), planeOpen, i, true);
			}
		}
		if (shatter < 0.0) {
			double lightningOpen = Mth.clamp((open - 0.5) / 0.5, 0.0, 1.0);
			for (Side side : sides) {
				lightning(side, entityId, lightningOpen);
			}
		}
		return quads;
	}

	// ---------------------------------------------------------------- 고정 모양

	/** 한쪽 날개씩 고정된 모양 ([0] = 왼쪽, [1] = 오른쪽). 설정이 바뀌면 다시 만든다. */
	private static Design[] designs(ShardWingVisual v) {
		return DESIGNS.computeIfAbsent(v, visual -> {
			Design rightSide = design(visual, visual.layout().seed());
			Design leftSide = visual.layout().mirrored() ? rightSide : design(visual, visual.layout().seed() * 31L + 17L);
			return new Design[] {leftSide, rightSide};
		});
	}

	private static Design design(ShardWingVisual v, long seed) {
		Random r = new Random(seed);
		ShardWingVisual.Shards s = v.shards();
		ShardWingVisual.Layout layout = v.layout();

		List<Blade> shards = new ArrayList<>();
		// 파편 사이 간격을 들쭉날쭉하게: 간격마다 무작위 크기를 정하고 누적한 위치를 각도 범위에 맞춘다
		double[] slots = new double[s.count()];
		double total = 0.0;
		for (int i = 0; i < s.count(); i++) {
			if (i > 0) {
				total += 1.0 + (r.nextDouble() * 2.0 - 1.0) * Mth.clamp(s.spacing(), 0.0, 0.95);
			}
			slots[i] = total;
		}
		// 고리 안쪽은 비워 둔다: 파편은 고리 바깥에서부터 시작한다
		double minStart = ringClear(v);
		for (int i = 0; i < s.count(); i++) {
			double u = total > 0.0 ? slots[i] / total : 0.5;
			u = bias(u, s.centerBias());
			double angle = Mth.lerp(u, s.angleFrom(), s.angleTo()) + (r.nextDouble() * 2.0 - 1.0) * s.angleJitter();
			boolean isLong = s.longEvery() > 0 && i % s.longEvery() == s.longEvery() / 2;
			double reach = reach(layout, angle);
			double start = Math.max(minStart, Mth.lerp(r.nextDouble(), s.startFrom(), s.startTo()));
			double tip = isLong ? 0.98 : Mth.lerp(r.nextDouble(), s.reachFrom(), s.reachTo());
			double length = Math.max(0.6, reach * tip - start);
			double width = Mth.lerp(r.nextDouble(), s.widthFrom(), s.widthTo()) * (isLong ? 0.85 : 1.0);
			width = Math.min(width, length * MAX_WIDTH_RATIO); // 짧은 파편이 잎처럼 뭉툭해지지 않게
			// 불꽃처럼 갈라지는 모양: 줄기 → 갈래들, 줄기 가장자리의 불꽃 가시, 휘어짐
			ShardWingVisual.Split sp = v.split();
			double bend = (r.nextDouble() * 2.0 - 1.0) * sp.bendDegrees();
			List<Prong> prongs = new ArrayList<>();
			double split = 1.0;
			if (r.nextDouble() < sp.chance()) {
				split = Mth.lerp(r.nextDouble(), sp.atFrom(), sp.atTo());
				int n = sp.prongsMin() + r.nextInt(Math.max(1, sp.prongsMax() - sp.prongsMin() + 1));
				int main = r.nextInt(Math.max(1, n)); // 가장 길고 굵은 갈래
				for (int k = 0; k < n; k++) {
					double pos = n == 1 ? 0.0 : k / (double) (n - 1) * 2.0 - 1.0; // -1(아래) ~ 1(위)
					double spread = pos * sp.spreadDegrees() * Mth.lerp(r.nextDouble(), 0.55, 1.15)
							+ (r.nextDouble() * 2.0 - 1.0) * 4.0;
					boolean isMain = k == main;
					prongs.add(new Prong(spread, isMain ? Mth.lerp(r.nextDouble(), 1.0, 1.2)
							: Mth.lerp(r.nextDouble(), 0.6, 0.95),
							isMain ? Mth.lerp(r.nextDouble(), 0.55, 0.7) : Mth.lerp(r.nextDouble(), 0.35, 0.5),
							pos * 0.6, (r.nextDouble() * 2.0 - 1.0) * sp.bendDegrees() * 0.8 + spread * 0.2,
							r.nextDouble() * Math.PI * 2.0));
				}
			}
			List<Spark> sparks = new ArrayList<>();
			int sparkCount = r.nextInt(Math.max(1, sp.sparksMax() + 1));
			for (int k = 0; k < sparkCount; k++) {
				sparks.add(new Spark(Mth.lerp(r.nextDouble(), 0.3, 0.9), r.nextBoolean() ? 1 : -1,
						Mth.lerp(r.nextDouble(), 16.0, 38.0), sp.sparkLength() * Mth.lerp(r.nextDouble(), 0.5, 1.2),
						Mth.lerp(r.nextDouble(), 0.25, 0.42), r.nextDouble() * Math.PI * 2.0));
			}
			boolean forked = !prongs.isEmpty();
			double[] t = forked ? TRUNK_T : BLADE_T;
			double[] up = jitter(forked ? TRUNK_UP : BLADE_UP, r);
			double[] down = jitter(forked ? TRUNK_DOWN : BLADE_DOWN, r);
			// 시작점을 옆으로 살짝 어긋나게: 파편들이 한 점에 모이지 않고 서로 엇갈린다
			double lateral = (r.nextDouble() * 2.0 - 1.0) * s.lateral();
			double originAngle = angle + (lateral >= 0.0 ? 90.0 : -90.0);
			shards.add(new Blade(angle, Math.abs(lateral), originAngle, start, length, width, t, up, down, split,
					prongs, sparks, bend, r.nextDouble() * Math.PI * 2.0,
					(r.nextDouble() * 2.0 - 1.0) * layout.depthSpread(), r.nextDouble(),
					(r.nextDouble() * 2.0 - 1.0) * v.palette().heat()));
		}

		ShardWingVisual.Flecks f = v.flecks();
		List<Blade> flecks = new ArrayList<>();
		for (int i = 0; i < f.count(); i++) {
			double angle = Mth.lerp(bias(r.nextDouble(), s.centerBias()), s.angleFrom(), s.angleTo());
			double origin = Math.max(minStart,
					reach(layout, angle) * Mth.lerp(r.nextDouble(), f.reachFrom(), f.reachTo()));
			double tilt = (r.nextDouble() * 2.0 - 1.0) * 8.0; // 거의 바깥을 향한 가는 조각
			double length = Mth.lerp(r.nextDouble(), f.lengthFrom(), f.lengthTo());
			double width = Mth.lerp(r.nextDouble(), f.widthFrom(), f.widthTo());
			flecks.add(new Blade(angle + tilt, origin, angle, 0.0, length, width, BLADE_T, jitter(BLADE_UP, r),
					jitter(BLADE_DOWN, r), 1.0, List.of(), List.of(),
					(r.nextDouble() * 2.0 - 1.0) * v.split().bendDegrees() * 0.6, r.nextDouble() * Math.PI * 2.0,
					(r.nextDouble() * 2.0 - 1.0) * layout.depthSpread(), 0.0,
					(r.nextDouble() * 2.0 - 1.0) * v.palette().heat()));
		}

		ShardWingVisual.Ghosts g = v.ghosts();
		List<Blade> byLength = new ArrayList<>(shards);
		byLength.sort(Comparator.comparingDouble((Blade b) -> -(b.start() + b.length())));
		List<Blade> ghosts = new ArrayList<>();
		for (int i = 0; i < Math.min(g.count(), byLength.size()); i++) {
			Blade b = byLength.get(i);
			double turn = (r.nextBoolean() ? 1.0 : -1.0) * g.angleOffset();
			ghosts.add(new Blade(b.angle() + turn, 0.0, 0.0, b.start() + g.offset(), b.length() * g.lengthScale(),
					b.width() * 0.6, b.t(), b.up(), b.down(), b.split(), b.prongs(), List.of(), b.bend(),
					b.phase() - 0.7, DEPTH_GHOST, 0.0, 0.0));
		}

		ShardWingVisual.Arc a = v.arc();
		List<Spike> spikes = new ArrayList<>();
		for (int i = 0; i < a.spikes(); i++) {
			double at = (i + 0.5 + (r.nextDouble() - 0.5) * 0.6) / Math.max(1, a.spikes());
			spikes.add(new Spike(Mth.clamp(at, 0.08, 0.92), 10.0 + (r.nextDouble() * 2.0 - 1.0) * 28.0,
					Mth.lerp(r.nextDouble(), 0.55, 1.2)));
		}
		return new Design(shards, flecks, ghosts, spikes);
	}

	/** 0~1 값을 가운데(0.5)로 몰리게 바꾼다 (strength 1 = 그대로, 클수록 가운데에 많이). */
	private static double bias(double u, double strength) {
		double x = u * 2.0 - 1.0;
		return 0.5 + 0.5 * Math.signum(x) * Math.pow(Math.abs(x), Math.max(0.1, strength));
	}

	/** 단면의 가운데 점들을 조금씩 흔들어 파편마다 모양이 다르게. */
	private static double[] jitter(double[] base, Random r) {
		double[] out = base.clone();
		for (int i = 1; i < out.length - 1; i++) {
			out[i] *= 0.78 + r.nextDouble() * 0.44;
		}
		return out;
	}

	/** 날개 크기(타원) 안에서 이 각도로 닿을 수 있는 거리. */
	private static double reach(ShardWingVisual.Layout layout, double angleDegrees) {
		double a = Math.toRadians(angleDegrees);
		double w = layout.width() * 0.5;
		double h = Math.sin(a) >= 0.0 ? layout.heightUp() : layout.heightDown();
		double cx = Math.cos(a) / w;
		double cy = Math.sin(a) / h;
		return 1.0 / Math.sqrt(cx * cx + cy * cy);
	}

	// ---------------------------------------------------------------- 광원

	/** 등 뒤 광원: 몸 뒤쪽 면에 놓인 둥근 빛 (가운데 흰빛 → 금빛 → 주황 → 투명). */
	private static void sun(ShardWingVisual v, Vec3 center, Vec3 right, Vec3 back, double planeOpen, double fade,
			float boost, double shatter, double time, List<Quad> quads) {
		ShardWingVisual.Sun sun = v.sun();
		if (sun.alpha() <= 0f) {
			return;
		}
		double pulseTicks = Math.max(1.0, sun.pulseSeconds() * Ticks.PER_SECOND);
		double radius = sun.radius() * (0.35 + 0.65 * planeOpen)
				* (1.0 + sun.pulse() * Math.sin(time / pulseTicks * Math.PI * 2.0)) * (1.0 + 0.1 * boost);
		float alpha = (float) (sun.alpha() * fade * (1.0 + 0.5 * boost));
		if (shatter >= 0.0) {
			radius *= 1.0 + 0.4 * shatter; // 꺼지면서 살짝 퍼진다
			alpha *= (float) ((1.0 - shatter) * (1.0 - shatter));
		}
		alpha = Math.min(1f, alpha);
		Vec3 c = center.add(back.scale(DEPTH_SUN));
		int inner = FxCanvas.argb(sun.innerColor(), alpha);
		int mid = FxCanvas.argb(sun.midColor(), alpha * 0.75f);
		int outer = FxCanvas.argb(sun.outerColor(), alpha * 0.3f);
		int none = FxCanvas.argb(sun.outerColor(), 0f);
		double[] rings = {0.0, 0.2, 0.5, 1.0};
		int[] colors = {inner, inner, mid, outer};
		for (int k = 0; k < SUN_SEGMENTS; k++) {
			double a0 = Math.PI * 2.0 * k / SUN_SEGMENTS;
			double a1 = Math.PI * 2.0 * (k + 1) / SUN_SEGMENTS;
			for (int ring = 0; ring < rings.length; ring++) {
				double r0 = rings[ring] * radius;
				double r1 = ring + 1 < rings.length ? rings[ring + 1] * radius : radius * 1.35;
				int c0 = colors[ring];
				int c1 = ring + 1 < colors.length ? colors[ring + 1] : none;
				quads.add(new Quad(ring(c, right, a0, r0), ring(c, right, a0, r1), ring(c, right, a1, r1),
						ring(c, right, a1, r0), c0, c1, c1, c0));
			}
		}
	}

	/** 파편과 번개가 시작하는 최소 거리: 주황 고리 바깥 (고리 굵기와 여유 거리 포함). */
	private static double ringClear(ShardWingVisual v) {
		ShardWingVisual.Ring ring = v.ring();
		return ring.radius() + ring.width() * 0.5 + ring.clearance();
	}

	/** 주황 고리: 날개 중심을 둘러싼 빛나는 원 (바깥·안쪽으로 번지는 빛 + 몸 + 가운데 밝은 줄). */
	private static void ring(ShardWingVisual v, Vec3 center, Vec3 right, Vec3 back, double planeOpen, double fade,
			float boost, double shatter, double time, List<Quad> quads) {
		ShardWingVisual.Ring ring = v.ring();
		if (ring.alpha() <= 0f) {
			return;
		}
		ShardWingVisual.Sun sun = v.sun();
		double pulseTicks = Math.max(1.0, sun.pulseSeconds() * Ticks.PER_SECOND);
		double radius = ring.radius() * (0.4 + 0.6 * planeOpen)
				* (1.0 + 0.5 * sun.pulse() * Math.sin(time / pulseTicks * Math.PI * 2.0));
		double width = ring.width();
		float alpha = (float) (ring.alpha() * fade * (1.0 + 0.4 * boost));
		if (shatter >= 0.0) {
			radius *= 1.0 + 0.6 * shatter; // 꺼지면서 퍼진다
			width *= 1.0 - 0.6 * shatter;
			alpha *= (float) ((1.0 - shatter) * (1.0 - shatter));
		}
		alpha = Math.min(1f, alpha);
		Vec3 c = center.add(back.scale(DEPTH_RING));
		int glow = FxCanvas.argb(ring.color(), alpha * 0.4f);
		int none = FxCanvas.argb(ring.color(), 0f);
		int body = FxCanvas.argb(ring.color(), alpha);
		int core = FxCanvas.argb(ring.coreColor(), alpha);
		double h = width * 0.5;
		for (int k = 0; k < RING_SEGMENTS; k++) {
			double a0 = Math.PI * 2.0 * k / RING_SEGMENTS;
			double a1 = Math.PI * 2.0 * (k + 1) / RING_SEGMENTS;
			// 바깥으로 번지는 빛, 안쪽으로 번지는 빛, 몸, 가운데 줄
			ringBand(quads, c, right, a0, a1, radius + h, radius + h * 5.0, glow, none);
			ringBand(quads, c, right, a0, a1, radius - h, radius - h * 4.0, glow, none);
			ringBand(quads, c, right, a0, a1, radius - h, radius + h, body, body);
			ringBand(quads, c, right, a0, a1, radius - h * 0.35, radius + h * 0.35, core, core);
		}
	}

	private static void ringBand(List<Quad> quads, Vec3 c, Vec3 right, double a0, double a1, double r0, double r1,
			int c0, int c1) {
		quads.add(new Quad(ring(c, right, a0, r0), ring(c, right, a1, r0), ring(c, right, a1, r1),
				ring(c, right, a0, r1), c0, c0, c1, c1));
	}

	private static Vec3 ring(Vec3 c, Vec3 right, double angle, double r) {
		return c.add(right.scale(Math.cos(angle) * r)).add(UP.scale(Math.sin(angle) * r));
	}

	// ---------------------------------------------------------------- 파편

	/** 큰 파편이나 잔파편 하나 (p = 펼쳐진 정도, 1에서 살짝 넘칠 수 있음). */
	private static void shardBlade(Side side, Blade b, double p, double planeOpen, int key, boolean main) {
		ShardWingVisual.Palette pal = side.v.palette();
		// 파편마다 색 차이: + 쪽은 노랗게 달아오르고, - 쪽은 짙은 붉은색
		int edge = b.heat() >= 0.0 ? lerpColor(pal.edgeColor(), pal.bodyColor(), b.heat() * 0.6)
				: lerpColor(pal.edgeColor(), 0x500008, -b.heat() * 0.5);
		int body = b.heat() >= 0.0 ? lerpColor(pal.bodyColor(), pal.coreColor(), b.heat() * 0.55)
				: lerpColor(pal.bodyColor(), pal.edgeColor(), -b.heat() * 0.7);
		float alpha = main ? pal.alpha() : pal.alpha() * 0.85f;
		drawBlade(side, b, p, planeOpen, key, new Look(edge, body, pal.tipColor(), pal.coreColor(), alpha,
				pal.tipAlpha(), main ? pal.coreAlpha() : pal.coreAlpha() * 0.6f, pal.glowAlpha(), true));
	}

	/** 분홍 잔상 하나: 큰 파편 모양(갈래 포함)을 옅은 한 가지 색으로. */
	private static void ghostBlade(Side side, Blade b, double p, double planeOpen, int key) {
		ShardWingVisual.Ghosts g = side.v.ghosts();
		drawBlade(side, b, easeOut(p), planeOpen, key, new Look(g.color(), g.color(), g.color(), g.color(),
				g.alpha(), g.alpha() * 0.25f, 0f, g.alpha() * 0.5f, false));
	}

	/**
	 * 파편 하나를 그린다: 줄기(갈래가 없으면 뾰족한 한 덩어리), 갈라진 갈래들, 줄기 가장자리의 불꽃 가시.
	 * 줄기와 갈래는 휘어 있고, 갈래 끝과 가시는 계속 조금씩 늘었다 줄었다 하며 일렁인다.
	 */
	private static void drawBlade(Side side, Blade b, double p, double planeOpen, int key, Look look) {
		if (p <= 0.0) {
			return;
		}
		ShardWingVisual.Split sp = side.v.split();
		double angle = Math.toRadians(Mth.lerp(p, FOLDED_ANGLE, b.angle()));
		double originAngle = Mth.lerp(p, FOLDED_ANGLE, b.originAngle());
		double length = b.length() * Mth.lerp(p, FOLDED_LENGTH, 1.0);
		double width = b.width() * Mth.lerp(p, FOLDED_WIDTH, 1.0);
		double start = b.start() * Mth.lerp(p, FOLDED_START, 1.0);
		double origin = b.origin() * Mth.lerp(p, FOLDED_START, 1.0);
		double bend = Math.toRadians(b.bend()) * Math.min(1.0, p);
		P o = polar(originAngle, origin).add(0.0, bob(side, b.phase(), planeOpen));
		P root = o.add(Math.cos(angle) * start, Math.sin(angle) * start);
		double grow = Mth.clamp((p - 0.15) / 0.85, 0.0, 1.2); // 갈래와 가시는 줄기보다 조금 늦게 뻗는다

		// 줄기
		double trunkLength = length * b.split();
		double trunkBend = bend * b.split();
		stroke(side, root, angle, trunkLength, trunkBend, b.t(), b.up(), b.down(), width, 0.0, b.split(), look,
				1f, 0.0, b.forked() ? 0.22 : 0.0, b.depth(), key, 0);

		// 갈래: 줄기 끝 조금 앞에서 시작해 벌어진다 (갈래 사이에 V자 파임)
		if (b.forked()) {
			double baseAlong = Math.max(0.0, b.split() - PRONG_OVERLAP) / Math.max(1.0e-6, b.split());
			P base = curvePoint(root, angle, trunkLength, trunkBend, baseAlong);
			double baseAngle = angle + trunkBend * baseAlong;
			double rest = length * (1.0 - b.split() + PRONG_OVERLAP);
			for (int k = 0; k < b.prongs().size(); k++) {
				Prong prong = b.prongs().get(k);
				double flicker = 1.0 + sp.flicker() * (Math.sin(side.time * 0.55 + prong.phase())
						+ 0.4 * Math.sin(side.time * 1.7 + prong.phase() * 2.3)) / 1.4;
				double half = width * 0.5;
				P start0 = base.add(-Math.sin(baseAngle) * prong.offset() * half,
						Math.cos(baseAngle) * prong.offset() * half);
				double a = baseAngle + Math.toRadians(prong.angle()) * Math.min(1.0, grow);
				stroke(side, start0, a, rest * prong.length() * flicker * grow,
						Math.toRadians(prong.bend()) * Math.min(1.0, p), PRONG_T, PRONG_UP, PRONG_DOWN,
						width * prong.width() * 0.5, b.split() - PRONG_OVERLAP, 1.0, look, 0.65f, 0.25, 0.0,
						b.depth() - 0.002 * (k + 1), key, 20 + k * 10);
			}
		}

		// 불꽃 가시: 줄기 가장자리에서 바깥쪽으로 비스듬히 튀어나옴
		for (int k = 0; k < b.sparks().size(); k++) {
			Spark spark = b.sparks().get(k);
			double along = spark.at();
			P on = curvePoint(root, angle, trunkLength, trunkBend, along);
			double localAngle = angle + trunkBend * along;
			double edgeHalf = width * 0.4 * spark.side();
			P base = on.add(-Math.sin(localAngle) * edgeHalf, Math.cos(localAngle) * edgeHalf);
			double flicker = 0.75 + 0.25 * Math.sin(side.time * 0.9 + spark.phase());
			double a = localAngle + Math.toRadians(spark.angle()) * spark.side();
			stroke(side, base, a, length * spark.length() * flicker * grow, 0.0, SPARK_T, SPARK_UP, SPARK_DOWN,
					width * spark.width() * 0.5, b.split() * along, Math.min(1.0, b.split() * along + 0.45), look,
					0f, 0.3, 0.0, b.depth() - 0.001, key, 60 + k * 5);
		}
	}

	/**
	 * 휘어진 날 하나: 시작점 from에서 angle(라디안) 방향으로 length만큼, 끝으로 갈수록 bend만큼 휜다.
	 * 단면 t·up·down(반폭 비율 × width), 색은 파편 전체에서의 위치 tg0~tg1로 정한다
	 * (뿌리 쪽은 진하고 끝 쪽은 끝 색으로 투명해짐). 몸, 가장자리 빛, 가운데 뜨거운 줄, 쏘는 동안 밝아지는 끝.
	 * 부서지는 중이면 구간마다 따로 흩어진다.
	 */
	private static void stroke(Side side, P from, double angle, double length, double bend, double[] t, double[] up,
			double[] down, double width, double tg0, double tg1, Look look, float coreScale, double fadeIn, double fadeOut, double depth,
			int key, int keyBase) {
		if (length <= 1.0e-3 || width <= 1.0e-4) {
			return;
		}
		int n = t.length;
		P[] c = new P[n];
		double[] nx = new double[n];
		double[] ny = new double[n];
		for (int k = 0; k < n; k++) {
			c[k] = curvePoint(from, angle, length, bend, t[k]);
			double a = angle + bend * t[k];
			nx[k] = -Math.sin(a);
			ny[k] = Math.cos(a);
		}
		float boost = look.boostable() ? side.boost : 0f;
		float f = (float) side.fade * (side.shatter < 0.0 ? 1f : (float) (1.0 - side.shatter));
		float coreAlpha = look.coreAlpha() * coreScale;
		for (int j = 0; j + 1 < n; j++) {
			// 이음새(줄기 끝, 갈래·가시 뿌리)는 옅게: 겹친 곳이 진한 네모로 보이지 않게
			float f0 = f * ramp(t[j], fadeIn, fadeOut);
			float f1 = f * ramp(t[j + 1], fadeIn, fadeOut);
			double g0 = Mth.lerp(t[j], tg0, tg1);
			double g1 = Mth.lerp(t[j + 1], tg0, tg1);
			Frag frag = fragAt(side, new P((c[j].x() + c[j + 1].x()) * 0.5, (c[j].y() + c[j + 1].y()) * 0.5),
					(g0 + g1) * 0.5, key, keyBase + j);
			double dep = depth + frag.depth();
			P c0 = frag.apply(c[j]);
			P c1 = frag.apply(c[j + 1]);
			P u0 = frag.apply(offset(c[j], nx[j], ny[j], width * up[j]));
			P u1 = frag.apply(offset(c[j + 1], nx[j + 1], ny[j + 1], width * up[j + 1]));
			P d0 = frag.apply(offset(c[j], nx[j], ny[j], -width * down[j]));
			P d1 = frag.apply(offset(c[j + 1], nx[j + 1], ny[j + 1], -width * down[j + 1]));

			// 가장자리 바깥 빛 (먼저: 몸 뒤에 깔림)
			int e0g = FxCanvas.argb(look.edge(),
					Math.min(1f, look.glowAlpha() * f0 * (float) (1.0 - 0.5 * g0) * (1f + boost)));
			int e1g = FxCanvas.argb(look.edge(),
					Math.min(1f, look.glowAlpha() * f1 * (float) (1.0 - 0.5 * g1) * (1f + boost)));
			int gz = FxCanvas.argb(look.edge(), 0f);
			P ug0 = frag.apply(offset(c[j], nx[j], ny[j], width * up[j] * (1.0 + EDGE_GLOW) + 0.01));
			P ug1 = frag.apply(offset(c[j + 1], nx[j + 1], ny[j + 1], width * up[j + 1] * (1.0 + EDGE_GLOW) + 0.01));
			P dg0 = frag.apply(offset(c[j], nx[j], ny[j], -width * down[j] * (1.0 + EDGE_GLOW) - 0.01));
			P dg1 = frag.apply(offset(c[j + 1], nx[j + 1], ny[j + 1],
					-width * down[j + 1] * (1.0 + EDGE_GLOW) - 0.01));
			side.quad(u0, u1, ug1, ug0, dep, e0g, e1g, gz, gz);
			side.quad(d0, d1, dg1, dg0, dep, e0g, e1g, gz, gz);

			// 몸: 가운데는 몸 색, 가장자리는 가장자리 색, 끝으로 갈수록 끝 색으로 바뀌며 투명해짐
			float a0 = bodyAlpha(look.alpha(), look.tipAlpha(), g0, boost) * f0;
			float a1 = bodyAlpha(look.alpha(), look.tipAlpha(), g1, boost) * f1;
			int b0 = FxCanvas.argb(lerpColor(look.body(), look.tip(), Math.pow(g0, 1.4)), a0);
			int b1 = FxCanvas.argb(lerpColor(look.body(), look.tip(), Math.pow(g1, 1.4)), a1);
			int e0 = FxCanvas.argb(lerpColor(look.edge(), look.tip(), Math.pow(g0, 1.4)), a0 * 0.92f);
			int e1 = FxCanvas.argb(lerpColor(look.edge(), look.tip(), Math.pow(g1, 1.4)), a1 * 0.92f);
			side.quad(c0, c1, u1, u0, dep - 0.001, b0, b1, e1, e0);
			side.quad(c0, c1, d1, d0, dep - 0.001, b0, b1, e1, e0);

			// 가운데 뜨거운 줄
			if (coreAlpha > 0f && g0 < CORE_END) {
				double k0 = Math.min(up[j], down[j]) * CORE_HALF * width;
				double k1 = Math.min(up[j + 1], down[j + 1]) * CORE_HALF * width;
				float ca0 = coreAlpha * f0 * (float) Math.pow(1.0 - Math.min(1.0, g0 / CORE_END), 0.6) * (1f + boost);
				float ca1 = coreAlpha * f1 * (float) Math.pow(1.0 - Math.min(1.0, g1 / CORE_END), 0.6) * (1f + boost);
				int k0c = FxCanvas.argb(look.core(), Math.min(1f, ca0));
				int k1c = FxCanvas.argb(look.core(), Math.min(1f, ca1));
				P ku0 = frag.apply(offset(c[j], nx[j], ny[j], k0));
				P ku1 = frag.apply(offset(c[j + 1], nx[j + 1], ny[j + 1], k1));
				P kd0 = frag.apply(offset(c[j], nx[j], ny[j], -k0));
				P kd1 = frag.apply(offset(c[j + 1], nx[j + 1], ny[j + 1], -k1));
				side.quad(ku0, ku1, kd1, kd0, dep - 0.002, k0c, k1c, k1c, k0c);
			}

			// 총을 쏘는 동안 끝이 밝아짐
			if (boost > 0f && g1 > 0.45) {
				int bright = lerpColor(look.tip(), 0xFFFFFF, 0.55);
				int h0 = FxCanvas.argb(bright, boost * f0 * (float) g0 * 0.7f);
				int h1 = FxCanvas.argb(bright, boost * f1 * (float) g1 * 0.7f);
				side.quad(u0, u1, d1, d0, dep - 0.003, h0, h1, h1, h0);
			}
		}
	}

	/** 휘어진 선 위의 점: from에서 angle 방향으로 시작해 끝까지 bend만큼 고르게 휘는 선의 길이 비율 t 지점. */
	private static P curvePoint(P from, double angle, double length, double bend, double t) {
		if (Math.abs(bend) < 1.0e-4) {
			return from.add(Math.cos(angle) * length * t, Math.sin(angle) * length * t);
		}
		double x = from.x();
		double y = from.y();
		int steps = Math.max(1, (int) Math.ceil(CURVE_STEPS * t));
		double dt = t / steps;
		for (int i = 0; i < steps; i++) {
			double a = angle + bend * (i + 0.5) * dt;
			x += Math.cos(a) * length * dt;
			y += Math.sin(a) * length * dt;
		}
		return new P(x, y);
	}

	/** 날의 양 끝을 옅게: 앞 fadeIn 비율 동안 옅은 데서 진해지고, 뒤 fadeOut 비율 동안 다시 옅어진다. */
	private static float ramp(double t, double fadeIn, double fadeOut) {
		double r = 1.0;
		if (fadeIn > 0.0 && t < fadeIn) {
			r *= Mth.lerp(t / fadeIn, 0.2, 1.0);
		}
		if (fadeOut > 0.0 && t > 1.0 - fadeOut) {
			r *= Mth.lerp((1.0 - t) / fadeOut, 0.3, 1.0);
		}
		return (float) r;
	}

	private static P offset(P c, double nx, double ny, double d) {
		return new P(c.x() + nx * d, c.y() + ny * d);
	}

	private static float bodyAlpha(float alpha, float tipAlpha, double t, float boost) {
		float a = Mth.lerp((float) Math.pow(t, 1.2), alpha, tipAlpha);
		return Math.min(1f, a + boost * (float) t * 0.3f);
	}

	// ---------------------------------------------------------------- 붉은 호

	/** 날개 중심을 둘러싼 붉은 원호 (가운데가 굵고 양 끝이 가늚)와 바깥으로 돋은 가시. reveal = 그려진 비율. */
	private static void arc(Side side, Design design, double reveal) {
		ShardWingVisual.Arc arc = side.v.arc();
		if (arc.alpha() <= 0f || reveal <= 0.0) {
			return;
		}
		double drawn = easeOut(reveal);
		double radius = arc.radius() * (1.0 + 0.015 * Math.sin(side.time * 0.06));
		float f = (float) side.fade * (side.shatter < 0.0 ? 1f : (float) (1.0 - side.shatter));
		float alpha = Math.min(1f, arc.alpha() * f * (1f + side.boost * 0.4f));
		int segments = Math.max(2, (int) Math.ceil(ARC_SEGMENTS * drawn));
		for (int k = 0; k < segments; k++) {
			double u0 = drawn * k / segments;
			double u1 = drawn * (k + 1) / segments;
			double a0 = Math.toRadians(Mth.lerp(u0, arc.angleFrom(), arc.angleTo()));
			double a1 = Math.toRadians(Mth.lerp(u1, arc.angleFrom(), arc.angleTo()));
			double w0 = arc.width() * (0.2 + 0.8 * Math.sin(Math.PI * u0));
			double w1 = arc.width() * (0.2 + 0.8 * Math.sin(Math.PI * u1));
			Frag frag = frag(side, new P(0, 0), Math.cos((a0 + a1) * 0.5), Math.sin((a0 + a1) * 0.5),
					radius, 0.8, 900, k);
			double dep = DEPTH_ARC + frag.depth();
			int glow = FxCanvas.argb(arc.color(), alpha * 0.35f);
			int body = FxCanvas.argb(arc.color(), alpha);
			int core = FxCanvas.argb(arc.coreColor(), alpha);
			int none = FxCanvas.argb(arc.color(), 0f);
			// 바깥 빛 → 몸 → 가운데 줄
			band(side, frag, a0, a1, radius, w0 * 0.5, w1 * 0.5, w0 * 3.0, w1 * 3.0, dep, glow, none);
			band(side, frag, a0, a1, radius, -w0 * 0.5, -w1 * 0.5, -w0 * 3.0, -w1 * 3.0, dep, glow, none);
			band(side, frag, a0, a1, radius, -w0 * 0.5, -w1 * 0.5, w0 * 0.5, w1 * 0.5, dep - 0.001, body, body);
			band(side, frag, a0, a1, radius, -w0 * 0.16, -w1 * 0.16, w0 * 0.16, w1 * 0.16, dep - 0.002, core, core);
		}
		// 가시: 호 위에서 바깥쪽으로 기울어 돋은 뾰족한 삼각형
		for (int i = 0; i < design.spikes().size(); i++) {
			Spike spike = design.spikes().get(i);
			if (spike.at() > drawn) {
				continue;
			}
			double grow = Mth.clamp((drawn - spike.at()) / 0.15, 0.0, 1.0);
			double a = Math.toRadians(Mth.lerp(spike.at(), arc.angleFrom(), arc.angleTo()));
			P base = new P(Math.cos(a) * radius, Math.sin(a) * radius);
			double dir = a + Math.toRadians(spike.tilt()) * (arc.angleTo() < arc.angleFrom() ? -1.0 : 1.0);
			double len = arc.spikeLength() * spike.length() * grow;
			double half = arc.width() * 0.75; // 가늘고 뾰족한 가시
			P tip = base.add(Math.cos(dir) * len, Math.sin(dir) * len);
			P b0 = base.add(-Math.sin(a) * half, Math.cos(a) * half);
			P b1 = base.add(Math.sin(a) * half, -Math.cos(a) * half);
			Frag frag = frag(side, new P(0, 0), Math.cos(a), Math.sin(a), radius + len * 0.5, 1.0, 950, i);
			int c0 = FxCanvas.argb(arc.color(), alpha);
			int c1 = FxCanvas.argb(lerpColor(arc.color(), arc.coreColor(), 0.3), alpha * 0.25f);
			side.quad(frag.apply(b0), frag.apply(tip), frag.apply(tip), frag.apply(b1), DEPTH_ARC + frag.depth(),
					c0, c1, c1, c0);
		}
	}

	/** 호의 띠 한 조각: 반지름 방향으로 inner0/1 ~ outer0/1 만큼 떨어진 두 선 사이. */
	private static void band(Side side, Frag frag, double a0, double a1, double r, double in0, double in1,
			double out0, double out1, double depth, int innerColor, int outerColor) {
		P p0 = frag.apply(new P(Math.cos(a0) * (r + in0), Math.sin(a0) * (r + in0)));
		P p1 = frag.apply(new P(Math.cos(a1) * (r + in1), Math.sin(a1) * (r + in1)));
		P q1 = frag.apply(new P(Math.cos(a1) * (r + out1), Math.sin(a1) * (r + out1)));
		P q0 = frag.apply(new P(Math.cos(a0) * (r + out0), Math.sin(a0) * (r + out0)));
		side.quad(p0, p1, q1, q0, depth, innerColor, innerColor, outerColor, outerColor);
	}

	// ---------------------------------------------------------------- 번개

	/** 금빛 번개: 정해진 간격마다 새 모양으로 바뀌며 일렁인다. reveal = 중심에서부터 그려진 비율. */
	private static void lightning(Side side, int entityId, double reveal) {
		ShardWingVisual.Lightning l = side.v.lightning();
		if (l.bolts() <= 0 || l.alpha() <= 0f || reveal <= 0.0) {
			return;
		}
		int refresh = Math.max(1, side.boost > 0f ? l.refreshTicks() / 2 : l.refreshTicks());
		long window = (long) Math.floor(side.time / refresh);
		Random r = new Random(side.v.layout().seed() ^ (entityId * 0x9E3779B97F4A7C15L) ^ (side.sign * 0x5DEECE66DL)
				^ (window * 0x2545F4914F6CDD1DL));
		float flicker = (float) (0.65 + 0.35 * r.nextDouble());
		float alpha = Math.min(1f, l.alpha() * (float) side.fade * flicker * (1f + side.boost * 0.5f));
		for (int b = 0; b < l.bolts(); b++) {
			double u = l.bolts() == 1 ? 0.5 : b / (double) (l.bolts() - 1);
			double angle = Mth.lerp(u, l.angleFrom(), l.angleTo()) + (r.nextDouble() * 2.0 - 1.0) * 10.0;
			double length = reach(side.v.layout(), angle) * Mth.lerp(r.nextDouble(), l.reachFrom(), l.reachTo());
			P start = polar(angle, ringClear(side.v)); // 고리 바깥에서부터
			bolt(side, r, start, angle, length * reveal, l.width(), l.branches(), 0, alpha);
		}
	}

	private static void bolt(Side side, Random r, P from, double angle, double length, double width, int branches,
			int depth, float alpha) {
		ShardWingVisual.Lightning l = side.v.lightning();
		int steps = Math.max(2, (int) Math.round(length / Math.max(0.03, l.segment())));
		double seg = length / steps;
		P cur = from;
		int branchesLeft = branches;
		for (int k = 0; k < steps; k++) {
			double a = angle + (r.nextDouble() * 2.0 - 1.0) * l.jagDegrees();
			P next = polar(a, seg).add(cur.x(), cur.y());
			if (Math.abs(next.x()) < HEAD_CLEAR_X && next.y() > HEAD_CLEAR_Y) {
				next = new P(next.x(), HEAD_CLEAR_Y); // 머리 뒤로는 번개가 올라가지 않는다
			}
			double w = width * (1.0 - 0.7 * k / (double) steps);
			ribbon(side, cur, next, w, l.coreColor(), l.glowColor(), alpha);
			if (branchesLeft > 0 && depth < 2 && k >= 1 && k < steps - 1 && r.nextDouble() < 0.35) {
				branchesLeft--;
				double turn = (r.nextBoolean() ? 1.0 : -1.0) * Mth.lerp(r.nextDouble(), 25.0, 48.0);
				double rest = (steps - k) * seg * Mth.lerp(r.nextDouble(), 0.4, 0.7);
				bolt(side, r, cur, angle + turn, rest, w * 0.7, depth == 0 ? 1 : 0, depth + 1, alpha * 0.85f);
			}
			cur = next;
		}
	}

	/** 번개 한 마디: 가운데 밝은 줄 + 바깥으로 옅어지는 빛. */
	private static void ribbon(Side side, P a, P b, double width, int coreColor, int glowColor, float alpha) {
		double dx = b.x() - a.x();
		double dy = b.y() - a.y();
		double len = Math.sqrt(dx * dx + dy * dy);
		if (len < 1.0e-5) {
			return;
		}
		double nx = -dy / len;
		double ny = dx / len;
		int core = FxCanvas.argb(coreColor, alpha);
		int glow = FxCanvas.argb(glowColor, alpha * 0.45f);
		int none = FxCanvas.argb(glowColor, 0f);
		double gw = width * 4.0;
		side.quad(a, b, b.add(nx * gw, ny * gw), a.add(nx * gw, ny * gw), DEPTH_LIGHTNING, glow, glow, none, none);
		side.quad(a, b, b.add(-nx * gw, -ny * gw), a.add(-nx * gw, -ny * gw), DEPTH_LIGHTNING, glow, glow, none,
				none);
		side.quad(a.add(nx * width, ny * width), b.add(nx * width, ny * width), b.add(-nx * width, -ny * width),
				a.add(-nx * width, -ny * width), DEPTH_LIGHTNING - 0.001, core, core, core, core);
	}

	// ---------------------------------------------------------------- 공통

	/**
	 * 부서지는 중인 조각의 움직임. 조각마다 고정된 무작위 방향으로 바깥으로 튀어 나가며 작아지고, 살짝 떨어진다.
	 *
	 * @param o    날 원점
	 * @param dx   날 방향
	 * @param at   원점에서 조각 중심까지 거리
	 * @param t    날 위치 비율 (바깥일수록 멀리 튐)
	 */
	private static Frag frag(Side side, P o, double dx, double dy, double at, double t, int key, int segment) {
		if (side.shatter < 0.0) {
			return Frag.NONE;
		}
		double e = easeOut(side.shatter);
		double h1 = hash(key, segment, side.sign, 1);
		double h2 = hash(key, segment, side.sign, 2);
		double h3 = hash(key, segment, side.sign, 3);
		double push = (0.35 + 0.9 * h1) * e * (0.5 + t);
		double drift = (h2 - 0.5) * 0.9 * e;
		P pivot = new P(o.x() + dx * at, o.y() + dy * at);
		return new Frag(pivot, 1.0 - 0.7 * e, dx * push - dy * drift, dy * push + dx * drift - 0.3 * e * e,
				(h3 - 0.5) * 0.5 * e);
	}

	/** 조각 중심 pivot에서 날개 중심 반대쪽(바깥)으로 튀는 부서짐. */
	private static Frag fragAt(Side side, P pivot, double t, int key, int segment) {
		if (side.shatter < 0.0) {
			return Frag.NONE;
		}
		double len = Math.sqrt(pivot.x() * pivot.x() + pivot.y() * pivot.y());
		double dx = len > 1.0e-6 ? pivot.x() / len : 1.0;
		double dy = len > 1.0e-6 ? pivot.y() / len : 0.0;
		return frag(side, new P(0.0, 0.0), dx, dy, len, t, key, segment);
	}

	private static double bob(Side side, double phase, double planeOpen) {
		ShardWingVisual.Motion m = side.v.motion();
		double ticks = Math.max(1.0, m.bobSeconds() * Ticks.PER_SECOND);
		return m.bobAmplitude() * Math.sin(side.time / ticks * Math.PI * 2.0 + phase) * planeOpen;
	}

	private static P polar(double angleDegrees, double r) {
		double a = Math.toRadians(angleDegrees);
		return new P(Math.cos(a) * r, Math.sin(a) * r);
	}

	private static int lerpColor(int a, int b, double t) {
		int r = (int) Math.round(Mth.lerp(t, (a >> 16) & 0xFF, (b >> 16) & 0xFF));
		int g = (int) Math.round(Mth.lerp(t, (a >> 8) & 0xFF, (b >> 8) & 0xFF));
		int bl = (int) Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
		return (r << 16) | (g << 8) | bl;
	}

	/** 0~1 사이의 고정된 무작위 값 (조각마다 같은 값). */
	private static double hash(int a, int b, int c, int d) {
		long h = a * 73856093L ^ b * 19349663L ^ (c + 3) * 83492791L ^ d * 2654435761L;
		h ^= (h >>> 13);
		h *= 0x5bd1e995L;
		h ^= (h >>> 15);
		return (h & 0xFFFF) / 65535.0;
	}

	private static double easeOut(double u) {
		u = Mth.clamp(u, 0.0, 1.0);
		return 1.0 - (1.0 - u) * (1.0 - u) * (1.0 - u);
	}

	/** 끝에서 살짝 넘쳤다가 돌아오는 펼침 ("촤악"). */
	private static double easeOutBack(double u) {
		u = Mth.clamp(u, 0.0, 1.0);
		double c1 = 1.4;
		double c3 = c1 + 1.0;
		return 1.0 + c3 * Math.pow(u - 1.0, 3) + c1 * Math.pow(u - 1.0, 2);
	}
}
