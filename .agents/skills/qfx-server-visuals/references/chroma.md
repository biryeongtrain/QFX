# QFX 0.18.2 · Chroma 조명

[0.18.2 설치와 장면 예제](integration.md)에서 시작한다. QFX가 [Chroma 26.3](https://github.com/JagerMeistars/Chroma/releases/tag/26.3)의 일부를 서버 팩에 통합했다. 별도 Chroma 모드나 원본 팩을 추가하지 않는다. Polymer가 합성한 최종 ZIP을 기존 공급자로 제공하고 `licenses/chroma-MIT.txt`를 유지한다. 클라이언트가 팩을 사용하면 보인다. 팩 수락을 입장 조건으로 삼지 않는다.

## 공격과 광원 선택

| 원하는 연출 | 0.18.2에서 사용할 호출 |
|---|---|
| 무기가 닿는 순간 지형·갑옷을 비춤 | `scene.impact(id, hitTick, hit, seed, viewers)`. 청색 광원은 접점 위 1.16블록에 생겨 15틱 동안 감쇠한다. 타격 효과 전체는 24틱이다. `seed`는 색상 인자가 아니다. |
| 광역 공격의 앞쪽이 이동하며 빛남 | `scene.wave(nextId, hitTick, hit, radius, viewers)`. 같은 접점과 틱, 다른 ID로 예약한다. 16틱간 반경 0.125~24블록까지 수평으로 퍼진다. |
| 횃불·마법진·무대 조명처럼 별도 색과 방향이 필요함 | `scene.light(scope, new Tracks.Light(...))`로 고정 광원을 한 번 예약한다. 수명은 `Scope`가 정한다. 직접 조명을 더해도 기존 파동의 색은 바뀌지 않는다. |

서버의 공격 판정에서 정한 접촉 틱을 `fx.now()`와 같은 시간축에 맞춘다. `warden/port:slash` 예제에서는 시작 후 68틱이다. 연타는 각 접촉 위치와 시점에 새 ID를 할당한다. 파동의 이동과 감쇠는 GPU에서 계산하므로 매 틱 광원을 다시 보낼 필요가 없다. 조명은 피해·충돌 판정이나 몹 생성에 쓰이는 블록 밝기에 영향을 주지 않는다.

## 점광원과 스포트라이트

[연동 코드](integration.md)의 `scene`, `at`, `now`, `viewers`를 그대로 사용한다. 아래 예제는 5초 동안 좌우에 두 색을 비춘다. `impact`와 `wave`만 필요하면 이 코드를 생략한다.

```java
var amberPos = new VisualApi.Point(at.x() - 2.4, at.y() + 1.48, at.z() + 1);
var bluePos = new VisualApi.Point(at.x() + 2.4, at.y() + 2.7, at.z() + 1);
var amber = scene.light(new Tracks.Scope(6, now, 100, viewers),
    new Tracks.Light(amberPos, 0xff712c, 8, 1.3));
var blue = scene.light(new Tracks.Scope(7, now, 100, viewers),
    new Tracks.Light(bluePos, 0x43cfff, 8, 1.8, Tracks.Shape.SPOT_WIDE, 0, 74));
```

- `Light(origin, rgb, radius, intensity)`는 `POINT`다. 위치는 월드 좌표, 색은 알파 없는 `0xRRGGBB`, 반경은 0.25~48블록, 강도는 0 초과 4 이하다. 반경은 0.25블록 간격으로 인코딩된다.
- 긴 생성자는 `shape, yaw, pitch`를 추가한다. `SPOT_NARROW`, `SPOT`, `SPOT_WIDE` 순으로 원뿔이 넓어진다. 각도는 도 단위다. yaw 0은 +Z, pitch 90은 수직 아래다. `DOME`은 광원 아래쪽 반구에 비치며 방향 인자를 회전에 쓰지 않는다.
- 조명만 조기 종료할 때 `amber.close()`, `blue.close()`를 쓴다. 공격 취소 시 연결한 `impact`와 `wave` 핸들도 닫는다. 장면 종료는 `scene.close()`, 관객 이탈은 `scene.detach(viewer.id(), viewer.connectionEpoch())`로 처리한다. 같은 장면에서 닫힌 ID를 재사용하지 않는다.

## 이동광과 차광

[연동 코드](integration.md)의 장면에 추가한다. 관객과 대상의 권한을 먼저 검사한다. 아래 `entityId`는 이미 추적 중인 생명체의 UUID다.

```java
var from = new VisualApi.Point(at.x() - 3, at.y() + 2, at.z());
var to = new VisualApi.Point(at.x() + 3, at.y() + 2, at.z());
var moving = scene.moveLight(new Tracks.Scope(8, now, 40, viewers),
    new Tracks.Light(from, 0xffba68, 9, 1.2), to);
var body = scene.caster(new Tracks.Scope(9, now, 40, viewers), entityId);
```

- 이동은 점광원만 가능하다. 각 축 변위의 절댓값은 15.875블록 이하, 1/8블록 단위, 1~255틱이다. 이동 경로를 여러 구간으로 나누면 구간마다 새 ID를 쓴다.
- QFX 리그는 자동 투영된다. 생명체는 `caster`로 등록한 대상 중 추적·가시성·생존·32블록 조건을 통과한 최대 16개를 캡슐로 처리한다. 장비나 몸의 정확한 실루엣으로 채점하지 않는다.
- `fx.chromaShadows(p, false)`는 관객별 차광 전송을 끈다. `-Dqfx.chromaShadows=false`는 전역 차광을 끈다. 비공개 지형은 반사와 차광을 모두 끄고 숨길 광로 자체도 등록하지 않는다. 지형 변경 경로를 우회한 호스트는 `Qfx.changed(level, pos)`를 서버 스레드에서 호출한다.
- RenderScale 사용 시 0.18.2의 `blit_screen.fsh`와 차광 격자를 확인한다. Danmo 고정 배율 검증 범위는 Vulkan 75·100%, OpenGL 50·100%다. FSR, 동적 배율, 다른 셰이더팩은 별도 확인한다. 광선 자체와 기믹용 직접광은 [광학 판정](optics.md)을 따른다.

## 수면과 베스퍼

- 일반 지형과 캐릭터만 비출 때는 `Surface` 없이 광원을 쓸 수 있다. 물에 반사하려면 관객에게 `new Tracks.Surface(at, 20, true)`를 먼저 재생하고 타격광이 끝날 때까지 유지한다. 연동 예제의 ID 3이 이미 이 작업을 한다. `at`은 물 바로 위 정수 Y에 두고 물은 아래 한 층에서 읽는다. `false`는 평면 거울이다. 한 관객에게는 먼저 활성화된 표면 하나만 적용된다.
- 수면의 반사광은 시선과 법선으로 근사한다. 가려진 곳의 블록 정보가 전달될 수 있으므로 비공개 영역은 [반사 범위](authoring.md)에서 제외한다. 독립 엔진에서 로컬 차광은 HIGH와 SHOW 모두 기본 활성이다. 벽 너머 누광이나 화면 가장자리의 단절은 각도를 바꿔 확인한다.
- 베스퍼의 석재 바닥에는 얕은 물을 셰이더로 표현한다. 실제 물 블록을 검사하는 예제와 구분한다. 통합본은 `VesperLights.cue`가 `Requiem.origin`과 종추 경로에서 공격 위치를 읽고, `VesperRaid`가 `lamps.hit`으로 역할별 공격·기술을 전달한다. 동일 직업은 광원을 공유한다. 이동형 보스나 부채꼴·역방향 파동을 이식할 때는 서버의 이동 경로와 도달 시간, `tools/chroma/shade.glsl`의 `chromaFront`를 함께 맞춘다. 다른 모드는 공개 `Tracks` API를 사용한다.

## 빛이 안 보이거나 프레임이 튈 때

1. [팩 대조](verification.md)에서 `--require-chroma`로 엔진과 팩 조합을 검사한다. `-Dqfx.chroma=false`는 서버 시작 시 광원 전송을 끈다. 통합본의 `-Dqfx.vesperShow=true`는 베스퍼의 SHOW 옵션이다. 원본 팩의 `minecraft:end_of_frame`을 덮어쓰지 않는다.
2. 공용 엔진은 관객별 HIGH 16개, SHOW 32개 안에 자동 광원까지 합산한다. 활성화 순서로 고르므로 긴 배경 조명으로 한도를 채우지 않는다. 광원 원점은 관객에서 64블록 이내에 둔다. 타격 입자와 링의 표시는 32블록 미만이다. `fx.stats(p)`에서 부하 보호와 노드 수를 확인하고 다른 장면의 카메라 점유도 검사한다.
3. `fx.quality(p, qfx.BudgetModel.Tier.HIGH, false)`의 마지막 인자는 움직임 감소다. `true`이면 이동광과 자동 타격광·파동광을 생략하되 직접 지정한 `Light`는 유지한다. SAFE·VANILLA는 전용 표시를 정리한다. 품질을 바꿀 때 플레이어의 기존 설정을 보존한다.
4. 독립 엔진은 허가된 관객의 대기실에서 선택적으로 `fx.prepare(p)`를 한 번 호출할 수 있다. 중립 표시를 최대 16틱 동안 사용한다. 진행 중인 장면, 부하 보호, SAFE·VANILLA 등에서는 거절될 수 있다. 반환값은 요청 전송 여부다. 준비와 첫 진입의 프레임 시간을 분리해 기록하고 이 호출로 출정을 지연시키지 않는다.

## 재현 절차

- **독립 예제**에서 물 바로 위를 원점으로 `/qfxexample lamps`를 실행하고 뒤로 물러나 주황 점광원과 청색 스포트라이트를 확인한다. 종료 후 같은 원점에서 `/qfxexample water`로 첫 타격과 퍼지는 링을 확인한다. `show`·`safe`·`high`·`stats`·`stop`은 같은 명령의 하위 명령이다. `prepare`는 장면을 열기 전에 시험한다.
- **베스퍼 QA 미리보기**는 격리한 `-Dqfx.qa=true` 서버에서만 쓴다. 운영자 플레이어로 `/tick freeze` → `/qfx ash 3` → `/tick step 56`을 실행한다. 틱 진행이 끝나면 카메라를 고정한 채 `/qfx qa_light 0`과 `/qfx qa_light 1`을 번갈아 캡처한다. 갑옷·지면과 배경 하늘을 대조한다. 종료 시 `/tick unfreeze`와 `/qfx leave`로 정리한다. 이 토글은 미리보기에만 적용된다.
- 실제 `/vesper start` 출정과 [FPS·서버 틱 측정](verification.md)은 미리보기와 분리한다. 소스가 있으면 QFX 루트의 `qa/check_chroma.py`로 빌드된 두 팩을, `CHROMA-QA.md`로 기존 측정 조건과 한계를 확인한다.
