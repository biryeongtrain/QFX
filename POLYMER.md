# QFX Engine · Polymer AutoHost

Minecraft 26.3 전용 서버 · Java 25 · Fabric Loader 0.20.1 · Fabric API 0.164.0+26.3 · Polymer Bundled 0.18.8+26.3

## 서버 설치

1. 서버의 `mods/`에 게임 모드, Fabric API, Polymer Bundled와 [엔진 JAR](ENGINE.md)을 설치한다. 게임 모드에 엔진이 내장되어 있으면 별도 엔진 JAR은 생략한다.
2. 운영자의 `config/polymer/auto-host.json`을 사용한다. QFX는 파일을 생성하거나 수정하지 않는다. Polymer 자체는 시작할 때 설정을 정규화할 수 있다. 기존 설정이 없다면 [external 예시](examples/engine/auto-host.external.json)를 참고해 실제 주소를 지정한다. 예시의 `required`와 `mod_override`는 모두 `false`다. 기존 서버에서 팩 거절 시에도 접속을 허용하려면 이 두 값을 확인한다. `server.properties`에 별도 필수 팩을 걸어 둔 경우 그 정책도 적용된다.
3. 서버 시작 시 QFX가 Polymer에 자산을 등록한다. 접속 시 팩 제안은 AutoHost가 맡는다. QFX는 팩 적용 여부를 확인하지 않는다. 팩을 거절한 플레이어에게도 퍼즐과 전투에 필요한 신호가 전달되도록 게임에서 별도 안내를 준비한다.

## 외부 호스팅

- `enabled`를 켜고 `type`은 `polymer:external`로 둔다. `settings.address`는 마지막 슬래시가 없는 공개 기본 주소다. 예를 들어 `https://cdn.example.org/minecraft`를 쓰면 이 주소 아래에 아래 디렉터리의 **내용**을 제공한다.
- 기본 내보내기 경로는 서버 작업 폴더의 `polymer/qfx-export/`다. 다른 디렉터리나 외부 서버와의 공유 볼륨을 사용하려면 JVM 옵션 `-Dqfx.polymerExportDir=/srv/www/minecraft`로 변경한다. 이 옵션은 로컬 경로만 바꾸며 공개 주소와 제공자는 Polymer가 결정한다.
- `include_hash_in_name`이 켜져 있으면 기본 파일은 `polymer/resources+<SHA-1>.zip`이다. 꺼져 있으면 `polymer/resources+pack.zip`이다. 외부 서버는 URL의 `+` 문자를 보존하고 ZIP을 변형 없이 제공해야 한다. 고정 이름에 장기 캐시를 적용하지 않는다.
- `polymer/resource_pack.zip`은 Polymer의 기본 생성 결과다. QFX는 완성된 통합 팩을 외부 경로로 복사한다. 운영 중인 서버에서 이미 같은 경로를 생성하고 있다면 기본 내보내기 폴더를 별개로 유지할 수 있다. 다른 주소로 자동 업로드하거나 별도 HTTP 서버를 실행하지 않는다.
- 서버 로그에서 `QFX Polymer AutoHost generated`의 SHA-1을 확인하고, 클라이언트에서 받은 통합 ZIP과 대조한다. 클라이언트에 QFX나 Polymer를 설치할 필요가 없다. 외부에서 가져오지 못하면 주소, 파일명, 접근 권한, 캐시를 확인한다. 수동 재생성은 `/polymer generate-pack reload`로 실행한다. 접속자의 리소스팩을 다시 불러오므로 점검 중 사용한다.
