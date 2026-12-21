# QFX Engine 0.18.2 · Fabric 26.3

[공용 엔진](ENGINE.md)은 GPU 리그 애니메이션, Chroma 조명과 그림자, 수면 반사, 광선 반사와 프리즘 분광을 지원한다. [광학 퍼즐 예제](examples/engine/src/main/java/example/OpticalPuzzle.java)에서 광선 판정과 장면 연동을 확인할 수 있다.

## 전투실 예제 0.16.0 · 잔광의 장례

Minecraft Java 26.3 Fabric 전용 서버에서 장면별 연출을 예약하고 시청자별로 전달하는 서버 모드와 전투실 예제다. Java 25, Loader 0.20.1, Fabric API 0.164.0+26.3, 팩 97.1로 구성했다. 클라이언트에 QFX 모드를 설치하지 않는다. High·Show는 서버에서 제공하는 QFX 전용 팩의 코어 셰이더를 사용한다.

## 0.16.0 Chroma 조명

[0.16.0 인게임 검증](CHROMA-QA.md) · [Chroma 26.3 원본](https://github.com/JagerMeistars/Chroma/releases/tag/26.3) · [라이선스](licenses/chroma-MIT.txt)

베스퍼의 타격, 전진하는 파동, 파티원의 공격과 기술은 장면의 광원을 함께 사용한다. 전투 판정과 착지점은 `Requiem`이 결정한다. 실제 물에서는 카메라와 수면 법선에 맞춰 빛을 반사한다. 베스퍼는 원래의 석재 위에 얕은 물과 젖은 표면을 셰이더로 표현한다. 호스트가 선택한 Polymer AutoHost 공급자를 유지한다. 원본 Chroma 팩을 중복 적용하지 않는다.

## 공용 라이브러리

[QFX Engine 연동과 제작 도구](ENGINE.md) · [0.16.0 공개 Maven](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.16.0%2B26.3/qfx-engine-0.16.0%2B26.3.pom) · [독립 소비 모드](examples/engine/src/main/java/example/RainScene.java) · [0.15.0 게시 결과와 실측](ENGINE-QA.md)

이 소스의 엔진 좌표는 `kim.biryeong:qfx-engine:0.18.2+26.3`이다. 월광 등 다른 모드에서 사용하려면 QFX 루트에서 `./gradlew :qfx-engine:publishAllPublicationsToStagingRepository`를 실행한다. 로컬 Maven 저장소는 `qfx-engine/build/staging-repo`에 생성된다. 위 공개 Maven 링크는 0.16.0 버전이다.

`:qfx-engine`은 명령과 차원 없이 동작한다. 루트 모드는 이 엔진을 내장하고 메리디언과 베스퍼를 추가한다. `./gradlew test build openTest`로 두 형태를 함께 빌드한다. `./gradlew :qfx-engine:build`는 엔진과 도구만 빌드한다.

## Polymer AutoHost

[설치·외부 호스팅](POLYMER.md) · [external 설정 예시](examples/auto-host.external.json)

`./gradlew test build openTest`로 배포본을 만든다. QFX는 Polymer에 모델, UI, 셰이더와 음원을 등록한다. 배포본은 기존 AutoHost 설정을 보존하며 별도 QFX 팩 서버를 열지 않는다.

## 0.13.0 직업 선택

운영자는 `/vesper roles`로 접속자 전체에게, `/vesper roles <닉네임>`으로 한 사람에게 선택창을 연다. 플레이어는 `/vesper`로 직접 열 수도 있다. 칼날의 검, 수문의 방패, 성가의 음차를 눌러 선택한다. 공개 모집 중에는 다시 열어 직업을 바꿀 수 있다. [설치와 조작](OPEN-TEST.md) · [실제 화면 검증](ROLES-QA.md)

## 0.12.0 레이드 전투창

하단의 전용 패널에 생명력, 기력, 연격, 직업 문장, 무기명, 공격·회피·기술·성수 단축키와 구조 정보를 통합했다. 서버 판정으로 숫자와 아이콘을 갱신한다. 원정 중에만 기본 하트와 음식, 방어도, 경험치·위치 표시줄과 9칸 단축바를 덮는다. 전투 중 팩 교체와 클라이언트 모드 설치가 필요 없다. [화면과 성능 검증](HUD-QA.md)

## 0.11.0 베스퍼 전용 UI

황동 문장, 명조 타이틀 8종, 전투 예고와 보스의 체력·방벽, 직업별 상태창, 대기·재참가 버튼이 한 팩에 들어 있다. 아트와 글자 폭을 `tools/lettering.py`에서 만들고 `VesperUi.java`에서 서버 판정에 맞춰 배치한다. 팩 적용 전 참가 안내에는 기본 글꼴이 남는다. [UI 검증 기록](UI-QA.md) · [글꼴 출처](tools/fonts/README.md)

## 0.10.0 공개 원정

[오픈 테스트 운영 안내](OPEN-TEST.md) · [레이드 공략](VESPER.md) · [테스트 기록](OPEN-QA.md)

별도 테스트 서버에서 `-Dqfx.openTest=true`를 켠 뒤 플레이어가 `/vesper`로 직업을 선택한다. 2~30명이 직업을 선택한 뒤 운영자가 `/vesper start`로 즉시 출발시킨다. 대기 인원은 다음 회차에 합류한다. `-Dqfx.publicOnly=true`를 사용하면 공개 원정만 허용한다. 공개 원정은 별도 토벌 횟수를 사용한다.

세 악장의 새 전투곡 **네 개의 서약**과 두 종류의 결과 음악, 1인칭 무기, 동료의 타격 궤적과 보호량, 구조 방향과 재참가 버튼을 추가했다. 일반 빌드는 저장된 Ogg를 포함한다. 악보 및 음원의 재생성은 [제작 방법](OPEN-TEST.md#음악-제작)에 정리했다.

## 0.9.2 검은 해의 종지기

베스퍼가 어깨를 낮추고 지면을 밀어 전력으로 달린다. 발을 모으는 동작 없이 다음 구간으로 이어지며 종추를 뒤로 끈 자세에서 곧바로 공격을 준비한다. [질주 검증](SPRINT-QA.md)에 동작 설계, 레퍼런스와 실제 전투 기록을 정리했다.

근접 시야는 별도의 반투명 표면으로 부드럽게 전환한다. 서버가 같은 전장 모델을 공유하고, 한 틱에 다섯 명까지 입장시킨다. 공허 전투실의 지형 전송과 시뮬레이션 중심을 고정한다. 전원의 이동이 끝나면 동시에 전투를 시작한다.

베스퍼가 표적을 바꿔가며 전장 안을 달린다. 종침의 돌진, 낙종의 도약, 삼연참의 세 발걸음은 서버가 경로를 확정하며 클라이언트 셰이더가 프레임 사이의 자세와 그림자를 계산한다.

[레이드 가이드](VESPER.md)에서 역할별 조작과 공략, 팩 설정과 미술 출처를 확인한다. [0.9 전투 검증](VESPER-QA.md)에 실서버와 클라이언트 기록을 분리해 정리했다.
- `/vesper join blade` → 파티장 `/vesper start`로 출정한다. 정식 원정은 20~30명이 필요하다.
- 전용 차원은 `qfx:vesper`다. 앱에 별도 클라이언트 모드를 넣지 않는다. 서버를 시작하면 Polymer가 통합 팩을 생성한다.

## 0.6 블록 텍스처 반사와 동시 투영

|사용 위치|명령|효과|
|---|---|---|
|전투실| `/qfx enter` → `/qfx ensemble 16` |1~16명을 선택한다. 숫자를 생략하면 1명과 4명 사이에서 전환한다. 전투 판정은 중앙 캐릭터에 있다.|
|일반 월드| `/qfx probe live 24` |수면 바로 위에서 실행한다. 수면 주변의 48×48×24칸을 읽고 이후 바뀐 구역만 갱신한다.|
|일반 월드| `/qfx cast` |현재 위치에 첫 문지기를 배치한다. 수면이 켜져 있으면 유지한다.|
|일반 월드| `/qfx cast add` 또는 `/qfx cast add helix reach` |위치를 옮겨 새 캐릭터를 추가한다. 시청자당 최대 16개다.|
|일반 월드| `/qfx cast reverse`, `/qfx cast toggle` |배치한 캐릭터의 조명 방향 또는 그림자 표시를 전환한다.|
|일반 월드| `/qfx cast off`, `/qfx probe off` |각각 캐릭터와 반사를 독립적으로 해제한다.|

수면에 보이는 원본이 화면에 있으면 현재 색 버퍼를 이용하고, 화면 밖 또는 카메라에서 가려진 면은 서버가 전달한 블록 상태와 면별 좌표로 클라이언트의 16×16 스프라이트를 읽는다. 투명한 부분은 광선을 계속 추적한다. 면 조명과 수면의 파동, 색은 합성한다. 기본 팩을 적용한 후 지형 변경, 캐릭터 추가와 조명 전환에 팩 리로드가 없다. 일반 월드의 지형 데이터는 지정한 시청자에게 전달되므로 공개해도 되는 구역에 사용한다.

0.6은 기존 0.5 팩과 전달 형식이 다르다. 0.14.0부터는 서버 JAR의 자산을 Polymer로 통합한다. QFX는 클라이언트의 FPS 설정을 변경하지 않는다.

### 최초 진입 준비

Polymer AutoHost가 접속 과정에서 팩을 전송한다. QFX는 플레이어의 수락·적용 여부를 확인하지 않는다. `/qfx pack`과 `fx.requestPack(player)`는 현재 AutoHost 팩을 수동으로 재요청한다.

서버 입장 시 실시간 반사·High와 베스퍼의 갑주 두 재질, 일반 투영·Show와 후처리, 배경과 이펙트를 나누어 준비한다. 화면에는 원래 색을 유지한다. 클라이언트 월드 로드 신호 뒤 28틱이 지나면 준비용 객체와 체인을 해제한다. 신호가 오지 않은 경우에도 시작 128틱을 넘기면 작업을 종료한다. 도중에 실제 장면을 요청하면 즉시 그 장면이 우선한다. `-Dqfx.prime=false`로 자동 준비를 끌 수 있다. 서버의 응답 시점은 GPU 준비 완료 여부를 보증하지 않는다.

0.6 시연실은 서버가 시작될 때 새 전용 차원 `qfx:meridian`에 준비한다. 건축물을 담는 64칸 높이를 사용한다. 기존 `qfx:quay` 차원은 그대로 보존하고, 그곳에서 `/qfx leave`로 나올 수 있다.

## 실행 전 확인

[제작 안내](AUTHORING.md)에서 예제와 적용 범위를, [실기 기록](QA.md)에서 성능과 한계를 확인할 수 있다.

- 전투실에서 `/qfx banks`로 경사면과 벽을 세우고 `/qfx shadow`, `/qfx sun`으로 조명 변화를 확인한다. `/qfx rig solstice flare`는 모프 타깃과 재질 맵을, `/qfx rig helix reach`는 Blockbench 메시·베지어·IK를 사용한다. `/qfx warden`으로 기본 전투에 복귀한다.
- 일반 월드에서 기본 팩을 한 번 적용하고 물 위에서 `/qfx probe live 24`로 실시간 반사를 활성화한다. 물에 비치는 지형을 바꿔도 새 팩을 전송하지 않는다. `/qfx probe off`로 종료한다. `/qfx cast`는 플레이어 위치에 문지기를 두고 주변 블록에 움직이는 그림자를 투영한다. `/qfx cast off`로 종료한다.
- 로컬 QA는 시간 분산 자동 저장이 켜져 있다. 운영에서는 `-Dqfx.spreadSaves=true`를 명시한 경우에만 사용한다. QFX와 관계없는 플레이어까지 포함해 서버 전체의 정기 플레이어 저장 시점을 바꾸므로 저장 계열 모드와 함께 쓸 때에는 격리 환경에서 확인한다.
- 시간 분산 시 자동 저장 직전 최대 60틱 동안 매 틱 기존 플레이어 최대 두 명을 같은 서버 스레드에서 저장한다. 한 건이 5ms 이상 걸리면 해당 틱에서 멈춘다. 마지막 시점에는 아직 기록하지 못한 플레이어와 월드 데이터를 저장한다. 수동·종료·접속 해제 저장은 그대로다. 저장 시점이 최대 3초 앞당겨질 수 있다.

## 실행

1. 개발은 `./gradlew runServer`로 실행한다. 공개 설정 재현은 `-PqfxOpenFixture`를 추가한다. 두 경로 모두 Polymer AutoHost를 사용한다.
2. 별도 서버에 `build/distributions/QFX-0.16.0-OpenTest.zip`의 모드와 Fabric API를 설치하고 [안내](POLYMER.md)에 따라 외부 호스트를 연결한다.
3. 게임 마스터 권한으로 `/qfx enter`를 실행하면 qfx:meridian 전용 차원에 입장한다. 팩 유무와 무관하게 선택한 그래픽 등급을 사용한다. 팩 없이 모델과 UI는 정상적으로 보이지 않을 수 있다. 등급과 화면 효과는 개인별로 독립적이다.
4. `/qfx leave`로 장면을 끝내고 입장 전 위치로 돌아간다. 시연실 지형은 전용 차원에만 생성하고 다음 입장 때 재사용한다.

|명령|기능|
|---|---|
|`/qfx high`, `/qfx show`|고급 전투 연출, 시네마틱 연출|
|`/qfx safe`, `/qfx vanilla`|두 단계 모두 기본 월드 대역과 기본 효과를 쓴다. 서버 팩 자체를 제거하지는 않는다.|
|`/qfx front`, `/qfx wide`, `/qfx close`, `/qfx side`|실제 플레이어 위치와 방향을 변경해 장면을 살펴본다.|
|`/qfx still 65`, `/qfx still 69`, `/qfx play`|0~119틱에서 공격 포즈 정지 또는 6초 루프 복귀. 빗줄기와 수면의 시간은 계속 흐른다.|
|`/qfx duel`, `/qfx guard`|피격·방어·회피 훈련 전환. 68틱에 거리·방향·높이를 검사한다. 직전 5틱 안에 새로 웅크리거나 방어 명령을 입력하면 막을 수 있다. 점수만 기록하며 체력 피해를 주지 않는다.|
|`/qfx quiet`, `/qfx miss`|장식 억제, 빗나감 시나리오 토글|
|`/qfx sample`|공용 API로 별도 위치에 접촉 효과를 낸다.|
|`/qfx pack`, `/qfx status`|팩 요청, 서버 로그에 리소스 수 확인|

## 게임 모드에서 호출

서버 스레드에서 온라인 플레이어를 명시적으로 선택한다. 이 예시는 이미 명중을 확정한 게임 이벤트에서 호출한다. 같은 장면에서 중복 ID는 한 번만 재생된다. 장면이 끝나면 핸들을 닫는다.

```java
var fx = Qfx.effects();
var recipient = fx.viewer(player, VisualApi.Role.TARGET);
var key = new VisualApi.Key(instanceId, generation,
    player.level().dimension().identifier().toString());
var origin = new VisualApi.Point(x, y, z);
Tracks scene = fx.open(key, origin);
long start = player.level().getServer().overworld().getGameTime();
scene.emit(new VisualApi.Cue(eventId, "qfx:stone_impact", start, 24,
    origin, origin, new VisualApi.Point(0, 1, 0), 263, List.of(recipient)));
// 권한 철회 시
scene.detach(recipient.id(), recipient.connectionEpoch());
// 전체 종료 시
scene.close();
```

- 게임 모드가 팩 적용을 요청하려면 `fx.requestPack(player)`를 호출한다. 이전 API의 `fx.ready(player)`는 연결 상태만 반환한다. `fx.quality`가 개인의 프로필과 움직임 감소 선택을 설정한다.
- `Director`는 시청자의 접속 세대와 장면 수명을 확인한다. `EffectBus`가 공용 렌더러다. 현재 내장 레시피는 등록된 리그 및 클립, warden 리그의 port:slash, rain, qfx:stone_impact 및 qfx:meridian 전용 구역 수면이다. Motion은 장면 원점과 +Z 방향을 사용한다. 실제 피해·권한·기본 대역과 목표 진행은 호출하는 게임이 소유한다.
- `Trial`은 같은 스케줄러 위에서 전투실의 하늘·건축·바닥·리본·운동·소리와 후처리의 수명을 묶어 관리한다. `View`는 시청자별 가상 엔티티와 패킷만 사용한다. 일반 월드에는 시각 엔티티를 소환하지 않는다.
- `tools/art.py`에서 지형과 15본 동작을 제작한다. `tools/bake.py`가 UV별 데이터, 48비트 회전, 40Hz 동작 시트와 6방향 풍경·깊이 자료를 생성한다. 런타임은 정점에서 회전·피벗을 보간하고 같은 클립에서 검 끝과 잔상을 다시 표본화한다.
- 120틱 중 12틱에 파동이 시작되고 48~67틱에 위험을 예고한다. 68틱 접촉 후 파편·잔광과 회수를 보여준다. 별도의 일반 게임 모드나 보상 시스템을 변경하지 않는다.

## 빌드와 확인

Java 25와 NumPy·Pillow가 설치된 Python 3을 사용한다. Gradle이 26.3 원본 클라이언트 JAR에서 해당 버전의 아이템 셰이더 인터페이스를 읽는다. 다른 캐시 경로에서는 `-PqfxClientJar=/경로/minecraft-client.jar`를 지정할 수 있다.

```sh
QFX_PYTHON=/path/to/python3 ./gradlew test build
/path/to/python3 qa/check_pack.py
/path/to/python3 qa/validate_rigs.py
/path/to/python3 qa/check_extended.py --codecs
/path/to/python3 qa/check_shaders.py
/path/to/python3 qa/check_veil.py
/path/to/python3 qa/check_stride.py
/path/to/python3 qa/validate_vesper.py
```

qa/FrameLog.java는 별도의 Vision 개발 클라이언트에만 넣은 계측 코드다. 서버 모드에 들어가지 않는다. qa/README.md에서 재현 방법을 확인한다. qa/probe-fixture.txt의 블록 배치 명령은 격리된 시험 월드 전용이다. 일반 월드에서 실행하면 기존 블록이 변경된다.
