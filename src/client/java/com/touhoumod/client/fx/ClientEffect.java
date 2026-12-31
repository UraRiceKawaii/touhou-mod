package com.touhoumod.client.fx;

import com.touhoumod.client.cutscene.CameraControl;
import com.touhoumod.client.render.FxFrame;

import com.touhoumod.skill.shield.ShieldCut;

import java.util.ArrayList;
import java.util.List;

/**
 * 클라이언트에서 진행 중인 렌더링 이펙트 하나 (서버가 보낸 시전 패킷 하나에 해당).
 * 새 큰 이펙트는 이 클래스를 상속하고 {@link ClientFx}에서 패킷을 받아 등록하면 된다.
 */
public abstract class ClientEffect {
	private final int castId;
	private final boolean viewedByCaster;
	private final List<ShieldCut> cuts = new ArrayList<>();

	protected ClientEffect(int castId, boolean viewedByCaster) {
		this.castId = castId;
		this.viewedByCaster = viewedByCaster;
	}

	/** 이 이펙트를 가린 방패들 (월드 좌표, 서버가 알려 준다). 레이저, 검기처럼 일부가 막힐 수 있는 이펙트가 그릴 때 쓴다. */
	protected List<ShieldCut> cuts() {
		return cuts;
	}

	/** 가린 방패가 움직였으면 가려진 자리도 따라 옮긴다. 방패가 사라지면 마지막 자리에 남는다. */
	protected void followShields(float partialTick) {
		cuts.replaceAll(cut -> ShieldWallEffect.follow(cut, partialTick));
	}

	void addCuts(List<ShieldCut> added) {
		cuts.addAll(added);
	}

	public int castId() {
		return castId;
	}

	/**
	 * 이 화면의 플레이어가 시전자인지. 시전자 화면에서는 시야를 가리지 않게 반투명하게 그린다.
	 * 단 궁극기 카메라 연출, 점령 시점처럼 카메라가 몸 밖에 있을 때는 시야를 가리지 않으므로 다른 플레이어처럼 선명하게 그린다.
	 */
	protected boolean viewedByCaster() {
		return viewedByCaster && !CameraControl.isDetached();
	}

	/** 이펙트가 보이는 전체 시간 (틱). 이 시간이 지나면 지워진다. */
	public abstract int durationTicks();

	/**
	 * 한 프레임을 그린다.
	 *
	 * @param age 시작 뒤 지난 시간 (틱, 프레임 사이 보간된 소수)
	 */
	public abstract void render(FxFrame frame, double age);
}
