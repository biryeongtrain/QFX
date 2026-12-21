# 호환성과 실측

## 팩 경로와 충돌

1. 호스트의 기존 `config/polymer/auto-host.json`에서 공급자·주소·해시 옵션을 확인한다. 운영자의 설정을 보존한다. `polymer:external`이면 `polymer/qfx-export/` 내용이 `settings.address` 아래 같은 경로로 제공되어야 한다. 출력 루트만 `-Dqfx.polymerExportDir=/absolute/path`로 지정할 수 있다. QFX는 이 파일들을 원격 CDN으로 복사하지 않는다.
2. 로그의 `QFX Polymer external export`와 `sha1=`을 확인한다. `polymer/resources+<SHA-1>.zip` 또는 `polymer/resources+pack.zip`이 실제 공개된 파일과 일치해야 한다. 테스트용 HTTP 서버는 127.0.0.1에 한정한다. 게임 JAR 안의 `qfx-engine.zip`, `qfx.zip`, 개인 제작 ZIP은 서버 입력으로만 쓴다.
3. 스킬 디렉터리 기준으로 Python 3 표준 라이브러리 검사기를 실행한다. 패키지를 변경하거나 호스트에 접속하지 않는다. `--polymer`를 생략하면 내장 자료만 확인한다. 별도 입력 ZIP을 쓰면 `--engine-pack build/custom.zip`을 덧붙인다.

```sh
python3 scripts/check_pack.py /path/qfx-engine-0.18.2+26.3.jar --polymer /path/resource_pack.zip --require-chroma --require-optics
python3 scripts/check_pack.py /path/qfx-engine-0.18.2+26.3.jar --polymer /path/merged.zip --require-chroma --require-optics --require-displayhud
python3 scripts/check_pack.py /path/qfx-0.16.0+26.3.jar --polymer /path/raid.zip --require-chroma
```

4. `--require-chroma`는 광원 API, 모델, 텍스처, MIT 고지와 후처리 패스를 검사한다. `--require-optics`는 0.18.2 독립 엔진의 차광 페이지, 광학 데이터 길이, 후처리 순서, RenderScale 자산도 검사한다. 통합 게임의 별도 팩은 `--require-chroma`만 사용한다. 외부 JAR 버전과 내장 엔진 버전이 다를 수 있다.
5. `--polymer`는 기본적으로 자산을 바이트 단위로 비교한다. DisplayHud 조합과 아틀라스는 별도 검사한다. 월광 0.5.13처럼 호스트가 광학 셰이더를 합성하면 우선 변경 경로가 `optical_cast.fsh`와 `optical_live.fsh` 둘뿐인지 확인한다. 엔진 원본과 호스트의 검토된 합성 코드로 두 파일을 따로 만들고 `--require-optics --polymer /path/to/served.zip --optical-shaders /path/to/expected`를 사용한다. 이 폴더 바로 아래에 두 파일을 둔다. 비교 대상 ZIP에서 추출한 파일을 정답으로 사용하지 않는다. 이 옵션은 두 파일의 비교 기준만 바꾼다.
6. `minigame-lib 2.4.1+26.3`의 DisplayHud가 같이 있으면 `QFX composed DisplayHud and world item shaders` 로그를 확인한다. 호스트 진입점 `qfxHostItem()`을 먼저 실행하고 `displayhud_is_hud(Position)`인 정점에는 QFX 변환을 적용하지 않는다. 다른 버전은 실제 include와 위치, sampler, varying을 확인한다. QFX 저장소에서 아래 명령으로 병합된 셰이더의 일곱 변형을 검사한다. `glslangValidator`가 필요하다.

```sh
python3 qa/check_engine.py /path/minecraft-client.jar qfx-engine/build/libs/qfx-engine-0.18.2+26.3.jar /path/resource_pack.zip
```

## 전용 서버와 화면

26.3 전용 테스트 서버와 같은 버전의 실클라이언트를 사용한다. 로컬에 있으면 `copper-golem-vision-client-fabric-26-3` 스킬을 참고한다. 기존 게임·서버와 포트, 저장 폴더, 계정을 분리한다. 허가 없이 운영 JAR을 바꾸거나 재시작하지 않는다.

| 상황 | 확인할 항목 |
|---|---|
| 독립 예제 | 운영자 권한으로 수면 위에서 `/qfxexample water` 실행 후 뒤로 물러난다. 거울 비교는 `mirror`를 쓴다. 두 리그·비·반사·공격 직후 링을 확인한다. `stats`로 관객별 상태를 본다. |
| HUD 병용 | HUD를 켠 상태로 고정 아이콘과 움직이는 월드 물체를 함께 캡처한다. 카메라를 돌린 뒤 아이콘 위치와 `/qfxexample stop` 후 HUD 잔존을 확인한다. FOV 기능이 GameTime을 바꾼다면 클립 속도도 비교한다. |
| 격리 | 같은 지점에서 선택자와 미선택자, 가능하면 팩 거절자도 접속한다. 미선택자의 노드와 패킷 증가분이 0인지 확인한다. 접속별 누계는 정리 후에도 남는다. |
| 변경·정리 | 시야 밖 블록 하나를 바꿔 변경 페이지와 HTTP 재요청 유무를 확인한다. SAFE 전환, 600틱 만료, 수동 종료, 사망·차원 이동·로그아웃·재접속 후 잔상, 노드, 후처리와 다음 장면 재생을 확인한다. |
| 통합 게임 | 직업창 왼쪽 클릭·우클릭·Esc, 최소 인원 미달, 직업 선택자만 출정, 패배·귀환 후 아이템·HUD·카메라 복구를 확인한다. 엔진 독립 예제에는 이 흐름이 없다. |

## 비용과 공개 검증

실제 렌더링 루프를 계측한 경우에만 다음 명령을 쓴다. 입력은 `unix_ms,frame_ns` 두 열이다. 첫 열은 프레임 종료 시각의 Unix 밀리초이고 두 번째 열은 직전 프레임과의 간격을 나노초로 나타낸다. CSV 헤더는 선택 사항이다. `START_MS`는 같은 시계로 기록한 장면 시작 시각이다. 관찰용 클라이언트에 별도 계측을 추가했다면 그 사실을 밝힌다.

```sh
python3 scripts/frame_stats.py frames.csv --start-ms "$START_MS" --entry-ms 5000 --steady-ms 20000
```

전체 파일을 한 구간으로 집계할 때는 `--start-ms`를 생략한다. 지정한 창 전후에 표본이 모자라면 오류로 종료한다. `p100`은 최대 간격이다. 첫 진입과 재진입 모두 같은 조건으로 측정하고 화면을 찍는 회차와 계측 회차를 분리한다.

- 같은 기기·해상도·시야·인원·장면·서버 설정으로 비교한다. FPS 제한 해제 시 창 활성 상태, 백그라운드 제한과 VSync를 확인한다. 서버 첫 기동, 첫 접속, 팩 리로드, 첫 장면, 재진입, 안정 구간을 구분한다. 프레임 기록과 서버 로그를 같은 시각으로 맞춘다. 캡처·GC·청크 로딩·셰이더 준비가 겹친 시점을 남긴다.
- 프레임 간격 ms의 p50·p95·p99·최대, 33.3ms 초과 횟수와 `1000 / 평균 간격(ms)`을 기록한다. 서버 `tick query`는 표본 수와 함께 기록한다. `fx.stats`의 노드와 패킷은 전송 바이트·GPU 시간과 구분한다. `-Dqfx.qa=true`의 `field READY`·`SYNC`로 스캔 비용과 페이지 수를 확인한다. 단일 지연 원인을 판단할 때는 JFR이나 별도 프로파일을 대조한다.
- 통합본 `ScenePrimer`는 실제 셰이더와 모델을 접속 시 분산 준비한다. 독립 엔진 0.18.2는 [선택형 사전 준비](chroma.md)의 `fx.prepare(p)`를 지원한다. 준비 자체의 비용, 접속 직후 전환과 미선택자에게 노출되는 프레임을 함께 측정한다. 캐시와 선행 장면, 보스의 공격 순서·진행 방향이 다른 결과는 별도 회차로 보고한다.
- 검증할 때는 빌드, 정적 셰이더 검사, 실제 화면, 성능, 오디오를 따로 보고한다. 프로토콜 접속자를 렌더링 클라이언트로 세지 않는다. 구체적인 게시 요청이 있을 때만 `r2-maven-publish`를 따라 `:qfx-engine:publishToR2 -PdryRun=true`와 경로·버전 확인을 먼저 진행한다. 게시 후 공개 메타데이터·해시와 독립 소비 빌드를 확인한다.
