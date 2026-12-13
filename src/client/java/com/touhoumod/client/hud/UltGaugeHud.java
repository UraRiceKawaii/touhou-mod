package com.touhoumod.client.hud;

import com.touhoumod.TouhouMod;
import com.touhoumod.client.render.HudCanvas;
import com.touhoumod.client.render.HudRender;
import com.touhoumod.item.SkillItem;
import com.touhoumod.ultimate.ModComponents;
import com.touhoumod.ultimate.UltCharge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 궁극기 게이지: 화면 오른쪽 아래, 핫바 바로 오른쪽에 바와 숫자(예: 45/100)를 그린다.
 * 게이지 값은 인벤토리의 궁극기 아이템에 붙은 {@link UltCharge}에서 읽는다 (서버가 매 틱 갱신).
 *
 * <ul>
 *   <li>차는 중: 바 테두리가 은은하게 숨 쉬듯 빛난다.</li>
 *   <li>가득 참: 처음에 바 전체가 하얗게 번쩍인 뒤, 빛줄기가 바를 계속 훑고 지나간다. (효과음은 서버가 보냄)</li>
 * </ul>
 */
public final class UltGaugeHud {
	/** 핫바 절반 너비 (바닐라 182 / 2). */
	private static final int HOTBAR_HALF_WIDTH = 91;
	/** 핫바 오른쪽 끝에서 떨어진 거리. */
	private static final int GAP = 8;
	private static final int BAR_WIDTH = 64;
	private static final int BAR_HEIGHT = 6;
	/** 화면 아래에서 바 아래쪽까지의 거리. */
	private static final int BOTTOM = 5;

	private static final int BACKGROUND = 0xA0000000;
	private static final int BORDER = 0xFF101010;
	private static final int FILL = 0xFF3FA9F5;
	private static final int FILL_TOP = 0xFF8FD8FF;
	private static final int READY_FILL = 0xFFFFC21A;
	private static final int READY_FILL_TOP = 0xFFFFEE8A;
	private static final int CHARGING_GLOW_RGB = 0x8FD8FF;
	private static final int READY_GLOW_RGB = 0xFFE066;
	private static final int TEXT = 0xFFFFFFFF;
	private static final int READY_TEXT = 0xFFFFE066;

	/** 차는 중 테두리가 한 번 숨 쉬는 틱 수. */
	private static final float CHARGING_PULSE_TICKS = 24f;
	/** 가득 찼을 때 처음 번쩍이는 틱 수. */
	private static final float READY_FLASH_TICKS = 16f;
	/** 가득 찬 동안 빛줄기가 한 번 훑는 틱 수 (쉬는 시간 포함). */
	private static final float SHINE_PERIOD_TICKS = 40f;
	private static final int SHINE_WIDTH = 10;

	private static boolean wasFull;
	private static long fullSinceTick;

	private UltGaugeHud() {
	}

	public static void register() {
		HudRender.register(TouhouMod.id("ult_gauge"), UltGaugeHud::draw);
	}

	private static UltCharge find(LocalPlayer player) {
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.getItem() instanceof SkillItem item && item.isUltimate()) {
				UltCharge charge = stack.get(ModComponents.ULT_CHARGE);
				if (charge != null) {
					return charge;
				}
			}
		}
		return null;
	}

	private static void draw(HudCanvas canvas) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || player.isSpectator()) {
			return;
		}
		UltCharge charge = find(player);
		if (charge == null || charge.max() <= 0) {
			wasFull = false;
			return;
		}
		float time = mc.level.getGameTime() + canvas.partialTick();
		boolean full = charge.full();
		if (full && !wasFull) {
			fullSinceTick = mc.level.getGameTime();
		}
		wasFull = full;

		int x0 = canvas.width() / 2 + HOTBAR_HALF_WIDTH + GAP;
		int x1 = x0 + BAR_WIDTH;
		int y1 = canvas.height() - BOTTOM;
		int y0 = y1 - BAR_HEIGHT;

		// 빛 (바깥 테두리 2겹)
		if (full) {
			float pulse = 0.6f + 0.4f * (float) Math.sin(time / 8f);
			glow(canvas, x0, y0, x1, y1, READY_GLOW_RGB, pulse);
		} else if (charge.charging()) {
			float pulse = 0.5f - 0.5f * (float) Math.cos(time / CHARGING_PULSE_TICKS * Math.PI * 2.0);
			glow(canvas, x0, y0, x1, y1, CHARGING_GLOW_RGB, 0.25f + 0.55f * pulse);
		}

		// 바
		canvas.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, BORDER);
		canvas.fill(x0, y0, x1, y1, BACKGROUND);
		int filled = Math.round(BAR_WIDTH * charge.fraction());
		if (filled > 0) {
			canvas.fill(x0, y0, x0 + filled, y1, full ? READY_FILL : FILL);
			canvas.fill(x0, y0, x0 + filled, y0 + 2, full ? READY_FILL_TOP : FILL_TOP);
		}

		if (full) {
			// 빛줄기가 왼쪽에서 오른쪽으로 훑고 지나감
			float phase = (time % SHINE_PERIOD_TICKS) / SHINE_PERIOD_TICKS * 1.6f; // 0~1.6 (뒤쪽 0.6은 쉬는 시간)
			int center = x0 + Math.round(phase * (BAR_WIDTH + SHINE_WIDTH * 2)) - SHINE_WIDTH;
			for (int x = Math.max(x0, center - SHINE_WIDTH); x < Math.min(x1, center + SHINE_WIDTH); x++) {
				float a = 1f - Math.abs(x - center) / (float) SHINE_WIDTH;
				canvas.fill(x, y0, x + 1, y1, argb(0xFFFFFF, 0.55f * a));
			}
			// 가득 찬 순간 바 전체가 하얗게 번쩍
			float sinceFull = time - fullSinceTick;
			if (sinceFull >= 0 && sinceFull < READY_FLASH_TICKS) {
				float a = 1f - sinceFull / READY_FLASH_TICKS;
				canvas.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, argb(0xFFFFFF, 0.85f * a));
			}
		}

		// 숫자 (바 위, 오른쪽 정렬)
		String label = charge.value() + "/" + charge.max();
		int textY = y0 - 2 - canvas.lineHeight();
		canvas.text(label, x1 - canvas.textWidth(label), textY, full ? READY_TEXT : TEXT);
	}

	/** 바 둘레 바깥으로 두 겹의 빛 테두리. */
	private static void glow(HudCanvas canvas, int x0, int y0, int x1, int y1, int rgb, float strength) {
		canvas.outline(x0 - 2, y0 - 2, x1 + 2, y1 + 2, argb(rgb, 0.9f * strength));
		canvas.outline(x0 - 3, y0 - 3, x1 + 3, y1 + 3, argb(rgb, 0.4f * strength));
	}

	private static int argb(int rgb, float alpha) {
		int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
		return (a << 24) | (rgb & 0xFFFFFF);
	}
}
