# touhoumod 작업 규칙

## 상태 효과(CC)와 강제 이동

- 이동이나 행동을 막는 상태 효과(CC)나 강제 이동을 새로 만들 때는, 반드시 공통 상태 효과 구조를 써서 죽을 때 자동으로 해제되게 할 것.
  - 상태 효과는 `ModEffects`에 등록하고 `ModEffects.apply` / `applyUntilRemoved`로 건다. 모드 효과(`touhoumod:*`)는 공통 사망 정리(`respawn/DeathCleanup`)에서 모두 지워지고, 죽었거나 방금 부활한 대상에게는 걸리지 않는다(`mixin/StatusEffectHooksMixin`).
  - CC를 거는 함수(`Stuns`, `Binds`, `Dazes`처럼)는 시작할 때 `MotionGuard.canCrowdControl(target)`을 확인한다(죽음, 방금 부활, CC 면역 검사).
  - 위치를 고정하거나 강제로 옮기는 코드는 시작할 때 `MotionGuard.life(entity)`를 기억해 두고, 옮기기 전마다 `MotionGuard.stillSameLife(entity, life)`가 false면 옮기지 말고 버린다. 들고 있는 목록은 `DeathCleanup.EVENT`에 정리 동작을 등록해 죽을 때(부활 텔레포트 전에) 바로 비운다.
  - 자세한 규칙: `effect/MotionGuard.java`.
- 새 CC를 만들면, 그 CC에 걸린 채 죽었을 때 부활 포인트로 정상 이동하는지 꼭 확인할 것.
  - `command/CcTestCommand`의 `Case`에 한 줄 추가하고, 게임에서 `/touhou cctest <CC>` 또는 `/touhou cctest all`로 확인한다(팀에 들어가 있어야 함).
  - 끌어당기기처럼 다른 플레이어가 필요한 강제 이동은 실제로 걸린 채 죽어서 확인한다.

## 궁극기

- 새 궁극기를 만들면, 사용할 때 시전자 화면에 궁극기 이름이 뜨는지 꼭 확인할 것.
  - 이름 표시는 공통 기능이다(`skill/fx/UltimateTitles`, 클라이언트 `cutscene/UltimateTitleHud`). `SkillItem`이 궁극기를 쓸 때마다 자동으로 띄우므로 궁극기 아이템 이름(`item.touhoumod.<id>` 번역)만 정하면 된다.
  - 컷신이 있으면 컷신이 이름을 띄우고(`Cutscenes.play`), 컷신이 없거나 `/touhou settings cutscene off`이면 공통 표시가 띄운다.
  - 두 번 눌러 쓰는 궁극기는 `Skill.isFollowUpUse`로 두 번째 누름을 알려 줘야 이름이 처음 누를 때만 뜬다.
