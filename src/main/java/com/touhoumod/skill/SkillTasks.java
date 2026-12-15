package com.touhoumod.skill;

import com.touhoumod.skill.fx.UltimateFx;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;

/**
 * 여러 틱에 걸쳐 진행되는 스킬 동작(시전 대기, 투사체 비행, 지속 이펙트 등)을 매 서버 틱마다 실행한다.
 * 새 스킬에서 시간이 걸리는 동작이 필요하면 {@link Task}를 구현해 {@link #add(Task)}로 등록하면 된다.
 */
public final class SkillTasks {
	/** 매 틱 호출되는 작업. */
	@FunctionalInterface
	public interface Task {
		/** @return 작업이 끝났으면 true (목록에서 제거된다) */
		boolean tick(MinecraftServer server);

		/** 서버 종료 등으로 작업이 도중에 취소될 때 호출된다 (소환한 엔티티 정리 등). */
		default void cancel() {
		}
	}

	/** 등록된 작업과, 등록될 때 궁극기 범위 안이었는지 (그렇다면 매 틱 궁극기 범위 안에서 실행, {@link UltimateFx}). */
	private record Entry(Task task, boolean ultimate) {
		boolean tick(MinecraftServer server) {
			return UltimateFx.call(ultimate, () -> task.tick(server));
		}

		void cancel() {
			UltimateFx.call(ultimate, () -> {
				task.cancel();
				return null;
			});
		}
	}

	private static final List<Entry> ACTIVE = new ArrayList<>();
	private static final List<Entry> PENDING = new ArrayList<>();

	private SkillTasks() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(SkillTasks::tick);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			ACTIVE.forEach(Entry::cancel);
			PENDING.forEach(Entry::cancel);
			ACTIVE.clear();
			PENDING.clear();
		});
	}

	/** 작업을 등록한다. 다음 서버 틱부터 실행된다. 궁극기 범위 안에서 등록하면 계속 궁극기 범위 안에서 실행된다. */
	public static void add(Task task) {
		PENDING.add(new Entry(task, UltimateFx.active()));
	}

	private static void tick(MinecraftServer server) {
		ACTIVE.addAll(PENDING);
		PENDING.clear();
		ACTIVE.removeIf(entry -> entry.tick(server));
	}
}
