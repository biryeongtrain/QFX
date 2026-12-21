---
name: qfx-server-visuals
description: Fabric 26.3 서버 모드에 QFX Engine을 연동하고 GPU 리그, 비, 충격파, Chroma 색광과 동적 그림자, 수면 반사, 거울·프리즘·그림자 퍼즐을 제작하고 검증한다. minigame-lib에서 이전하거나 DisplayHUD, RGB 지도, ShaderFX, 동적 FOV, 시네마틱, 한글 대화창, 폰트, 스킨, OGG 음향을 다룰 때 사용한다. Polymer AutoHost 합성 팩과 DisplayHud 충돌, RenderScale에서 사라지는 광원, 지형 누광과 프레임 급락을 진단할 때 사용한다.
---

# QFX 서버사이드 비주얼

1. 호스트의 Minecraft·Loader·Polymer와 실제 엔진 버전을 확인한다. 이 지침의 기준은 `kim.biryeong:qfx-engine:0.19.0+26.3`이다. 저장소 루트에 `qfx-engine/`이 있으면 그 소스와 README를 먼저 확인한다. 소비 프로젝트에서는 Gradle이 선택한 버전의 소스 JAR과 도구 ZIP을 사용한다.
2. 게임이 서버에서 소유할 상태, 연출을 볼 접속, 장면의 종료 조건을 먼저 정한다. 피해·이동·문 열림·보상은 서버에서 결정한다. 연출만 허가된 관객에게 보내고 팩 승인이나 효과 완료로 판정을 막지 않는다.
3. 아래에서 작업에 맞는 문서를 읽고 적용한다. 게임 규칙과 표시 대상은 소비 모드가 정한다. 0.19의 HUD·카메라·음악은 엔진에 포함된다. 별도 minigame-lib JAR을 설치하지 않는다.
4. 실행한 검증과 남은 한계를 구분한다. 서버 설정과 게임 규칙을 보존한다. 빌드나 테스트 요청만 받았다면 운영 서버 교체와 외부 게시는 하지 않는다.

| 작업 | 읽을 문서 |
|---|---|
| 공개 Maven, 장면별 키와 관객, 예약과 종료 | [연동과 장면 수명](references/integration.md) |
| HUD·지도·전환 효과, 카메라·대화·편집기, BGM과 사운드 재생 | [미디어 API와 정리 방법](references/media.md) |
| 공격, 이동광, 차광, 생명체 그림자, RenderScale | [Chroma](references/chroma.md) |
| 광선 분광·반사, 색 합성, 동적 장치, 그림자 채점 | [광학 판정](references/optics.md) |
| 리그·파동·재질·반사·인터페이스 제작 | [자산 제작](references/authoring.md) |
| 팩 충돌, 틱과 프레임 급증, 첫 진입 부하 | [검증 절차](references/verification.md) |

[팩 대조](scripts/check_pack.py)와 [프레임 집계](scripts/frame_stats.py)는 Python 3 표준 라이브러리로 로컬 파일만 읽는다. 검사 명령은 이 스킬 폴더를 기준으로 한다. 프로젝트에서 `qa/`를 사용하는 명령은 QFX 저장소 루트에서 실행한다.
