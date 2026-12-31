package com.touhoumod.item;

import com.touhoumod.character.CharacterDefinition;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.skill.Skill;
import com.touhoumod.skill.SkillContext;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.skill.SkillStats;
import com.touhoumod.skill.SkillTiming;
import com.touhoumod.skill.fx.UltimateFx;
import com.touhoumod.skill.fx.UltimateTitles;
import com.touhoumod.ultimate.ModComponents;
import com.touhoumod.ultimate.UltCharge;
import com.touhoumod.ultimate.UltimateConfig;
import com.touhoumod.ultimate.UltimateGauge;
import com.touhoumod.zone.ZoneCapture;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * 캐릭터 스킬 아이템. 좌클릭 평타 + 우클릭 스킬.
 * 평타 데미지는 등록 시 아이템 공격력 속성으로 들어가 바닐라 공격 판정을 그대로 쓴다 ({@link ModItems}).
 * 일반 스킬은 우클릭하면 바로 발동하거나 충전하고, 내부 쿨타임으로 다시 쓸 수 있는 간격을 정한다 ({@link SkillTiming}, 진행은 {@link SkillCasts}).
 * 궁극기 아이템({@link #isUltimate()})은 궁극기 게이지({@link UltimateGauge})가 다 차야 쓸 수 있다.
 */
public class SkillItem extends Item {
	/** 아이템 내구도 바의 최대 너비 (바닐라 13픽셀). */
	private static final int BAR_WIDTH = 13;
	/** 충전 스킬을 누르고 있을 수 있는 최대 시간 (틱). 사실상 무제한. */
	private static final int CHARGE_USE_DURATION = 72000;

	private final CharacterDefinition character;
	private final SkillStats stats;
	/** 일반 스킬의 발동 방식. 궁극기는 null. */
	private final SkillTiming timing;
	private final Skill skill;

	public SkillItem(Properties properties, CharacterDefinition character, SkillStats stats, SkillTiming timing,
			Skill skill) {
		super(properties);
		this.character = character;
		this.stats = stats;
		this.timing = timing;
		this.skill = skill;
	}

	public Skill skill() {
		return skill;
	}

	/** 일반 스킬의 사용 방식 (일반/충전, 내부 쿨타임). 궁극기는 null. */
	public SkillTiming timing() {
		return timing;
	}

	private boolean ultimate() {
		return timing == null;
	}

	/** 캐릭터가 준 아이템인지 (스킬 아이템, 왼손 고정 아이템): 버리거나 상자에 넣을 수 없고, 캐릭터를 바꾸면 사라진다. */
	public static boolean isSkillItem(ItemStack stack) {
		return stack.getItem() instanceof SkillItem || stack.getItem() instanceof FixedOffhandItem;
	}

	public CharacterDefinition character() {
		return character;
	}

	public SkillStats stats() {
		return stats;
	}

	/** 궁극기인지 (게이지 사용). */
	public boolean isUltimate() {
		return ultimate();
	}

	/** 평타 데미지 = 캐릭터 공격력 × 평타 배율 */
	public double basicAttackDamage() {
		return character.attack() * stats.attackMultiplier();
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (skill.isPassive()) {
			return InteractionResult.PASS;
		}
		if (!canUseSkill(player)) {
			return InteractionResult.FAIL;
		}
		if (!hasSkillResource(player, stack)) {
			if (player instanceof ServerPlayer serverPlayer) {
				UltCharge charge = UltimateGauge.state(serverPlayer, false);
				serverPlayer.sendOverlayMessage(Component.translatable("message.touhoumod.ultimate_not_ready",
						charge.value(), charge.max()));
			}
			return InteractionResult.FAIL;
		}
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			// 클라이언트: 실제 판정은 서버. 충전 / 유지형 스킬은 누르고 있는 동안 아이템 사용 상태를 유지해야 뗄 때 서버에 알려진다.
			if (timing != null && timing.isHeld()) {
				player.startUsingItem(hand);
				return InteractionResult.CONSUME;
			}
			return InteractionResult.SUCCESS;
		}

		SkillContext context = new SkillContext(serverPlayer, serverLevel, stack, character, stats, 1.0);
		if (ultimate()) {
			boolean followUp = skill.isFollowUpUse(serverPlayer); // 두 번째 누름 등: 이름을 다시 띄우지 않음
			if (!UltimateFx.call(() -> skill.use(context))) { // 궁극기 범위: 소리, 이펙트가 멀리까지 (UltimateFx)
				return InteractionResult.FAIL;
			}
			if (!followUp) {
				// 시전자 화면에 궁극기 이름 (컷신이 띄웠으면 생략). 새 궁극기도 아이템 이름만 정하면 자동으로 뜬다
				UltimateTitles.show(serverPlayer, skill.titleKey(serverPlayer, getDescriptionId()));
			}
			ZoneCapture.interrupt(serverPlayer); // 궁극기를 쓰면 점령 시도에서 빠진다
			Respawns.endProtection(serverPlayer); // 부활 무적 중에 궁극기를 쓰면 무적이 풀린다
			if (skill.consumesUltimateOnUse()) {
				UltimateGauge.consume(serverPlayer); // 쿨타임 0 모드면 줄지 않음
			}
			return InteractionResult.SUCCESS;
		}

		// 일반 스킬: 바로 발동(또는 충전 시작), 내부 쿨타임은 SkillCasts가 처리한다
		if (!SkillCasts.begin(serverPlayer, this, context)) {
			return InteractionResult.FAIL;
		}
		if (timing.isHeld()) {
			player.startUsingItem(hand);
			return InteractionResult.CONSUME;
		}
		return InteractionResult.SUCCESS;
	}

	// ---------- 충전 / 유지형 스킬: 누르고 있는 동안 아이템 사용 상태, 떼면 발동 / 끝 ----------

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return timing != null && timing.isHeld() ? CHARGE_USE_DURATION : 0;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.NONE;
	}

	@Override
	public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remainingTime) {
		if (entity instanceof ServerPlayer player) {
			SkillCasts.release(player, this);
		}
		return true;
	}

	/**
	 * 스킬을 쓸 수 있는 상태인지. 스킬 봉인(궁극기 시전, 방어 자세 등), 침묵, 충전 / 유지 중, 행동 불가, 부활 대기면 불가 (궁극기 포함).
	 * 카메라 모드 중에는 궁극기만, 속박 중에는 이동 스킬만 쓸 수 없다.
	 */
	protected boolean canUseSkill(Player player) {
		if (player.hasEffect(ModEffects.SKILL_LOCK) || player.hasEffect(ModEffects.SILENCED)
				|| player.hasEffect(ModEffects.LAUNCHED) || ModEffects.blocksActions(player)) { // 침묵, 띄워짐: 스킬, 궁극기 모두 불가
			return false;
		}
		if (player.hasEffect(ModEffects.SHIELD_WALL) && !ultimate()) {
			return false; // 방어태세 강화 중에는 해제(궁극기)만
		}
		if (player.hasEffect(ModEffects.CAMERA_MODE) && !ultimate()) {
			return false; // 카메라 모드 중에는 궁극기(촬영)만
		}
		return !(player.hasEffect(ModEffects.BOUND) && timing != null && timing.movementSkill()); // 속박 중 이동 스킬 불가
	}

	/**
	 * 스킬을 쓰는 데 필요한 자원이 있는지. 궁극기는 게이지가 가득 차 있어야 한다 (쿨타임 0 모드면 항상 가능).
	 * 서버는 실제 게이지를, 클라이언트는 아이템에 붙은 게이지 상태를 본다.
	 */
	protected boolean hasSkillResource(Player player, ItemStack stack) {
		if (!ultimate() || skill.usableWithoutGauge(player)) {
			return true;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			return UltimateGauge.state(serverPlayer, false).ready();
		}
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return charge != null && charge.ready();
	}

	// ---------- 궁극기 게이지 표시 (내구도 바 자리, 반짝임) ----------

	@Override
	public boolean isBarVisible(ItemStack stack) {
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return ultimate() && charge != null && charge.max() > 0 && !charge.full();
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return charge == null ? 0 : Math.round(BAR_WIDTH * charge.fraction());
	}

	@Override
	public int getBarColor(ItemStack stack) {
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return charge != null && charge.full() ? UltimateConfig.ITEM_BAR_READY_COLOR : UltimateConfig.ITEM_BAR_COLOR;
	}

	/** 게이지가 가득 차면 인챈트처럼 빛난다. */
	@Override
	public boolean isFoil(ItemStack stack) {
		UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
		return ultimate() && charge != null && charge.full();
	}

	/** 번들, 셜커 상자 등 아이템 보관 아이템에 넣을 수 없게 한다. */
	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}

	@Override
	@SuppressWarnings("deprecation") // 바닐라도 아직 쓰는 메서드라 정상 동작함
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> tooltip, TooltipFlag flag) {
		if (stats.canBasicAttack()) {
			tooltip.accept(Component.translatable("tooltip.touhoumod.basic_attack", format(basicAttackDamage()))
					.withStyle(ChatFormatting.GRAY));
		} else {
			tooltip.accept(Component.translatable("tooltip.touhoumod.basic_attack_none").withStyle(ChatFormatting.DARK_GRAY));
		}
		double skillDamage = stats.flatDamage() + character.attack() * stats.skillMultiplier();
		if (skillDamage > 0) {
			tooltip.accept(Component.translatable("tooltip.touhoumod.skill_damage", format(skillDamage))
					.withStyle(ChatFormatting.GRAY));
		}
		if (skill.isPassive()) {
			tooltip.accept(Component.translatable("tooltip.touhoumod.passive").withStyle(ChatFormatting.GREEN));
		}
		if (ultimate()) {
			UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
			int max = charge == null ? character.ultimateGauge() : charge.max();
			int value = charge == null ? 0 : charge.value();
			tooltip.accept(Component.translatable("tooltip.touhoumod.ultimate_gauge", value, max)
					.withStyle(charge != null && charge.full() ? ChatFormatting.GOLD : ChatFormatting.AQUA));
		}
	}

	static String format(double value) {
		return ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(value);
	}
}
