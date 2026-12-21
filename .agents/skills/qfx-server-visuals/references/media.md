# QFX 0.19 · HUD, 카메라와 소리

[설치와 이전](integration.md)부터 확인한다. 서버에는 QFX Engine 한 벌과 Fabric API, Polymer Bundled가 필요하다. 아래 코드는 서버가 시작된 뒤 서버 스레드에서 호출한다. `server`는 `MinecraftServer`, `player`는 `ServerPlayer`다. `Qfx.media(server)`로 해당 서버의 서비스를 얻는다. 별도 초기화나 서비스 종료는 엔진에 맡긴다.

```java
import qfx.Qfx;
import java.util.List;
import kim.biryeong.minigamelib.displayhud.*;
import kim.biryeong.minigamelib.rgbutils.api.*;
import kim.biryeong.minigamelib.shaderfx.api.ShaderEffects;
import kim.biryeong.minigamelib.camera.api.CameraEffects;
import kim.biryeong.minigamelib.cinematic.CinematicBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
```

## 개인 HUD와 공유 HUD

```java
String id = "example/time";
DisplayHud.removeHud(player, id);
var hud = new TextDisplayHud();
hud.setText(Component.literal("00:00"));
hud.setScale(36, 36, 1);
hud.setLocation(960, 92, 0);
hud.spawn(player, id);
```

인스턴스를 참가자별로 보관한다. 초가 바뀔 때만 `hud.setText("00:01")` 후 `hud.update()`를 호출한다. 위치를 보간할 때는 `setLocation(x, y, z, ticks)`를 쓴다. 종료 시 `hud.remove()`하고 보관한 참조를 지운다. `setAboveHand(true)`, `setPointer(true)`는 손과 겹치는 위치나 포인터가 필요한 요소에만 적용한다. `ItemDisplayHud.setItem(ItemStack)`과 `BlockDisplayHud.setBlock(BlockState)`도 같은 방식으로 표시한다.

여러 관객이 같은 문구를 공유하면 `var shared = GlobalHud.text("example/phase")`로 한 번 생성한다. `shared.getHud().setText("개기월식")` 후 `shared.show(player)`로 관객을 추가한다. 변경분은 `shared.getHud().update()`로 전송한다. 한 명이 나가면 `shared.hide(player)`, 장면이 끝나면 `shared.remove()`를 호출한다. 개인별 시간이나 점수는 분리한다.

## RGB 지도

Map Canvas 타입을 직접 쓰는 모듈은 `https://maven.nucleoid.xyz/`에서 `compileOnly 'eu.pb4:map-canvas-api:0.9.1+26.2'`를 받는다. 런타임은 엔진에 포함된다. `image`는 `BufferedImage`, `pos`는 설치할 `BlockPos`다.

```java
var canvas = RgbMapCombinedCanvasAdapter.encodeImageToRgbMapCombinedCanvas(
    image, RgbMapCodec.createDefault());
var board = eu.pb4.mapcanvas.api.utils.VirtualDisplay.builder(canvas, pos, Direction.SOUTH)
    .glowing().invisible().build();
canvas.addPlayer(player);
canvas.sendUpdates();
board.addPlayer(player);
```

관객을 추가할 때 캔버스와 디스플레이를 모두 연결한다. 정적 이미지는 한 번 인코딩하고 재사용한다. 마지막 관객이 떠나면 `board.destroy()` 후 `canvas.destroy()`를 호출한다. 색이 깨지면 클라이언트가 적용한 팩의 `text.fsh`에서 `rgbmap_decode`가 남았는지 확인한다.

## 화면 효과와 시야각

```java
var fx = ShaderEffects.effectComponent(ShaderEffects.FRACTAL1.location(), 0x72bbff);
player.connection.send(new ClientboundSetTitlesAnimationPacket(5, 30, 10));
player.connection.send(new ClientboundSetTitleTextPacket(fx));
```

세 숫자는 등장, 유지, 퇴장 틱이다. 이미지 전환은 `fx` 대신 `ShaderEffects.transitionComponent(ShaderEffects.TRANSITION_ENCLOSING_TRIANGLES.location(), 0x72bbff)`를 보낸다. 타이틀은 한 채널이므로 게임 알림과 재생 시간이 겹치지 않게 한다. 새 GLSL 효과는 팩 생성 전에 `ShaderEffects.register(id, snippet)`로 등록한다. `config/minigame-lib/shaderfx.json`에서 이모지 변환은 `enable-animated-emoji-conversion`으로 제어한다.

시야각이 필요할 때만 `"dynamic-fov-shader": true`를 그 파일에 병합한 뒤 Polymer 팩을 다시 만든다. 기본은 꺼짐이다. `CameraEffects.setFov(player, 65f)`로 설정하고 종료·취소 시 `CameraEffects.resetFov(player)`로 복원한다. 1~179도에서 1도 단위로 전송한다. 카메라와 게임 코드가 동시에 값을 바꾸지 않게 한다.

## 카메라 이동, 대화, 액터

```java
var media = Qfx.media(server);
var eye = player.getEyePosition();
var scene = CinematicBuilder.scene("dawn")
    .dimension(player.level().dimension()).duration(160).letterbox()
    .shot(0, k -> k.key(0, eye, player.getYRot(), player.getXRot()).fov(74).smooth()
        .key(159, eye.add(0, 1.5, 0), player.getYRot(), 12f).fov(60))
    .dialogue(12, d -> d.say("월광", null, "물결이 잠들면 달은 어디에 머물까.")
        .color(0x8cdeff).duration(110));
if (media.music().catalog().playlists().containsKey("dusk")) scene.music(0, "dusk");
var run = media.cinematics().play(scene.build(), List.of(player));
```

- `shot` 안에서 `smooth()`로 보간하거나 `cut()`으로 전환한다. 먼 컷은 청크 전송 비용을 별도로 측정한다. `marker`, `effect`, `transition`은 해당 틱에 맞춘다. 입력 대사에 `waitForInput()`을 붙였으면 `media.cinematics().waiting(player)`일 때만 `advance(player)`를 호출한다.
- 팩 생성 전에 `cinematic.Skins.register("guide", skinImage)`로 등록한 스킨을 `mannequin`의 액터 빌더에서 `skin("guide")`로 지정한다. `cinematic.dialogue.DialogueFonts.register(id, ttfBytes, size, shift)`는 새 글꼴을 등록한다. 기본 대화 글꼴은 `config/minigame-lib/dialogue/fonts/` 아래 `text.ttf`, `name.ttf`, `name_fallback.ttf`를 교체한다. PNG 초상화는 `dialogue/portraits/`에 둔다.
- 저장한 장면은 `config/minigame-lib/cinematics/`에서 읽는다. `media.editor().open(player)`은 호스트의 편집 권한 검사 후 호출한다. 게임을 중단할 때는 `media.cinematics().stop(player)`로 카메라를 회수한다.
- 장면과 음악이 돌려주는 `Playback`은 `done()`으로 확인하고 `stop()`으로 중단한다. `run.completion().thenAccept(result -> server.execute(() -> { /* result.status() 처리 */ }))`에서 `COMPLETED`만 정상 완료로 본다. `CANCELLED`, `REPLACED`, `FAILED`를 구분하고 이전 장면의 콜백이 새 장면의 HUD를 지우지 않도록 현재 핸들을 대조한다.

## 음악 목록과 주크박스 채널

`config/minigame-lib/music/`에 재생할 OGG Vorbis 파일을 넣는다. 같은 폴더의 `playlists.json`에 상대 경로를 지정한 뒤 서버에서 Polymer 팩을 다시 생성하고 실제 전송본을 확인한다. External 호스팅이면 갱신한 파일을 운영 경로에도 반영한다.

```json
{"dusk":{"tracks":["piano.ogg"],"repeat":true}}
```

```java
var music = Qfx.media(server).music();
var audience = List.of(player);
if (music.catalog().playlists().containsKey("dusk")) {
    var bgm = music.play("dusk", audience);
}
```

- 파일명 대신 `music.catalog().tracks().keySet()`에서 개별 ID를 얻는다. 트랙이 있으면 `all` 목록이 자동 생성된다. 개인 재생은 `next(audience)`, `stop(audience)`로 제어한다. 전체 채널은 `playGlobal("dusk")`, `nextGlobal()`, `stopGlobal()`을 쓴다.
- 기본 믹서는 `MUSIC`이다. 등록된 사운드 이벤트 `soundId`가 12초라면 `music.playSound(soundId, 12.0, 0.8f, audience, false, SoundSource.RECORDS)`로 주크박스 채널을 선택한다. `false`는 시네마틱 전용 재생 여부다. 팩 적용 여부, 실제 길이와 클라이언트의 해당 채널 음량을 확인한다.
- `config/minigame-lib/music.json`의 `autoStart` 기본값은 `false`다. 접속 전환이나 팩 필수화도 기존 운영 설정을 확인한 뒤 선택한다. 효과 품질을 낮춰도 독립 HUD와 음악은 직접 정리해야 한다.

## 게임 내 확인 순서

1. [팩 검사](verification.md)에서 `--require-media`를 사용한다. 음원이 없는 서버도 통과하므로 BGM을 넣었다면 `streaming_tracks` 수를 확인한다.
2. 전용 테스트 서버에 `-Dqfx.mediaCommands=true -Dqfx.mediaQa=true`를 지정한다. `/displayhudtest demo`, `/rgbmapdebug`로 배치와 색을 보고 각 명령의 `clear`로 제거한다. `/minigamelib music list`, `/minigamelib music play all`, `/minigamelib music stop` 순서로 출력과 중단을 확인한다.
3. 별도 예제 모드를 설치했다면 수면 중앙에서 `/qfxexample water`를 실행한다. 남쪽으로 일곱 블록 이동해 북쪽을 바라보고 `/qfxexample media`를 실행한다. 월드 광원과 HUD, 지도, 전환 효과가 서로를 가리지 않는지 확인한다. 완주와 강제 중단 후 시점·FOV·음악·HUD가 원상 복구되는지 다시 확인한다. 팩 검사만으로 화면, FPS, 실제 스피커 출력을 판정하지 않는다.
