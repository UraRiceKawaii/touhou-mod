package com.touhoumod.client.fx;

import com.touhoumod.item.ModItems;
import com.touhoumod.item.SkillItem;
import com.touhoumod.skill.DefenseStanceSkill;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * 3인칭에서 방패(호시노 "아이언 호루스", 모미지 "익스펠리즈 가나안")를 든 팔: 앞으로 뻗은 채 고정해 방패 면이 앞을 향하게 한다.
 * 걸을 때 팔이 흔들리면 방패도 같이 흔들리므로 바닐라 팔 동작을 덮어쓴다. 방패의 크기와 각도는 아이템 모델의
 * {@code thirdperson_*} 값이고, {@link #ARM_ANGLE}에 맞춰져 있으므로 바꾸면 모델의 x 회전(= 90 - 팔 각도)도 바꿔야 한다.
 */
public final class HeldShieldPose {
	/** 팔을 앞으로 든 각도 (도, 0 = 내린 팔). */
	private static final float ARM_ANGLE = 50f;
	/** 방패로 칠 때 더 들어 올리는 각도와, 안쪽으로 휘두르는 각도 (도). */
	private static final float BASH_LIFT = 25f;
	private static final float BASH_SWEEP = 40f;

	private HeldShieldPose() {
	}

	private static boolean isShield(ItemStack stack) {
		return stack.is(ModItems.ironHorus())
				|| stack.getItem() instanceof SkillItem item && item.skill() instanceof DefenseStanceSkill;
	}

	public static void apply(HumanoidModel<?> model, AvatarRenderState state) {
		if (state.isVisuallySwimming || state.isFallFlying) {
			return;
		}
		if (isShield(state.rightHandItemStack)) {
			pose(model.rightArm, state, HumanoidArm.RIGHT);
		}
		if (isShield(state.leftHandItemStack)) {
			pose(model.leftArm, state, HumanoidArm.LEFT);
		}
	}

	private static void pose(ModelPart arm, AvatarRenderState state, HumanoidArm side) {
		float bash = 0f;
		if (state.currentSwing != null && state.currentSwing.hand().asArm(state.mainArm) == side) {
			bash = Mth.sin(state.swingAnimation * Mth.PI);
		}
		arm.xRot = -(ARM_ANGLE + BASH_LIFT * bash) * Mth.DEG_TO_RAD;
		arm.yRot = (side == HumanoidArm.RIGHT ? -1f : 1f) * BASH_SWEEP * bash * Mth.DEG_TO_RAD;
		arm.zRot = 0f;
	}
}
