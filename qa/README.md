# QFX 0.2~0.6 · 로컬 검증 재현

초기 버전의 검증 환경과 명령을 기록한 문서다. 현재 엔진의 검사 절차는 [README](../README.md#skill)에서 확인한다.

## 준비

- Java 25, Minecraft 26.3, 전용 시험 서버와 별도의 26.3 Vision 클라이언트 개발 사본을 사용한다. qfx 모드는 서버에만 설치한다. 플레이 중인 프로필은 수정하지 않는다.
- 이 프로젝트의 Gradle runServer는 개발 플래그를 전달한다. 재현용 서버에서는 게임 포트 25673과 테스트용 외부 호스트를 루프백에 한정한다. 개발 계정용으로 외부에서 접속할 수 없는 시험용 월드와 화이트리스트를 사용한다.
- `FrameLog.java`는 측정용 Vision 프로젝트 사본의 com.coppergolem.visionclient.mixin에 넣고, 그 사본의 vision-control.mixins.json의 client 목록에 FrameLog를 추가한다. 윈도 크기 960×540의 Retina 2배율에서 실제 PNG 1920×1080을 확인했다. VSync 끔, 비활성 FPS 제한 minimized, maxFps 260, FOV 70°, 흔들림 끔, 기본 Fancy 설정이다. 기록된 클라이언트 옵션의 렌더 거리는 16청크이며 서버 view-distance는 7이다.
- 클라이언트 자동 접속은 127.0.0.1:25673, 계정 MinigameQA, 관측 포트 8102를 사용했다. 서버는 팩 상태 SUCCESSFULLY_LOADED를 받았고 실제 캡처에서 전용 셰이더가 적용된 모습을 확인했다.
- Vision 전용 로그 frames.csv는 Minecraft.renderFrame 진입 간격의 나노초 값이다. OS 출력 프레임 수나 GPU 타이머 쿼리 결과를 뜻하지 않는다. 260 설정은 이 구성의 최대값이며 렌더 루프 계측값이 이보다 높을 수도 있다. 프레임 캡처 및 녹화와 성능 측정은 시간을 분리한다.

## 실행

1. 프로젝트 루트에서 `./gradlew test build`를 실행하고 NumPy와 Pillow를 사용할 수 있는 Python으로 `qa/check_pack.py`를 실행한다. JAR와 팩 동일성, 메타데이터·전용 UV, 후처리 참조, 241프레임 15본의 재복호화, 루프 폐합 및 가상 검 끝을 확인한다.
2. `./gradlew runServer`로 시험 서버를 시작한다. `qa/observers.py 39 --prepare`는 이 프로젝트의 로컬 시험용 run/whitelist.json에 MinigameQA와 관전 계정 39개를 추가한다. 콘솔에서 `whitelist reload`를 실행한다. 이 도구에는 원격 서버 주소를 지정할 수 없다.
3. Vision 클라이언트를 실행하고 콘솔에서 `execute as MinigameQA run qfx enter`를 입력한다. 정면 FOV와 1인칭 시점, HUD 숨김 상태를 유지한다. `/state`에서 qfx:quay, 180°/0°를 확인한다. 반복 재생 중 12초 준비 후 60초간 화면 캡처나 입력 없이 유지한다.
4. `python3 qa/observers.py 39`를 실행한다. 화면 없는 관전자들은 26.3 프로토콜 777로 실제 로컬 서버와 연결한다. 위치·청크·연결 유지 메시지를 처리하고 시험용으로 팩 수신 상태를 모사한다. 팩 다운로드·렌더링에 드는 비용은 Vision 클라이언트에서만 발생한다. 관전자별 CSV의 열은 초 단위 시각, 수신 바이트, 패킷 수, 메타데이터 바이트, 입자 바이트다. 프레이밍과 압축이 적용된 게임 패킷이며 TCP/IP 헤더는 제외한다.
5. 39명 관전자가 들어오면 다음 콘솔 명령을 연속으로 입력한다. 서버가 실제 로그인 40명과 노드 320개, 충돌 시 360개를 집계하는지 확인한다.

```text
gamemode spectator @a[name=!MinigameQA]
execute as @a[name=!MinigameQA] run qfx enter
execute as @a run qfx high
list
```

6. 12초 준비 후 180초 이상 유지한다. 1,200틱씩 연속 세 구간을 사용한다. `qa/report.py run/qfx-ticks.csv /path/to/frames.csv build build/bench`가 각 구간의 시각과 p50·p95·p99·최댓값을 낸다. 서버 시간은 다음 행에 기록된 전 틱의 MinecraftServer.getTickTimesNanos를 사용한다. qfx_ns는 END_SERVER_TICK의 QFX 처리 구간 경과 시간이다. Netty 스레드, 별도 명령, 팩 빌드, 맵의 첫 생성과 최초 로딩은 제외된다.
7. 성능 구간이 끝나고 UI·정지 자세·영상 캡처를 별도로 진행한다. 최종 Vision 사본은 해당 실행 폴더의 record-once 파일을 감지하면 8.6초간 movie/에 RGBA를 기록한다. `qa/encode.py <movie 폴더> <출력.mp4> [시작밀리초]`로 6초를 잘라낸다. 1920×1080, 30Hz에 시간상 가장 가까운 원본 프레임을 골라 사용한다. 보간·색보정·임의 카메라는 넣지 않는다. MP4는 무음이다. 0.4는 ZIP의 evidence/movie4.py를 사용해 다섯 구간을 순서대로 기록했다. 3024×1726 원본 두 구간에는 비율을 보존한 축소와 좌우 여백 처리가 포함된다.
8. 끝난 후 `execute as @a run qfx leave`로 관람을 해제한다. 시험용 관전 세션과 자체 실행한 클라이언트·서버만 종료한다.

## 해석

기본형과 향상형은 렌더링 내용이 다르다. 0.3과 0.4 간에 셰이더와 리소스가 달라 팩 해시가 다르다. 0.4 반복에서는 같은 팩 해시를 유지했다. 39명은 정지한 네트워크 관전자다. 40대의 화면이나 40명이 이동과 개별 전투를 하는 경우를 재현하지는 않는다. 기기별 저사양 한계, 고지연, 다른 팩과의 코어 셰이더 충돌, Vulkan·OIT 전체 조합은 별도 실기로 확인한다.

## 정적 캡처와 기본 리그 검사

실제 GLB와 BBModel을 별도 앱 없이 검증하려면 `qa/validate_rigs.py`를 실행한다. 컴파일된 데이터에서 위치·관절·가중치·시각별 변환을 복원한다. 시험에 포함된 원본 GLB와 동일한 Base64 glTF를 임시로 생성하고 키프레임의 동등성을 확인한다. 최대 위치 오차는 전체 프레임이 아닌 선택한 프레임과 정점에서 얻은 결과다.

정적 복셀 반사는 성능 측정과 분리한다. 이 단락은 snapshotwater의 설명이다. qa/probe-fixture.txt는 이 시험의 평지 월드에만 사용한 블록 설치 명령이다. 일반 서버에 일괄 실행하지 않는다. 쿼리 시점에서 반경 24는 한 변 49개, 총 117,649개 블록이다. 셰이더가 받는 깊이는 1/6블록 간격으로 표현한다. 이미지가 달라지면 클라이언트에서 임시 팩을 다시 로드한다. 고정 수면이 없는 지형이나 엄격한 전투 타이밍이 필요한 장면은 미리 구운 전용 팩을 사용한다.

## 0.4 시험

- `qa/check_extended.py`는 실제 팩에서 모든 모프 가중치, 정점 델타, 재질 보조 맵, 그림자 깊이 앞뒤 값, IK 손 위치를 확인한다. `--codecs`는 DracoPy와 meshoptimizer로 임시 삼각형 압축 파일도 만들고 다시 읽는다.
- `qa/check_shaders.py`는 glslangValidator로 사용자 정의 후처리 프로그램 4개를 링크한다. 실제 26.3 클라이언트에서 코어 셰이더와 합성 결과도 검증한다.
- `qa/FrameLog.java`는 12ms를 넘는 프레임의 단계별 경과 시간을 qfx-slow.csv에 남긴다. prepare는 진입 후 GameRenderer.render 전, draw는 해당 호출, submit은 렌더가 끝난 후 제출까지, present는 제출 이후 화면 표시 호출 종료까지, finish는 메서드 복귀까지, between은 다음 renderFrame 진입까지다. GPU 단독 시간이나 운영체제 내부 대기 원인을 뜻하지 않는다.
- `/qfx qa_burst`와 `/qfx qa_spread`는 테스트 플래그에서만 등록된다. 다음 자동 저장을 65틱 뒤로 설정하고 원래 방식과 시간 분산 방식을 비교한다. 최종 40연결 측정에는 명령으로 앞당긴 저장을 사용하지 않았다.
- 일반 월드 표본에서는 기본 팩을 적용한 후 `/qfx probe live 24`를 켜고 블록을 바꾼다. 0.3과 같은 별도 복셀 팩 실험은 snapshotwater 명령으로만 요청한다.

## 0.4의 수면 변동 및 벽면 비교 재현

1. 격리 평지에서만 qa/probe-fixture.txt에 있는 수조를 만든다. 최초 서버 팩이 적용됐는지 확인한다. 관람 중이면 `/qfx leave`로 퇴장하고 관전 모드의 MinigameQA를 (100.5, −59.96, 100.5)로 옮긴다. `/qfx probe live 24`를 실행한 다음 (100.5, −56.4, 110.5), 180°, 10°로 이동한다.
2. 준비 후 아래 세 줄씩 연속 실행한 뒤 매번 4.5초 이상 기다린다. 전체 여섯 줄을 두 차례 반복해 총 네 번 교체한다. status는 개발 빌드의 시각 표식 용도다. 이 시험 중에는 캡처와 녹화를 끈다.

```text
fill 89 -60 91 111 -48 94 minecraft:lapis_block replace minecraft:red_concrete
fill 97 -60 86 103 -54 87 minecraft:orange_concrete replace minecraft:cyan_concrete
execute as MinigameQA run qfx status

fill 89 -60 91 111 -48 94 minecraft:red_concrete replace minecraft:lapis_block
fill 97 -60 86 103 -54 87 minecraft:cyan_concrete replace minecraft:orange_concrete
execute as MinigameQA run qfx status
```

3. 마지막 교체 후에도 5초 이상 기다린다. 콘솔의 블록 교체와 status 기록을 events.txt에 두고, 같은 시각을 포함한 ticks.csv와 frames.csv를 모아 `python3 qa/live_bench.py <디렉터리>`로 측정한다. 서버 표식 이후 완료된 프레임과 해당 틱부터 80틱을 집계한다. 블록 전송에서 최종 화면 표시까지의 정확한 지연은 이 숫자로 알 수 없다.
4. `/qfx probe off`로 종료한다. `/qfx cast`는 캐릭터 원점에서 X축 양의 방향으로 1~2블록 떨어진 흰 벽과 반 블록을 놓고 확인한다. `/qfx cast toggle`로 그림자를 끄고 같은 카메라에서 벽과 단차를 비교한다. 종료 명령은 `/qfx cast off`다.
5. 폴더별 40개 연결 측정은 위와 같은 report.py로 산출한다. 배포 ZIP의 QFX 폴더에서 `python3 qa/trace.py ../evidence`를 실행하면 각 긴 프레임의 구간과 JVM 정지 시각, 플레이어 저장 분산 시험을 다시 집계한다. limited는 maxFps만 120으로 바꾼 전용 시험 프로필이고 repeat04는 260으로 되돌린 시험 프로필이다.


## 0.4 프레임과 시점 검증

- 첫 성능 시험의 계측 코드는 배포 ZIP의 evidence/initial-shots/FrameLog.java에 있다. 추가 시험의 qa/FrameLog.java는 각 프레임의 시각, 실제 메인 렌더 타깃 너비와 높이, 플레이어 방향, 창의 활성 상태를 qfx-view.csv에 기록한다. 시험 클라이언트에서만 사용한다.
- 120과 260 두 설정에 대해 각각 빈 시험 폴더에서 시작한다. 동일한 options.txt의 maxFps만 바꾼다. 40개 연결 구간에 들어가기 전 카메라를 다시 front로 맞춘다. 프레임별 utc를 frames.csv와 대조하고 가로·세로 및 방향이 달라진 표본이 있는지 확인한다. 설정값과 실제 화면 크기는 다를 수 있다.
- 측정 폴더마다 ticks.csv, frames.csv, qfx-slow.csv, qfx-view.csv, frame-gc.log, peers/를 둔다. report.py가 results.csv를 생성한다. trace.py는 결과 파일에서 시간 구간을 가져와 각 프레임의 단계를 대조한다. 0.3의 리그 비교 시점은 해당 버전의 별도 측정 틱에 맞춰 있다.
- 같은 머신에서 연속 실행해도 JVM, 디스플레이, 다른 프로세스의 부하를 완전히 통제할 수는 없다. 기록은 각 구간별로 유지하고 최장 프레임과 16.7ms 초과를 함께 본다.

## 0.5 재현 방법

`qa/fixture5.txt`는 위의 평지 월드와 전용 전투실에서만 쓰는 좌표 예시다. 설치 전 시험용 월드를 격리한다.

1. 일반 월드의 시선은 가려진 벽에서 180°/10°, 지붕에서 180°/40°다. 벽은 석영 가림막을 설치한 상태에서 98개, 지붕은 카메라 위에 안 보이는 블록 69개를 교체한다. 각 fill 직후 같은 틱에 `execute as MinigameQA run qfx status`로 시각을 남기고 4.5초 이상 기다린다. 같은 좌표에서 원복과 교체를 번갈아 총 4회씩 한다. 두 번째 석영 벽으로 반사 경로까지 막는 검사와 영상은 성능 시험과 분리한다.
2. 수면을 유지한 채 일반 월드의 문지기 두 명, Orbit, Helix를 차례로 배치한다. 180°/31°에서 7초 이상 안정화하고 아홉 번째 status 명령 뒤 60초 이상 측정한다. 촬영할 때 사용한 일반 월드 블록을 복구하고 수면·캐릭터를 해제한다.
3. 전투실은 이전과 동일한 교전 장면으로 시작한다. 단일 문지기 실험과 네 명의 실험 모두 High 정면에서 시선 180°/0°를 유지한다. 네 명 실험에서 실제 플레이어는 입장 직후 `/qfx ensemble`을 한 번 켠다. 39명이 입장할 때 추가 인원에게만 `execute as @a[name=!MinigameQA] run qfx ensemble`을 한 번 호출한다. 마지막으로 `execute as @a run qfx high`와 front를 적용해서 재생 시점을 맞춘다. ensemble은 토글이다. 기존 참여자에게 같은 명령을 두 번 보내지 않는다.
4. 매 회차의 1,200개 틱에서 시청자당 기본 표시 수를 확인한다. 캐릭터 한 명은 8개, 네 명은 11개다. 타격 68~91틱에는 각각 9개와 12개다. 계측 클라이언트는 qfx-view.csv에 실효 FPS 설정값과 FramerateLimiter.limitDisplayFPS 호출의 누적 횟수를 기록한다. 26.3에서 260은 제한 코드를 건너뛰는 설정이다. 초기 메뉴에서 쌓인 횟수는 남아 있으므로 해당 구간에서 증가량이 0인지 확인한다. preSwap은 GPU 제출 이후 화면 교환 함수 진입까지이며 present는 GpuSurface.present 호출 자체의 시간이다.
5. 배포 ZIP의 QFX 폴더에서 `python3 qa/measure5.py ../evidence`로 수면 시험과 전투실의 모든 회차를 재계산한다. `python3 qa/screens.py ../evidence/screenshots`는 원본 PNG의 픽셀 비교를 재현한다. NumPy와 Pillow가 필요하다. 0.4 기준선은 `python3 qa/report.py ../evidence/previous/ticks.csv ../evidence/previous/frames.csv ../evidence/previous/peers build/previous`로 확인한다.
6. 정지 포즈에서 `/qfx qa_full`은 전체 건축 모델을 강제로 적용하거나 해제한다. 개발 실행에서만 제공한다. 관람 영역 안에서 같은 방향으로 두 모델을 비교하고, 관람 영역 밖에서는 자동으로 전체 모델이 선택되는지 검사한다.

### 같은 벽에서 반사 켜기와 끄기

같은 팩으로 한 번 접속한 상태에서 fixture5.txt의 가림막 한 겹을 유지한다. A는 `/qfx probe live 24`, B는 `/qfx probe off`이다. A, B, B, A 순서로 매번 수면 원점에서 명령을 호출하고 180°/10° 관측점으로 이동한다. 6초 이상 기다린 다음 가려진 벽의 청록과 주황을 4번 번갈아 바꾼다. 매번 98개 블록을 교체한 직후 같은 틱에 status를 실행하고 4초 이상 기다린다. 반사만 껐을 때도 팩은 계속 적용되어 있다.

16회 표식과 field, Successfully filled 기록이 담긴 events.txt 및 각 CSV를 `evidence/toggle`에 두고 `python3 qa/toggle5.py ../evidence/toggle`로 계산한다. 한 조건의 4초 구간 8개를 합쳐 계산한 백분위수와 각 구간의 수치를 모두 measurements.json에 남긴다. 이 비교에는 시작, 카메라 전환과 수면 설정 시점이 포함되지 않는다.

## 0.6 실기 재현

이전 단계와 동일한 장비에서 전용 시험 월드와 계정만 사용한다. 0.6의 전투실은 qfx:meridian, 연못은 minecraft:overworld에 있다. 시점과 렌더 타깃을 변경하지 않는다. qfx-view.csv의 overlay, screen, dimension, pollNs 열은 격리한 클라이언트의 관측용이다. pollNs는 Minecraft.run이 RenderSystem.pollEvents 안에서 경과한 시간이며 프레임 간격에 이미 포함된다.

### 첫 사용

- 각 시험마다 서버와 클라이언트를 새로 시작한다. qfx.qa, qfx.spreadSaves를 켜고 VSync를 끈다. 게임 화면은 1920×1080, Fancy, FOV 70°, maxFps 260, view-distance 7, 클라이언트 설정 16이다. 서버 팩 적용을 확인하고 HUD를 숨긴다. 0.6의 기본 준비를 비활성화하지 않는다.
- 서버 팩 응답을 확인한 시점에서 기본 6.4초, early 1.7초, late 12.2초 뒤 관전 모드로 전환한다. 시간을 정오로, 날씨를 맑음으로 고정한다. fixture5.txt의 연못 원점으로 이동한다. 5.1초 후 같은 콘솔 입력 묶음으로 MinigameQA의 status, probe live 24와 180°/10° 관측점 이동을 실행한다. 서버 시각의 실제 간격은 폴링과 명령 처리 시간에 따라 달라진다.
- 5.7초 후 probe off를 실행한다. 크리에이티브 모드로 복귀하고 시험 원점 (9.5, −60, 9.5)으로 옮긴다. 약 3.8초 뒤 enter를 실행하고 7초 후 status로 기록한다. 0.5의 장면 외 status 명령은 안내가 있었고 0.6에서는 QA용 표식만 남긴다. 0.5는 overlay와 pollNs 기록이 없으므로 전체 초기 구간으로 비교한다.
- 0.6은 접속 직후 렌더러 준비가 동작한다. 설정된 팩, 서버가 ready로 처리한 시각과 창 활성 여부, 제한 함수 누적값을 확인한다. 직접 실행하면 events.txt에는 필터링한 server.log의 QFX mark, prime, scene, field 줄을 보존한다. 최초 5초와 6.5초를 집계할 때 순간적인 긴 프레임을 제거하지 않는다.

### 지속 시험

- 전투실에 입장한 채로 로컬 관전자 39개를 연결한다. 추가 인원만 관전 모드로 enter를 호출하고 전체에 front, high를 적용한다. 이어서 `execute as @a run qfx ensemble 1`을 입력한다. 40명과 노드 수를 확인한다. 194.7초 간격으로 4, 16을 순서대로 적용한다. 마지막 명령 후에도 같은 시간 동안 기다린다.
- 각 조건의 age 0부터 240틱 준비 뒤 1,200틱 세 구간을 분석한다. 앞서 입력한 ensemble 표식을 events.txt에 보관한다. peers/에 관전자별 CSV를 넣는다. 각 틱에서 40 × (7 + 캐릭터 수 + 타격 시 1)개인지 검증한다. 전투실을 나가고 시험용 관전자를 종료한다.
- 일반 월드에서는 연못 원점에서 probe live 24를 실행한다. x는 92.5, 97.5, 103.5, 108.5, z는 94.5, 98.5, 102.5, 106.5, y는 −60이다. 첫 지점은 cast, 나머지는 cast add로 배치한다. 카메라를 (100.5, −48, 115.5), 180°/38°로 옮기고 10초 이상 기다린 뒤 status를 입력한다. 1,200틱 이후에 캡처한다.

### 화질 확인

- fixture5.txt의 가림막 하나를 둔다. 가려진 벽을 책장으로 바꾸고 x=97..103, y=−60..−54, z=89에 유리를 한 겹씩 바꾼다. 일반, 적색, 청색 순이다. 청색은 유지하고 뒤의 책장을 금 블록으로 바꾼다. z=88에 적색 유리 한 겹을 추가한다. 그 후 두 번째 불투명 벽을 설치하고 금 블록과 책장을 비교한다. 시험 후 원래 블록을 복구한다.
- 지붕은 fixture5.txt의 180°/40° 시점을 사용한다. 일반 월드의 QA 전용 명령 `/qfx qa_tiles`는 각 텍스처 행의 RGB와 알파를 각각 24비트로 해시한다. 이때 캡처한 파일이 proof.png다. 히스토리의 tile slot 로그를 tiles.txt에 모은다. 이 화면은 무결성 확인으로만 쓰고 실시간 반사를 다시 켠다.
- 추가로 (100.5, −51.0, 108.5), 180°/62° 카메라에서 x=93..107, z=97..108의 y=−49에 불투명 천장을, y=−50에 색유리를 놓는다. 각 층은 180칸이다. 카메라 위쪽의 천장을 새긴 석영, 책장 순으로 바꾸고 유리는 청색, 적색 순으로 바꾼다. 제거하고 원래 화면과 비교한다.
- 16명 비교에는 평지의 흰 콘크리트 위 x=33.5부터, z=30.5부터 각각 8칸 간격으로 4×4 배치한다. 카메라는 (45.5, −36.5, 46.0), 180°/82°다. tick freeze 후 cast toggle, cast reverse 및 tick step으로 확인한다. 촬영을 마치면 반드시 tick unfreeze를 사용하고 시험한 평면만 복구한다.

### 배포본 검산

배포 ZIP의 QFX 디렉터리를 기준으로 실행한다. 0.6 패키지에는 이전 릴리스 전체의 로그를 반복해서 담지 않았다. 실기 검산용 Python에는 NumPy와 Pillow가 필요하다.

```sh
rtk proxy python3 qa/entry.py ../evidence/old1 ../evidence/old2 ../evidence/old3 ../evidence/final1 ../evidence/final2 ../evidence/final3 ../evidence/early ../evidence/late
rtk proxy python3 qa/fps6.py ../evidence/forty ../evidence/mixed
rtk proxy python3 qa/verify_tiles.py ../evidence/screenshots
rtk proxy python3 qa/pixels6.py ../evidence/screenshots
```
