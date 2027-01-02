package com.touhoumod.skill.hoshino;

import com.touhoumod.TouhouMod;
import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.character.CharacterManager;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.character.roster.Hoshino;
import com.touhoumod.effect.Dazes;
import com.touhoumod.effect.HiddenBodies;
import com.touhoumod.effect.ItemLocks;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.MotionGuard;
import com.touhoumod.item.FixedOffhandItem;
import com.touhoumod.item.ModItems;
import com.touhoumod.item.SkillItem;
import com.touhoumod.match.MatchEvents;
import com.touhoumod.network.SidearmFirePayload;
import com.touhoumod.respawn.DeathCleanup;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.zone.ZoneCapture;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 호시노의 방어모드 / 공격모드. 지금 모드는 서버가 기억하고, 매 틱 모드에 딸린 것을 맞춘다:
 * 왼손 아이템(방패 / 보조권총), 이동속도, 버프창 표시(효과), 궁극기 아이템의 이름과 그림.
 *
 * <ul>
 *   <li>캐릭터 선택, 게임 시작, 부활, 접속 때 항상 방어모드.</li>
 *   <li>캐릭터를 바꾸거나 해제하면 {@link #forget}이 방패, 조준, 효과를 모두 정리한다
 *       (왼손 아이템은 스킬 아이템과 같이, 이동속도는 캐릭터 스탯과 같이 사라진다).</li>
 *   <li>클라이언트는 본인의 모드를 효과({@link ModEffects#ATTACK_MODE})로 안다.</li>
 * </ul>
 */
public final class HoshinoModes {
	public enum Mode {
		DEFENSE, ATTACK
	}

	private static final Identifier CHARACTER = TouhouMod.id(Hoshino.ID);
	private static final Map<UUID, Mode> MODES = new HashMap<>();

	/** 지금 처리 중인 방패 타격의 대상과, 그 평타가 실제로 데미지를 줬는지. */
	private static LivingEntity bashTarget;
	private static boolean bashLanded;

	private HoshinoModes() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(HoshinoModes::tick);
		DeathCleanup.EVENT.register(entity -> {
			if (entity instanceof ServerPlayer player && isHoshino(player)) {
				set(player, Mode.DEFENSE);
			}
		});
		MatchEvents.STARTED.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (isHoshino(player)) {
					forget(player);
					Hoshino.EYE_OF_HORUS.reset(player);
					set(player, Mode.DEFENSE);
				}
			}
		});
		ServerPlayerEvents.LEAVE.register(HoshinoModes::forget);
		// 효과는 저장되므로, 쓰던 중에 나갔다 들어오면 지운다 (모드 표시는 다음 틱에 다시 걸린다)
		ServerPlayerEvents.JOIN.register(HoshinoModes::removeEffects);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> MODES.clear());
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity == bashTarget) {
				bashLanded = true;
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(SidearmFirePayload.TYPE,
				(payload, context) -> fireSidearm(context.player()));
	}

	// ===================== 모드 =====================

	/** 호시노를 고른 플레이어인지. 클라이언트에서는 본인에게만 쓸 수 있다. */
	public static boolean isHoshino(Player player) {
		CharacterDefinition character = PlayerCharacterData.get(player);
		return character != null && character.id().equals(CHARACTER);
	}

	public static Mode mode(ServerPlayer player) {
		return MODES.getOrDefault(player.getUUID(), Mode.DEFENSE);
	}

	/** 공격모드인지 (보조권총을 쥐고 있음). */
	public static boolean isAttacking(ServerPlayer player) {
		return isHoshino(player) && mode(player) == Mode.ATTACK;
	}

	/**
	 * 태세 변화: 모드를 바꾸고 스킬 1을 손에 든다. 공격모드가 되면 보조권총이 바로 가득 찬다.
	 * 스킬 2와 집중 돌파의 착륙이 같이 쓴다.
	 */
	public static void change(ServerPlayer player, Mode mode) {
		set(player, mode);
		int slot = Hoshino.EYE_OF_HORUS.hotbarSlot(player);
		if (slot >= 0) {
			ItemLocks.selectSlot(player, slot);
		}
	}

	private static void set(ServerPlayer player, Mode mode) {
		MODES.put(player.getUUID(), mode);
		Hoshino.SIDEARM.reset(player); // 공격모드가 될 때 바로 가득
		refresh(player);
	}

	/** 캐릭터 선택, 해제, 나감: 모드와 진행 중인 궁극기를 모두 정리한다. */
	public static void forget(ServerPlayer player) {
		ShieldWallSkill.cancel(player);
		BreakthroughSkill.cancel(player);
		MODES.remove(player.getUUID());
		removeEffects(player);
	}

	private static void removeEffects(ServerPlayer player) {
		player.removeEffect(ModEffects.DEFENSE_MODE);
		player.removeEffect(ModEffects.ATTACK_MODE);
		player.removeEffect(ModEffects.SUPER_ARMOR);
		player.removeEffect(ModEffects.SHIELD_WALL);
		player.removeEffect(ModEffects.BREAKTHROUGH);
		player.removeEffect(ModEffects.UNTARGETABLE);
		HiddenBodies.show(player);
	}

	private static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (isHoshino(player) && player.isAlive()) {
				refresh(player);
			} else if (player.hasEffect(ModEffects.DEFENSE_MODE) || player.hasEffect(ModEffects.ATTACK_MODE)) {
				removeEffects(player);
			}
		}
	}

	/** 모드에 딸린 것들이 지금 모드와 다르면 맞춘다. */
	private static void refresh(ServerPlayer player) {
		boolean attack = mode(player) == Mode.ATTACK;
		CharacterManager.setSpeedMultiplier(player, attack ? Hoshino.ATTACK_MODE_SPEED : Hoshino.DEFENSE_MODE_SPEED);

		var shown = attack ? ModEffects.ATTACK_MODE : ModEffects.DEFENSE_MODE;
		var other = attack ? ModEffects.DEFENSE_MODE : ModEffects.ATTACK_MODE;
		if (player.hasEffect(other)) {
			player.removeEffect(other);
		}
		if (!player.hasEffect(shown)) {
			ModEffects.applyUntilRemoved(player, shown); // 부활한 틱에는 걸리지 않으므로 다음 틱에 다시 건다
		}

		Inventory inventory = player.getInventory();
		Item held = attack ? ModItems.sidearm() : ModItems.ironHorus();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (slot != Inventory.SLOT_OFFHAND) {
				if (stack.getItem() instanceof FixedOffhandItem) {
					inventory.setItem(slot, ItemStack.EMPTY); // 크리에이티브 등으로 옮겨진 것
				} else if (stack.getItem() instanceof SkillItem item
						&& item.skill() instanceof StanceUltimateSkill) {
					dress(stack, attack);
				}
			}
		}
		ItemStack offhand = inventory.getItem(Inventory.SLOT_OFFHAND);
		if (!offhand.is(held)) {
			inventory.setItem(Inventory.SLOT_OFFHAND, new ItemStack(held));
			if (!offhand.isEmpty() && !(offhand.getItem() instanceof FixedOffhandItem)) {
				inventory.add(offhand); // 들고 있던 다른 아이템은 인벤토리로
			}
		}
	}

	/** 궁극기 아이템의 이름과 그림을 모드에 맞춘다. */
	private static void dress(ItemStack stack, boolean attack) {
		Component name = Component.translatable(ultimateTitle(attack));
		if (!name.equals(stack.get(DataComponents.ITEM_NAME))) {
			stack.set(DataComponents.ITEM_NAME, name);
			stack.set(DataComponents.ITEM_MODEL,
					TouhouMod.id(attack ? "hoshino_breakthrough" : "hoshino_ultimate"));
		}
	}

	static String ultimateTitle(boolean attack) {
		return attack ? "item.touhoumod.hoshino_breakthrough" : "item.touhoumod.hoshino_ultimate";
	}

	// ===================== 정면 데미지 감소 =====================

	/**
	 * 방어모드: 바라보는 쪽 180도 안에 있는 공격자의 데미지를 줄인다 (공격자가 없는 낙하, 용암 등은 그대로).
	 * {@code GuardDamageMixin}이 방어구 계산 전에 부른다.
	 */
	public static float reduceFrontDamage(LivingEntity target, DamageSource source, float amount) {
		Entity attacker = source.getEntity();
		if (attacker == null || attacker == target || !target.hasEffect(ModEffects.DEFENSE_MODE)) {
			return amount;
		}
		Vec3 facing = Vec3.directionFromRotation(0.0f, target.getYRot());
		Vec3 toward = attacker.position().subtract(target.position());
		return toward.x * facing.x + toward.z * facing.z >= 0.0
				? amount * (float) (1.0 - Hoshino.DEFENSE_MODE_REDUCTION) : amount;
	}

	// ===================== 좌클릭 =====================

	/** 스킬 1을 들고 있는지. */
	public static boolean holdsEye(Player player) {
		return player.getMainHandItem().getItem() instanceof SkillItem item && item.skill() == Hoshino.EYE_OF_HORUS;
	}

	/** 좌클릭이 평타 대신 보조권총인지 (공격모드에서 스킬 1을 듦). 클라이언트에서는 본인에게만 쓸 수 있다. */
	public static boolean usesSidearm(Player player) {
		return holdsEye(player) && player.hasEffect(ModEffects.ATTACK_MODE);
	}

	/** 평타를 휘두르는 손: 방어모드에서 스킬 1을 들었으면 방패를 든 왼손. 클라이언트에서는 본인에게만 쓸 수 있다. */
	public static InteractionHand swingHand(Player player, InteractionHand hand) {
		return holdsEye(player) && !usesSidearm(player) ? InteractionHand.OFF_HAND : hand;
	}

	/** 평타 하나를 실행한다. 방어모드의 스킬 1이면 방패 타격: 데미지가 들어갔을 때 짧게 기절시킨다. */
	public static void basicAttack(ServerPlayer attacker, Entity target, Runnable attack) {
		if (!(target instanceof LivingEntity living) || !holdsEye(attacker) || !isHoshino(attacker)
				|| mode(attacker) != Mode.DEFENSE) {
			attack.run();
			return;
		}
		bashTarget = living;
		bashLanded = false;
		try {
			attack.run();
		} finally {
			bashTarget = null;
		}
		if (bashLanded) {
			Hoshino.BASH_SOUND.play(attacker.level(), living.position());
			if (MotionGuard.canCrowdControl(living)) {
				Dazes.apply(living, Hoshino.BASH_DAZE_SECONDS);
			}
		}
	}

	private static void fireSidearm(ServerPlayer player) {
		if (!player.isAlive() || player.isSpectator() || !isAttacking(player) || !holdsEye(player)
				|| ModEffects.blocksAttack(player)) {
			return;
		}
		SkillContext context = new SkillContext(player, player.level(), player.getOffhandItem(),
				PlayerCharacterData.get(player), Hoshino.SIDEARM_STATS, 1.0);
		if (Hoshino.SIDEARM.fireOnce(context)) {
			ZoneCapture.interrupt(player); // 평타와 같이: 점령 시도에서 빠지고 부활 무적이 풀린다
			Respawns.endProtection(player);
		}
	}

	/** 이 캐릭터의 스킬 아이템 중 skill을 쓰는 것. */
	static SkillItem itemOf(ServerPlayer player, Class<?> skill) {
		CharacterDefinition character = PlayerCharacterData.get(player);
		List<SkillItem> items = character == null ? List.of() : character.skillItems();
		for (SkillItem item : items) {
			if (skill.isInstance(item.skill())) {
				return item;
			}
		}
		return null;
	}
}
