# QFX Engine · 리그와 반사 제작 안내

## 리그 가져오기

1. 추가할 `.glb`, `.gltf`, `.bbmodel`을 별도 폴더에 넣는다. glTF의 상대 경로 파일과 텍스처는 원본과 같은 디렉터리나 하위 디렉터리에 둔다. [제작 도구](ENGINE.md)에 포함된 기본 리그와 등록 키가 겹치면 빌드가 중단된다.
2. 필요하면 같은 이름의 `my_rig.qfx.json`에서 `{"scale":0.8,"offset":[0,0.12,0]}`처럼 크기와 표시 원점의 추가 이동을 정한다. glTF는 한 단위를 1블록으로, Blockbench는 16단위를 1블록으로 해석한다. Y축이 위쪽이다.
3. 아래 명령으로 기본 리그와 사용자 리그를 함께 굽는다. 등록 키, 프레임 수, 삼각형 수와 가중치 손실을 확인한다.

```sh
python3 tools/bake.py /path/to/minecraft-client.jar --engine build/custom.zip --rigs ./my-rigs
unzip -p build/custom.zip qfx-rigs.json
```

4. 서버 시작 시 `-Dqfx.enginePack=/absolute/path/custom.zip`을 지정한다. 배포할 파일은 [Polymer가 생성한 통합 팩](POLYMER.md)이다.
5. `Actor.rig`와 `Action.clip`에 등록 키의 앞뒤 값을 넣는다. 아래 코드는 장면의 원점에서 `aster/hover`를 60틱 동안 표시한다.

```java
var fx = Qfx.effects();
var audience = List.of(fx.viewer(player, VisualApi.Role.OBSERVER));
var key = new VisualApi.Key(matchUuid, generation,
    player.level().dimension().identifier().toString());
var scene = fx.open(key, new VisualApi.Point(x, y, z));
long tick = player.level().getServer().overworld().getGameTime();
var actor = new Tracks.Actor(1L, generation, "aster", "default");
var action = new Tracks.Action(actor, "hover", "root", tick);
var playback = scene.play(new Tracks.Scope(1L, tick, 60, audience),
    new Tracks.Motion(action));
// 게임 종료 시 scene.close() 또는 fx.stop(key)
```

## GPU 리그 제작

- 표준 glTF 2.0의 삼각형, 스트립, 팬과 스킨을 지원한다. 동일 정점의 여러 JOINTS_n·WEIGHTS_n 세트는 상위 4개를 재정규화한다. 관절이 64개를 넘거나 삼각형이 8,192개를 넘으면 자산을 분리한다. 기본 단위는 블록이다. 원격 URL·상위 경로는 읽지 않는다.
- glTF의 이동·회전·스케일, 모프 가중치는 STEP, LINEAR, CUBICSPLINE으로 평가한다. 빌드에서 초당 40번 표본화하고, GPU에서 모프 위치와 법선을 더한 뒤 4개 관절로 스키닝한다. 모프는 프리미티브당 최대 8개, 리그당 가중치 255개, 델타 축당 ±16블록 미만이다. 표본 사이의 STEP 경계가 부드러워질 수 있다. 모프의 접선 변화는 저장하지 않는다.
- BBModel은 큐브와 삼각·사각 메시, 그룹과 null_object를 읽는다. 16단위가 1블록이다. 숫자 키프레임의 linear, step, catmullrom, bezier를 처리하며 베지어의 시간·값 핸들을 축별로 평가한다. 표현식이나 임의 스크립트 실행은 지원하지 않는다. 5각 이상은 원본에서 삼각형으로 내보낸다. 파일 포맷을 직접 읽었고 편집기와 모든 곡선의 일치 여부는 검증하지 않았다.
- IK는 null_object의 ik_target과 ik_source를 그룹 UUID로 연결한다. 대상은 손목처럼 끝 관절에 놓는다. 손목 원점까지의 위치 오차를 줄이는 CCD를 빌드 시에 적용한다. pole, 관절별 한계 각도, 실시간 충돌 제약은 구현하지 않았다. 파일 옆의 설정으로 glTF 노드 이름이나 BBModel 그룹 이름을 직접 연결할 수도 있다. 중복 이름을 피하거나 노드 인덱스를 사용한다.

```json
{"scale":1.0,"offset":[0,0,0],"ik":[{"root":"arm","end":"hand","target":"goal","iterations":24,"weight":1.0}]}
```

- 기본색은 최대 네 재질에 256²씩, 법선·오클루전/거칠기/금속성·발광은 재질별로 128²씩 저장한다. 기본색과 발광은 색 공간을 변환하며 재질 강도와 법선 세기를 굽는다. TEXCOORD_0과 KHR_texture_transform을 읽는다. 변환 전 UV를 0~1로 제한한다. MASK는 임계값, BLEND는 디더링으로 표현한다. 투명한 여러 층의 정확한 합성, 확장 재질 전체, KTX2를 보장하지 않는다.
- 한 1,024² 시트에 메시와 관절·모프·재질을 배치한다. 표본 수는 끝점 포함 최대 384 × floor(128 / 관절 슬롯 수)다. PBR 보조 맵을 사용하면 128 × floor(128 / 관절 슬롯 수)로 작아지고 모프 표와 공유한다. 빌드는 데이터가 겹치기 전에 오류를 반환한다. 정지 좌표 범위는 축당 ±64블록, 관절 이동은 ±32블록, 행렬의 선형 성분은 ±4 미만이다.
- 일반 예제에는 NumPy와 Pillow가 필요하다. 압축 원본은 빌드에 사용하는 Python 환경에 해당 디코더를 추가한다. glTF의 [Draco 확장](https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Khronos/KHR_draco_mesh_compression)과 [meshopt 확장](https://github.com/KhronosGroup/glTF/tree/main/extensions/2.0/Vendor/EXT_meshopt_compression)의 표준 버퍼 경로를 구현했다. 시험한 버전은 DracoPy 2.2.0과 meshoptimizer 0.2.30a0이다. 이 의존성은 서버나 클라이언트에 설치할 필요가 없다. 출처를 신뢰하는 파일만 오프라인으로 빌드한다.
- 기본 리그 생성기는 `qa/make_aster.py`, `qa/make_orbit.py`, `qa/make_extended.py`다. `solstice/flare`는 모프와 재질, `helix/reach`는 역운동학을 확인하는 데 사용한다.

## 리로드 없는 실시간 반사

[수면 반사 API](README.md#surface)에서 장면에 `Tracks.Surface`를 등록한다. 물 바로 위의 블록 위치를 원점으로 두고 물 마스크가 필요하면 `water=true`를 지정한다. 같은 장면에서 블록을 바꿀 때는 팩을 다시 만들 필요가 없다.

- 8×8×24칸씩 최대 36개 구역이다. 한 칸은 8비트 재질 ID이고 빈 칸은 0이다. 24비트 색 하나가 세 칸을 담는다. 팩에 있는 공통 모델의 색상 정보만 갱신한다. 빈 구역은 표시를 만들지 않는다. 구역의 원점과 거리, 수면 종류가 같은 시청자끼리 월드 읽기를 공유한다.
- 최초 계산은 서버 틱마다 총 5구역까지 진행한다. 한 구역을 마쳤을 때 0.7ms를 넘겼으면 다음 틱에 이어서 한다. 이 값은 한 번의 읽기가 점유하는 시간의 절대 상한은 아니다. 일반 블록 갱신을 받으면 해당 구역을 우선 검사하고, 별도로 매 4틱마다 한 구역을 순회해 누락된 변경을 보완한다. 부하 보호가 켜져 있는 동안은 검사를 늦춘다. 이미 로드된 청크만 읽는다.
- 26.3 클라이언트의 블록 상태와 모델 상속 관계를 빌드할 때 읽는다. 각 면의 스프라이트 참조와 회전을 기록하고 모양과 발광 여부를 추가한다. 원본 블록 PNG를 배포 팩에 복제하지 않는다. 각 텍스처는 실행 중인 클라이언트가 아이템 아틀라스에 연결한다. 이를 통해 애니메이션의 현재 프레임과 알파를 읽는다. 다른 팩에서 모델 구조나 스프라이트 해상도를 변경하는 경우는 별도 검증이 필요하다.
- 수면 교차점에서 복셀을 따라간다. 첫 번째 불투명 면이 카메라에 보이면 깊이를 대조해 실제 화면 색을 이용한다. 유리 뒤에 다시 유리나 지형이 있으면 앞에서부터 남은 투과율과 원본 알파를 곱해 합성한다. 같은 종류의 유리 블록이 이어지면 내부면을 생략한다. 반 블록의 상하, 유리판의 중앙 기둥과 동서남북 연결을 별도 판정한다. 반사 경로에 불투명한 장애물이 있으면 그 뒤의 물체는 비치지 않는다.
- 한 수면당 재질 191개와 스프라이트 128개까지 연결한다. 사용 중인 스프라이트를 다른 재질에 재할당하지 않는다. 한도 초과나 지원하지 않는 모델은 주로 불투명한 경우 지도색으로 대체하고 일부 투명 모델은 건너뛴다. 복합 모델, 비정형 지형, 바이옴의 정확한 색·간접광, 16×16 이외의 해상도, 일반 엔티티와 물 자체의 다중 굴절은 정확도를 보증하지 않는다.

## 경사면과 벽 그림자

리그 변형 결과를 조명 좌표계에 양방향으로 투영하고 각 방향의 가장 가까운 표면과 가장 먼 표면을 저장한다. 프레임마다 시점과 깊이로 복원한 실제 지형 위치를 두 표본과 비교하고 4×4 필터로 부드럽게 합성한다. 그림자 표본은 128², 클립당 최대 128시점, 팩 전체 최대 1,024시점과 255클립이다. 모든 모션의 그림자 데이터를 공유하므로 클립 전환에 팩 재적용이 필요 없다.

여러 캐릭터를 표시하려면 각 `Tracks.Motion`에 서로 다른 위치와 트랙 ID를 준다. 관객마다 최대 16개의 포즈가 투영된다. HIGH는 근거리 2명과 중거리 14명, SHOW는 근거리 3명과 중거리 13명이 기준이다. 중거리 임포트 리그는 삼각형 2,048개 이하에 한한다. [Chroma 광원과 차광](README.md#light)에서는 지형과 생명체의 가림을 별도로 처리한다.
