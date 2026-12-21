# QFX 0.19 · 화면과 소리

## 기존 서버에서 이전하기

게임의 Gradle 의존성을 `kim.biryeong:qfx-engine:0.19.0+26.3`으로 바꾸고 `fabric.mod.json`에서 기존 `minigamelib` 의존성을 `"qfx-engine": ">=0.19.0+26.3 <0.20"`으로 교체한다. 별도 minigame-lib JAR이나 구버전 QFX를 함께 넣으면 로더가 시작을 막는다. 게임이 직접 사용하던 `kim.biryeong.minigamelib` Java 이름과 팩 네임스페이스를 유지했다. 별도 모드 ID로 검사하던 코드는 `qfx-engine`을 검사하도록 수정한다.

서버에 Fabric API와 Polymer Bundled를 설치한다. Map Canvas와 Adventure Platform Fabric은 서버 엔진에 포함된다. 소비 모드에서 이들의 타입을 직접 쓸 때는 해당 컴파일 의존성도 선언한다. 기존 `config/minigame-lib/`를 보존하고 모든 에셋을 Polymer로 다시 생성한다. 자동 호스팅 모드와 주소는 기존 운영 설정을 따른다. 서버의 게임 명령과 참여 조건은 호스트가 정한다.

## 서버 스레드에서 호출하기

```java
var media = Qfx.media(server);
var scene = CinematicBuilder.scene("arrival")
    .dimension(player.level().dimension()).duration(140).letterbox()
    .still(0, x, y, z, yaw, pitch)
    .dialogue(12, d -> d.say("월광", null, "비가 그친 자리에 무엇이 남았을까.")
                       .color(0x8cdeff).duration(100))
    .build();
var playing = media.cinematics().play(scene, List.of(player));
// 중간 종료 시
media.cinematics().stop(player);
```

- `cinematic.CinematicBuilder`가 카메라, 액터, 대화 및 효과를 틱 단위로 구성한다. `shot`의 `key`, `smooth`, `cut`, `fov`로 시점을 편집한다. `actor`와 `mannequin`은 가상 액터를, `marker`는 서버 이벤트를, `effect`, `transition`, `music`은 연출을 지정한다. 기존 JSON은 `config/minigame-lib/cinematics/`에서 읽는다. `media.editor().open(player)`는 권한이 있는 사용자에게만 호출한다.
- `cinematic.dialogue.DialogueFonts.register`로 팩 생성 전 폰트를 등록한다. 기본 글꼴 변경은 `dialogue/fonts/`의 `text.ttf`, `name.ttf`, `name_fallback.ttf`를 사용한다. PNG 초상화는 `dialogue/portraits/`에 넣는다. 타이핑 속도와 입력 대기는 `speed`, `waitForInput`으로 지정한다. 스킨과 초상화는 재사용하고 팩 변경 시에만 재생성한다.
- 개인 HUD는 `new TextDisplayHud()`에 `setText(Component)`, `setAlignment`, `setLocation`을 적용하고 `spawn(player, id)`로 표시한다. 블록과 아이템은 `BlockDisplayHud`, `ItemDisplayHud`, 여러 관객은 `GlobalHud`를 쓴다. 같은 인스턴스를 갱신하고 종료 시 `remove()`한다. `EffectBus.quality`가 별도 HUD나 음악을 중단하지는 않는다.
- RGB 이미지는 `RgbMapCombinedCanvasAdapter.encodeImageToRgbMapCombinedCanvas(image, RgbMapCodec.createDefault())`로 변환한다. 정적 이미지는 한 번만 변환하고 가상 디스플레이를 제거할 때 캔버스도 해제한다. 구체적인 생명주기는 `RgbMapDebugCommand`에 있다.
- `shaderfx.api.ShaderEffects`의 `effectComponent`, `transitionComponent`로 타이틀용 구성 요소를 만든다. 추가 효과와 이미지 전환은 팩 생성 전에 등록한다. 타이틀을 공유하는 다른 모드의 메시지와 재생 시간을 분리한다. 애니메이션 이모지 변환은 `shaderfx.json`의 `enable-animated-emoji-conversion`으로 설정한다.
- OGG Vorbis 파일을 `music/`에 넣은 뒤 팩을 다시 만든다. `media.music().catalog().tracks()`에서 실제 ID를 구하고 `media.music().play(id, List.of(player))`를 호출한다. 전체 재생 목록은 `"all"`이다. `stop`, `next`, `playGlobal`, `stopGlobal`로 개인과 전체 채널을 제어한다. 별도 사운드는 `playSound(soundId, seconds, volume, players, false, SoundSource.RECORDS)`로 재생한다. 카탈로그 기본 채널은 MUSIC이다. 실제 팩을 로드한 관객에게만 음악 패킷을 전송한다. 음악 시계는 채널이 비면 기본 설정에서 멈춘다.

## 셰이더 소유권과 성능

Polymer가 전송할 아이템 정점 셰이더를 한 번 합성한다. DisplayHUD 표식이 있는 정점은 화면 좌표를 쓰고, 나머지에 QFX 월드 처리를 적용한다. 텍스트 프래그먼트는 RGB 지도, ShaderFX, 이모지를 함께 처리한다. 후처리는 기존 QFX 체인을 쓴다. 이 경로와 같은 코어 파일을 외부 팩이 교체하면 다시 검증한다. 다른 셰이더 모드 전체의 호환성을 보장하지 않는다.

시야각은 `shaderfx.json`에서 `"dynamic-fov-shader": true`로 선택한 뒤 팩을 재생성한다. 기본값은 꺼짐이다. `CameraEffects.setFov(player, 65f)`와 `resetFov(player)`를 짝지어 사용한다. 1~179도 구간을 1도 단위로 전송한다. FOV를 바꿀 때 GPU에 보내는 동작과 광원 시작값을 보정한다. 서버 판정에는 원래 시계를 쓴다. 같은 차원의 시네마틱에서는 카메라 위치로 거리 예산을 계산한다. 다른 차원으로 이동한 카메라에는 플레이어 본체 쪽 장면을 투영하지 않는다. 먼 카메라 컷은 별도의 청크 전송 비용이 든다.

기본값에서 자동 음악, 접속 전환, 팩 강제, 운영 명령은 꺼져 있다. 기존 설정은 유지된다. 운영 명령은 `-Dqfx.mediaCommands=true`로 연다. 테스트 서버에서 `-Dqfx.mediaQa=true`도 주면 `/displayhudtest demo`, `/rgbmapdebug`를 쓸 수 있다. 별도 예제 모드에서 수면 중앙에 서서 `/qfxexample water`를 실행한 뒤 남쪽으로 일곱 블록 이동해 `/qfxexample media`를 호출하면 장면과 미디어를 겹쳐 확인할 수 있다.
