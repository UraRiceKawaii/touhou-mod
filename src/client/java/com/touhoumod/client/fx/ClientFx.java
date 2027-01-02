package com.touhoumod.client.fx;

import com.touhoumod.client.breakthrough.BreakthroughClient;
import com.touhoumod.client.cutscene.CutsceneDirector;
import com.touhoumod.client.render.FxFrame;
import com.touhoumod.client.render.FxRender;
import com.touhoumod.network.BeamCastPayload;
import com.touhoumod.network.BladeCastPayload;
import com.touhoumod.network.BreakthroughMovePayload;
import com.touhoumod.network.BreakthroughPayload;
import com.touhoumod.network.BurstCastPayload;
import com.touhoumod.network.FocusMarkPayload;
import com.touhoumod.network.WingCastPayload;
import com.touhoumod.network.FxCancelPayload;
import com.touhoumod.network.PillarPayload;
import com.touhoumod.network.MemorialPayload;
import com.touhoumod.network.RiftBeamPayload;
import com.touhoumod.network.ShieldCutPayload;
import com.touhoumod.skill.tenshi.KeystonePillars;
import com.touhoumod.network.ShieldWallPayload;
import com.touhoumod.skill.fx.BeamVisual;
import com.touhoumod.skill.fx.BladeVisual;
import com.touhoumod.skill.fx.BurstVisual;
import com.touhoumod.skill.fx.DodgeVisual;
import com.touhoumod.skill.fx.FocusVisual;
import com.touhoumod.skill.fx.WingVisual;
import com.touhoumod.skill.fx.FxVisual;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 클라이언트 렌더링 이펙트 관리: 서버가 보낸 시전 패킷을 받아 이펙트를 만들고, 매 프레임 그리고, 끝나면 지운다.
 *
 * <p>새 큰 이펙트를 추가하려면:
 * <ol>
 *   <li>공통 코드에 모습 설정({@link FxVisual})과 시전 패킷을 만들고 {@code ModNetworking}에 등록</li>
 *   <li>여기서 패킷을 받아 {@link ClientEffect} 하위 클래스를 {@link #add}로 등록</li>
 *   <li>모양은 {@code client/fx/shape}의 공통 모양(빔, 마법진, 칼날)을 조합해서 그린다</li>
 * </ol>
 */
public final class ClientFx {
	/** 진행 중인 이펙트와 시작한 게임 시간(틱). 렌더 스레드에서만 접근한다. */
	private record Active(ClientEffect effect, ClientLevel level, long startTime) {
	}

	private static final List<Active> ACTIVE = new ArrayList<>();

	private ClientFx() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(BeamCastPayload.TYPE, (payload, context) -> {
			BeamVisual visual = FxVisual.get(payload.visual(), BeamVisual.class);
			if (visual != null) {
				add(new BeamEffect(payload, visual, isLocalPlayer(context.client(), payload.casterId())));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(BladeCastPayload.TYPE, (payload, context) -> {
			BladeVisual visual = FxVisual.get(payload.visual(), BladeVisual.class);
			if (visual != null) {
				add(new BladeEffect(payload, visual, isLocalPlayer(context.client(), payload.casterId())));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(BurstCastPayload.TYPE, (payload, context) -> {
			BurstVisual visual = FxVisual.get(payload.visual(), BurstVisual.class);
			if (visual != null) {
				add(new BurstEffect(payload, visual, isLocalPlayer(context.client(), payload.casterId())));
			}
			DodgeVisual dodge = FxVisual.get(payload.visual(), DodgeVisual.class);
			if (dodge != null) {
				add(new DodgeEffect(payload, dodge, isLocalPlayer(context.client(), payload.casterId())));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(WingCastPayload.TYPE, (payload, context) -> {
			WingVisual visual = FxVisual.get(payload.visual(), WingVisual.class);
			if (visual != null) {
				add(new WingEffect(payload, visual, isLocalPlayer(context.client(), payload.casterId())));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(FocusMarkPayload.TYPE, (payload, context) -> {
			FocusVisual visual = FxVisual.get(payload.visual(), FocusVisual.class);
			if (visual != null) {
				add(new FocusMarkEffect(payload, visual, isLocalPlayer(context.client(), payload.casterId())));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(ShieldWallPayload.TYPE, (payload, context) ->
				add(new ShieldWallEffect(payload, isLocalPlayer(context.client(), payload.ownerId()))));
		ClientPlayNetworking.registerGlobalReceiver(BreakthroughPayload.TYPE, (payload, context) -> {
			boolean mine = isLocalPlayer(context.client(), payload.casterId());
			if (mine) {
				BreakthroughClient.phase(context.client(), payload);
			}
			BreakthroughEffect running = breakthrough(payload.castId());
			if (running != null) {
				running.enter(payload);
			} else if (context.client().level != null) {
				add(new BreakthroughEffect(payload, context.client().level, mine));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(BreakthroughMovePayload.TYPE, (payload, context) -> {
			BreakthroughClient.correct(payload.castId(), payload.sequence(), payload.position());
			BreakthroughEffect running = breakthrough(payload.castId());
			if (running != null) {
				running.move(payload.position());
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(PillarPayload.TYPE, (payload, context) -> add(new PillarEffect(payload)));
		KeystonePillars.setClientSource(PillarEffect::standing);
		ClientPlayNetworking.registerGlobalReceiver(RiftBeamPayload.TYPE, (payload, context) ->
				add(new RiftBeamEffect(payload, isLocalPlayer(context.client(), payload.casterId()))));
		ClientPlayNetworking.registerGlobalReceiver(MemorialPayload.TYPE, (payload, context) ->
				add(new MemorialEffect(payload, isLocalPlayer(context.client(), payload.casterId()))));
		ClientPlayNetworking.registerGlobalReceiver(ShieldCutPayload.TYPE, (payload, context) -> {
			for (Active active : ACTIVE) {
				if (active.effect().castId() == payload.castId()) {
					active.effect().addCuts(payload.cuts());
				}
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(FxCancelPayload.TYPE,
				(payload, context) -> {
					ACTIVE.removeIf(active -> active.effect().castId() == payload.castId());
					CutsceneDirector.cancel(payload.castId());
					BreakthroughClient.cancel(payload.castId());
				});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ACTIVE::clear));
		FxRender.register(ClientFx::render);
	}

	/** 이펙트를 지금부터 시작한다. 렌더 스레드(패킷 처리 포함)에서 부를 것. */
	public static void add(ClientEffect effect) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level != null) {
			ACTIVE.add(new Active(effect, level, level.getGameTime()));
		}
	}

	/** 지금 보이는 이펙트 중 type인 것. */
	static <T extends ClientEffect> List<T> active(Class<T> type) {
		List<T> list = new ArrayList<>();
		for (Active active : ACTIVE) {
			if (type.isInstance(active.effect())) {
				list.add(type.cast(active.effect()));
			}
		}
		return list;
	}

	private static BreakthroughEffect breakthrough(int castId) {
		for (BreakthroughEffect effect : active(BreakthroughEffect.class)) {
			if (effect.castId() == castId) {
				return effect;
			}
		}
		return null;
	}

	private static boolean isLocalPlayer(Minecraft client, int entityId) {
		return client.player != null && client.player.getId() == entityId;
	}

	private static void render(FxFrame frame) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		ClientLevel level = Minecraft.getInstance().level;
		Iterator<Active> it = ACTIVE.iterator();
		while (it.hasNext()) {
			Active active = it.next();
			if (level == null || active.level() != level) {
				it.remove();
				continue;
			}
			double age = (level.getGameTime() - active.startTime()) + frame.partialTick();
			if (age >= active.effect().durationTicks()) {
				it.remove();
				continue;
			}
			active.effect().render(frame, age);
		}
	}
}
