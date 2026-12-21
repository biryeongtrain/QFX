# QFX Engine 0.19.0 · Fabric 26.3

[인게임 측정과 한계](qa/QFX-0.19.md) · [0.19 화면과 소리 사용법](MEDIA.md) · DisplayHUD, RGB 지도, ShaderFX, 카메라와 시네마틱, 한글 대화창, 스킨, OGG 음악을 통합했다. `Qfx.media(server)`로 재생과 편집 서비스를 얻는다. 별도 minigame-lib JAR은 제거한다. [원본 및 라이선스 고지](THIRD-PARTY.md)를 확인한다.

QFX는 Fabric 서버 모드가 **어느 공간에서, 누가, 언제까지 무엇을 볼지** 지정하는 Java 라이브러리다. 서버는 장면과 광학 판정을 관리하고, 클라이언트는 Polymer가 전달한 리소스팩으로 리그 애니메이션, 비, 조명, 그림자와 반사를 그린다. 플레이어가 QFX 모드를 설치할 필요는 없다.

[설치](#install) · [장면 수명](#scene) · [품질과 부하 보호](#quality) · [리그](#rig) · [비와 충격파](#effects) · [조명과 그림자](#light) · [수면 반사](#surface) · [광학 판정](#optics) · [성능 실측](#cost) · [운영 점검](#ops) · [프로젝트 스킬](#skill)

| 만들려는 기능 | 처음 호출할 API | 먼저 정할 것 |
|---|---|---|
| 캐릭터가 공격하고 착지점에서 파동이 퍼짐 | `motion` → `impact` + `wave` | 리그 원점, 서버의 타격 틱, 반경 |
| 색광이 벽에서 끊기고 움직이는 대상이 그림자를 드리움 | `light` 또는 `moveLight` + `caster` | 빛의 범위, 그림자를 공개할 대상 |
| 실제 물에 주변 지형과 캐릭터가 비침 | `play(scope, new Surface(...))` | 수면 바로 위의 블록 좌표와 영역 |
| 거울과 프리즘에서 갈라진 빛으로 문을 엶 | `Optics.beam` → `paths` → 수신판 검사 | 광로의 끝점, 채널, 최소 세기 |
| 물체를 돌려 그림자 문양을 맞춤 | `animate` → `advance` → `scan` | 목표 마스크와 틱당 검사 행 수 |
| 저사양 관객의 연출을 줄임 | `quality`, `chromaShadows`, `stats` | 화면 효과가 사라져도 전달할 필수 신호 |

**판정의 기준을 먼저 정한다.** 타격과 피해는 게임의 서버 시계로, 광선과 가림은 `Optics`로 계산한다. `Handle.active()`는 예약이 살아 있다는 뜻이다. 팩 적용, 화면 표시, 공격 성공을 보증하지 않는다. 일반 QFX 조명은 월드의 블록 밝기나 몹 생성 규칙을 바꾸지 않는다.

<a id="install"></a>
## 1. 서버 모드에 연결하기

`kim.biryeong:qfx-engine:0.19.0+26.3`은 `https://repo.biryeong.kim/releases/`에 게시됐다. [메타데이터](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/maven-metadata.xml) · [엔진 JAR](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3.jar) · [소스 JAR](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3-sources.jar) · [제작 도구와 예제 ZIP](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3-tools.zip)

검증 조합은 Minecraft Java 26.3, JDK 25, Fabric Loader 0.20.1, Fabric API 0.164.0+26.3, Polymer Bundled 0.18.8+26.3이다. 기존 Loom 프로젝트의 `build.gradle`에 다음을 합친다. 저장소를 이 모듈에만 한정하면 다른 의존성의 검색 순서가 바뀌지 않는다.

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

게임 모드의 `fabric.mod.json`에는 기존 `depends`에 아래 항목을 추가한다.

```json
{
  "depends": {
    "qfx-engine": ">=0.19.0+26.3 <0.20"
  }
}
```

1. 서버 `mods/`에 게임 모드, 엔진 JAR, Fabric API, Polymer Bundled를 넣는다. `implementation`만으로 서버에 JAR이 복사되지는 않는다. 게임 JAR에 엔진을 포함하려면 `dependencies`에 `include 'kim.biryeong:qfx-engine:0.19.0+26.3'`을 추가하고 독립 엔진 JAR은 뺀다.
2. 기존 `config/polymer/auto-host.json`의 공급자와 배포 정책을 유지한다. QFX가 Polymer 생성 과정에 자산을 등록한다. Chroma 셰이더도 포함되어 있으므로 원본 Chroma 팩을 따로 겹치지 않는다.
3. `polymer:external`이면 생성된 `polymer/qfx-export/` **안의 상대 경로 그대로** 웹 루트에 배포한다. 예를 들어 `settings.address`가 `https://cdn.example.org/mc`라면 해시 사용 시 `https://cdn.example.org/mc/polymer/resources+<SHA-1>.zip`을 제공한다. 해시를 끄면 파일명은 `resources+pack.zip`이다. [Polymer 배포 절차](POLYMER.md)
4. 접속 시 팩 제안은 AutoHost가 맡는다. 운영자가 다시 제안할 때만 `fx.requestPack(player)`를 호출한다. `ready`는 폐기 예정이며 연결 상태만 반환한다. 팩을 거절한 플레이어에게도 서버는 연출을 전송할 수 있다.

이 저장소는 `qfx-engine` 라이브러리만 빌드한다. 월드 생성, HUD 구성과 게임 규칙은 소비 모드가 담당한다. 이전 데모 모드 `qfx`는 제거한 뒤 설치한다. [독립 예제](examples/engine/)는 별도 프로젝트이며 엔진 JAR에 포함되지 않는다.

소스에서 빌드하려면 JDK 25와 NumPy·Pillow가 설치된 Python 3 환경에서 `./gradlew build`를 실행한다. Python 경로는 `QFX_PYTHON`으로 지정할 수 있다. 서버 JAR은 `qfx-engine/build/libs/`, 제작 도구 ZIP은 `qfx-engine/build/distributions/`에 생성된다. [로컬 검증 절차](qa/README.md)에서 현재 소스로 빌드한 엔진을 소비 프로젝트에 연결할 수 있다. 공개 Maven 링크는 게시된 릴리스를 가리킨다.

<a id="scene"></a>
## 2. 한 방의 시작부터 종료까지

게임의 방 객체가 `RoomFx` 하나를 소유하도록 한다. 아래 코드는 파일 하나로 컴파일할 수 있다. **이후 Java 블록은 이 클래스의 마지막 닫는 중괄호 앞에 추가할 멤버**다. 호출은 모두 서버 스레드에서 한다. 시각은 `fx.now()`로 통일한다. 이 값은 오버월드의 `getGameTime()`이며 20 TPS에서 20틱이 1초다.

```java
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import qfx.*;
import qfx.BudgetModel.Tier;
import qfx.OpticalObject.Kind;
import qfx.OpticalObject.Pose;
import qfx.Tracks.*;
import qfx.VisualApi.*;

final class RoomFx implements AutoCloseable {
    final EffectBus fx;
    final Tracks scene;
    final List<Viewer> audience;
    final Point center;
    private long sequence;

    RoomFx(ServerPlayer player, UUID roomId, long generation, Point center) {
        var level = player.level();
        this.fx = Qfx.effects(level.getServer());
        this.center = center;
        var key = new Key(roomId, generation, level.dimension().identifier().toString());
        this.audience = List.of(fx.viewer(player, Role.OBSERVER));
        this.scene = fx.open(key, center);
    }

    long nextId() { return sequence++; }

    Scope scope(int ticks) {
        return new Scope(nextId(), fx.now(), ticks, audience);
    }

    void leave(Viewer viewer) {
        scene.detach(viewer.id(), viewer.connectionEpoch());
    }

    @Override public void close() { scene.close(); }
}
```

| 게임에서 호출할 시점 | 호출과 처리 |
|---|---|
| 서버 시작 완료 후, 플레이어 접속과 레벨 진입이 끝났을 때 | `Qfx.effects(server)`로 현재 서버의 `EffectBus`를 얻는다. 비동기 저장 작업에서 돌아오면 `server.execute(...)`로 복귀하고 플레이어가 여전히 같은 접속인지 확인한다. |
| 로비에서 장면 진입을 예상할 때 | `Qfx.effects(server).prepare(player)`를 한 번 호출한다. HIGH·SHOW에서 최대 16틱 동안 `live`·`cast` 경로를 준비한다. 장면이 먼저 시작하면 양보한다. 이미 준비 중이거나 트랙이 활성화됐거나 과부하 상태면 거절될 수 있다. 반환값은 준비 요청의 수락 여부다. |
| 방에 입장할 때 | `new RoomFx(player, roomId, round, center)`를 보관한다. 동일한 `Key`를 다시 열면 기존 장면이 돌아온다. 열린 동안 기준점은 고정된다. 같은 키에 별도 래퍼 두 개를 만들면 ID가 충돌한다. |
| 라운드 중 | `Scope(id, start, duration, audience)`의 유효 구간은 `[start, start + duration)`이다. 시작 시각을 미래로 주면 예약된다. QFX는 서버 틱 끝에 시계를 읽으므로 마지막 틱 이후에 도착한 요청은 재생되지 않는다. |
| 효과 하나를 취소할 때 | 반환받은 `Handle`에 `close()` 또는 `stop(End.CANCELLED)`를 호출한다. 이미 종료된 핸들을 다시 닫아도 된다. |
| 관전 해제·권한 상실 | `leave(viewer)`로 이 접속을 기존 예약에서 제거한다. **이후 요청의 관객 목록에서도 직접 제외**한다. 위 단일 관객 구현은 플레이어가 떠나면 방 전체를 닫는 편이 간단하다. |
| 방 전환·게임 종료 | `close()` 또는 `fx.stop(scene.key())`로 정리한다. 비동기 종료 통지에는 `scene.revoke(expectedGeneration)`을 사용하면 세대가 다른 장면을 닫지 않는다. |

**이벤트 ID는 모든 종류의 트랙이 공유한다.** 같은 ID를 다시 보내면 기존 핸들이 돌아오거나 이미 끝난 요청으로 무시된다. 같은 ID로 위치와 색을 덮어쓸 수 없다. 새 이벤트에만 `nextId()`를 쓰고, 재전송은 처음 할당한 ID를 보관해 쓴다. 장면은 종료 전까지 사용한 ID를 기억하므로 장시간 서버 전체를 한 장면으로 유지하지 않는다.

여러 명에게 보낼 때는 권한을 확인한 뒤 각 접속에서 `fx.viewer(player, role)`를 얻어 같은 `Scope`에 넣는다. `SOURCE`, `TARGET`, `ALLY`, `OBSERVER`는 역할 표시다. 접근 권한은 게임이 검사한다. 동일 UUID와 접속 세대는 첫 역할로 한 번만 전송된다. 재접속·리스폰·차원 이동 후에는 새 `Viewer`를 얻고 남은 연출을 새 ID로 예약한다. 기존 목록에 관객을 추가해도 이미 시작한 효과는 재생되지 않는다.

[접속 및 장면 처리](qfx-engine/src/main/java/qfx/EffectBus.java) · [예약과 중복 제거](qfx-engine/src/main/java/qfx/Director.java) · [공개 트랙 정의](qfx-engine/src/main/java/qfx/Tracks.java)


<a id="quality"></a>
## 3. 관객별 품질과 자동 부하 보호

`fx.quality(player, Tier.HIGH, false)`가 기본 설정이다. 플레이어가 설정을 바꿀 때만 다시 호출한다. 방 하나의 설정이 아니라 **해당 접속의 모든 장면에 적용**된다. 재접속 시 저장한 선호도를 다시 적용한다.

```java
void configure(ServerPlayer player, Tier tier, boolean reduceMotion, boolean shadows) {
    fx.quality(player, tier, reduceMotion);
    fx.chromaShadows(player, shadows);
}
```

| 관객 한 명의 동시 예산 | VANILLA / SAFE | HIGH | SHOW |
|---|---:|---:|---:|
| 근거리 리그 슬롯, 최대 12블록 | 0 | 2 | 3 |
| 중거리 리그 슬롯, 최대 32블록 | 0 | 14 | 13 |
| 비 쿼드 | 0 | 2,048 | 4,096 |
| 타격 파편과 충격파가 공유하는 쿼드 | 0 | 512 | 1,024 |
| Chroma 광원 합계 | 0 | 16 | 32 |
| 활성 반사면 / 광학 장면 | 0 / 0 | 1 / 1 | 1 / 1 |

- **거리와 순서**. 같은 접속에 들어온 모든 장면이 표의 예산을 나눈다. 리그는 가까운 순서로 고르고 같은 거리에서는 내부 등록 순서를 사용한다. 근거리 슬롯에서 밀린 리그도 중거리 슬롯을 쓸 수 있다. 광원은 활성 트랙 순서대로 채운다. 중요한 조명을 먼저 등록하고 순간광이 쓸 자리를 남긴다.
- **VANILLA와 SAFE**. 0.19.0의 일반 `EffectBus`에서는 둘 다 전용 표시를 내린다. 타격의 바닐라 입자는 남을 수 있고 활성 시간도 계속 흐른다. HIGH로 복귀하면 남은 트랙을 다시 투영한다. 이미 한 번 발생한 신호를 재발행하지 않는다.
- **움직임 감소**. 세 번째 인자를 `true`로 주면 비, 타격 파편, 파동, 이동광과 타격·파동 광원이 빠진다. 고정광, 광학 장치와 리그는 계속 표시될 수 있다. 광과민 사용자를 위한 전체 효과 해제가 필요하면 SAFE도 제공한다.
- **리그 후보가 7개 이상**이면 비와 파편 예산이 반으로 줄어든다. 최종 선별 전 후보 수를 기준으로 하므로 멀리 있는 리그도 영향을 준다. 사용하지 않는 트랙은 닫는다.
- **서버 압력**. 20틱마다 최근 20틱 중 두 번째로 긴 시간을 본다. 40ms 초과가 2회 연속이면 보호 상태로 진입하고, 34ms 미만이 5회 연속이면 복귀한다. 리그는 근거리 1개와 중거리 2개, 파편은 최대 128쿼드로 낮아진다. 비와 카메라 기반 조명·반사·광학 투영이 중단된다. 호스트에서 수행하는 광선 및 그림자 판정은 직접 조절해야 한다.

이 보호 장치는 클라이언트 FPS를 읽지 않는다. 서버 틱이 정상이고 특정 플레이어의 화면만 느리면 그 접속에서 SHOW → HIGH, 비 감소, 반사면 제거 순으로 한 항목씩 측정한다. [선별 기준과 임계값](qfx-engine/src/main/java/qfx/Plan02.java)

<a id="rig"></a>
## 4. GPU 스키닝과 커스텀 리그

`motion`은 하나의 고정 원점에 준비된 클립을 재생한다. 서버가 리그와 시작 시점을 보내면 클라이언트 셰이더가 각 프레임의 정점을 계산한다. 같은 모션을 매 틱 재요청하면 시작 시각이 겹치고 리그 슬롯을 소모한다. 클립을 교체할 때는 이전 핸들을 닫고 새 ID를 쓴다.

```java
Handle playClip(Point origin, String rig, String clip, int ticks) {
    if (!fx.hasClip(rig, clip)) {
        throw new IllegalArgumentException("Unknown QFX clip " + rig + "/" + clip);
    }
    return scene.motion(scope(ticks), origin, rig, clip);
}
```

`playClip(center, "aster", "surge", 60)`은 20 TPS에서 3초 동안 표시한다. 기본 전방은 +Z이며 호출 좌표는 월드 절대 좌표다. `Scope.duration`은 표시 수명이다. 클립 속도를 바꾸거나 캐릭터의 월드 이동을 만들어 주지 않는다. `Action.contactTick`, `socket`, `Actor.appearance`에 값을 넣어도 현재 일반 투영 경로가 타격 판정이나 장비 교체를 실행하지 않는다. 타격은 게임이 정한 틱에 별도로 예약한다.

| 배포 팩의 `rig/clip` | 뼈 | 삼각형 | 원본 길이 | 20 TPS 한 주기 |
|---|---:|---:|---:|---:|
| `aster/hover`, `aster/surge` | 9 | 1,536 | 3초 | 60틱 |
| `helix/reach` | 9 | 1,004 | 4초 | 80틱 |
| `orbit/turn` | 5 | 972 | 4초 | 80틱 |
| `solstice/flare` | 9 | 1,536 | 3초 | 60틱 |

`fx.clips()`는 현재 팩에서 읽은 키를 돌려준다. 내장 절차형 모션 `fx.hasClip("warden", "port:slash")`도 사용할 수 있다. 가져온 리그는 **2,048삼각형 이하**여야 중거리 슬롯에 표시된다. 더 큰 모델은 근거리 슬롯에서 밀리면 사라질 수 있다. `warden`만 별도 중거리 모델을 쓴다.

### 자체 캐릭터를 등록하는 순서

1. `qfx-engine-0.19.0+26.3-tools.zip`을 풀고 `tools/`와 `rigs/`를 유지한다. Python 3에 NumPy와 Pillow를 설치한다.
2. `my-rigs/`에 `.glb`, `.gltf` 또는 `.bbmodel`과 필요한 외부 텍스처를 넣는다. glTF 1단위, Blockbench 16단위가 각각 1블록이다. 원점과 크기는 같은 이름의 `.qfx.json`에 `{"scale":0.8,"offset":[0,0.12,0]}`처럼 지정한다.
3. 아래 명령으로 팩을 굽고 `qfx-rigs.json`에서 실제 등록 키, `durationMs`, `triangles`, `discardedWeightMax`를 확인한다. 관절 가중치는 상위 4개로 정규화한다. 손잡이·관절 경계가 틀어지면 원본 가중치와 원점부터 확인한다.
4. 서버 JVM에 `-Dqfx.enginePack=/absolute/path/my-scene.zip`을 지정하고 재시작한다. 새 클립은 Polymer 합성 팩 배포 후 사용한다. 등록이 끝난 클립을 재생하거나 월드의 블록을 바꿀 때는 팩을 다시 보낼 필요가 없다.

```sh
python3 tools/bake.py /path/to/26.3/minecraft-client.jar --engine build/my-scene.zip --rigs ./my-rigs
unzip -p build/my-scene.zip qfx-rigs.json
```

제작 한도는 관절 64개, 삼각형 8,192개, 재질 4개, 클립 시트 1,024×1,024다. 모프·보조 맵·애니메이션 프레임이 같은 공간을 쓰므로 개별 한도 안에서도 분리가 필요할 수 있다. 팩 전체 그림자 데이터는 내장분을 포함해 1,024프레임, 255클립까지다. [리그 변환기](tools/rig.py) · [Blockbench 변환기](tools/blockbench.py) · [그림자 생성기](tools/shadowmaps.py)

<a id="effects"></a>
## 5. 비, 타격 파편과 충격파

```java
Handle startRain(Point at, int ticks, int seed) {
    return scene.rain(scope(ticks), at, seed, 2048);
}

List<Handle> strike(Point hit, long hitTick, int seed) {
    var burst = scene.impact(nextId(), hitTick, hit, seed, audience);
    var ring = scene.wave(nextId(), hitTick, hit, 12.0, audience);
    return List.of(burst, ring);
}
```

`strike(hit, fx.now() + 8, 73)`을 공격 예고 시 한 번 예약한다. 공격이 취소되면 돌려받은 목록에 `handles.forEach(Handle::close)`를 호출한다. 이미 전송한 바닐라 입자는 회수할 수 없다.

| 호출 | 표시 조건과 실제 비용 |
|---|---|
| `rain` | 원점까지 32블록 미만. 요청은 512~4,096쿼드다. 남은 예산과 요청 중 작은 값을 2의 거듭제곱으로 내린다. 1,500 요청은 최대 1,024다. 같은 시드는 패턴을 유지한다. |
| `impact` | `qfx:stone_impact`를 24틱 예약한다. 시작 시 바닐라 CRIT 입자 9개를 요청하고, 전용 효과는 남은 예산에 따라 512 또는 128쿼드를 쓴다. 2틱 넘게 늦은 시작에는 기본 입자만 요청한다. 정상 시작 시 15틱의 청색 순간광이 따라온다. |
| `wave` | 16틱 동안 수평으로 퍼지는 128쿼드 링이다. 반경은 0.125~24블록, 1/8블록 단위로 반올림한다. 링을 따라가는 광원도 한 슬롯을 쓴다. |
| `emit` / `play` | 독립 엔진의 일반 입자 레시피는 `rain`, 타격 큐는 `qfx:stone_impact`다. 임의 이름을 넣어도 새로운 셰이더나 입자가 자동 등록되지 않는다. |

파편과 링도 관객에서 32블록 미만일 때만 나온다. 첫 링이 128쿼드를 선점해 HIGH에서 한 번에 파동과 타격을 요청하면 512 중 384가 남고, 파편은 128 버전을 선택한다. SHOW는 첫 링 이후 896이 남아 512 버전을 쓸 수 있다. 화면에 32블록 밖의 파동은 없어도 광원은 별도 64블록 규칙에 따라 남을 수 있다.

서버도 같은 속도로 판정하려면 반경 12의 경우 8틱 뒤 6블록, 16틱 뒤 12블록에 도달하도록 한다. 틱마다 이전 반경과 현재 반경 사이를 통과한 대상만 처리하고 공격 ID별로 중복 피해를 막는다. 마지막 경계 판정은 서버가 직접 처리한다. 시각 트랙은 16틱째 만료된다.


<a id="light"></a>
## 6. Chroma 색광과 동적 그림자

빛 자체는 `Light`로 정의하고 수명은 `Scope`로 준다. 아래 세 메서드는 독립적으로 호출할 수 있다. `castShadow`를 쓸 때는 대상이 보이는 관객에게만 권한을 주고, 같은 시간대에 Chroma 광원도 활성화한다.

```java
Handle spotlight(Point at, int ticks) {
    var light = new Light(at, 0xffbd68, 10, 1.25, Shape.SPOT, 0, 35);
    return scene.light(scope(ticks), light);
}

Handle travelingLight(Point from, Point to) {
    return scene.moveLight(scope(30), new Light(from, 0x74d9ff, 7, 1.1), to);
}

Handle castShadow(UUID livingEntity, int ticks) {
    return scene.caster(scope(ticks), livingEntity);
}
```

| 인자 | 의미와 경계 |
|---|---|
| `origin` / `rgb` | 월드 좌표와 `0xRRGGBB`. 알파 채널은 넣지 않는다. |
| `radius` / `intensity` | 반경 0.25~48블록, 세기 0 초과 4 이하. 전송 시 반경은 1/4블록, 세기는 약 1/63 단위다. |
| `POINT` / `DOME` | 네 인자 생성자는 모든 방향으로 퍼지는 점광원이다. 돔은 아래쪽 반구를 비춘다. |
| `SPOT_NARROW` / `SPOT` / `SPOT_WIDE` | 좁은 순서대로 선택한다. Minecraft 기준 도 단위로 yaw 0은 +Z, pitch 양수는 아래쪽이다. pitch 범위는 −90~90°다. |
| `moveLight` | 점광원만 허용한다. 1~255틱, 각 축 이동량의 절댓값은 15.875블록 이하, 1/8블록 단위다. 더 긴 경로는 시작 틱을 이어서 여러 구간으로 예약한다. |

**시작점과 반경을 구분한다.** 일반 광원은 시작점이 플레이어로부터 64블록 안에 있어야 후보가 된다. 이동광이 나중에 관객 쪽으로 들어와도 시작점으로 선별한다. 고정광과 이동광, 광학 장면의 직접광, 순간광과 링이 한 목록에 들어간다. `light`에 같은 색을 여러 번 제출해도 자동으로 합쳐지지 않는다. 색이나 반경을 바꿀 때는 기존 핸들을 닫고 한 번 교체한다.

### 그림자 경로를 선택하는 법

| 무엇이 빛을 막는가 | 활성화 방법 | 정밀도와 비용 |
|---|---|---|
| QFX 리그 | `motion`만 등록 | 선별된 최대 16개 포즈가 기본 방향광 그림자에 참여한다. Chroma 조명에는 포즈별 거리장을 사용한다. 같은 리그를 `caster`로 중복 등록할 필요가 없다. |
| 플레이어·몹·갑옷 거치대 | `scene.caster(scope, uuid)` | 관객당 최대 16개. 바운딩 박스로 만든 캡슐이므로 장비·무기 모양까지 재현하지 않는다. 같은 차원, 32블록 이내, 생존, 비관전, 보이는 대상이어야 한다. 본인 외에는 실제 추적 중인지도 검사한다. |
| 벽·바닥·닫힌 문 | 기본 활성. 접속별 `fx.chromaShadows(player, true)` | 블록의 위·아래 절반을 구분한다. 일반 유리와 물은 투과하고 차광 유리와 닫힌 문은 막는다. 복잡한 계단·울타리 형상과 얇은 물체에는 오차가 있다. |
| 광학 장치 | `Optics.put` 후 `scene.optics` | 불투명 장치는 광학 장면에서 별도로 가린다. 기믹 판정은 `visibility` 또는 `scan`으로 읽는다. |

`fx.chromaShadows(player, false)`는 이 접속의 로컬 광원 차광 데이터 전송을 해제한다. 빛이 벽을 통과할 수 있고 RenderScale의 깊이 복원도 제한된다. 기본 방향광 그림자와 별도 `Surface`는 개별 경로다. **비공개 지형이 있는 방에서는 관객을 등록하기 전에 차광을 끄고 반사면도 보내지 않는다.** 화면 밖 지형 데이터도 클라이언트에 도달하기 때문이다.

[광원 인코딩](qfx-engine/src/main/java/qfx/Chroma.java) · [차광 마스크와 생명체 검사](qfx-engine/src/main/java/qfx/ShadowField.java) · [누광 실험](qfx-engine/SHADOW-QA.md)

<a id="surface"></a>
## 7. 수면과 평면 반사

```java
Handle reflect(Point abovePlane, int radius, boolean water, int ticks) {
    return scene.play(scope(ticks), new Surface(abovePlane, radius, water));
}
```

- **실제 물**. 물 블록의 Y가 63이라면 `reflect(new Point(32, 64, 8), 16, true, 600)`을 호출한다. 원점을 블록 좌표로 내린 후 바로 아래 한 층에서 물을 읽는다. 여러 높이의 수면을 한 평면으로 추적하지 않는다.
- **수평 거울**. `water=false`는 물이 없어도 평면을 투영한다. 광선의 방향을 바꾸는 거울은 별도로 `Kind.MIRROR`로 등록한다.
- **중복과 전환**. 관객과 64블록 이내인 활성 표면 중 먼저 선택된 하나만 사용한다. 방을 옮길 때 이전 표면의 핸들을 닫는다. 같은 기준점의 광학 장면과 함께 사용하면 장치와 광선도 수면에 반사된다.
- **변경 반영**. 일반 블록 변경은 엔진이 감지한다. 다른 모드가 통상적인 블록 갱신 경로를 우회했다면 서버 스레드에서 실제로 바뀐 위치에 `Qfx.changed(level, blockPos)`를 호출한다. 반사, 차광 캐시, 로드 지형을 참조하는 광학 판정을 갱신한다.

### 반경이 비용을 바꾸는 방식

`radius`는 6~24의 정수다. 반사용 지형의 가로·세로는 각각 `2 × radius`이고 높이는 원점부터 24블록이다. 중앙의 **물 확인 영역**은 한 변이 `2 × floor(radius / 2)`인 정사각형이다. 반경 16을 지정하면 주변 지형 32×32와 물 16×16을 읽는다.

| 반경 | 지형 영역 | 물 확인 영역 | 교차하는 8×8 페이지 | 한 번씩 읽는 데 필요한 최소 작업 틱 |
|---:|---:|---:|---:|---:|
| 8 | 16×16×24 | 8×8 | 4 | 1 |
| 16 | 32×32×24 | 16×16 | 16 | 4 |
| 24 | 48×48×24 | 24×24 | 36 | 8 |

표의 마지막 열은 이 영역만 작업하고 한 틱에 5페이지를 끝낸다는 **계산상 하한**이다. 서버 전체가 최대 5페이지를 공유하고 한 페이지를 마친 뒤 누적 0.7ms가 넘으면 그 틱의 작업을 멈춘다. 0.7ms는 선점형 시간 제한이 아니다. 같은 레벨·정수 원점·반경·물 모드의 관객은 스캔을 공유하지만 전송은 접속마다 발생한다.

화면 밖 블록은 서버가 전달한 블록 상태와 면별 좌표로 클라이언트의 스프라이트를 읽는다. 표면마다 면 재질 191개(코드 1~191)와 텍스처 슬롯 128개를 관리하고, 수용량이 부족하면 지도 색상으로 대체한다. [재질 팔레트](qfx-engine/src/main/java/qfx/TerrainMaterials.java)에서 실제 교체 조건을 확인할 수 있다. 스캔 때문에 청크를 강제로 로드하지 않는다. 미로딩 지형이나 임의의 모드 블록까지 화면과 동일하게 반사된다고 가정하지 않는다. [지형 스캔](qfx-engine/src/main/java/qfx/TerrainField.java) · [공유 및 전송](qfx-engine/src/main/java/qfx/LiveSurface.java)

<a id="optics"></a>
## 8. 직접광, 광선, 그림자를 게임 규칙으로 쓰기

먼저 **어떤 빛으로 판정할지** 정한다. 빛줄기가 수신판을 맞혔다는 사실과 공간의 한 점이 밝다는 사실은 서로 다른 질의다.

| 질문 | 입력 | 서버에서 읽을 값 |
|---|---|---|
| 이 좌표를 어떤 색 조명이 비추는가 | `bench.light(id, light)` | `sampleColor(sensor)`, `isIlluminated(sensor)` |
| 두 점 사이에 장애물이 있는가 | 광원 위치와 센서 위치 | `visibility(source, sensor)`. 범위·원뿔·밝기는 검사하지 않는다. |
| 빛이 닿을 거리인데 모두 막혔는가 | 광학 장면의 직접광 | `isInShadow(sensor)`. 후보 광원이 전혀 없는 암실에서는 거짓이다. |
| 광선이 센서 근처를 지나가는가 | `bench.beam(id, ray)` | `beamHits(center, radius, channels)`. 지정한 비트 중 하나라도 겹치면 통과한다. |
| 어느 판에 어떤 색이 도착했는가 | 같은 광선 | `paths().segments()`의 `event`, `objectId`, `rgb`, `power` |
| 그림자 윤곽이 목표와 일치하는가 | 광원 좌표와 `PANEL` | `scan`, `shadowCoverage`, `matchesSilhouette` |

`scene.light`는 연출용이다. `bench.light`는 직접광 판정에 쓰이고 `scene.optics`가 활성화되면 표시 광원 목록에도 들어간다. `beam`은 광선을 추적한다. 광선이 빛나 보여도 `sampleColor`에는 자동 합산되지 않는다. 같은 지점에 직접광도 필요하면 `bench.light`를 따로 등록하고 두 곳에 중복 제출하지 않는다.

### 8.1 판정 공간과 표시를 연결한다

```java
Optics inWorld(ServerPlayer player) {
    return new Optics(OpticalTerrain.loaded(player.level()));
}

Handle display(Optics bench, int ticks) {
    return scene.optics(scope(ticks), bench);
}

static Point point(Vec3 v) { return new Point(v.x, v.y, v.z); }

static boolean yellowAt(Optics bench, Vec3 sensor) {
    Vec3 rgb = bench.sampleColor(sensor);
    return rgb.x >= 0.35 && rgb.y >= 0.35 && rgb.z < 0.10;
}
```

판정 공간은 방마다 한 번 만든다. `Optics bench = inWorld(player)`로 연결한 뒤 장치를 놓고 `display(bench, 600)`을 한 번 호출한다. `new Optics()`만 쓰면 실제 블록을 무시하므로 지형이 없는 단위 검사에 적합하다. 생성한 스레드에서만 접근하고 게임 틱마다 **판정 전에** `bench.advance(fx.now())`를 호출한다. 화면이 꺼진 관객만 있을 때도 게임이 시계를 진행해야 한다.

`sampleColor`의 반환값은 R·G·B 선형 입사량이다. 재질 색, 노출, 화면의 최종 픽셀과 다르며 여러 광원이 겹치면 1을 넘을 수 있다. 위 0.35와 0.10은 게임이 정한 예시 기준이다. `bench.light(0, new Light(point(redPos), 0xff0000, 8, 1))`처럼 서로 다른 ID에 빨강과 초록을 두면 두 광원의 거리 감쇠와 차광이 각각 반영된다. 판정 지점은 불투명한 수신판 내부를 피해 빛을 받는 면 바로 앞에 둔다.

`OpticalTerrain.loaded`는 로드된 청크의 반 블록 마스크를 쓰고 미로딩 구간은 막힌 것으로 처리한다. 자체 지형은 `OpticalTerrain.mask(x,y,z)`에 하단 1, 상단 2, 전체 3, 빈 공간 0을 반환한다. 변경 때 `revision()`을 올리거나 `bench.invalidate()`를 호출한다. 직접 가시성 검사는 256블록까지다.


### 8.2 유한 거울과 프리즘으로 RGB를 분리한다

아래 코드는 기준점 `base`에 대한 상대 배치다. `Optics`에는 `base.add(...)`로 변환한 절대 좌표가 들어간다. 빈 공간에서 실행하면 거울 반사 1구간, 프리즘 입사 1구간, 내부 RGB 3구간, 출사 후 수신판까지 3구간으로 총 8구간이 나온다.

```java
static void setupPrism(Optics bench, Vec3 base) {
    bench.put(1, new OpticalObject(Kind.MIRROR,
        new Pose(base.add(-4.6, 2.15, -6.8), new Vec3(2.35, 2.55, .105), -45, 0, 0),
        0xb8dcf9));
    bench.put(2, new OpticalObject(Kind.PRISM,
        new Pose(base.add(-.5, 2.15, -6.725), new Vec3(1.72, 2.38, 1.49)),
        0x5cbeff, 1.425, .096));
    bench.put(3, new OpticalObject(Kind.PANEL,
        new Pose(base.add(3.55, 2.15, -10.55), new Vec3(6.6, 4, .15), 45, 0, 0),
        0x26354a));
    bench.beam(0, new BeamTrace.Ray(base.add(-4.6, 2.15, -2.61),
        new Vec3(0, 0, -1), 0xffffff, 23, 1.04, 12));
}

static boolean splitRgbArrived(Optics bench, int panelId) {
    BeamTrace trace = bench.paths();
    if (trace.truncated()) return false;
    int received = 0;
    for (var s : trace.segments()) {
        if (s.event() != BeamTrace.Event.ABSORB || s.objectId() != panelId
                || s.power() < .1) continue;
        received |= switch (s.rgb()) {
            case 0xff0000 -> 1;
            case 0x00ff00 -> 2;
            case 0x0000ff -> 4;
            default -> 0;
        };
    }
    return received == 7;
}
```

`splitRgbArrived(bench, 3)`는 위 흰색 광선에서 분리된 **순수한 세 채널**이 한 판에 모두 도착해야 참이다. 흰색 한 줄기가 곧장 닿는 우회는 거부한다. 섞은 색이 노랑이어야 한다면 이 규칙에서는 빨강 1과 초록 2만 받은 값 `3`을 요구한다. 입력색의 세기가 255보다 작은 퍼즐은 각 채널을 추출해 별도 임계값을 정한다. 판의 어느 위치를 맞혔는지도 중요하면 `s.to()`를 목표점과 비교한다.

- `Kind.MIRROR`의 넓은 두 면만 반사한다. 테두리는 흡수한다. `PRISM`은 로컬 XZ 단면이 삼각형이고 Y축으로 뻗는다. 굴절률은 R·G·B 순서로 `index − dispersion`, `index`, `index + dispersion`이다. 기본값은 1.5와 0.035다. 세 굴절률이 모두 1~3 안에 있고 분산은 0~0.5여야 한다.
- `BLOCK`·`PANEL`은 광선을 흡수한다. `EMITTER`는 광원 위치를 나타내는 물체다. 광선과 직접광은 `beam`과 `light`로 각각 등록한다. 물체의 색은 외관에 쓰인다.
- `Ray`는 방향을 정규화한다. 거리 0 초과 128 이하, 세기 0 초과 4 이하, 추가 진행 횟수 0~32다. 네 인자 생성자는 세기 1, 횟수 12다. 거울 반사마다 세기가 0.955배, 프리즘 투과마다 0.965배, 전반사마다 0.995배가 된다.
- `paths()`는 물체·지형·광로가 그대로일 때 계산 결과를 재사용한다. 등록 가능한 광선은 16개지만 **모든 광선이 총 16구간을 공유**한다. 반사나 굴절이 예산에서 잘릴 수 있으므로 완료 판정 전에 `truncated()`를 확인한다. `traceBeam(ray)`는 단일 광선을 최대 128구간까지 별도로 계산하므로 화면 경로의 판정과 다를 수 있다.
- `bench.beamHits(center, .2, 0xff0000)`은 반경 0.2 안에 빨강 성분이 있는 구간 하나라도 지나면 참이다. 흰색도 통과한다. `0xffff00`은 빨강과 초록의 동시 도착을 보증하지 않는다.

### 8.3 장치를 움직이고 광로를 갱신한다

```java
void turnMirror(Optics bench, double targetYaw) {
    Pose start = bench.get(1).pose();
    bench.animate(1, start.rotate(targetYaw, start.pitch(), start.roll()), fx.now(), 10);
}

static void movePrism(Optics bench, Vec3 destination) {
    bench.transform(2, bench.get(2).pose().move(destination));
}
```

`Pose`는 중심, 축별 **전체 길이**(1/64~32블록), 도 단위 yaw·pitch·roll 순이다. `move`와 `rotate`는 절대 목표값을 반환한다. `resize`로 전체 크기를 바꿀 수도 있다. `animate`는 현재 자세에서 짧은 방향으로 회전하고 양끝에서 감속한다. 새 애니메이션을 예약하면 이전 동작이 교체된다. `stop(id)`는 현재 자세에서 멈추고 `transform`은 즉시 바꾼다. 서버 틱을 거꾸로 보내지 않는다.

한 `Optics`에 물체 12개, 직접광 16개까지 등록한다. 물체·광원·광선은 각자 별도 ID 공간을 쓰며 `remove`, `removeLight`, `removeBeam`으로 해제한다. 표시 대상은 관객마다 64블록 이내 장면 기준점 하나다. 표면, 첫 투영 리그, 광학 장면 순으로 선택되는 카메라 기준점에서 물체 중심이나 광선 끝이 511블록을 초과하면 해당 광학 장면 전체가 표시되지 않는다. 장치를 같은 방 근처에 모아 둔다.

### 8.4 그림자를 48×48 문양과 비교한다

한 번에 완성하려면 `bench.silhouette(source, panel)`을 사용한다. 게임 중에는 같은 `Scan`을 유지하며 일을 나눈다. 아래 코드는 **별도의 빈 장면**에서 수신판과 차광 블록을 놓고, 중앙 16×16 사각형과 겹친 비율을 계산한다. 94%는 이 퍼즐이 선택한 기준이다.

```java
static final class ShadowLock {
    final Optics bench;
    final Optics.Mask goal = Optics.Mask.of((x, y) ->
        x >= 16 && x < 32 && y >= 16 && y < 32);
    final Optics.Scan scan;
    long evaluated = -1;
    boolean solved;

    ShadowLock(Optics bench, Vec3 base) {
        this.bench = bench;
        Vec3 source = base.add(0, 0, 4);
        bench.put(1, new OpticalObject(Kind.PANEL,
            new Pose(base.add(0, 0, -4), new Vec3(6, 6, .1)), 0x222222));
        bench.put(2, new OpticalObject(Kind.BLOCK,
            new Pose(base.add(1, 0, 0), new Vec3(1, 1, .1)), 0xdddddd));
        bench.light(0, new Light(point(source), 0xffeebb, 12, 1));
        bench.target(1, goal);
        scan = bench.scan(source, 1);
    }

    boolean tick(long now) {
        bench.advance(now);
        if (solved || bench.revision() == evaluated) return solved;
        if (bench.moving()) return false;
        var actual = scan.step(8);
        if (actual.isEmpty()) return false;
        double score = Optics.shadowCoverage(actual.get(), goal);
        solved = score >= .94;
        bench.feedback(score, solved);
        evaluated = bench.revision();
        return solved;
    }
}
```

`new ShadowLock(bench, base)`를 한 번 만들고 서버 틱마다 `lock.tick(fx.now())`을 호출한다. 블록 2를 `base`로 옮기면 지형 없는 상태에서 정확히 256칸이 가려진다. 참이 된 뒤에는 게임의 상태 전환에서 문을 한 번만 연다. 재도전을 허용하려면 잠금 상태와 판정을 다시 초기화한다.

- 수신면은 판의 로컬 +Z 면이고 0행은 아래쪽이다. `true`가 그림자다. 점수는 교집합 ÷ 합집합으로, 양쪽이 모두 비어 있으면 0이다. 목표는 비어 있을 수 없다.
- `step(8)`은 한 번에 최대 384개 시선을 검사한다. 같은 상태가 6틱 유지되어야 2,304칸이 완성된다. 20 TPS에서 약 0.3초 분량이다. 표본이 비어 있는 동안 문을 열거나 오답 처리하지 않는다.
- 도중에 장면의 리비전이 바뀌면 이전 행은 폐기된다. `feedback`도 값이 바뀌면 리비전을 올린다. 완료 전 매 틱 진행률을 갱신하면 검사가 계속 처음부터 시작될 수 있다. 광원 위치를 바꾸면 새 좌표로 `scan`을 다시 만든다.
- `scan`은 기하학적 가림을 검사한다. 광원의 켜짐, 원뿔, 최소 밝기 같은 추가 조건은 게임에서 검사한다. `feedback`은 문양과 점수를 표시한다. 보상 지급은 게임이 맡는다.

[광학 API](qfx-engine/src/main/java/qfx/Optics.java) · [반사·굴절 계산](qfx-engine/src/main/java/qfx/BeamTrace.java) · [지형 마스크](qfx-engine/src/main/java/qfx/OpticalTerrain.java)


<a id="cost"></a>
## 9. 부하를 계산하고 검증하는 법

### 9.1 어디에 비용이 생기는가

| 증가시키는 값 | 서버에서 늘어나는 일 | 관객 쪽에서 늘어나는 일 | 먼저 줄일 것 |
|---|---|---|---|
| 관객·동시 트랙 | 틱마다 수명과 권한 확인, 관객별 후보 선별 | 접속별 가상 표시와 상태 갱신 | 실제 관람자만 등록하고 만료된 장면 닫기 |
| 리그·삼각형·비 | 리그 선별과 표시 변경 | 스키닝, 정점 처리, 화면 중첩 | 중거리 모델 2,048삼각형 이내, 비 2,048 → 1,024 |
| 광원·차광체 | 광원 목록과 지형 페이지 생성, 생명체 위치 갱신 | 타일별 조명, 차광 및 포즈 검사 | 영향 범위가 넓은 광원부터 반경 축소 |
| 반사면·지형 변경 | 고유한 표면마다 변경 페이지 재스캔 | 텍스처·페이지 수신과 반사 계산 | 같은 좌표 공유, 반경 24 → 16 → 8 |
| 거울·프리즘 조작 | 광로 무효화 후 교차·굴절 재계산 | 물체와 광선 데이터 갱신 | 입력이 변할 때만 변환, 같은 틱의 중복 갱신 합치기 |
| 그림자 정답 검사 | 시선마다 물체와 지형 교차 검사 | 목표 마스크와 점수 표시 | 동작 중 채점 보류, `step(8)` 또는 `step(4)` |

서버는 표시 노드의 자산·색상 데이터·오프셋이 같으면 재전송을 생략한다. 원점이 바뀌면 해당 노드를 제거하고 다시 만들 수 있다. 비나 리그를 매 틱 재등록하기보다 수명이 긴 트랙 하나를 유지한다. 광학 장면의 기본 전송 단위는 물체 프레임 1개, 목표가 있을 때 마스크 1개, 광선이 있을 때 경로 1개다. 여기에 카메라·조명·차광·반사 노드가 더해진다.

차광 캐시는 서버 틱마다 새 페이지를 최대 32개 읽는다. 두 페이지 이상 작업한 뒤 누적 0.9ms에 도달하면 추가 스캔을 미룬다. 캐시 한도는 2,048페이지이고 한 관객에게 상세 차광 페이지를 최대 64개 연결한다. 빈 영역과 꽉 찬 영역은 더 간단히 표현한다. 누락된 구역은 보수적으로 가려서 첫 진입에 빛이 늦게 보일 수 있다.

**부하 산정 예시**. 같은 틱에 10개 방이 모두 `step(8)`을 부르면 최대 3,840개 시선을 검사한다. 각 방을 4줄로 줄이면 틱당 최대 1,920개가 되고 완성까지는 12틱이 걸린다. 조작을 끝낸 방부터 순환 처리하면 동시에 정지한 여러 방이 한 틱에 몰리는 현상을 줄일 수 있다. 이 계산은 작업 개수다. 시선 길이와 지형에 따라 실제 밀리초는 달라진다.

### 9.2 0.18.2 배포 JAR의 광학 연산 시간

Apple M4 Pro, GraalVM JDK 25, 힙 512 MiB, 별도 JVM 3회. `new Optics()`로 실제 청크·패킷·클라이언트 렌더링을 제외했다. 각 작업을 2,500묶음 예열하고 2,000묶음 측정했다. 각 셀은 세 회차의 **최솟값~최댓값**이다. 단위는 마이크로초(µs)이며 1,000µs가 1ms다.

| 작업 | 묶음당 호출 | 중앙값 µs | p95 µs | p99 µs |
|---|---:|---:|---:|---:|
| 변동 없는 `paths()` 조회 | 128 | 0.012~0.015 | 0.013~0.016 | 0.029~0.045 |
| `invalidate()` 후 8구간 재계산 | 8 | 1.13~4.95 | 1.72~18.02 | 4.85~84.00 |
| `Scan.step(8)` 한 번 | 1 | 23.00~74.42 | 55.08~179.79 | 135.92~456.00 |
| `silhouette` 전체 검사 | 1 | 77.79~109.25 | 138.46~218.75 | 190.21~495.63 |

`System.nanoTime()`으로 한 묶음을 재고 호출 수로 나눴다. 광로는 8.2의 거울·프리즘·판 구성, 그림자는 8.4의 차광 블록을 중앙에 둔 상태다. 분할 검사는 6번마다 새 검사를 시작했다. 첫 두 행의 백분위수는 묶음 평균의 분포다. 캐시 조회는 JVM 최적화에 민감하다. 전체 검사의 단일 최장 표본은 **19.44ms**, 8줄 검사는 **3.97ms**였다. 짧은 실행에서도 편차가 크므로 이 값을 방당 고정 비용이나 동시 접속 한도로 사용하지 않는다.

<details>
<summary>같은 조건으로 광학 연산 시간을 다시 재기</summary>

이 코드를 8.4까지 작성한 `RoomFx`에 넣고 개발용 런타임 클래스패스에서 JDK 25로 `RoomFx`를 실행한다. JVM 옵션은 `-Xms512m -Xmx512m`이다. 별도 프로세스로 세 번 반복하고 각 행의 분포를 비교한다. 운영 서버의 틱 콜백에서는 실행하지 않는다.

```java
private static volatile long checksum;

static void measure(String label, int batch, java.util.function.IntSupplier operation) {
    long[] ns = new long[2000];
    long sum = 0;
    for (int n = -2500; n < ns.length; n++) {
        long start = System.nanoTime();
        for (int i = 0; i < batch; i++) sum += operation.getAsInt();
        long elapsed = System.nanoTime() - start;
        if (n >= 0) ns[n] = elapsed;
        checksum = sum;
    }
    java.util.Arrays.sort(ns);
    double divisor = 1000.0 * batch;
    System.out.printf("%s p50=%.3f p95=%.3f p99=%.3f max=%.3f us%n",
        label, ns[999]/divisor, ns[1899]/divisor, ns[1979]/divisor, ns[1999]/divisor);
}

public static void main(String[] args) {
    var optics = new Optics();
    setupPrism(optics, Vec3.ZERO);
    if (!splitRgbArrived(optics, 3)) throw new AssertionError("RGB");
    var p = new Optics();
    Vec3 source = new Vec3(0, 0, 4);
    p.put(1, new OpticalObject(Kind.PANEL,
        new Pose(new Vec3(0, 0, -4), new Vec3(6, 6, .1)), 0x222222));
    p.put(2, new OpticalObject(Kind.BLOCK,
        new Pose(Vec3.ZERO, new Vec3(1, 1, .1)), 0xdddddd));
    var scan = p.scan(source, 1);
    if (p.silhouette(source, 1).size() != 256) throw new AssertionError("mask");
    measure("cached", 128, () -> optics.paths().segments().size());
    measure("retrace", 8, () -> {
        optics.invalidate();
        return optics.paths().segments().size();
    });
    measure("step8", 1, () -> {
        var mask = scan.step(8);
        if (mask.isEmpty()) return 0;
        p.invalidate();
        return mask.get().size();
    });
    measure("full", 1, () -> p.silhouette(source, 1).size());
}
```

</details>

### 9.3 실제 인게임 기록에서 보는 프레임과 서버 틱

아래는 **0.17.0과 0.18.0의 기존 시험**이다. 0.18.2의 위 CPU 측정과 분리해 읽는다. Apple M4 Pro 한 대에서 전용 서버와 관찰 클라이언트 1명, HIGH, 1920×1080, Fancy, 시야 거리 16청크, VSync 해제, 프레임 제한 함수 호출 증가 0회 조건이다. 이미 팩을 적용한 상태에서 첫 2초를 분리했다. p99 열은 느린 쪽 1%의 경계이며 낮을수록 좋다.

| 버전·창 상태 | 장면 | 평균 FPS | 프레임 p99 ms | 최장 프레임 ms | 서버 p99 ms, 회차별 |
|---|---|---:|---:|---:|---:|
| 0.17 활성 | 두 리그와 이동광, 차광 끔 | 186.35 | 9.664 | 38.949 | 1.0 / 1.4 |
| 0.17 활성 | 같은 구성, 차광 켬 | 174.79 | 9.758 | 11.029 | 0.6 / 0.6 |
| 0.18 백그라운드 | 회전·이동·크기 변화 퍼즐 | 126.17 | 10.411 | 15.670 | 2.8 / 0.6 |
| 0.18 백그라운드 | 거울·프리즘 | 127.37 | 9.880 | 19.527 | 0.6 / 0.9 |
| 0.18 백그라운드 | 수면 위 거울·프리즘 | 118.92 | 10.677 | 27.461 | 7.5 / 0.8 |

- 같은 0.17 활성 창에서 차광을 켜자 평균 FPS가 약 6.2% 감소했다. 해당 장면은 4노드에서 15노드로 늘었다. 백그라운드에서 같은 차광 비교는 약 22% 감소했다. 창 상태를 섞어 비교하지 않는다.
- 0.18 수면 장면은 일반 분광 장면보다 평균 8.45 FPS 낮았다. 카메라와 지형도 달라 수면 기능 하나의 비용으로 환산할 수 없다. 서버 p99는 회차 종료 직전 100틱씩 두 표본이다. 0.18 인게임 분할 검사에서 최대 26.953ms가 기록된 별도 회차도 있다. 당시 원인은 확인되지 않았다.
- 단독 비, 리그 하나, 광원 하나당 고정 FPS 비용과 0.18.2의 다중 접속 수용량은 이 기록으로 알 수 없다. [0.17 차광 측정 원문](qfx-engine/SHADOW-QA.md) · [0.18 광학 측정 원문](qfx-engine/OPTICS-QA.md) · [0.16 수면 조명과 첫 진입 측정](CHROMA-QA.md)

### 9.4 내 서버에서 재는 절차

```java
static void report(EffectBus fx, ServerPlayer player, EffectBus.Stats previous) {
    var s = fx.stats(player);
    long sent = s.packets() - previous.packets();
    System.out.printf("tracks=%d nodes=%d packetsDelta=%d pressure=%s%n",
        s.activeTracks(), s.nodes(), sent, s.pressure());
}
```

1. 같은 접속에서 `var before = fx.stats(player)`를 보관하고 100틱 뒤 `report(fx, player, before)`를 부른다. 이동이나 재접속으로 관객 객체가 교체되면 기준을 다시 잡는다. 매 틱 모든 플레이어의 로그를 쓰면 측정 자체가 부하가 된다.
2. `activeTracks`는 이 접속에서 시작된 트랙 수, `nodes`는 현재 표시 노드 수, `packets`는 해당 뷰의 디스플레이·후처리 패킷 누계다. 전체 네트워크 바이트, 실제 GPU 시간, 팩 수신 상태는 포함하지 않는다. `pressure`는 서버 공통 상태다.
3. 같은 위치·카메라·관객·품질로 기능 하나만 끄고 켜며 A → B → B → A를 재생한다. 첫 접속, 첫 장면, 재진입, 안정 구간을 나눈다. FPS와 프레임 p95·p99·최장 시간, 서버 `tick query`와 전송량 차이를 기록한다.
4. 접속별 리그·광원·반사면을 각각 줄여 효과를 비교한다. 서버만 느리면 광학 스캔 및 지형 갱신을, 클라이언트만 느리면 해상도와 화면을 덮는 효과를 먼저 분리한다. 모든 장면 종료 후 해당 관객에게 남은 노드가 있는지 다시 확인한다.

<a id="ops"></a>
## 10. 서버 설정과 문제 해결

JVM 속성은 `java`와 `-jar` 사이에 넣고 서버를 재시작한다. 아래는 독립 엔진에서 읽는 설정이다.

| JVM 속성 | 기본값 | 사용 시점 |
|---|---|---|
| `-Dqfx.chroma=false` | `true` | Chroma 광원 전송을 전체 해제해 조명 비용과 충돌을 분리한다. `Optics`의 서버 계산은 계속된다. |
| `-Dqfx.chromaShadows=false` | `true` | 전체 로컬 광원의 차광을 끈다. 전역 해제 상태에서는 관객별 `true`만으로 다시 켤 수 없다. |
| `-Dqfx.enginePack=/absolute/path/pack.zip` | JAR 내장 팩 | 독립 엔진의 등록표와 자산을 함께 교체한다. 구버전 도구의 팩은 새 도구로 다시 굽는다. |
| `-Dqfx.polymerExportDir=/path/to/webroot` | `polymer/qfx-export` | External 공급자의 내보내기 루트를 지정한다. 공급자나 공개 주소는 Polymer에서 정한다. |
| `-Dqfx.qa=true` | `false` | 지형 스캔의 `field READY`, `field SYNC` 등 진단 로그를 켠다. |

| 증상 | 점검 순서 |
|---|---|
| 트랙은 있지만 화면에 보이지 않음 | 접속 세대와 차원 → 거리와 등급 → `pressure` → 실제 팩 적용 → 동일 접속의 선점된 표면·광학 장면 순서로 확인한다. |
| `qfx:post/live` 또는 `optic_live` 누락 | 서버 로그의 `QFX contributed`, `QFX Polymer AutoHost generated`와 공개 ZIP의 SHA-1을 대조한다. 최종 ZIP의 `assets/qfx/post_effect/live.json`, `optical_live.json` 및 각 패스가 참조하는 셰이더를 검사한다. 구버전 사용자 팩이나 중복 엔진이 섞였는지 확인한다. |
| RenderScale에서 조명이 사라짐 | 0.18.2의 `assets/minecraft/shaders/core/blit_screen.fsh`와 차광 격자를 확인한다. 깊이가 사라진 화면에서는 이 격자로 표면을 근사한다. Danmo와 RTX 3080의 고정 배율 Vulkan 75·100%, OpenGL 50·100%에서 확인됐다. FSR과 자동 배율은 미검증이다. [검증 범위](ENGINE.md#0182-renderscale-호환성) |
| HUD가 사라지거나 아이템이 깨짐 | 최종 `item.vsh`·`item.fsh`와 아이템 아틀라스를 확인한다. 인식한 DisplayHud 정점 셰이더만 자동 결합한다. 다른 팩과의 충돌 경고가 있으면 실제 합성 결과를 비교한다. |
| 프리즘이 보이지만 문이 열리지 않음 | `paths().truncated()`, 마지막 `event`와 `objectId`, 채널, 광선 잔여 거리, 청크 로드 여부를 확인한다. 표시 광원과 판정용 광선이 모두 필요한지 구분한다. |

<a id="skill"></a>

### 프로젝트 스킬과 검사 도구

[`qfx-server-visuals`](.agents/skills/qfx-server-visuals/SKILL.md)는 이 저장소의 프로젝트 스킬이다. 프로젝트 스킬을 읽는 에이전트에서 `$qfx-server-visuals`로 요청하거나 [연동](.agents/skills/qfx-server-visuals/references/integration.md) · [조명](.agents/skills/qfx-server-visuals/references/chroma.md) · [광학](.agents/skills/qfx-server-visuals/references/optics.md) · [검증](.agents/skills/qfx-server-visuals/references/verification.md) 지침을 직접 읽을 수 있다. 두 Python 스크립트는 표준 라이브러리만 사용한다.

```sh
./gradlew :qfx-engine:test :qfx-engine:build
scripts=.agents/skills/qfx-server-visuals/scripts
jar=qfx-engine/build/libs/qfx-engine-0.19.0+26.3.jar
python3 "$scripts/check_pack.py" "$jar" --require-chroma --require-optics
python3 "$scripts/check_pack.py" "$jar" --polymer /path/to/served.zip --require-chroma --require-optics
python3 "$scripts/frame_stats.py" frames.csv --start-ms "$START_MS" --entry-ms 5000 --steady-ms 20000
```

`--polymer`는 플레이어가 실제로 받는 ZIP을 지정한다. 커스텀 팩은 `--engine-pack /path/to/pack.zip`을 추가한다. 프레임 CSV는 `unix_ms,frame_ns` 두 열이며 `START_MS`는 같은 시계로 측정한 장면 시작 시각이다. 서버 로그만으로 클라이언트 FPS를 구할 수는 없다.

월광처럼 호스트가 `optical_cast.fsh`와 `optical_live.fsh`를 별도로 합성하면 기본 검사에서 두 차이를 보고한다. 이 경우 원본과 호스트 합성 코드로 기대 파일 두 개를 따로 생성하고 `--optical-shaders /path/to/expected`를 추가한다. 실제 배포 ZIP에서 복사한 파일을 기대값으로 쓰면 잘못된 변경을 잡을 수 없다.

### 더 읽기

[엔진 API와 배포](ENGINE.md) · [리그 제작 배경](AUTHORING.md) · [서드파티 고지](THIRD-PARTY.md) · [독립 소비 모드](examples/engine/) · [광학 퍼즐 전체 흐름](examples/engine/src/main/java/example/OpticalPuzzle.java)
