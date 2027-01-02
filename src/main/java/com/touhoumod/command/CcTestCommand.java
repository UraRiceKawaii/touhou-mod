package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.skill.hoshino.BreakthroughSkill;
import com.touhoumod.team.Relations;
import com.touhoumod.TouhouMod;
import com.touhoumod.character.roster.Exia;
import com.touhoumod.character.roster.Hoshino;
import com.touhoumod.skill.hoshino.HoshinoModes;
import com.touhoumod.character.roster.Junko;
import com.touhoumod.character.roster.Koishi;
import com.touhoumod.character.roster.Lemuen;
import com.touhoumod.character.roster.Momiji;
import com.touhoumod.character.roster.Tenshi;
import com.touhoumod.effect.Launches;
import com.touhoumod.skill.tenshi.TenshiWeather;
import com.touhoumod.skill.tenshi.Weather;
import com.touhoumod.zone.Zones;
import com.touhoumod.effect.Binds;
import com.touhoumod.effect.Dazes;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.PhotoFreezes;
import com.touhoumod.effect.Silences;
import com.touhoumod.effect.UnconsciousGazes;
import com.touhoumod.effect.Stuns;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.team.Teams;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * /touhou cctest &lt;CC&gt; : CC에 걸린 채 죽었을 때 부활 포인트로 제대로 가는지 확인한다 (관리자 전용, 혼자서도 가능).
 *
 * <p>명령어를 쓴 플레이어에게 그 CC를 걸고 바로 죽인 뒤, 부활 위치에 도착했는지, 그 뒤 2초 동안 순간이동으로
 * 끌려가지 않았는지(걸어서 움직이는 것은 괜찮음), 효과가 남지 않았는지 확인해서 알려 준다.
 * 팀에 들어가 있어야 한다 (즉시 부활은 팀이 있을 때만). 부활 보호는 테스트 전에 지운다.
 * 새 CC를 만들면 {@link Case}에 한 줄 추가해서 확인한다.
 */
public final class CcTestCommand {
	/**
	 * 죽인 뒤 확인까지 (틱). 그 사이 위치 고정, 강제 이동이 남아 있으면 죽은 자리로 되돌려 놓았을 것이다.
	 * 시전 뒤 옮기는 스킬(천리안에 시전 시간을 둘 때)이 옮겼을 시점보다 넉넉히 길게.
	 */
	private static final int CHECK_DELAY_TICKS = 40;
	/** 부활 직후 위치가 부활 위치에서 이만큼(블록) 안이면 도착. */
	private static final double TOLERANCE = 1.5;
	/** 한 틱 사이에 이만큼(블록) 넘게 움직이면 순간이동(위치 고정, 강제 이동이 되돌려 놓음)으로 본다. 걷기, 달리기는 한 틱에 0.5블록 미만. */
	private static final double JUMP_LIMIT = 1.0;

	/** 테스트할 CC. 이름은 명령어에 쓰는 이름. */
	private enum Case {
		STUNNED("stunned", Stuns::apply),
		ROOTED("rooted", p -> ModEffects.apply(p, ModEffects.ROOTED, 5.0)),
		BOUND("bound", p -> Binds.apply(p, 5.0)),
		DAZED("dazed", p -> Dazes.apply(p, 5.0)),
		PHOTO_FREEZE("photo_freeze", p -> {
			Dazes.apply(p, 5.0);
			PhotoFreezes.apply(p, 5.0);
		}),
		// 모미지 천리안: 가장 가까운 거점으로 순간이동한 뒤 바로 죽는다 (시전 시간을 다시 두면, 시전 중에 죽은 뒤 거점으로 끌려가면 실패)
		SENRIGAN("senrigan", p -> Momiji.SENRIGAN.startTestCast(p),
				p -> Zones.nearest(p.level(), p.position()).isPresent()),
		// 침묵 (여러 캐릭터 공용)
		SILENCED("silenced", p -> Silences.apply(p, 5.0)),
		// 코이시 궁극기: 무의식의 시선 (걷기 속도 감소, 공격 속도 고정, 침묵)
		UNCONSCIOUS_GAZE("unconscious_gaze", p -> UnconsciousGazes.apply(p, 5.0)),
		// 코이시 캐치 앤드 로즈: 기절한 채 앞 6블록 지점으로 끌려가는 도중 죽는다 (죽은 뒤 끌려가면 실패)
		ROSE_PULL("rose_pull", p -> Koishi.CATCH_AND_ROSE.startTestPull(p, 6.0)),
		// 엑시아 하늘 대청소: 장전 중 (아이템 잠금) 죽는다 (잠금이 남으면 실패)
		GUN_RELOAD("gun_reload", p -> Exia.SKY_SWEEP.beginReload(p)),
		// 엑시아 궁극기: 발포 중독증 중 (아이템 잠금, 날개) 죽는다 (효과, 잠금이 남으면 실패)
		FIRING_FRENZY("firing_frenzy", p -> Exia.FIRING_FRENZY.startTest(p)),
		// 준코 식탁 위의 무법자: 장전 중 (아이템 잠금) 죽는다 (잠금이 남으면 실패)
		JUNKO_RELOAD("junko_reload", p -> Junko.TABLE_OUTLAW.beginReload(p)),
		// 모미지 익스펠리즈 가나안: 유지 중 걷기 (점프, 달리기, 평타, 스킬 불가) 상태로 죽는다 (효과가 남으면 실패)
		HELD_WALK("held_walk", p -> ModEffects.applyUntilRemoved(p, ModEffects.HELD_WALK)),
		// 호시노 호루스의 눈: 장전 중 (아이템 잠금) 죽는다 (잠금이 남으면 실패)
		HOSHINO_RELOAD("hoshino_reload", p -> Hoshino.EYE_OF_HORUS.beginReload(p)),
		// 호시노 방어태세 강화: 방패를 세운 채 죽는다 (방패, 슈퍼아머, 행동 제한이 남으면 실패)
		HOSHINO_SHIELD("hoshino_shield", p -> Hoshino.SHIELD_WALL.raise(p)),
		// 호시노 집중 돌파: 공격모드에서 준비 중(고정됨), 하늘에 떠서 표시를 움직이는 중(몸 숨김), 표시가 고정되어 떨어지는 중 죽는다
		// (착륙 지점으로 끌려가거나 무적, 숨김, 중력 끄기가 남으면 실패)
		HOSHINO_WINDUP("hoshino_windup", p -> breakthrough(p, BreakthroughSkill.TestStage.WINDUP), HoshinoModes::isHoshino),
		HOSHINO_AIR("hoshino_air", p -> breakthrough(p, BreakthroughSkill.TestStage.AIR), HoshinoModes::isHoshino),
		HOSHINO_DIVE("hoshino_dive", p -> breakthrough(p, BreakthroughSkill.TestStage.FIXED), HoshinoModes::isHoshino),
		// 띄워짐 (텐시 요석): 떠오르자마자 죽는다 (효과가 남거나 다시 떠오르면 실패)
		LAUNCHED("launched", p -> Launches.apply(p, 10.0)),
		// 텐시 전 인류의 비상천: 시전 중 (고정됨, 무적, 공중에 뜸) 죽는다 (효과가 남거나 죽은 자리로 끌려가면 실패)
		TENSHI_HISOUTEN("tenshi_hisouten", Tenshi.HISOUTEN::startTest, TenshiWeather::isTenshi),
		// 르무엔 수호총: 조준 중 (느려짐, 점프 불가) 죽는다 (확대 화면, 느려짐이 남으면 실패)
		LEMUEN_SCOPE("lemuen_scope", p -> ModEffects.applyUntilRemoved(p, ModEffects.SCOPED), Lemuen::is),
		// 르무엔 수호총: 장전 중 (아이템 잠금) 죽는다 (잠금이 남으면 실패)
		LEMUEN_RELOAD("lemuen_reload", p -> Lemuen.GUARDIAN_RIFLE.beginReload(p), Lemuen::is),
		// 르무엔 무인 조종 휠체어: 주행 중 (슈퍼아머, 아이템 잠금) 죽는다 (주행, 슈퍼아머가 남으면 실패)
		LEMUEN_DRIVE("lemuen_drive", Lemuen.DRIVE::start, Lemuen::is),
		// 르무엔 강제적인 추모: 시전 중 (고정됨, 무적, 날개) 죽는다 (효과가 남거나 죽은 자리로 끌려가면 실패)
		LEMUEN_MEMORIAL("lemuen_memorial", Lemuen.FORCED_MEMORIAL::startTest, Lemuen::is);

		final String id;
		final Consumer<ServerPlayer> apply;
		/** 테스트할 수 있는 상태인지 (필요한 거점이 있는지 등). false면 건너뛴다. */
		final Predicate<ServerPlayer> ready;

		Case(String id, Consumer<ServerPlayer> apply) {
			this(id, apply, p -> true);
		}

		Case(String id, Consumer<ServerPlayer> apply, Predicate<ServerPlayer> ready) {
			this.id = id;
			this.apply = apply;
			this.ready = ready;
		}
	}

	private static void breakthrough(ServerPlayer player, BreakthroughSkill.TestStage stage) {
		HoshinoModes.change(player, HoshinoModes.Mode.ATTACK);
		Hoshino.BREAKTHROUGH.startTest(player, stage);
	}

	/** 진행 중인 테스트 하나. */
	private static final class Run {
		final ServerPlayer player;
		final Case test;
		/** 이 틱에 CC를 걸고 죽인다. */
		final int startAt;
		/** 죽기 직전 위치, 죽은 직후(부활 텔레포트 뒤) 위치. 아직 시작 안 했으면 null. */
		Vec3 deathPos;
		Vec3 arrival;
		/** 지난 틱 위치, 지금까지 한 틱 사이에 가장 크게 순간이동한 거리. */
		Vec3 last;
		double maxJump;
		int checkAt;

		Run(ServerPlayer player, Case test, int startAt) {
			this.player = player;
			this.test = test;
			this.startAt = startAt;
		}
	}

	private static final List<Run> RUNS = new ArrayList<>();

	private CcTestCommand() {
	}

	public static void registerTicker() {
		ServerTickEvents.END_SERVER_TICK.register(CcTestCommand::tick);
	}

	public static LiteralArgumentBuilder<CommandSourceStack> node() {
		LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("cctest")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
		for (Case test : Case.values()) {
			root.then(Commands.literal(test.id).executes(ctx -> run(ctx, List.of(test))));
		}
		root.then(Commands.literal("all").executes(ctx -> run(ctx, List.of(Case.values()))));
		return root;
	}

	private static int run(CommandContext<CommandSourceStack> ctx, List<Case> tests) {
		CommandSourceStack source = ctx.getSource();
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			return 0;
		}
		if (!Relations.isPlaying(player)) {
			source.sendFailure(Component.translatable("message.touhoumod.cctest.no_team"));
			return 0;
		}
		// 여러 개면 차례대로 (앞 테스트의 확인이 끝난 뒤)
		int now = player.level().getServer().getTickCount();
		for (int i = 0; i < tests.size(); i++) {
			RUNS.add(new Run(player, tests.get(i), now + i * (CHECK_DELAY_TICKS + 10)));
		}
		return tests.size();
	}

	private static void tick(MinecraftServer server) {
		if (RUNS.isEmpty()) {
			return;
		}
		int now = server.getTickCount();
		for (Iterator<Run> it = RUNS.iterator(); it.hasNext(); ) {
			Run run = it.next();
			if (run.player.isRemoved() || run.player.hasDisconnected()) {
				it.remove();
				continue;
			}
			if (run.deathPos == null) {
				if (now >= run.startAt) {
					if (!run.test.ready.test(run.player)) {
						it.remove(); // 테스트할 수 없음 (거점이 없음 등): 건너뛴다
						run.player.sendSystemMessage(Component.translatable("message.touhoumod.cctest.no_zone",
								run.test.id).withStyle(ChatFormatting.YELLOW));
						continue;
					}
					start(run, now);
				}
				continue;
			}
			// 매 틱 위치를 본다: 걸어서 움직이는 것(한 틱에 1블록 미만)은 괜찮고, 순간이동(되돌려짐)만 잡는다
			Vec3 pos = run.player.position();
			run.maxJump = Math.max(run.maxJump, horizontal(pos, run.last));
			run.last = pos;
			if (now >= run.checkAt) {
				it.remove();
				report(run);
			}
		}
	}

	/** CC를 걸고 죽인다. 즉시 부활은 이 안에서 일어나므로 바로 뒤 위치가 부활 위치다. */
	private static void start(Run run, int now) {
		ServerPlayer player = run.player;
		ModEffects.clearAll(player); // 부활 보호가 있으면 그 자리에서 일어나므로 지운다
		run.test.apply.accept(player);
		run.deathPos = player.position();
		player.hurtServer(player.level(), player.damageSources().genericKill(), Float.MAX_VALUE);
		run.arrival = player.position();
		run.last = run.arrival;
		run.checkAt = now + CHECK_DELAY_TICKS;
	}

	/**
	 * 결과: 부활 위치에 도착했는지, 그 뒤 2초 동안 순간이동으로 끌려가지 않았는지(위치 고정, 강제 이동이 덮어쓰지 않았는지),
	 * 모드 효과와 중력 끄기가 남지 않았는지.
	 */
	private static void report(Run run) {
		ServerPlayer player = run.player;
		Vec3 expected = Respawns.respawnPosition(player);
		String leftover = player.getActiveEffects().stream()
				.map(MobEffectInstance::getEffect)
				.filter(e -> e.value() != ModEffects.DEFENSE_MODE.value()) // 호시노는 부활하면 항상 방어모드
				.filter(e -> !Weather.isDisplay(e)) // 텐시의 날씨는 부활해도 그대로
				.filter(e -> e.unwrapKey().map(k -> TouhouMod.MOD_ID.equals(k.identifier().getNamespace())).orElse(false))
				.map(e -> e.unwrapKey().get().identifier().getPath())
				.collect(Collectors.joining(", "));
		double arrivalError = expected == null ? Double.NaN : horizontal(run.arrival, expected);
		boolean arrived = expected != null && arrivalError <= TOLERANCE;
		boolean notPulledBack = run.maxJump <= JUMP_LIMIT;
		boolean ok = arrived && notPulledBack && leftover.isEmpty() && !player.isNoGravity();
		String error = expected == null ? "?" : format(arrivalError);
		player.sendSystemMessage(ok
				? Component.translatable("message.touhoumod.cctest.pass", run.test.id, error,
						format(horizontal(run.deathPos, expected))).withStyle(ChatFormatting.GREEN)
				: Component.translatable("message.touhoumod.cctest.fail", run.test.id, error, format(run.maxJump),
						leftover.isEmpty() ? "-" : leftover, player.isNoGravity() ? "O" : "X")
						.withStyle(ChatFormatting.RED));
	}

	private static double horizontal(Vec3 a, Vec3 b) {
		double dx = a.x - b.x;
		double dz = a.z - b.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	private static String format(double value) {
		return String.format(Locale.ROOT, "%.1f", value);
	}
}
