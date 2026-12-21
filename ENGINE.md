# QFX Engine 0.19.0+26.3

[0.19 화면과 소리 사용법](MEDIA.md) · DisplayHUD, RGB 지도, ShaderFX, 카메라와 시네마틱, 한글 대화창, 스킨, OGG 음악을 통합했다. `Qfx.media(server)`로 재생과 편집 서비스를 얻는다. 별도 minigame-lib JAR은 제거한다. [원본 및 라이선스 고지](THIRD-PARTY.md)를 확인한다.

다른 Fabric 서버 모드가 장면을 열고, 명시한 플레이어에게만 모델·비·충격파·수면 반사를 보낸다. HUD와 음악은 호스트가 선택해 표시하거나 재생한다. 바닐라 클라이언트는 Polymer가 전달하는 서버 팩으로 그린다. 전투 판정과 접근 권한은 호출한 게임이 관리한다.

## 0.18.3 라이브러리 전용 배포

- 서버에는 `qfx-engine`과 소비 모드를 설치한다. 예전 데모 모드 ID `qfx`는 이 버전과 함께 로드할 수 없다. 기존 데모 JAR을 제거하고 엔진이 중복 설치되지 않았는지 확인한다.
- 전용 게임의 내부 연동 코드와 셰이더 분기를 제거했다. 공용 장면, 리그, Chroma와 광학 API는 기존 호출을 유지한다. 커스텀 리그를 사용하는 서버는 이 버전의 도구 ZIP으로 팩을 다시 구우면 정리된 셰이더가 적용된다.

## 0.18.2 RenderScale 호환성

- 색상만 복사한 화면에서는 원래의 깊이 텍스처가 초기화된다. 깊이와 카메라 표식이 함께 사라진 경우 기존 Chroma 그림자 격자에서 광선이 처음 만나는 반 블록 표면을 찾아 조명 위치와 법선을 복원한다. 정상 깊이가 있는 픽셀은 기존 경로를 쓴다. 서버가 별도 깊이 패킷을 보내지는 않는다.
- 화면의 이진 데이터를 2×2 픽셀 단위로 기록한다. 화면 합성 단계에서 QFX 카메라 표식이 있는 크기 변환에만 데이터 영역의 중심을 읽는다. 다른 팩이 `assets/minecraft/shaders/core/blit_screen.fsh`를 대체하면 함께 검증한다.
- RTX 3080과 Danmo (9)에서 RenderScale 1.4.0-alpha.6의 고정 배율을 검증했다. Vulkan 75%와 100%, OpenGL 50%와 100%에서 월광 2번 방의 붉은 조명을 확인했다. FSR과 자동 배율은 끈 상태였다. 프레임 단위 배율 변경, 50% 미만, 다른 셰이더팩 조합은 미검증이다.
- 이 경로에는 기본적으로 켜져 있는 Chroma 그림자 격자가 필요하다. 격자에 없는 엔티티, 얇은 장식, 투명 물체는 원본 깊이와 다르게 보일 수 있다. 커스텀 팩도 같은 도구로 다시 굽는다.

## 0.18.1 호환성 수정

- 전송 직전에 아이템 색상 목록을 불변 스냅샷으로 만든다. 다음 틱에 그림자 버퍼를 비워도 Netty는 이전 패킷을 끝까지 읽는다.
- 광원 플래그 8비트와 렌즈 유효 상태를 `optics.w`에 함께 넣는다. 0은 무효, 1~256은 플래그에 1을 더한 값이다. 위치 31을 비워 NVIDIA 정점 출력 한도에 맞춘다. 16개 캐릭터의 자세 및 광원 방향 정밀도는 유지한다.
- 변경된 정점·프래그먼트 셰이더를 함께 사용한다. 커스텀 아카이브를 쓰는 경우 같은 버전의 도구로 다시 굽고 Polymer 팩을 재생성한다.

## 연결

`kim.biryeong:qfx-engine:0.19.0+26.3`은 `https://repo.biryeong.kim/releases/`에 게시됐다. [메타데이터](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/maven-metadata.xml) · [엔진 JAR](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3.jar) · [소스 JAR](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3-sources.jar) · [제작 도구와 예제 ZIP](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3-tools.zip)

Minecraft Java 26.3, Java 25, Fabric Loader 0.20.1, Fabric API 0.164.0+26.3, Polymer Bundled 0.18.8+26.3 조합에서 검증했다. 기존 26.3 Loom 프로젝트의 Groovy DSL에 추가한다.

```groovy
repositories {
    exclusiveContent {
        forRepository { maven { url = uri(providers.gradleProperty('qfxRepo').getOrElse('https://repo.biryeong.kim/releases/')) } }
        filter { includeModule 'kim.biryeong', 'qfx-engine' }
    }
}
dependencies {
    implementation 'kim.biryeong:qfx-engine:0.19.0+26.3'
}
```

- 서버의 `mods/`에 `qfx-engine-0.19.0+26.3.jar`, Fabric API, Polymer Bundled와 게임 모드를 설치한다. 엔진 POM에는 호스트가 제공하는 모드가 전이 의존성으로 들어가지 않는다. `fabric.mod.json`의 `depends`에 `"qfx-engine": ">=0.19.0+26.3 <0.20"`을 추가한다.
- 게임 JAR에 엔진을 내장하려면 Loom `include 'kim.biryeong:qfx-engine:0.19.0+26.3'`도 추가한다. 동일 엔진을 이중 설치하지 않는다. 구버전 엔진에 고정된 호스트는 의존성 범위와 팩을 함께 갱신해야 한다.
- `qfx-engine-0.19.0+26.3-tools.zip`의 [독립 예제](examples/engine/src/main/java/example/RainScene.java)는 Gradle 9.7.1과 Loom 1.18.2를 사용한다. 도구를 푼 디렉터리에서 `gradle -p examples/engine build verifyEngine` 또는 기존 Gradle 래퍼로 같은 명령을 실행한다. `examples/engine/build/libs/qfx-example-1.0.0.jar`는 예제 명령어가 필요한 테스트 서버에만 넣는다.
- 독립 예제에서 로컬 엔진을 시험할 때만 `-PqfxRepo=/absolute/path/to/maven`으로 저장소를 바꾼다. QFX 루트에서 `./gradlew :qfx-engine:publishAllPublicationsToStagingRepository`로 생성한 `qfx-engine/build/staging-repo`의 절대 경로를 사용한다.

## 타격 한 번과 10초간의 수면

다음 코드는 서버 스레드에서 호출한다. `player`는 이 장면에 대한 시청 권한을 이미 확인한 `ServerPlayer`다. `runId`는 이번 인스턴스의 UUID, `generation`은 라운드 세대다. `Point`는 월드 절대 좌표다.

```java
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import qfx.Qfx;
import qfx.Tracks;
import qfx.VisualApi.*;

final class EncounterFx {
    static Tracks start(ServerPlayer player, UUID runId, long generation, Point at) {
        var fx = Qfx.effects(player.level().getServer());
        var key = new Key(runId, generation, player.level().dimension().identifier().toString());
        var audience = List.of(fx.viewer(player, Role.TARGET));
        var scene = fx.open(key, at);
        long t = fx.now();
        scene.play(new Tracks.Scope(1, t, 200, audience), new Tracks.Surface(at, 20, true));
        scene.rain(new Tracks.Scope(2, t, 200, audience), at, 263, 2048);
        scene.motion(new Tracks.Scope(3, t, 120, audience), at, "warden", "port:slash");
        var hit = new Point(at.x() + 1.55, at.y() + .06, at.z() + 2.1);
        scene.impact(4, t + 68, hit, 263, audience);
        scene.wave(5, t + 68, hit, 6, audience);
        return scene;
    }
}
```

게임의 라운드 객체가 반환된 `Tracks`를 보관한다. 예고 도중 공격이 취소되면 해당 `Handle.close()`를 호출한다. 전체 종료·교체에는 `scene.close()`, 퇴장·권한 철회에는 `scene.detach(viewer.id(), viewer.connectionEpoch())`를 호출하고 다음 이벤트 대상 목록에서도 제외한다. 닫기는 여러 번 호출해도 안전하다. 예약 직후 `try` 블록을 빠져나가면 재생 전에 닫힌다.

- 서버가 작동할 때 `Qfx.effects(server)`와 `fx.now()`를 쓴다. 비동기 결과는 `server.execute`로 넘기고 현재 인스턴스·세대를 다시 확인한다. 접속 종료·리스폰·차원 전환 뒤에는 `viewer`를 새로 얻는다.
- 동일한 열린 장면의 ID 공간은 모든 효과가 공유한다. 같은 ID의 재시도는 한 번만 보인다. 종료한 이벤트 ID도 장면을 닫을 때까지 기억한다. 라운드가 끝나면 반드시 닫고 장시간 유지되는 세계는 장면을 구간별로 나눈다. `revoke`에는 닫으려는 세대를 건넨다.
- 여러 명에게 같은 효과를 줄 때 `Scope.audience`에 허가된 관객을 한 번에 담는다. 한 관객의 역할을 중복해도 같은 접속에는 한 번만 전송한다. `Role` 자체가 팀 권한을 검사하지는 않는다.
- 전용 리소스팩이 없어도 게임이 진행되게 한다. 위험 영역과 사운드 등 필수 신호는 게임에서 따로 처리한다. `impact`는 기본 CRIT 입자도 보낸다. `fx.requestPack`은 명시적인 재전송 요청에만 쓴다.

## 첫 실행 준비

독립 게임은 대기실에서 허가된 참가자에게 `fx.prepare(player)`를 한 번 호출할 수 있다. 진행 중인 표시와 SAFE·VANILLA 상태에서는 요청을 거절한다. 임시 표시 한 개와 중립 상태의 수면·그림자 후처리를 최대 16틱 동안 실행한다. 장면이 먼저 시작되면 즉시 정리한다. 첫 셰이더 컴파일 비용이 준비 구간에 발생할 수 있다. 반환값은 서버에서 요청을 보냈다는 의미이며 클라이언트 준비 완료를 뜻하지 않는다. 실제 전투의 시작 조건으로 사용하지 않는다. 독립 예제의 `/qfxexample prepare`로 확인할 수 있다.

## 장면 설계와 비용

| 호출 | 의미와 한계 |
|---|---|
| `motion(scope, at, rig, clip)` | 기본 방향 +Z, 고정 원점마다 한 배우. `fx.clips()`는 가져온 클립 목록, `fx.hasClip`은 내장 `warden/port:slash`도 검사한다. 기본 예제는 `aster/hover`, `aster/surge`, `helix/reach`, `orbit/turn`, `solstice/flare`다. |
| `rain(scope, at, seed, cap)` | 512~4,096 쿼드 범위. 남은 예산 안에서 2의 거듭제곱으로 낮춘다. 배경 비의 시계는 전역 게임 시각이다. |
| `wave(id, tick, at, radius, viewers)` | 수평 링이 16틱 동안 퍼진다. 반경 0.125~24블록, 1/8블록 양자화. `impact`와 함께 쓰면 첫 링에 128쿼드를 우선 배정한다. 겹치는 경고의 판정을 이 시각 신호에 의존하지 않는다. |
| `new Tracks.Surface(at, radius, water)` | 반경 6~24블록. 원점은 정수 블록 좌표로 내림한다. `true`는 바로 아래 Y층의 물을 읽고 `false`는 평면 거울을 만든다. 한 관객당 먼저 시작한 활성 표면 하나를 선택한다. |
| `fx.quality(player, tier, reducedMotion)` | 기본 HIGH. SHOW는 비와 충격 예산을 늘린다. SAFE와 VANILLA에서는 전용 노드를 정리한다. 움직임 감소는 비와 파편·링을 줄이고 기본 피격 표시는 유지한다. |
| `fx.stats(player)` | 현재 활성 트랙, 가상 노드 수, 해당 접속의 디스플레이·후처리 전송 누계, 서버 부하 보호 상태. 전체 네트워크 바이트나 GPU 시간은 별도 측정한다. |

HIGH는 가까운 주역 2명과 중거리 14명, SHOW는 3명과 13명까지 선별한다. 거리는 각각 12·32블록이며 중거리 임포트 리그는 2,048삼각형 이하다. 기본 방향광은 최대 16개의 포즈에 대해 미리 구운 두 방향 깊이 데이터를 사용한다. Chroma 광원은 별도의 거리장으로 각 포즈를 검사한다.

반사는 48×48×24블록을 최대 36페이지로 공유하며 같은 차원·좌표·반경·물 모드끼리 스캔을 공유한다. 반사 데이터에는 화면 밖 블록과 일부 가려진 지형도 들어간다. **서버에서 숨겨야 하는 공간이 근처에 있으면 표면을 활성화하지 않는다.** 로드된 청크만 읽고 변경 페이지를 갱신한다. 128개 스프라이트 슬롯을 사용하며 복잡한 형상이나 초과 항목은 근사 표현될 수 있다. 지형 변경에는 팩 리로드가 없다.

## Chroma 컬러 조명

`impact`와 `wave`는 타격광과 이동하는 광원을 자동으로 전달한다. 팩의 셰이더는 프레임마다 `GameTime`으로 위치와 감쇠를 계산한다. 직접 조명을 지정하려면 앞 예제의 `scene`과 `audience`를 사용한다. 같은 장면에서 사용하지 않은 이벤트 ID를 지정한다.

```java
var source = new Point(at.x() + 2, at.y() + 3, at.z());
var lamp = scene.light(new Tracks.Scope(6, t, 100, audience),
    new Tracks.Light(source, 0xff8938, 9, 1.3, Tracks.Shape.SPOT_WIDE, 0, 65));
```

- `Tracks.Light(origin, rgb, radius, intensity)`는 점광원이다. 방향형은 `POINT`, `SPOT_NARROW`, `SPOT`, `SPOT_WIDE`, `DOME` 중 하나와 마인크래프트 yaw, pitch 각도를 받는다. 반경 0.25~48블록, 광도 0 초과 4 이하, 색 0xRRGGBB를 사용한다. `lamp.close()`로 일찍 끌 수 있다.
- 관객당 HIGH 16개, SHOW 32개이며 공격·파동 광원도 합계에 들어간다. 먼저 시작한 트랙부터 고른다. SAFE·VANILLA에서는 전용 표시를 정리한다. 움직임 감소는 이동광·타격광·파동을 생략한다. 서버 부하 시 조명보다 기본 판정을 우선한다.
- SHOW는 공용 노멀맵으로 표면 디테일을 보강한다. 물의 반사광은 시선과 수면 법선을 사용한 근사치다. 실제 블록 밝기와 몹 스폰 규칙은 바뀌지 않는다.
- `-Dqfx.chroma=false`로 광원 전송을 끈다. Chroma 26.3의 MIT 고지를 도구와 팩에 포함했다. 원본 팩을 이중으로 설치하지 않는다.

### 0.17 이동광과 그림자

HIGH와 SHOW에서 기본으로 켜진다. `motion`으로 재생하는 리그와 지형은 별도 등록이 필요 없다. 아래 예제에서 `entity`는 게임이 해당 관객에게 노출해도 된다고 판단한 생명체다.

```java
var from = new Point(at.x() - 4, at.y() + 4, at.z() - 2);
var to = new Point(at.x() + 4, at.y() + 4, at.z() - 2);
var sweep = scene.moveLight(new Tracks.Scope(7, t, 60, audience),
    new Tracks.Light(from, 0xff9946, 13, 2.5), to);
var body = scene.caster(new Tracks.Scope(8, t, 60, audience), entity.getUUID());
```

- 이동은 한 구간에 1~255틱, 축별 최대 15.875블록, 1/8블록 단위의 점광원이다. 구간 시작과 종료를 예약하면 셰이더가 매 프레임 위치를 보간한다. 긴 경로는 서로 다른 이벤트 ID로 나눈다.
- QFX 리그는 스키닝된 삼각형을 프레임마다 64³으로 샘플링하고 32³ 거리장으로 저장한다. 두 포즈의 차광을 보간한다. 가는 칼날·머리카락·텍스처의 투명한 부분은 실루엣과 차이가 날 수 있다.
- 기본 엔티티는 관객당 최대 16개를 리그 16개와 별도로 처리한다. `caster`에 등록한 대상 중 같은 차원의 32블록 이내, 관객이 추적 중인 생명체만 사용한다. 자기 자신은 추적 검사에서 제외한다. 사망·관전·투명 대상은 제외한다. 몸체는 충돌 상자로부터 만든 캡슐이다. 팀·은신 등 게임 권한이 바뀌면 호스트에서 즉시 핸들을 닫거나 관객을 해제한다.
- 화면에 보이는 지형과 캐릭터의 깊이에서 각 광원까지 검사한다. 수면 반사광과 광택에도 같은 가림을 적용한다. 충격파는 중심부터 이동 중인 링까지도 검사한다. 충격파 입자 자체의 경로나 피해 판정은 호스트가 관리한다.
- 관객별로 광원들의 중심 주변 112×108×112블록 안에서 필요한 페이지만 사용한다. 청크를 강제로 로드하지 않는다. 16×12×16 페이지의 수직 반 블록 마스크를 사용한다. 일반 유리와 물은 투과하고 차광 유리는 막는다. 반 블록은 위·아래를 구분한다. 닫힌 문·담장과 일부 비정형 블록은 보수적으로 처리하며 구멍이나 비스듬한 경계에 오차가 있다.
- 균일하지 않은 페이지를 관객별 최대 64개 전송한다. 서버 캐시는 2,048페이지다. 한 틱당 최대 32페이지를 스캔하며 최소 두 페이지 처리 후 0.9ms를 넘기면 남은 작업을 다음 틱으로 넘긴다. 미준비·미로드·영역 밖·용량 초과 구간은 빛을 막으므로 멀리 떨어진 광원 다수나 복잡한 구간에서 어두워질 수 있다. 지형 편집과 조명 이동에 팩 리로드는 없다.
- **숨겨야 하는 지형이 있으면** 장면 시작 전 `fx.chromaShadows(player, false)` 또는 서버 옵션 `-Dqfx.chromaShadows=false`로 가림 데이터 전송을 끈다. 마스크는 재질 정보 없이 화면 밖 블록의 위치를 포함한다. 이때 Chroma 광원은 벽을 통과할 수 있다. 별도의 수면 반사도 숨김 구역에서 쓰지 않는다. 기본 방향광 그림자는 독립적이다.

예제 서버에서 동일한 원점을 지정해 `/qfxexample left`, `right`, `pair`, `sweep`, `duo`를 실행한다. `wall`은 광원만 남긴다. `caster <entity>`는 진행 중인 장면에 대상을 추가한다. `shadows_off`와 `shadows_on`으로 비교한다. `lamps`는 수면에 두 광원을 비추고 `water`는 타격과 링을 반복한다. `show`, `high`, `safe`, `stats`, `stop`으로 품질과 수명을 확인한다.

## 0.18 광학 장면

[독립 예제의 전체 코드](examples/engine/src/main/java/example/OpticalPuzzle.java)는 서버가 소유한 `Optics`와 표시용 `scene.optics(scope, bench)`를 함께 쓴다. 판정 결과와 보상은 호출한 게임이 관리한다. 클라이언트의 프레임이나 팩 수락을 기다리지 않는다.

### 예제 실행

1. Java 25, Minecraft Java 26.3 전용 Fabric 서버의 `mods/`에 Fabric API, Polymer Bundled, 0.19 엔진과 예제 JAR을 각각 한 번씩 넣는다. 예제는 운영자용이다. Polymer가 내보낸 팩을 외부 호스트에서 제공한다.
2. 북쪽(−Z)으로 13블록 이상, 좌우 8블록, 높이 9블록 이상 비어 있는 평지에서 북쪽을 본다. `/qfxexample puzzle`은 명령 실행 위치를 기준으로 한 사람에게만 장면을 띄운다. 지형과 인벤토리를 변경하지 않는다. 다른 사람과 함께 조작하는 예제는 아니다.
3. 왼쪽이나 오른쪽 조형물을 향해 웅크렸다 일어나면 선택한 조형물이 30° 회전한다. 눈높이에서 약간 위를 보면 두 조형물이 보인다. 한 번 회전이 끝난 다음 입력한다. 관전자는 명령을 사용한다. `/qfxexample turn left`, `turn right`, `turn reset`, `turn status`도 같은 게임 상태를 사용한다.
4. 황금선 안에 그림자를 맞춘다. 서버가 전체 마스크에서 94% 이상 일치하는 상태를 마지막 판정 후 8틱 유지하면 청록색으로 바뀌고 파동이 발생한다. `/qfxexample stop`으로 종료한다. 6,000틱 경과, 사망, 차원 이동, 재접속 시 장면을 정리한다.

| 명령 | 동작 |
|---|---|
| `/qfxexample puzzle_demo` | 좌우 회전과 중앙 보석의 이동·회전·크기 변경을 반복한다. 자동 시연은 완료 처리를 하지 않는다. |
| `/qfxexample prism` | 광원이 거울을 거쳐 삼각기둥으로 들어간다. 좌우 입력으로 거울을 5°씩 움직인다. 세 색을 한 수신판에서 관찰할 수 있다. |
| `/qfxexample prism_water` | 같은 실험을 수면 위에 표시한다. 발밑 바로 아래가 수면이 되도록 시작한다. 반사 중심은 7블록 북쪽이다. |
| `/qfxexample turn status` | 일치율, 정답 여부, 이동 여부, 판정 작업 시간, 광선 경로와 잘림 여부를 확인한다. |

<details><summary>그림자 퍼즐 해법</summary>

초기 상태에서 왼쪽 두 번, 오른쪽 세 번. 180° 회전 대칭인 두 조형물의 그림자가 같은 방향으로 겹치면 판정이 완료된다. 광원과 패널 사이의 실제 블록도 점수에 포함된다.

</details>

### 게임 모드에서 사용하기

위 예제에서 `scene`, `at`, `audience`, `player`, `t`를 준비한 뒤 아래처럼 배치한다. `Optics`와 광학 오브젝트는 서버 스레드에서 다룬다. 게임 세션별로 인스턴스를 만들고 입력과 권한은 호출자가 검사한다.

```java
var bench = new qfx.Optics(qfx.OpticalTerrain.loaded(player.level()));
var origin = new net.minecraft.world.phys.Vec3(at.x(), at.y(), at.z());
var mirror = new qfx.OpticalObject.Pose(
    origin.add(-3, 2, -6), new net.minecraft.world.phys.Vec3(2, 2, .1), -45, 0, 0);
bench.put(1, new qfx.OpticalObject(qfx.OpticalObject.Kind.MIRROR, mirror, 0xaaffff));
var crystal = new qfx.OpticalObject.Pose(
    origin.add(0, 2, -5.93), new net.minecraft.world.phys.Vec3(1.72, 2.38, 1.49));
bench.put(2, new qfx.OpticalObject(qfx.OpticalObject.Kind.PRISM, crystal, 0x66ccff, 1.425, .096));
bench.beam(1, new qfx.BeamTrace.Ray(origin.add(-3, 2, -2),
    new net.minecraft.world.phys.Vec3(0, 0, -1), 0xffffff, 24));
bench.light(1, new Tracks.Light(new Point(at.x(), at.y()+4, at.z()-3), 0x86cbff, 10, 1.3));
var projection = scene.optics(new Tracks.Scope(15, t, 600, audience), bench);
bench.animate(1, mirror.rotate(-40, 0, 0), t+40, 12);
```

- 게임 틱에서 `bench.advance(fx.now())`를 먼저 호출한다. 같은 틱에 다시 호출해도 같은 포즈가 나온다. 이 호출은 게임의 판정 시점을 고정한다. 시청자가 있을 때 엔진도 표시 직전에 시계를 진행한다. 낮은 품질이나 시청자가 없는 상황에서도 게임이 사용하는 시계는 계속 진행해야 한다.
- `put`, `transform`, `animate`, `stop`, `remove`로 물체를 제어한다. `Pose`는 월드 중심, 전체 크기, yaw·pitch·roll 각도다. `move`는 목표 절대 좌표, `resize`는 목표 전체 크기를 받는다. `animate`는 각 축의 최단 회전과 부드러운 가감속을 사용한다. 계속 움직일 때는 틱 단위로 새 포즈를 전송한다. 정지 상태에서는 변경된 표만 보낸다. 이 제어는 전용 광학 물체 5종에 적용한다. 임포트 리그는 기존 `motion`으로 재생한다.
- `BLOCK`은 차광체, `MIRROR`는 유한한 평면 거울, `PRISM`은 로컬 XZ 삼각형을 Y 방향으로 늘린 삼각기둥, `PANEL`은 로컬 +Z 면을 사용하는 수신판이다. `EMITTER`는 빛의 출발점을 표시하고 광로를 가리지 않는다. 광선과 조명은 별도로 등록한다. 거울은 양쪽 넓은 면에서 광선을 반사하고 테두리에서는 흡수한다. 거울 표면의 광택은 시각 효과다. 방 전체를 거울 안에서 재귀적으로 그리지는 않는다.
- `visibility`는 두 지점 사이의 직접 가시성이다. `sampleColor`는 `bench.light`로 등록한 점·원뿔·돔 광원의 선형 입사량을 반환한다. `isInShadow`는 닿을 수 있는 광원이 모두 가려진 경우에만 참이다. `isIlluminated`로 실제 도달 여부를 확인한다. 표면색·자동 효과광·톤 매핑과 화면 픽셀 밝기는 판정에 넣지 않는다. 리그나 플레이어로 정답을 막으려면 게임에서 대응하는 광학 물체를 갱신한다.
- `paths()`는 화면에 그리는 유한한 광선 목록이다. `traceBeam`은 개별 광선을 최대 128구간까지 조사한다. 플레이 목표가 보이는 광선을 기준으로 한다면 `paths().truncated()`를 확인하고 `beamHits(center, radius, channels)`를 사용한다. `channels`는 허용 색상의 비트 마스크다. 예를 들어 `0xff0000`은 빨강이 포함된 빛을 감지한다. 각 경로에서 `objectId`, `event`, RGB, 남은 광량, 양 끝점을 확인할 수 있다.
- 굴절은 공기와 단일 프리즘의 두 경계에서 스넬 법칙으로 계산한다. 굴절률은 R·G·B에 각각 `index-dispersion`, `index`, `index+dispersion`이다. 예제는 시각적 분리를 위해 차이를 확대했다. 전반사, 거리, 반사 횟수와 광량 감쇠를 처리한다. 겹쳐 놓은 여러 매질이나 파동 간섭은 지원 범위 밖이다.
- `silhouette(source, panelId)`는 가림만 측정하는 48×48 마스크다. 입사각과 밝기 조건은 따로 검사한다. `scan(source,panelId).step(8)`을 사용할 때는 같은 Scan 객체를 보관해 틱마다 8줄씩 진행한다. 결과가 비어 있으면 판정을 보류한다. 물체·광원·지형이 바뀌면 미완료 표본을 무효화한다. `shadowCoverage`는 교집합 크기를 합집합 크기로 나누며 빈 마스크 두 장은 0이다. `target`과 `feedback`은 수신판 문양과 진행 상태를 표시한다.
- `OpticalTerrain.loaded`는 로드된 지형의 반 블록 마스크를 사용한다. 청크를 강제로 불러오지 않는다. 직접 만든 지형 제공자는 변경 시 `revision()`을 증가시키거나 `bench.invalidate()`를 호출한다. 빈 공간에서 수학 검사만 할 때는 `new Optics()`를 사용한다.
- 관객당 활성 광학 장면 하나, 물체 12개, 표시 광선 16구간, 직접광 16개까지 지원한다. 광원 예산은 다른 Chroma 효과와 공유한다. 한 광선의 거리 한도는 128블록, 센서 시선은 256블록이다. 장면 원점은 관객에서 64블록 이내로 잡고 조명과 장치를 가까이 배치한다. 카메라 기준 511블록 밖의 물체·광로가 있으면 해당 광학 레이어를 생략한다. 수면 반사는 한 번만 계산하는 근사 표현이다.
- SAFE·VANILLA, 서버 과부하 보호, 팩 미적용, 차광 비활성화에서는 필수 시각 단서가 보이지 않을 수 있다. 플레이에 필요한 정보에는 별도 신호를 제공한다. 관객이 알면 안 되는 공간의 광로와 마스크는 전송하지 않는다. 게임이 끝나면 `scene.close()`로 모든 표시를 해제한다.

## 개인 리그를 추가하기

도구 ZIP 안의 `tools/`와 `rigs/`를 한 디렉터리에 유지한다. Python 3과 NumPy, Pillow가 필요하다. 추가 원본은 별도 폴더에 모은다. 신뢰하는 자산만 오프라인에서 변환한다.

```sh
python3 tools/bake.py /path/to/26.3/minecraft-client.jar --engine build/my-scene.zip --rigs ./my-rigs
unzip -p build/my-scene.zip qfx-rigs.json
```

`.glb`, `.gltf`, `.bbmodel`의 파일명과 클립명이 키가 된다. 선택적으로 같은 이름의 `.qfx.json`에 `{"scale":0.8,"offset":[0,0.12,0]}`를 넣는다. glTF 1단위와 Blockbench 16단위가 1블록이다. 상위 4개 관절 가중치를 정규화한다. 관절 64개, 삼각형 8,192개, 재질 4개, 클립별 시트 1,024² 한도 내에서도 프레임과 모프·보조 맵에 따라 분리가 필요할 수 있다. 그림자 프레임 합계는 1,024개, 클립은 255개 이하다. 내장 자산도 이 예산을 사용한다.

서버 시작 옵션에 `-Dqfx.enginePack=/absolute/path/my-scene.zip`을 넣으면 독립 엔진이 해당 ZIP의 등록표와 렌더 자산을 함께 사용한다. 이 ZIP은 Polymer 입력이다. 클라이언트에 그대로 전송하지 않는다. 0.16 및 0.17 사용자 ZIP은 0.18 도구로 재생성한다. 서버가 구형 ZIP에서 그림자용 항목을 찾지 못하면 초기화를 중단한다.

## Polymer AutoHost와 확인 절차

호스팅 공급자와 수락 정책은 서버 운영자가 선택한다. QFX는 `auto-host.json`을 덮어쓰거나 팩 승인 응답을 기다리지 않는다. `polymer:external`을 쓸 때는 [설정 예시](examples/engine/auto-host.external.json)의 `settings.address`를 실제 기본 주소로 정한다. `polymer/qfx-export/` 안의 내용을 그 주소 아래에서 제공한다. `-Dqfx.polymerExportDir=/srv/www/pack`으로 로컬 출력 위치를 지정할 수 있다. 파일 이름은 `polymer/resources+<SHA-1>.zip` 또는 해시 옵션을 끄면 `polymer/resources+pack.zip`이다. 외부 호스트 전송은 운영 환경에서 담당한다.

QFX는 `assets/minecraft/shaders/core/item.vsh`, `item.fsh` 및 `assets/minecraft/atlases/items.json`을 사용한다. 다른 모드가 같은 파일을 바꾸면 최종 Polymer ZIP에서 실제 셰이더와 아틀라스 소스를 비교한다. 별도의 후처리 패킷을 쓰는 기능과도 카메라 소유권을 맞춘다.

내장 DisplayHUD를 위해 팩 생성 중 기존 HUD 정점 처리를 유지하고 나머지 아이템에 QFX 디스패치를 적용한다. 로그에서 `QFX composed DisplayHud and world item shaders`를 확인한다. 화면 고정 아이템이 카메라를 따라 움직이지 않는지, QFX만 종료해도 HUD가 유지되는지 테스트한다. 다른 버전·셰이더의 자동 합성은 보장하지 않는다. 특히 GameTime을 바꾸는 선택형 FOV 효과는 포즈와 충격파의 시계를 함께 확인한다.

독립 예제에서 운영자가 수면 위에서 `/qfxexample water` 또는 `/qfxexample mirror`를 실행하고 뒤로 물러난다. `stats`, `safe`, `high`, `stop`으로 개별 상태를 확인한다. 자동 종료는 600틱이다. 한 명만 선택하고 다른 계정에 표시가 없는지, 블록 수정 후 팩을 다시 받지 않는지, 종료·차원 변경 후 노드가 사라지는지 검사한다. 실클라이언트의 장면 캡처와 프레임 분포, 서버 틱을 구분해서 기록한다.
