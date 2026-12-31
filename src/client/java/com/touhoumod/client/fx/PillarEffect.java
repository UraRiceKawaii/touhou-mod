package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.KeystoneShape;
import com.touhoumod.client.fx.shape.RubbleShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.PillarPayload;
import com.touhoumod.skill.tenshi.KeystonePillars;
import com.touhoumod.util.Ticks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 땅에서 솟은 돌기둥 (텐시 "요석"). 땅이 갈라지고 돌조각이 튀며 솟고, 시간이 지나면 금이 번져 무너져 내린다 ({@link RubbleShape},
 * {@link KeystoneShape#collapse}). 막는 것은 솟는 순간부터 무너지기 전까지다 ({@link KeystonePillars}).
 */
final class PillarEffect extends ClientEffect {
	private static final double RISE_TICKS = 4.0;
	private static final int BREAK_TICKS = 22;
	/** 무너지기 전에 금이 번지는 시간 (틱). */
	private static final double CRACK_TICKS = 11.0;
	/** 무너지기 직전에 떠는 시간 (틱)과 폭 (블록). */
	private static final double TREMBLE_TICKS = 5.0;
	private static final double TREMBLE = 0.025;

	private final Vec3 base;
	private final double diameter;
	private final double height;
	private final int ticks;
	private final KeystonePillars.Pillar pillar;
	private final ClientLevel level = Minecraft.getInstance().level;
	private final long start = level.getGameTime();

	PillarEffect(PillarPayload payload) {
		super(payload.castId(), false);
		this.base = payload.base();
		this.diameter = payload.diameter();
		this.height = payload.height();
		this.ticks = payload.ticks();
		this.pillar = KeystonePillars.Pillar.at(base, diameter, height);
	}

	/** 지금 level에서 막고 있는 기둥들. */
	static List<KeystonePillars.Pillar> standing(Level level) {
		List<KeystonePillars.Pillar> pillars = new ArrayList<>();
		for (PillarEffect effect : ClientFx.active(PillarEffect.class)) {
			if (effect.level == level && level.getGameTime() - effect.start < effect.ticks) {
				pillars.add(effect.pillar);
			}
		}
		return pillars;
	}

	@Override
	public int durationTicks() {
		return ticks + BREAK_TICKS;
	}

	@Override
	public void render(FxFrame frame, double age) {

		float light = 0.3f + 0.7f * level.getMaxLocalRawBrightness(BlockPos.containing(base.add(0.0, height + 0.5, 0.0))) / 15f;
		Vec3 at = base.subtract(frame.camera());
		double seconds = age / Ticks.PER_SECOND;
		double broken = age - ticks;
		double left = Math.clamp(1.0 - broken / BREAK_TICKS, 0.0, 1.0);
		frame.draw(FxLayer.OPAQUE, canvas -> {
			RubbleShape.rocks(canvas, at, diameter / 2.0, seconds, Math.min(1.0, left / 0.4), light, castId());
			if (broken >= 0.0) {
				KeystoneShape.collapse(canvas, at, diameter, height, broken / Ticks.PER_SECOND, left, light, castId());
				return;
			}
			double k = Math.min(1.0, (age + 0.4) / RISE_TICKS);
			double shake = TREMBLE * Math.clamp((broken + TREMBLE_TICKS) / TREMBLE_TICKS, 0.0, 1.0);
			KeystoneShape.draw(canvas, at.add(Math.sin(age * 5.3) * shake, 0.0, Math.cos(age * 6.7) * shake), diameter, height,
					1.0 - Math.pow(1.0 - k, 3.0), Math.clamp((broken + CRACK_TICKS) / CRACK_TICKS, 0.0, 1.0), light, castId());
		});
		frame.draw(FxLayer.GLOW, canvas -> RubbleShape.glow(canvas, at, diameter / 2.0, seconds, left, castId()));
	}
}
