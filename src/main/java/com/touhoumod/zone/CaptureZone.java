package com.touhoumod.zone;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.touhoumod.team.ZoneTeam;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 점령지 하나.
 *
 * <h2>다른 코드에서 쓰는 정보 (읽기 전용)</h2>
 * {@link #owner()} 소유 팀, {@link #claimedRings()} 팀 색으로 바뀐 바닥 겹 수 (0~{@link #ringCount()}),
 * {@link #capturingTeam()} / {@link #captureProgress()} 지금 점령을 시도하는 팀과 진행률.
 * 목록은 {@link Zones}, 변화 알림은 {@link ZoneEvents}.
 *
 * <h2>모양</h2>
 * 바닥: center와 같은 높이, 중심 거리(반올림) 0~{@link #radius()}인 블록. 중심 거리가 곧 겹 번호.
 * 반지름과 기본 점령 시간은 점령지마다 저장된다 (설치할 때 {@link ZoneType}으로 정함).
 * 기둥: center 바로 위로 {@link ZoneConfig#PILLAR_HEIGHT}칸.
 */
public final class CaptureZone {
	/** 설치 전 원래 블록 하나 (삭제할 때 되돌린다). */
	record OriginalBlock(BlockPos pos, BlockState state) {
		static final Codec<OriginalBlock> CODEC = RecordCodecBuilder.create(i -> i.group(
				BlockPos.CODEC.fieldOf("pos").forGetter(OriginalBlock::pos),
				BlockState.CODEC.fieldOf("state").forGetter(OriginalBlock::state)
		).apply(i, OriginalBlock::new));
	}

	/**
	 * 반지름, 기본 점령 시간을 저장하기 전에 설치한 점령지의 값 (그때는 모두 반지름 11, 5초였다).
	 * 기본 점령지 크기가 바뀌어도 이미 깔린 바닥과 맞도록 따로 둔다.
	 */
	private static final int LEGACY_RADIUS = 11;
	private static final double LEGACY_BASE_SECONDS = 5.0;

	static final Codec<CaptureZone> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(CaptureZone::id),
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(CaptureZone::dimension),
			BlockPos.CODEC.fieldOf("center").forGetter(CaptureZone::center),
			Codec.STRING.optionalFieldOf("name", "").forGetter(CaptureZone::name),
			ZoneTeam.CODEC.optionalFieldOf("owner").forGetter(z -> Optional.ofNullable(z.owner)),
			Codec.INT.optionalFieldOf("radius", LEGACY_RADIUS).forGetter(CaptureZone::radius),
			Codec.DOUBLE.optionalFieldOf("base_seconds", LEGACY_BASE_SECONDS).forGetter(CaptureZone::baseSeconds),
			Codec.INT.fieldOf("claimed_rings").forGetter(CaptureZone::claimedRings),
			OriginalBlock.CODEC.listOf().fieldOf("originals").forGetter(z -> z.originals.entrySet().stream()
					.map(e -> new OriginalBlock(e.getKey(), e.getValue())).toList())
	).apply(i, (id, dimension, center, name, owner, radius, baseSeconds, rings, originals) -> {
		CaptureZone zone = new CaptureZone(id, dimension, center, Math.max(0, radius), baseSeconds);
		zone.name = name.isEmpty() ? label(id - 1) : name;
		zone.owner = owner.orElse(null);
		zone.claimedRings = Math.max(0, Math.min(zone.ringCount(), rings));
		originals.forEach(o -> zone.originals.put(o.pos(), o.state()));
		return zone;
	}));

	private final int id;
	private final ResourceKey<Level> dimension;
	private final BlockPos center;
	/** 바닥 원 반지름 (블록). */
	private final int radius;
	/** 1명 기준 기본 점령 시간 (초). */
	private final double baseSeconds;
	private String name = "";
	private ZoneTeam owner;
	private int claimedRings;
	/** 설치 전 원래 블록 (바닥 원 + 기둥 자리). */
	final Map<BlockPos, BlockState> originals = new LinkedHashMap<>();

	// ---- 실행 중 상태 (저장하지 않음: 월드를 다시 켜면 점령 시도는 처음부터) ----
	/** 점령을 시도 중인 플레이어. */
	final Set<UUID> attempters = new HashSet<>();
	/** 점령을 시도 중인 팀 (시도 인원이 없으면 null). */
	ZoneTeam attemptTeam;
	/** 점령 게이지 (틱 단위로 쌓임). */
	double progressTicks;
	/**
	 * 이번 점령 시도에 필요한 시간 (틱, 1명 기준). 시도를 시작할 때({@link #beginAttempt}) 그때 남은 겹 수로 정하고,
	 * 시도 중에 겹이 줄어들어도 바뀌지 않는다.
	 */
	double attemptRequiredTicks;
	/** 이번 점령 시도를 시작할 때 남아 있던 상대 팀 겹 수. 진행에 맞춰 바깥 겹부터 회색으로 돌아간다. 중립이면 0. */
	int attemptStartRings;
	/** 점령이 취소된 플레이어: 웅크리기를 뗐다가 다시 눌러야 다시 시도할 수 있다. */
	final Set<UUID> excluded = new HashSet<>();
	/** 다음 겹까지 확장 진행도 (0~1). */
	double ringProgress;
	/** 이번 실행에서 바닥 모양(반지름 변경 등)을 확인했는지. */
	boolean shapeChecked;

	CaptureZone(int id, ResourceKey<Level> dimension, BlockPos center, int radius, double baseSeconds) {
		this.id = id;
		this.dimension = dimension;
		this.center = center.immutable();
		this.radius = radius;
		this.baseSeconds = baseSeconds;
	}

	CaptureZone(int id, ResourceKey<Level> dimension, BlockPos center, ZoneType type) {
		this(id, dimension, center, type.radius(), type.baseSeconds());
	}

	// ===================== 공개 정보 =====================

	public int id() {
		return id;
	}

	public ResourceKey<Level> dimension() {
		return dimension;
	}

	/** 바닥 원의 중심 블록 (기둥 바로 아래). */
	public BlockPos center() {
		return center;
	}

	/** 바닥 원 반지름 (블록). */
	public int radius() {
		return radius;
	}

	/** 1명 기준 기본 점령 시간 (초). 상대 팀 점령지는 여기에 바뀐 겹당 시간이 더해진다. */
	public double baseSeconds() {
		return baseSeconds;
	}

	/** 바닥 겹 수 (중심 0겹 ~ 반지름 겹 = 반지름 + 1). */
	public int ringCount() {
		return radius + 1;
	}

	/** 이름 (A, B, C ...). 현황 표시에 쓴다. /touhou zone rename으로 바꿀 수 있다. */
	public String name() {
		return name;
	}

	/** 소유 팀. 중립이면 null. */
	public ZoneTeam owner() {
		return owner;
	}

	/** 소유 팀 색으로 바뀐 바닥 겹 수 (0 ~ {@link #ringCount()}). 중립이면 0. */
	public int claimedRings() {
		return claimedRings;
	}

	/** 바닥이 모두 팀 색으로 바뀐 최대 점령 상태인지. */
	public boolean isFullyClaimed() {
		return owner != null && claimedRings >= ringCount();
	}

	/** 지금 점령을 시도하는 팀. 없으면 null. */
	public ZoneTeam capturingTeam() {
		return attempters.isEmpty() ? null : attemptTeam;
	}

	/** 점령 진행률 (0~1). 시도가 없으면 0. */
	public double captureProgress() {
		ZoneTeam team = capturingTeam();
		return team == null || attemptRequiredTicks <= 0.0 ? 0.0 : Math.min(1.0, progressTicks / attemptRequiredTicks);
	}

	/** 지금 시도 중인 점령에 필요한 시간 (틱, 1명 기준). 시도 시작 때 정해진 값. */
	public double attemptRequiredTicks() {
		return attemptRequiredTicks;
	}

	/** team이 지금 이 점령지를 점령하기 시작하면 필요한 시간 (틱, 1명 기준). 기본 점령 시간 + 남은 상대 겹당 시간. */
	public double requiredTicks(ZoneTeam team) {
		double seconds = baseSeconds;
		if (owner != null && owner != team) {
			seconds += ZoneConfig.CAPTURE_SECONDS_PER_ENEMY_RING * claimedRings;
		}
		return seconds * 20.0;
	}

	// ===================== 상태 변경 (Zones, ZoneCapture만 씀) =====================

	void setName(String name) {
		this.name = name;
	}

	void setOwner(ZoneTeam owner) {
		this.owner = owner;
	}

	void setClaimedRings(int claimedRings) {
		this.claimedRings = claimedRings;
	}

	/**
	 * team의 새 점령 시도를 시작한다: 게이지 0, 필요 시간과 줄어들 겹 수를 지금 남은 겹 수로 정한다.
	 * (지난 시도에서 이미 회색이 된 겹은 빠진 채로 계산된다.)
	 */
	void beginAttempt(ZoneTeam team) {
		attemptTeam = team;
		progressTicks = 0.0;
		attemptRequiredTicks = requiredTicks(team);
		attemptStartRings = owner != null && owner != team ? claimedRings : 0;
	}

	/**
	 * 지금 게이지에서 남아 있어야 하는 상대 팀 겹 수. 시작 때 겹 수 N을 시도 시간 전체에 고르게 나눠,
	 * 진행률이 k/N이 되는 순간 k번째 겹이 회색이 된다 (진행률 100%에 마지막 가운데 겹).
	 */
	int ringsLeftAtProgress() {
		if (attemptStartRings <= 0 || attemptRequiredTicks <= 0.0) {
			return claimedRings;
		}
		double progress = Math.min(1.0, progressTicks / attemptRequiredTicks);
		int removed = (int) Math.floor(progress * attemptStartRings + 1.0E-9);
		return Math.max(0, attemptStartRings - removed);
	}

	void clearRuntime() {
		attempters.clear();
		attemptTeam = null;
		progressTicks = 0.0;
		attemptRequiredTicks = 0.0;
		attemptStartRings = 0;
		ringProgress = 0.0;
	}

	// ===================== 모양 =====================

	/** 0 → A, 1 → B, ..., 25 → Z, 26 → AA, ... */
	public static String label(int index) {
		StringBuilder sb = new StringBuilder();
		int n = Math.max(0, index);
		do {
			sb.insert(0, (char) ('A' + n % 26));
			n = n / 26 - 1;
		} while (n >= 0);
		return sb.toString();
	}

	/** 중심에서 (dx, dz)만큼 떨어진 블록의 겹 번호 (원 밖이면 반지름보다 크다). */
	public static int ringOf(int dx, int dz) {
		return (int) Math.round(Math.sqrt(dx * dx + dz * dz));
	}

	/** 바닥 원 블록 전체. */
	public List<BlockPos> floorCells() {
		List<BlockPos> cells = new ArrayList<>();
		int r = radius;
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (ringOf(dx, dz) <= r) {
					cells.add(center.offset(dx, 0, dz));
				}
			}
		}
		return cells;
	}

	/** ring번째 겹의 바닥 블록. */
	public List<BlockPos> ringCells(int ring) {
		List<BlockPos> cells = new ArrayList<>();
		for (int dx = -ring; dx <= ring; dx++) {
			for (int dz = -ring; dz <= ring; dz++) {
				if (ringOf(dx, dz) == ring) {
					cells.add(center.offset(dx, 0, dz));
				}
			}
		}
		return cells;
	}

	/** 기둥 블록 (아래부터). */
	public List<BlockPos> pillarCells() {
		List<BlockPos> cells = new ArrayList<>();
		for (int i = 1; i <= ZoneConfig.PILLAR_HEIGHT; i++) {
			cells.add(center.above(i));
		}
		return cells;
	}

	/** 기둥 중심축 위의 점 (바닥 윗면 높이). */
	public Vec3 pillarBase() {
		return new Vec3(center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5);
	}

	/** 수평 거리 (기둥 중심축에서). */
	public double horizontalDistance(Vec3 pos) {
		double dx = pos.x - (center.getX() + 0.5);
		double dz = pos.z - (center.getZ() + 0.5);
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** 높이가 점령지 범위 안인지 (바닥 윗면 ~ 그 위 PRESENCE_HEIGHT). */
	public boolean inHeight(Vec3 feet) {
		double floorTop = center.getY() + 1.0;
		return feet.y >= floorTop - 0.5 && feet.y <= floorTop + ZoneConfig.PRESENCE_HEIGHT;
	}

	/** 발 위치가 바닥 원 안인지 (원 블록 위에 서 있음). */
	public boolean contains(Vec3 feet) {
		if (!inHeight(feet)) {
			return false;
		}
		int dx = (int) Math.floor(feet.x) - center.getX();
		int dz = (int) Math.floor(feet.z) - center.getZ();
		return ringOf(dx, dz) <= radius;
	}

	/** 기둥 중심축에서 옆면까지 (기둥 굵기 1블록의 절반). */
	private static final double PILLAR_HALF_WIDTH = 0.5;
	/** 플레이어 위치(몸 가운데)에서 몸 가장자리까지 (플레이어 폭 0.6의 절반). */
	private static final double PLAYER_HALF_WIDTH = 0.3;

	/** 기둥에서 점령 시도 가능 거리 안인지 (기둥 옆면에서 몸 가장자리까지 {@link ZoneConfig#CAPTURE_RANGE} 이내). */
	public boolean inCaptureRange(Vec3 feet) {
		return inHeight(feet)
				&& horizontalDistance(feet) <= ZoneConfig.CAPTURE_RANGE + PILLAR_HALF_WIDTH + PLAYER_HALF_WIDTH;
	}
}
