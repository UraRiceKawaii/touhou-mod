package com.touhoumod.ffa;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 개인전 관리자 도구 (아이템과 명령어가 같이 쓰는 동작): 범위 꼭짓점, 거점/부활 지점 설치와 삭제, 확인 순간이동.
 * 모두 관리자(OP)만 쓰고, 생성 중, 시작 카운트다운 중, 게임 중에는 배치를 바꿀 수 없다.
 */
public final class FfaTools {
	/** 직접 설치를 지울 때 찾는 거리 (블록). */
	private static final double REMOVE_RANGE = 32.0;

	/** 확인 아이템으로 마지막에 간 위치 (OP마다, 종류마다 따로). */
	private static final Map<UUID, Map<FfaPoint.Kind, Integer>> CHECK_INDEX = new HashMap<>();
	/** {@code /touhou ffa next}로 마지막에 간 위치 (OP마다, 모든 위치 순서). */
	private static final Map<UUID, Integer> NEXT_INDEX = new HashMap<>();

	private FfaTools() {
	}

	public static void register() {
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			CHECK_INDEX.clear();
			NEXT_INDEX.clear();
		});
	}

	/** 관리자가 아니면 알리고 false. */
	public static boolean requireAdmin(ServerPlayer player) {
		if (FfaArenas.isAdmin(player)) {
			return true;
		}
		player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.admin_only")
				.withStyle(ChatFormatting.RED));
		return false;
	}

	/** 배치를 바꿀 수 있는 단계인지 (아니면 알리고 false). */
	public static boolean requireEditable(ServerPlayer player) {
		FfaArenas.Stage stage = FfaArenas.stage(player.level().getServer());
		if (stage == FfaArenas.Stage.SETUP || stage == FfaArenas.Stage.REVIEW) {
			return true;
		}
		player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.locked." + stage.name().toLowerCase())
				.withStyle(ChatFormatting.RED));
		return false;
	}

	// ===================== 범위 =====================

	/** 꼭짓점을 찍는다 (which = 1, 2, 0이면 차례대로). 범위가 완성되면 크기를 알리고 설치 아이템을 준다. */
	public static void setCorner(ServerPlayer player, BlockPos pos, int which) {
		if (!requireAdmin(player) || !requireEditable(player)) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		boolean hadReview = FfaArenas.stage(server) == FfaArenas.Stage.REVIEW;
		int corner = FfaArenas.setCorner(player, pos, which);
		player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.corner", corner,
				pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.YELLOW));
		if (hadReview) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.corner_review_dropped")
					.withStyle(ChatFormatting.GOLD));
		}
		Optional<FfaArena> arena = FfaArenas.arena(server);
		if (arena.isEmpty()) {
			boolean both = FfaArenas.data(server).pos1 != null && FfaArenas.data(server).pos2 != null;
			player.sendSystemMessage(Component.translatable(both ? "message.touhoumod.ffa.corner_dimension"
					: "message.touhoumod.ffa.corner_other", corner == 1 ? 2 : 1).withStyle(ChatFormatting.GRAY));
			return;
		}
		FfaArena a = arena.get();
		player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.arena_size", a.width(), a.depth(),
				a.floorY()).withStyle(ChatFormatting.GREEN));
		if (a.width() > FfaConfig.MAX_ARENA_SIZE || a.depth() > FfaConfig.MAX_ARENA_SIZE) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.gen.too_big",
					FfaConfig.MAX_ARENA_SIZE).withStyle(ChatFormatting.RED));
		}
		player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.next.arena")
				.withStyle(ChatFormatting.AQUA));
		FfaAdminItems.givePlaceItems(player);
	}

	// ===================== 직접 설치 =====================

	/** 직접 설치. 자동 조건에 맞지 않으면 경고만 하고 설치한다. */
	public static void place(ServerPlayer player, FfaPoint.Kind kind, BlockPos feet) {
		if (!requireAdmin(player) || !requireEditable(player)) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		List<Component> problems = FfaSpots.problems(server, player.level(), kind, feet, null);
		FfaPoint point = FfaArenas.add(server, kind, feet, true);
		player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.placed", kind.displayName(),
				FfaArenas.label(server, point), feet.getX(), feet.getY(), feet.getZ()).withStyle(ChatFormatting.GREEN));
		warn(player, problems);
		player.sendSystemMessage(Component.translatable(FfaArenas.stage(server) == FfaArenas.Stage.REVIEW
				? "message.touhoumod.ffa.next.review" : "message.touhoumod.ffa.next.placed")
				.withStyle(ChatFormatting.AQUA));
	}

	/** 가까운 것을 지운다 (자동 생성된 것도). */
	public static void removeNearest(ServerPlayer player, FfaPoint.Kind kind, BlockPos from) {
		if (!requireAdmin(player) || !requireEditable(player)) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		FfaPoint nearest = FfaArenas.nearest(server, kind, from);
		if (nearest == null || nearest.pos().distSqr(from) > REMOVE_RANGE * REMOVE_RANGE) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.remove_none", kind.displayName(),
					(int) REMOVE_RANGE).withStyle(ChatFormatting.GRAY));
			return;
		}
		String label = FfaArenas.label(server, nearest);
		FfaArenas.remove(server, nearest);
		player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.removed", kind.displayName(), label)
				.withStyle(ChatFormatting.YELLOW));
	}

	/** 경고 목록을 보낸다. */
	public static void warn(ServerPlayer player, List<Component> problems) {
		for (Component problem : problems) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.warn", problem)
					.withStyle(ChatFormatting.GOLD));
		}
	}

	// ===================== 확인 =====================

	/** 확인 아이템: 이 종류의 다음(dir 1) / 이전(dir -1) 위치로 간다. */
	public static void cycle(ServerPlayer player, FfaPoint.Kind kind, int dir) {
		if (!requireAdmin(player)) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		if (FfaArenas.stage(server) == FfaArenas.Stage.RUNNING) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.check_running")
					.withStyle(ChatFormatting.RED));
			return;
		}
		List<FfaPoint> list = FfaArenas.points(server, kind);
		if (list.isEmpty()) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.check_none", kind.displayName())
					.withStyle(ChatFormatting.GRAY));
			return;
		}
		Map<FfaPoint.Kind, Integer> mine = CHECK_INDEX.computeIfAbsent(player.getUUID(),
				id -> new EnumMap<>(FfaPoint.Kind.class));
		Integer last = mine.get(kind);
		int index = last == null ? (dir > 0 ? 0 : list.size() - 1) : Math.floorMod(last + dir, list.size());
		mine.put(kind, index);
		teleport(player, list.get(index));
	}

	/** {@code /touhou ffa next}: 모든 위치(거점 먼저)를 차례로 간다. */
	public static void next(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		List<FfaPoint> list = FfaArenas.allPoints(server);
		if (list.isEmpty()) {
			player.sendSystemMessage(Component.translatable("message.touhoumod.ffa.list_empty")
					.withStyle(ChatFormatting.GRAY));
			return;
		}
		int index = Math.floorMod(NEXT_INDEX.getOrDefault(player.getUUID(), -1) + 1, list.size());
		NEXT_INDEX.put(player.getUUID(), index);
		teleport(player, list.get(index));
	}

	/**
	 * 그 위치로 안전하게 순간이동하고 액션바에 "거점 B (2/3) - 자동 생성"처럼 알린다.
	 * 부활 지점은 실제 부활 위치에 정확히 도착하고, 거점은 설 수 없는 자리면 가까운 설 수 있는 자리로 간다.
	 */
	public static void teleport(ServerPlayer player, FfaPoint point) {
		MinecraftServer server = player.level().getServer();
		ServerLevel level = FfaArenas.arenaLevel(server);
		if (level == null) {
			level = player.level();
		}
		BlockPos feet = point.kind() == FfaPoint.Kind.SPAWN ? point.pos() : FfaSpots.safeNear(level, point.pos());
		Vec3 to = FfaSpots.standPos(level, feet);
		player.teleportTo(level, to.x, to.y, to.z, Set.of(), player.getYRot(), player.getXRot(), true);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
		List<FfaPoint> list = FfaArenas.points(server, point.kind());
		player.sendOverlayMessage(Component.translatable("message.touhoumod.ffa.check_bar", point.kind().displayName(),
				FfaArenas.label(server, point), list.indexOf(point) + 1, list.size(),
				Component.translatable(point.manual() ? "message.touhoumod.ffa.manual" : "message.touhoumod.ffa.auto"))
				.withStyle(point.kind() == FfaPoint.Kind.ZONE ? ChatFormatting.GOLD : ChatFormatting.AQUA));
	}
}
