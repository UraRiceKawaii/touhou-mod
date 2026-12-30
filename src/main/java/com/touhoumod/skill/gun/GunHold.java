package com.touhoumod.skill.gun;

/**
 * 총을 손에 든 모습. 클라이언트가 총구 위치 계산({@code GunMuzzles})과 왼손 총 그리기에 쓴다.
 * 손에 든 그림의 회전, 크기는 아이템 모델 json(display)에 있다.
 *
 * @param muzzleX 손에 드는 그림(32x32)에서 총구 끝: 왼쪽에서 몇 픽셀
 * @param muzzleY 위에서 몇 픽셀
 * @param dual    양손에 한 자루씩 든 것처럼 보일지. 반대손 총은 겉모습만이고 (보조손 칸은 비어 있음)
 *                화염과 궤적이 두 총에서 번갈아 나온다
 */
public record GunHold(float muzzleX, float muzzleY, boolean dual) {
}
