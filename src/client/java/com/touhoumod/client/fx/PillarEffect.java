package com.touhoumod.client.fx;

import com.touhoumod.client.fx.shape.KeystoneShape;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxLayer;
import com.touhoumod.network.PillarPayload;
import com.touhoumod.skill.tenshi.KeystonePillars;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 땅에서 솟은 돌기둥 (텐시 "요석"). 서 있는 동안 내 움직임도 막는다 ({@link KeystonePillars}). 시간이 지나면 땅속으로 가라앉는다
 * (가라앉는 동안은 막지 않음).
 */
final class PillarEffect extends ClientEffect {
	private static final double RISE_TICKS = 1.5;
	private static final int SINK_TICKS = 4;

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
		return ticks + SINK_TICKS;
	}

	@Override
	public void render(FxFrame frame, double age) {
		double rise = age < ticks ? Math.min(1.0, (age + 0.5) / RISE_TICKS) : 1.0 - (age - ticks) / SINK_TICKS;
		float light = 0.3f + 0.7f * level.getMaxLocalRawBrightness(BlockPos.containing(base.add(0.0, height + 0.5, 0.0))) / 15f;
		frame.draw(FxLayer.SOLID, canvas -> KeystoneShape.draw(canvas, base.subtract(frame.camera()), diameter, height,
				rise, light));
	}
}
