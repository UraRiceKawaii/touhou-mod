package com.touhoumod.client.tooltip;

import com.touhoumod.client.level.LevelClientState;
import com.touhoumod.item.SkillItem;
import com.touhoumod.skill.SkillDescription;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 스킬 아이템의 설명({@link SkillDescription})을 화면 크기에 맞게 줄바꿈해서 툴팁에 넣는다. */
public final class SkillTooltips {
	/** 보통 때의 폭 (GUI 픽셀). 화면이 낮아 다 들어가지 않으면 넓힌다. */
	private static final int WIDTH = 200;
	private static final int WIDTH_STEP = 20;
	/** 툴팁 테두리와 화면 끝 여백을 뺀, 글자가 쓸 수 있는 폭과 높이. */
	private static final int MARGIN_X = 16;
	private static final int MARGIN_Y = 16;
	private static final int LINE_HEIGHT = 10;

	private SkillTooltips() {
	}

	public static void register() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (stack.getItem() instanceof SkillItem item && !lines.isEmpty()) {
				replace(item, stack, lines);
			}
		});
	}

	private static void replace(SkillItem item, ItemStack stack, List<Component> lines) {
		Minecraft minecraft = Minecraft.getInstance();
		lines.set(0, stack.getHoverName().copy().withStyle(item.isUltimate() ? ChatFormatting.GOLD : ChatFormatting.AQUA));
		List<Component> body = SkillDescription.of(item, stack, minecraft.player, LevelClientState.level());
		// 크리에이티브 검색 목록은 다른 스레드에서 만든다: 글꼴을 쓰지 않고 그대로 넣는다
		lines.addAll(1, minecraft.isSameThread() ? fit(minecraft, body, lines.size()) : body);
	}

	/** 화면 밖으로 나가지 않는 가장 좁은 폭으로 줄바꿈한다. others = 이미 있는 줄 수. */
	private static List<Component> fit(Minecraft minecraft, List<Component> body, int others) {
		int widest = Math.max(WIDTH_STEP, minecraft.getWindow().getGuiScaledWidth() - MARGIN_X);
		int rows = (minecraft.getWindow().getGuiScaledHeight() - MARGIN_Y) / LINE_HEIGHT;
		int width = Math.min(WIDTH, widest);
		List<Component> wrapped = wrap(minecraft, body, width);
		while (wrapped.size() + others > rows && width < widest) {
			width = Math.min(width + WIDTH_STEP, widest);
			wrapped = wrap(minecraft, body, width);
		}
		return wrapped;
	}

	private static List<Component> wrap(Minecraft minecraft, List<Component> body, int width) {
		List<Component> wrapped = new ArrayList<>();
		for (Component line : body) {
			for (FormattedText part : minecraft.font.getSplitter().splitLines(line, width, Style.EMPTY)) {
				MutableComponent row = Component.empty();
				part.visit((style, text) -> {
					row.append(Component.literal(text).withStyle(style));
					return Optional.empty();
				}, Style.EMPTY);
				wrapped.add(row);
			}
		}
		return wrapped;
	}
}
