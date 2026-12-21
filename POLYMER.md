# QFX 0.16.0 · Polymer AutoHost

Minecraft 26.3 전용 서버 · Java 25 · Fabric Loader 0.20.1 · Fabric API 0.164.0+26.3

아래 설치 및 운영 절차는 레이드 배포본 기준이다. 0.15.0부터 레이드 JAR에 `qfx-engine`이 내장된다. 별도 모드에서 공용 엔진만 쓰는 절차는 [엔진 안내](ENGINE.md)에 있다.

1. 서버를 멈춘 뒤 기존 QFX와 Polymer의 중복 설치를 피하며 `mods`의 두 JAR을 배치한다. Fabric API는 기존 서버에 따로 필요하다.
2. 운영자의 `config/polymer/auto-host.json`을 사용한다. QFX는 파일을 생성하거나 수정하지 않는다. Polymer 자체는 시작할 때 설정을 정규화할 수 있다. 기존 설정이 없다면 [external 예시](examples/auto-host.external.json)를 참고해 실제 주소를 지정한다. 예시의 `required`와 `mod_override`는 모두 `false`다. 기존 서버에서 팩 거절 시에도 접속을 허용하려면 이 두 값을 확인한다. `server.properties`에 별도 필수 팩을 걸어 둔 경우 그 정책도 적용된다.
3. 공개 레이드용 설정을 쓸 때만 기존 서버 실행 명령의 `-jar` 앞에 `@qfx-open.args`를 추가한다. 인증, 화이트리스트, 서버 실행 파일은 운영 환경을 유지한다.
4. 접속 후 운영자는 `/vesper roles`, 플레이어는 `/vesper`를 사용한다. 직업을 선택하면 참가가 확정된다. 운영자가 `/vesper start`를 입력하면 현재 참가자만 즉시 출발한다. 콘솔에서는 `vesper start`를 사용한다. 운영자 자신은 직업을 고른 경우에만 포함된다. 기본 2~30명이며 취소는 `/vesper leave`다.

## 역할 선택과 팩

QFX는 접속자의 팩 수락 및 적용 여부를 수집하거나 확인하지 않는다. 거절해도 직업 선택과 레이드 입장, 전투를 막지 않는다. 팩 없이 전용 직업창이나 모델이 정상 표시되지 않으면 `/vesper chat`에서 기본 글꼴 버튼을 사용하거나 `/vesper open blade`, `/vesper open guard`, `/vesper open cantor`로 참가한다. `/qfx pack`은 운영자가 본인에게 다시 요청할 때만 쓴다.

## 외부 호스팅

- `enabled`를 켜고 `type`은 `polymer:external`로 둔다. `settings.address`는 마지막 슬래시가 없는 공개 기본 주소다. 예를 들어 `https://cdn.example.org/minecraft`를 쓰면 이 주소 아래에 아래 디렉터리의 **내용**을 제공한다.
- 기본 내보내기 경로는 서버 작업 폴더의 `polymer/qfx-export/`다. 다른 디렉터리나 외부 서버와의 공유 볼륨을 사용하려면 JVM 옵션 `-Dqfx.polymerExportDir=/srv/www/minecraft`로 변경한다. 이 옵션은 로컬 경로만 바꾸며 공개 주소와 제공자는 Polymer가 결정한다.
- `include_hash_in_name`이 켜져 있으면 기본 파일은 `polymer/resources+<SHA-1>.zip`이다. 꺼져 있으면 `polymer/resources+pack.zip`이다. 외부 서버는 URL의 `+` 문자를 보존하고 ZIP을 변형 없이 제공해야 한다. 고정 이름에 장기 캐시를 적용하지 않는다.
- `polymer/resource_pack.zip`은 Polymer의 기본 생성 결과다. QFX는 완성된 통합 팩을 외부 경로로 복사한다. 운영 중인 서버에서 이미 같은 경로를 생성하고 있다면 기본 내보내기 폴더를 별개로 유지할 수 있다. 다른 주소로 자동 업로드하거나 별도 HTTP 서버를 실행하지 않는다.
- 정적 반사 명령 `/qfx probe snapshot`과 `snapshotwater`는 `qfx/snapshot/` 아래의 임시 파일을 사용한다. 외부 웹 서버가 실시간으로 같은 디렉터리를 볼 수 있게 한다. 폴더 목록과 임시 파일 캐싱은 끈다. 임시 파일은 새 캡처로 교체하거나 취소·이탈할 때 또는 전송 후 600틱이 지나면 정리한다. 일반 원정과 실시간 지형 반사는 임시 팩을 요구하지 않는다.
- 새 버전은 기존 QFX 전용 팩 URL과 HTTP 리스너를 사용하지 않는다. 서버의 이전 QFX 전용 배포 인자를 제거한다. 다른 모드용 설정은 보존한다.
- 서버 로그에서 `QFX Polymer AutoHost generated`의 SHA-1을 확인하고, 클라이언트에서 받은 통합 ZIP과 대조한다. 클라이언트에 QFX나 Polymer를 설치할 필요가 없다. 외부에서 가져오지 못하면 주소, 파일명, 접근 권한, 캐시를 확인한다. 수동 재생성은 `/polymer generate-pack reload`로 실행한다. 접속자의 리소스팩을 다시 불러오므로 점검 중 사용한다.
