# 광학 판정과 표시

## 작업 전에 결정할 것

- 호스트의 방 객체가 `Optics`와 `Tracks`를 소유한다. 기준점을 방 중앙으로 고정한다. `OpticalTerrain.loaded(level)`을 사용하면 로드된 지형의 위·아래 절반이 차광에 반영되고, 미로딩 청크는 막힌다. 순수 기하 테스트에는 `new Optics()`를 쓴다.
- 생성·변환·채점은 같은 서버 스레드에서 수행한다. 표시를 꺼도 게임 측에서 `bench.advance(fx.now())`를 판정 전에 호출한다. `Optics`에는 절대 월드 좌표를 전달한다.
- 관객 한 명에게 광학 장면 하나만 활성화한다. 장면 기준점에서 64블록 안에 관객을 두고, 물체·광선 끝점은 카메라 기준점에서 511블록 이내로 유지한다. 민감한 장치와 마스크는 관전자에게 전송하지 않는다.

## 등록과 이동

[연동 코드](integration.md)의 `p`, `at`, `scene`, `now`, `viewers`를 사용한다. `net.minecraft.world.phys.Vec3`와 `qfx.*`를 가져온다. 다음은 물체가 없는 방에서 수신판을 맞히는 최소 구성이다.

```java
var bench = new Optics(OpticalTerrain.loaded(p.level()));
var base = new Vec3(at.x(), at.y(), at.z());
var panel = new OpticalObject.Pose(base.add(0, 2, -4), new Vec3(3, 3, .1));
bench.put(1, new OpticalObject(OpticalObject.Kind.PANEL, panel, 0x8799bb));
bench.beam(0, new BeamTrace.Ray(base.add(0, 2, 0), new Vec3(0, 0, -1), 0xff0000, 10));
var projection = scene.optics(new Tracks.Scope(20, now, 600, viewers), bench);
```

- `Pose`의 인자는 중심·전체 크기·yaw·pitch·roll 순이다. `bench.transform(id, pose)`로 즉시 갱신하고 `bench.animate(id, to, start, duration)`으로 부드럽게 전환한다. `move`와 `rotate`는 절대 목표를 반환한다. 매 틱 같은 애니메이션을 다시 예약하지 않는다.
- `bench.stop(id)`는 현재 위치에서 멈춘다. `remove`, `removeBeam`, `removeLight`는 각자 다른 ID 공간을 쓴다. 표시만 끝내려면 `projection.close()`를 부른다. 방 종료 시 장면과 해당 방의 판정 참조도 정리한다.

## 수신 조건을 고르는 법

1. 광선의 도착은 `paths().segments()`에서 `ABSORB`와 수신판 ID, `rgb`, `power`를 함께 검사한다. `truncated()`가 참이면 완성된 광로로 채점하지 않는다. `beamHits`는 지정 비트 중 하나만 겹쳐도 참이다. 흰빛 우회를 막으려면 각 단색 구간을 따로 검사한다.
2. `MIRROR`의 양쪽 넓은 면만 반사한다. `PRISM`은 로컬 XZ 삼각형을 Y축으로 늘린 형상이다. 굴절률과 분산, 전반사, 사거리와 남은 진행 횟수를 점검한다. 엔진은 물체 12개, 등록 광선 16개, 표시 구간 합계 16개까지 지원한다. `traceBeam`의 개별 128구간 결과와 혼동하지 않는다.
3. 주변에 빛을 비춰 단서를 읽는 기믹에는 `bench.light`를 등록하고 `sampleColor`에서 R·G·B별 최소·최대값을 판정한다. `scene.light`와 `beam`만으로 직접광 표본이 바뀌지 않는다. `isInShadow`는 도달 가능한 광원이 모두 가려졌을 때만 참이다. 광원이 없는 상태도 시험한다.
4. 그림자는 판의 로컬 +Z 면, 아래에서 위로 48×48칸이다. 목표를 `Mask.of`로 만든 뒤 `target`에 지정한다. 같은 `scan(source, panelId)`을 보관하고 매 틱 `step(8)`로 384개씩 검사한다. 6틱 뒤 완성된 마스크만 `shadowCoverage`로 비교한다. 동작 중에는 채점을 미루고 광원 위치가 바뀌면 새 Scan을 만든다. `feedback`은 리비전을 바꾸므로 검사 도중 갱신하지 않는다.
5. SAFE, 관객 이탈, 실제 벽 설치·제거, 반사면 동시 사용과 반복 해제를 검사한다. 창 활성 상태, 최초 진입과 재진입, 평균·p99·최장 프레임을 분리한다. [검증 절차](verification.md)와 QFX 저장소의 `qfx-engine/OPTICS-QA.md`에서 조건을 대조한다.
