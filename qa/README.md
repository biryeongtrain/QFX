# QFX Engine 검증

저장소 루트에서 JDK 25와 Python 3을 사용한다. 리그와 팩 생성에는 NumPy와 Pillow, GLSL 링크 검사에는 `glslangValidator`가 필요하다. 기본 클라이언트 JAR 경로는 `~/.gradle/caches/fabric-loom/26.3/minecraft-client.jar`다. 다른 경로를 쓰면 빌드에 `-PqfxClientJar=/path/to/minecraft-client.jar`를 추가하고 두 셰이더 검사 스크립트에도 첫 인자로 같은 파일을 전달한다.

## 라이브러리와 소비 모드

```sh
export QFX_PYTHON="$(command -v python3)"
./gradlew build :qfx-engine:publishAllPublicationsToStagingRepository
./gradlew -p examples/engine -PqfxRepo="$PWD/qfx-engine/build/staging-repo" clean build verifyEngine
```

첫 명령은 엔진을 테스트하고 서버 JAR, 소스 JAR, 제작 도구 ZIP을 로컬 Maven 디렉터리에 기록한다. 둘째 명령은 별도 예제가 해당 디렉터리의 엔진을 사용하도록 한다. 출력의 `QFX consumer SHA-256`과 `qfx-engine/build/libs/`에 있는 서버 JAR의 SHA-256이 일치해야 한다. 공개 저장소에 업로드하는 단계는 없다.

## 팩과 셰이더

```sh
python3 qa/check_engine.py
python3 qa/check_shaders.py
python3 qa/check_chroma.py
python3 qa/check_pack.py
python3 qa/validate_rigs.py
python3 qa/check_extended.py
python3 .agents/skills/qfx-server-visuals/scripts/check_pack.py \
  qfx-engine/build/libs/qfx-engine-0.18.2+26.3.jar --require-chroma --require-optics
```

- `check_engine.py`는 서버 진입점, 믹스인, 리그와 그림자 등록표, 후처리 참조 및 아이템 셰이더 7가지 조합을 확인한다.
- `check_shaders.py`와 `check_chroma.py`는 후처리 단계의 링크, 타일 크기와 입력 연결을 확인한다.
- `check_pack.py`는 모델의 UV와 색상 데이터 주소를 읽고 내장 리그의 접촉 프레임을 복원한다.
- `validate_rigs.py`와 `check_extended.py`는 임포트, 모프와 재질, IK, 양방향 그림자 깊이를 검사한다. DracoPy와 meshoptimizer를 설치한 환경에서는 `python3 qa/check_extended.py --codecs`로 압축 입력도 확인할 수 있다.
- 프로젝트 스킬 검사기에 `--polymer /path/to/resource_pack.zip`을 추가하면 최종 배포 팩과 비교한다.

## 실클라이언트 측정

[검증 절차](../.agents/skills/qfx-server-visuals/references/verification.md)에 따라 분리된 테스트 서버와 클라이언트에서 측정한다. [FrameLog.java](FrameLog.java)는 테스트용 클라이언트의 계측 소스다. 서버 라이브러리에 포함되지 않는다. 녹화와 프레임 측정은 따로 실행한다. 오프라인 검사로는 클라이언트 화질이나 FPS를 확인할 수 없다.
