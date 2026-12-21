# 다른 Fabric 모드에 연결하기

## 의존성과 실행 범위

먼저 호스트의 `settings.gradle`, Loom 버전, Minecraft 버전, `fabric.mod.json`, 기존 중첩 JAR과 서버 `mods/`를 확인한다. 이 안내의 기준은 Java 25, Minecraft 26.3, Fabric Loader 0.20.1, Fabric API 0.164.0+26.3, Polymer Bundled 0.18.8+26.3이다. 다른 버전은 해당 소스와 소비 프로젝트에서 다시 확인한다.

### 0.19.0 공개판 설치와 이전

기존 게임에서 `minigamelib`와 구형 데모 모드 `qfx`를 Gradle, `fabric.mod.json`, 중첩 JAR, 서버 `mods/`에서 제거한다. Java 패키지와 팩 네임스페이스 `minigamelib` 및 `config/minigame-lib/` 경로는 유지한다. 모드 존재 검사는 `qfx-engine`으로 변경한다. [HUD·카메라·음악 사용법](media.md)과 [팩 검사](verification.md)를 함께 확인한다.

`kim.biryeong:qfx-engine:0.19.0+26.3`은 `https://repo.biryeong.kim/releases/`에 게시됐다. [메타데이터](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/maven-metadata.xml) · [엔진 JAR](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3.jar) · [소스 JAR](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3-sources.jar) · [제작 도구와 예제 ZIP](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3-tools.zip)

기존 Loom 프로젝트의 Gradle Groovy DSL에 다음 설정을 병합한다. 기본값은 공개 저장소다. 버전 문자열에는 `+`를 그대로 쓴다. 의존성 저장소를 `settings.gradle`에서 관리하는 프로젝트는 저장소 블록을 해당 설정에 둔다.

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

`fabric.mod.json`의 `depends`에 `"qfx-engine": ">=0.19.0+26.3 <0.20"`을 병합한다. 업그레이드 시 이전 상한과 서버 JAR을 함께 갱신한다. 서버가 Fabric API·Polymer와 엔진 JAR을 제공하게 한다. 게임에 내장할 때만 Loom `include 'kim.biryeong:qfx-engine:0.19.0+26.3'`도 추가한다. 소비 모드와 엔진의 버전은 다를 수 있다. `fabric.mod.json`의 엔진 의존성과 중첩 JAR을 대조한다. 엔진은 한 번만 설치한다.

같은 버전의 도구 ZIP을 푼 루트에서 `gradle -p examples/engine build verifyEngine`을 실행한다. 예제는 Gradle 9.7.1·Loom 1.18.2를 사용한다. `QFX consumer SHA-256`이 [공개 JAR 체크섬](https://repo.biryeong.kim/releases/kim/biryeong/qfx-engine/0.19.0%2B26.3/qfx-engine-0.19.0%2B26.3.jar.sha256)과 일치하는지 확인한다. `ENGINE.md`와 `examples/engine/src/main/java/example/RainScene.java`에서 [Chroma 사용법](chroma.md)을 대조한다. 미디어 관리 명령은 기본적으로 꺼져 있다. 게임 월드·저장 정책은 호스트가 정한다. `/qfxexample`은 예제 모드를 설치한 테스트 서버에서만 쓴다.

로컬 변경을 시험할 때만 `-PqfxRepo=/absolute/path/to/maven`으로 저장소를 바꾼다. 배포 폴더의 `maven` 또는 QFX 루트의 `./gradlew :qfx-engine:publishAllPublicationsToStagingRepository`가 만든 `qfx-engine/build/staging-repo`의 절대 경로를 쓴다. 공개판 검증 시에는 로컬 경로 지정이나 기존 `qfxRepo` 설정이 없는지 확인한다.

## 라운드가 장면을 소유한다

게임이 플레이어를 선별하고 공격 시각을 결정한다. 서버 시작 후 서버 스레드에서 `ServerPlayer p`, `UUID runId`, `long generation`, `VisualApi.Point at`을 준비한다. `at`은 월드 좌표다. 아래 예제는 `qfx.Qfx`, `qfx.Tracks`, `qfx.VisualApi`, `java.util.List`를 가져온다.

```java
var fx = Qfx.effects(p.level().getServer());
var key = new VisualApi.Key(runId, generation, p.level().dimension().identifier().toString());
var viewer = fx.viewer(p, VisualApi.Role.TARGET);
var viewers = List.of(viewer);
Tracks scene = fx.open(key, at);
long now = fx.now();
scene.motion(new Tracks.Scope(1, now, 120, viewers), at, "warden", "port:slash");
scene.rain(new Tracks.Scope(2, now, 200, viewers), at, 263, 2048);
scene.play(new Tracks.Scope(3, now, 200, viewers), new Tracks.Surface(at, 20, true));
var hit = new VisualApi.Point(at.x()+1.55, at.y()+.06, at.z()+2.1);
var impact = scene.impact(4, now+68, hit, 263, viewers);
var wave = scene.wave(5, now+68, hit, 6, viewers);
```

- 위 두 이벤트는 접촉광과 이동하는 파동 조명을 함께 예약한다. [점광원과 스포트라이트 예제](chroma.md)는 이 장면의 변수와 ID 6부터 이어 쓴다.
- 보관할 값은 `scene`, 이벤트 핸들, 참가자별 접속 세대다. 예약 직후 닫으면 첫 프레임도 나오지 않는다. 공격 취소 시 `impact.close()`와 `wave.close()` 등 관련 핸들을 닫는다. 장면 전체 종료·교체에는 `scene.close()`를 호출한다.
- 같은 라운드 안에서는 전 효과가 하나의 ID 공간을 쓴다. 닫힌 효과의 ID도 장면 수명 동안 중복으로 취급한다. 반복 공격에는 새 ID를 배정하고 재시도만 같은 ID를 쓴다. 긴 월드는 유한한 구간으로 나눈다.
- 한 효과의 허가된 모든 관객을 같은 `Scope`에 담는다. `Role`은 설명용이다. 팀·거리·은신·관전 권한은 호스트에서 판정한다. 퇴장과 권한 회수 때 `scene.detach(viewer.id(), viewer.connectionEpoch())`를 호출하고 이후 목록에서 뺀다.
- 차원 이동·리스폰·재접속 시 이전 관객을 버린다. 비동기 결과는 `server.execute`로 넘긴 뒤 현재 인스턴스·세대·차원·접속을 다시 대조한다. 오래된 콜백이 새 라운드를 닫지 않게 한다.
- 부하·품질 설정에 따라 생략되는 표시가 게임 판정에 영향을 주면 안 된다. 위험 경고에는 기본 입자·소리 등 독립 신호를 마련한다. 게임 흐름에 리소스팩 승인이나 `requestPack` 자동 재시도를 끼워 넣지 않는다.

## 구현 추적

`qfx-engine/src/main/java/qfx/`에서 `VisualApi`·`Tracks`는 공개 계약, `EffectBus`·`Director`는 수명과 전달, `Plan02`·`EffectBus`는 관객별 예산, `Packs`·`ItemShader`는 팩 합성, `LiveSurface`·`TerrainField`는 반사, `ShadowField`는 차광, `Optics`·`BeamTrace`는 [서버 광학 판정](optics.md)을 맡는다. 변경 시 같은 모듈 `src/test/java/qfx/`의 `SceneApiTest`, `EngineTest`, `ProjectionTest`, `ItemShaderTest`에서 회귀를 검사한다. 미디어 구현과 관련 테스트는 각각 `src/main/java/kim/biryeong/minigamelib/`와 `src/test/java/kim/biryeong/minigamelib/`에 있다.
