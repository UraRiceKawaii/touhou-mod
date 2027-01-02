# TouhouMod

동방 프로젝트 캐릭터를 중심으로 여러 작품의 캐릭터가 나오는 마인크래프트 PvP 대전 모드. 비공식, 비상업 팬 모드다.

- **팀 점령전**: 블루 대 레드 3대3. 거점을 차지한다.
- **개인전**: 3~8명. 킬과 거점 점수로 겨룬다.
- **르무엔 레이싱**: 1명부터, 인원 제한 없음. 모두 르무엔이 되어 전용 맵을 3바퀴 달린다.

## 필요한 것

- 마인크래프트 26.3 (Java Edition), Fabric Loader 0.20.1 이상, Fabric API
- 개발할 때는 JDK 25

## 실행과 빌드

```
.\gradlew runClient    # 게임 실행
.\gradlew build        # build/libs 에 jar 생성 (-sources가 없는 파일이 배포용)
```

## 개발 안내

- [MOD_GUIDE.md](MOD_GUIDE.md): 구조, 규칙, 캐릭터 수치, 명령어, 새 캐릭터 추가 순서
- [CLAUDE.md](CLAUDE.md): 꼭 지켜야 하는 작업 규칙
- `main`에 직접 작업하지 않는다. 새 브랜치에서 작업하고 PR을 만든다.

## 라이선스

All Rights Reserved. 자세한 내용은 [LICENSE](LICENSE)를 본다.
