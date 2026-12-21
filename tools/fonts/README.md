# 리소스팩 서체 원본

아래 세 글꼴은 Google Fonts 저장소의 SIL Open Font License 1.1 원본이다. 파일명은 빌드에서 읽기 쉽게 정리했다. 글꼴 자체와 각 저작권 고지의 Git blob ID는 다음과 같다.

|서체|역할|TTF blob|OFL blob|
|---|---|---|---|
|[나눔명조 Bold](https://github.com/google/fonts/blob/main/ofl/nanummyeongjo/NanumMyeongjo-Bold.ttf)|대형 한글, 무기명과 보스명|`23b79de4816b8a302e2e1b9276d22a41ba1757c4`|[f1277166eb2e0a38c6a487149827c5c3b34d4e2b](https://github.com/google/fonts/blob/main/ofl/nanummyeongjo/OFL.txt)|
|[Noto Sans KR](https://github.com/google/fonts/blob/main/ofl/notosanskr/NotoSansKR%5Bwght%5D.ttf)|조작 안내, 전투 수치와 채팅|`b386890ba945e1f39448a6b59f20c5d194f58808`|[1c9f43281b8f216c5461fe9ac729afbade7724e4](https://github.com/google/fonts/blob/main/ofl/notosanskr/OFL.txt)|
|[Cinzel](https://github.com/google/fonts/blob/main/ofl/cinzel/Cinzel%5Bwght%5D.ttf)|라틴 문자와 단축키|`d218a0b9c8879fd5a708872cc0ef357e507b35ca`|[afdfd1412be934fe7cc40a5a2c5e06e354c44dcf](https://github.com/google/fonts/blob/main/ofl/cinzel/OFL.txt)|

`git hash-object tools/fonts/<파일명>`으로 원본을 확인한다. 빌드는 로컬 파일만 읽는다. 리소스팩에는 전용 비트맵과 `licenses/` 아래 저작권·사용 조건 전문이 포함된다. TTF 3개는 소스에만 둔다. 문장과 날개, 해와 종, 균열, 조명, 무기, 체력계 등은 `tools/lettering.py`에서 직접 그린다.
