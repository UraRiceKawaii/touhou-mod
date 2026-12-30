package com.touhoumod.skill.gun;

import com.touhoumod.skill.fx.FxVisual;
import com.touhoumod.skill.fx.SoundFx;
import net.minecraft.resources.Identifier;

/**
 * 총 이펙트 (클라이언트가 그림, 모두에게 보임). 서버는 쏜 총알의 출발 위치와 방향만 보내고({@code GunShotPayload}),
 * 클라이언트가 총구 화염과 날아가는 궤적을 그리고 발사음을 낸다. 파티클을 쓰지 않아 연사해도 가볍다.
 *
 * @param id              설정 이름
 * @param casterAlpha     쏘는 사람 1인칭 화면에서의 궤적 불투명도 비율
 * @param tracerColor     궤적 머리 색 (0xRRGGBB). 꼬리로 갈수록 투명해진다
 * @param tracerWidth     궤적 굵기 (블록)
 * @param tracerLength    궤적 길이 (블록)
 * @param flashColor      총구 화염 색 (0xRRGGBB)
 * @param flashSize       총구 화염 크기 (블록)
 * @param fireSound       발사음 (클라이언트가 재생)
 * @param soundInterval   쏘는 사람 하나당 발사음 최소 간격 (틱). 연사가 빨라도 이보다 자주 나지 않는다
 * @param reloadSound     장전 시작 소리 (서버가 재생, 주변에 들림)
 * @param reloadDoneSound 장전 끝 소리 (서버가 재생)
 * @param extras          화려한 추가 이펙트 (없으면 {@link Extras#NONE})
 */
public record GunVisual(Identifier id, float casterAlpha, int tracerColor, double tracerWidth, double tracerLength,
		int flashColor, double flashSize, SoundFx fireSound, int soundInterval, SoundFx reloadSound,
		SoundFx reloadDoneSound, Extras extras) implements FxVisual {

	/** 추가 이펙트 없는 기본 총 이펙트. */
	public GunVisual(Identifier id, float casterAlpha, int tracerColor, double tracerWidth, double tracerLength,
			int flashColor, double flashSize, SoundFx fireSound, int soundInterval, SoundFx reloadSound,
			SoundFx reloadDoneSound) {
		this(id, casterAlpha, tracerColor, tracerWidth, tracerLength, flashColor, flashSize, fireSound, soundInterval,
				reloadSound, reloadDoneSound, Extras.NONE);
	}

	/**
	 * 화려한 추가 이펙트 (모두 0이면 없음).
	 *
	 * @param glowWidth   궤적 둘레 번지는 빛 굵기 (궤적 굵기 배율, 0 = 없음)
	 * @param glowColor   궤적 둘레 빛 색 (0xRRGGBB)
	 * @param flashTicks  총구 화염이 보이는 시간 (틱)
	 * @param rays        총구에서 별처럼 뻗는 빛줄기 수 (0 = 없음)
	 * @param rayLength   빛줄기 길이 (총구 화염 크기 배율)
	 * @param ringSize    총구에서 퍼지는 빛 고리 최대 지름 (블록, 0 = 없음)
	 * @param flameLength 총구 앞으로 뿜어지는 불꽃 길이 (블록, 0 = 없음)
	 * @param sparks      총구에서 앞으로 튀는 불티 수 (0 = 없음)
	 * @param sparkSpeed  불티가 날아가는 속도 (틱당 블록)
	 * @param sparkSpread 불티가 퍼지는 정도 (0 = 총알 방향으로만, 1 = 넓게)
	 * @param sparkColor  불티 색 (0xRRGGBB)
	 */
	public record Extras(double glowWidth, int glowColor, double flashTicks, int rays, double rayLength,
			double ringSize, double flameLength, int sparks, double sparkSpeed, double sparkSpread, int sparkColor) {
		public static final Extras NONE = new Extras(0.0, 0, 1.5, 0, 0.0, 0.0, 0.0, 0, 0.0, 0.0, 0);
	}
}
