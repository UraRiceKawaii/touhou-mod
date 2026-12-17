package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.TouhouMod;
import com.touhoumod.effect.Binds;
import com.touhoumod.effect.Dazes;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.PhotoFreezes;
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
import java.util.stream.Collectors;

/**
 * /touhou cctest &lt;CC&gt; : CC에 걸린 채 죽었을 때 부활 포인트로 제대로 가는지 확인한다 (관리자 전용, 혼자서도 가능).
 *
 * <p>명령어를 쓴 플레이어에게 그 CC를 걸고 바로 죽인 뒤, 1초 뒤에 부활 위치와 남은 효과를 확인해서 알려 준다.
 * 팀에 들어가 있어야 한다 (즉시 부활은 팀이 있을 때만). 부활 보호는 테스트 전에 지운다.
 * 새 CC를 만들면 {@link Case}에 한 줄 추가해서 확인한다.
 */
public final class CcTestCommand {
	/** 죽인 뒤 확인까지 (틱). 그 사이 위치 고정, 강제 이동이 남아 있으면 죽은 자리로 되돌려 놓았을 것이다. */
	private static final int CHECK_DELAY_TICKS = 20;
	/** 부활 위치에서 이만큼(블록) 안이면 통과. */
	private static final double TOLERANCE = 1.5;

	/** 테스트할 CC. 이름은 명령어에 쓰는 이름. */
	private enum Case {
		STUNNED("stunned", Stuns::apply),
		ROOTED("rooted", p -> ModEffects.apply(p, ModEffects.ROOTED, 5.0)),
		BOUND("bound", p -> Binds.apply(p, 5.0)),
		DAZED("dazed", p -> Dazes.apply(p, 5.0)),
		PHOTO_FREEZE("photo_freeze", p -> {
			Dazes.apply(p, 5.0);
			PhotoFreezes.apply(p, 5.0);
		});

		final String id;
		final Consumer<ServerPlayer> apply;

		Case(String id, Consumer<ServerPlayer> apply) {
			this.id = id;
			this.apply = apply;
		}
	}

	private record Pending(ServerPlayer player, Case test, Vec3 deathPos, int checkAt) {
	}

	private static final List<Pending> PENDING = new ArrayList<>();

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
		if (Teams.get(player) == null) {
			source.sendFailure(Component.translatable("message.touhoumod.cctest.no_team"));
			return 0;
		}
		// 여러 개면 1.5초 간격으로 차례대로 (앞 테스트의 확인이 끝난 뒤)
		int now = player.level().getServer().getTickCount();
		for (int i = 0; i < tests.size(); i++) {
			Case test = tests.get(i);
			int startAt = now + i * (CHECK_DELAY_TICKS + 10);
			PENDING.add(new Pending(player, test, null, startAt));
		}
		return tests.size();
	}

	private static void tick(MinecraftServer server) {
		if (PENDING.isEmpty()) {
			return;
		}
		int now = server.getTickCount();
		List<Pending> next = new ArrayList<>();
		for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
			Pending pending = it.next();
			if (pending.checkAt() > now) {
				continue;
			}
			it.remove();
			ServerPlayer player = pending.player();
			if (player.isRemoved() || player.hasDisconnected()) {
				continue;
			}
			if (pending.deathPos() == null) {
				next.add(start(player, pending.test(), now));
			} else {
				check(player, pending);
			}
		}
		PENDING.addAll(next);
	}

	/** CC를 걸고 죽인다. */
	private static Pending start(ServerPlayer player, Case test, int now) {
		ModEffects.clearAll(player); // 부활 보호가 있으면 그 자리에서 일어나므로 지운다
		test.apply.accept(player);
		Vec3 deathPos = player.position();
		player.hurtServer(player.level(), player.damageSources().genericKill(), Float.MAX_VALUE);
		return new Pending(player, test, deathPos, now + CHECK_DELAY_TICKS);
	}

	/** 부활 위치와 남은 모드 효과를 확인해 알려 준다. */
	private static void check(ServerPlayer player, Pending pending) {
		Vec3 expected = Respawns.respawnPosition(player);
		Vec3 pos = player.position();
		String leftover = player.getActiveEffects().stream()
				.map(MobEffectInstance::getEffect)
				.filter(e -> e.unwrapKey().map(k -> TouhouMod.MOD_ID.equals(k.identifier().getNamespace())).orElse(false))
				.map(e -> e.unwrapKey().get().identifier().getPath())
				.collect(Collectors.joining(", "));
		boolean atSpawn = expected != null && horizontal(pos, expected) <= TOLERANCE;
		boolean ok = atSpawn && leftover.isEmpty() && !player.isNoGravity();
		String fromSpawn = expected == null ? "?" : format(horizontal(pos, expected));
		String fromDeath = format(horizontal(pos, pending.deathPos()));
		player.sendSystemMessage(ok
				? Component.translatable("message.touhoumod.cctest.pass", pending.test().id, fromSpawn)
						.withStyle(ChatFormatting.GREEN)
				: Component.translatable("message.touhoumod.cctest.fail", pending.test().id, fromSpawn, fromDeath,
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
