# 키싱크 (KeySync)

[![Build APK](https://img.shields.io/github/actions/workflow/status/sesthemt99-spec/keymaping/ci.yml?label=Build%20APK)](https://github.com/sesthemt99-spec/keymaping/actions)
[![release](https://img.shields.io/github/v/release/sesthemt99-spec/keymaping?label=release)](https://github.com/sesthemt99-spec/keymaping/releases/latest)

게임패드·키보드·마우스 입력을 화면 터치로 완벽하게 동기화하는 개인용 안드로이드 앱이에요. 광고가 없고, 본인 기기에서만 쓰는 용도로 만들었어요.

- **최신 릴리스 (APK 다운로드):** https://github.com/sesthemt99-spec/keymaping/releases/latest
- **전체 릴리스 목록:** https://github.com/sesthemt99-spec/keymaping/releases
- **자동 빌드 (GitHub Actions):** https://github.com/sesthemt99-spec/keymaping/actions

## 주요 기능
- 버튼 → 터치, 스틱/WASD → 이동 조이스틱, 오른쪽 스틱/마우스 → 시점 조작
- 매크로(여러 지점 연속 터치) — 시퀀스(한 번 훑기) / 연타(누르고 있는 동안 반복) / 토글(다시 누르면 멈춤) 중 선택, 장면 전환 키
- FPS, MOBA, RPG, 레이싱, 격투 기본 프리셋
- 게임별 프로필 자동 전환 (게임을 켜면 그 게임 배치로 자동 변경)
- 레노버 데스크탑 모드 on/off, 허브로 연결한 외부 모니터(HDMI) 자동 대응
- USB-C 허브로 연결한 유선 패드·키보드·마우스·터치패드 인식
- K2er 개인 키매핑 가져오기
- 앱 내 자동 업데이트: GitHub Releases에서 새 버전을 확인하고, 받아서 바로 설치할 수 있어요
- 내장 게임 프리셋: 원스휴먼·디아블로 4·쁘띠 플래닛 완성형 배치를 내 프로필로 바로 복사해서 쓸 수 있어요
- 프로필 빠른 전환, 백업(JSON 내보내기·가져오기)

## 요구 사항
- Android 10 이상 (Android 16 포함)
- Shizuku 설치 및 실행 (무선 디버깅 방식)
- "다른 앱 위에 표시" 권한
- (자동 업데이트를 쓰려면) 인터넷 연결, 그리고 설치 시점에 "출처를 알 수 없는 앱 설치" 허용

## 설치 및 처음 설정
1. [최신 릴리스](https://github.com/sesthemt99-spec/keymaping/releases/latest)에서 받은 APK를 태블릿/폰에 설치하세요. "출처를 알 수 없는 앱" 경고는 허용하세요.
2. Play 스토어에서 Shizuku를 설치하고, 안내에 따라 무선 디버깅으로 시작하세요. 기기를 재부팅할 때마다 다시 시작해야 해요.
3. 키싱크를 열고 Shizuku 권한과 "다른 앱 위에 표시" 권한을 허용한 뒤 매퍼 시작을 누르세요.
4. 게임을 켜고 화면에 뜬 동그란 버튼을 길게 누르면 배치 편집기가 열려요. 컨트롤을 게임 버튼 위로 끌어다 놓고 저장하세요.
5. 떠 있는 버튼을 한 번 누르거나, 단축키(기본: 패드 홈 버튼 / 키보드 F12)를 누르면 매핑이 켜지고 꺼져요.
6. PC로 화면공유/미러링을 할 때 화면이 멈추면, 단축키(기본: 키보드 F11) 또는 알림의 "오버레이 숨기기" 버튼으로 매핑은 켠 채 떠있는 버튼 자체를 숨길 수 있어요(다시 F11이나 알림으로 되돌려요).

## 사용법

### 배치 편집기
- ＋버튼: 탭 한 번으로 누를 버튼
- ＋이동: 스틱 또는 WASD로 조작하는 이동 조이스틱
- ＋시점: 오른쪽 스틱 또는 마우스로 조작하는 시점(카메라)
- ＋매크로: 여러 지점을 순서대로 눌러야 하는 동작(스킬 콤보 등). 실행 방식은 시퀀스(누르면 한 번 훑고 끝) / 연타(누르고 있는 동안 반복, 연사용) / 토글(한 번 누르면 시작, 다시 누르면 멈춤) 중에서 고를 수 있어요.
- ＋장면키: 다른 배치(장면)로 전환하는 버튼
- 컨트롤을 탭하면 키 지정, 크기, 감도 등을 설정할 수 있어요.

### 프로필
- 메인 화면에서 프로필을 누르면 편집, 게임 연결(자동 전환), 데드존, 배치 표시 등을 설정할 수 있어요.
- 게임을 프로필에 연결해 두면, 그 게임을 켤 때 자동으로 해당 배치로 바뀌어요.

### 화면 모드
- 레노버 데스크탑 모드를 켜고 끄면 해상도·배율 변화를 자동 감지해서, 모드별로 따로 저장된 배치를 적용해요.
- 허브로 외부 모니터(HDMI)를 연결하면, 게임이 떠 있는 화면(태블릿/모니터)에 자동으로 터치를 넣어요. 메인 화면의 터치 대상 화면에서 자동/태블릿 고정/모니터 고정을 선택할 수 있어요.

### 입력 장치 연결 확인
- 연결된 장치: 인식된 게임패드/키보드/마우스 목록. 인식 안 된 장치는 눌러서 직접 게임패드로 지정할 수 있어요.
- USB·허브 진단: 허브 뒤에 연결된 장치가 입력 장치로 등록됐는지 확인해요.
- 🎮 입력 테스트: 키보드 키, 마우스 클릭/이동, 패드 버튼을 눌렀을 때 어느 장치에서 들어오는지 실시간으로 보여줘요.

### K2er에서 가져오기
- K2er 앱에서 게임별로 프리셋을 적용해 두면, 키싱크의 ⇩ K2er에서 가져오기로 버튼 위치·키·스틱·시점·매크로를 그대로 옮길 수 있어요.
- K2er가 태블릿에 저장한 내 설정만 가져와요. K2er 서버의 유료 프리셋 라이브러리는 가져오지 않아요.

### 내장 게임 프리셋
프로필 화면의 🎮 내장 게임 프리셋에서 만들기를 누르면 완성형 배치를 바로 고를 수 있어요. 원본은 항상 보호되고(선택할 때마다 새로 복사해서 내 프로필로 만들어요), 고른 직후에 태그와 조정 메모를 다이얼로그로 보여줘요.
- 원스휴먼(Once Human) — 이동(스틱/WASD)·시점(오른쪽 스틱/마우스), 사격·조준·점프·웅크리기·질주·재장전·무기 전환·상호작용/루팅·무기 메뉴(모듈) 등 기본 전투 배치, 그리고 연사 보조(REPEAT)·채집 유지(TOGGLE) 매크로 예시가 들어있어요.
- 디아블로 4(Diablo 4) — 이동·시점, 기본 공격·회피·핵심 스킬 3개·궁극기·물약·상호작용·탈것 배치, 그리고 기본공격 연타(REPEAT)·스킬 콤보 반복(TOGGLE) 매크로 예시가 들어있어요.
- 쁘띠 플래닛(Petit Planet) — 레노버 리전 Y700 5세대(8.8인치, 16:10, 가로 3040×1904) 가로 모드 기준 배치예요. 이동(WASD)·시점, 도구 사용(좌클릭)·상호작용/줍기/대화·점프/건너기·대시/스프린트·도구 휠·정밀 농사/페인트 모드 전환·가구 회전(반시계/시계)·카메라 줌 인/아웃·임무 노트·메뉴를 포함하고, 매핑 ON/OFF(F12)·오버레이 숨기기(F11)·마우스 조준 전환(`)와 겹치는 키는 쓰지 않아요. 농사·낚시·채집·회전 조작의 타이밍을 방해하지 않도록 연타(REPEAT)/토글(TOGGLE) 매크로는 일부러 넣지 않았고, 다른 기기/해상도에서는 배치 편집기로 미세 조정 후 JSON 백업을 권장해요.

두 프리셋 모두 화면 비율(태블릿 가로/세로, 외부 모니터·데스크톱 모드)이 바뀌면 그 화면 모드로 처음 들어갈 때 한 번만 좌표를 손보면 되도록, 프로필의 "설명 메모 보기"(프로필 메뉴)에 뭘 조정하면 좋은지 적어놨어요.

### 프로필 백업 (JSON 내보내기·가져오기)
- ⇪ 백업 내보내기: 모든 프로필(배치·매크로 포함)을 JSON 파일 하나로 만들어 "다른 앱으로 전달" 화면을 띄워줘요. 파일 앱, 메신저, 클라우드 등 원하는 곳으로 보내 보관하면 돼요.
- ⇩ 백업 가져오기: 그 JSON 파일을 다시 선택하면, 안에 들어있는 프로필 목록을 보여주고 원하는 것만 골라서 복원할 수 있어요(같은 이름의 프로필이 있으면 덮어써요). 기기를 바꾸거나 실수로 프로필을 지웠을 때 유용해요.

## 자동 업데이트
메인 화면 업데이트 항목에서:
- 지금 업데이트 확인: sesthemt99-spec/keymaping의 공개 GitHub Releases에서 releases/latest를 인증 토큰 없이 조회해, 현재 버전(BuildConfig.VERSION_NAME/VERSION_CODE)과 비교해요.
- 앱 시작 시 자동으로 업데이트 확인 토글로 켜고 끌 수 있고(기본값: 켜짐), 마지막으로 확인한 시각도 보여줘요. 자동 확인은 앱이 켜져 있는 동안 한 번만 실행되고(중복 호출 방지), 수동 확인과 동시에 겹치지도 않아요.
- 새 버전이 있으면 버전 번호·릴리스 노트 요약·APK 크기를 보여주는 다이얼로그가 뜨고, 업데이트를 누르면 0~100% 진행률과 함께 APK를 받아요. 이미 같은 이름·크기로 받아둔 파일이 있으면 다시 받지 않고(중복 다운로드 방지), 실패한 다운로드의 임시 파일은 자동으로 정리돼요.
- 릴리스에 체크섬 자산(<APK 이름>.sha256)이나 릴리스 설명에 SHA-256 해시가 있으면, 다운로드가 끝난 뒤 그 값과 실제 파일 해시를 비교해요. 체크섬이 안 맞으면 파일을 지우고 실패로 안내해요(체크섬 정보가 아예 없는 릴리스는 검증 없이 넘어가요).
- 네트워크 오류나 GitHub API Rate Limit(403/429)이 나면 앱이 죽지 않고 원인을 알려주는 메시지만 보여줘요.
- 설치할 때 "출처를 알 수 없는 앱 설치" 권한이 없으면 설정 화면으로 바로 보내줘요. 업데이트는 같은 서명 키로 만든 APK끼리만 자리에서 바로 설치돼요(아래 "알아둘 점" 참고). 기존 프로필(JSON), K2er로 가져온 키매핑, 배치 설정은 앱 업데이트와 무관하게(안드로이드가 앱 데이터를 보존하므로) 그대로 유지돼요.

## 알아둘 점
- 매핑이 켜져 있는 동안 이 앱이 게임패드(그리고 필요시 키보드/마우스)를 독점해요. 게임은 터치 입력만 받아요.
- 화면을 직접 터치하면서 매핑을 같이 쓰면 일부 기기에서 터치가 끊길 수 있어요.
- 온라인 게임 중 일부는 입력 변환 앱을 제재할 수 있으니 주의하세요.
- PC 화면공유/미러링과 함께 쓸 때: 이 앱은 FLAG_SECURE(화면 보호)를 어디에도 쓰지 않고, "플레이 중 배치 표시(HUD)"를 켠 채 매핑을 켜도 실제 컨트롤이 있는 영역만큼만 오버레이가 뜨도록(화면 전체를 덮지 않도록) 만들었어요. 다만 일부 안티치트가 있는 온라인 게임(원스휴먼 등)은 매핑이 꺼져 있어도 항상 떠 있는 작은 버튼(48dp) 자체를 감지해서 자기 화면을 보호 모드로 바꿔 화면공유가 멈추는 경우가 있어요 — 이럴 때는 단축키(기본 F11, 설정에서 변경 가능) 또는 알림의 "오버레이 숨기기" 버튼으로 매핑은 그대로 켠 채 떠있는 버튼 창만 숨길 수 있어요. 숨긴 뒤 다시 같은 단축키나 알림 버튼을 누르면 되돌아와요.
- 자동 업데이트는 서명 키가 같을 때만 "자리에서 바로 설치"가 돼요. 릴리스 Secrets(SIGNING_KEY_STORE_BASE64 등)를 등록해 항상 같은 키로 서명하면 문제없이 업데이트돼요. Secrets 없이 디버그 키로 대체 서명된 빌드를 썼다가 나중에 실제 키로 바꾸면(또는 그 반대), 안드로이드가 "서명이 다른 앱"으로 보고 설치를 거부해요 — 이 경우 기존 앱을 지우고 새로 설치해야 하고, 프로필 등 앱 데이터는 삭제돼요(기기 백업을 해뒀다면 복원 가능).

## 모듈 구조

```
app/src/main/java/com/personal/padmapper/
├─ engine/   입력 캡처·파싱, 데드존·감도·매크로 엔진, 터치 주입 (안드로이드 비의존 순수 로직은 별도 파일)
│  ├─ InputDevices.kt / DeviceReader.kt   장치 열거·탐지, /dev/input 직접 읽기
│  ├─ DeviceParser.kt                     getevent -p 파싱 + 장치 분류 (순수 코틀린)
│  ├─ AnalogMath.kt                       데드존 / 조준 감도 곡선 / WASD 합산 벡터 (순수 코틀린)
│  ├─ MacroScheduler.kt                   매크로 시퀀스/연타/토글 상태 머신 (순수 코틀린, 시간 주입형)
│  ├─ MapperEngine.kt                     위 모듈들을 엮어 이벤트 루프를 돌리는 오케스트레이션
│  ├─ TouchInjector.kt                    숨은 API로 합성 터치 주입
│  └─ MapperUserService.kt                Shizuku UserService 진입점 (AIDL 구현체)
├─ model/    프로필·배치·컨트롤 데이터 모델과 JSON 직렬화, K2er 가져오기, 프리셋(장르별 빈 배치 + 내장 게임 프리셋), 백업
├─ update/   자동 업데이트: GitHub Releases 조회, 버전 비교, APK 다운로드·체크섬 검증, 설치 흐름
└─ ui/       메인 화면, 배치 편집기, 플로팅 서비스/오버레이, 화면 정보·설정 저장, 업데이트 다이얼로그
```

engine/update 패키지 안에서도 "순수 로직"(DeviceParser/AnalogMath/MacroScheduler, update의 ReleaseInfo/VersionCompare/ChecksumVerifier/UpdateState/ApkDownloader/GithubReleaseApi — 안드로이드 API 없이 JVM 단위 테스트 가능)과 "안드로이드 연동"(DeviceReader/TouchInjector/MapperEngine, update의 UpdateManager/UpdateInstaller, ui의 UpdateUi — 실 기기에서만 검증 가능)을 분리해 뒀어요.

## 개발 환경 / 테스트 / Lint
```bash
export ANDROID_HOME=/path/to/android-sdk

./gradlew lintRelease           # 정적 분석 (경고만 있으면 통과, 오류는 빌드 실패)
./gradlew testReleaseUnitTest    # 단위 테스트 (장치 분류, 데드존/감도 곡선, 매크로 상태 머신, 프로필 JSON 왕복, K2er 변환, 자동 업데이트, 내장 프리셋, 백업)
./gradlew assembleRelease        # 릴리스 APK 빌드
```

단위 테스트는 실제 기기가 필요 없는 순수 로직만 다뤄요(`DeviceParserTest`, `AnalogMathTest`, `MacroSchedulerTest`, `ModelTest`, `K2erImportTest`, 자동 업데이트의 `VersionCompareTest`/`ReleaseInfoTest`/`ChecksumVerifierTest`/`UpdateStateTest`/`ApkDownloaderTest`, 내장 프리셋/백업의 `GamePresetsTest`/`ProfileBackupTest`, HUD 오버레이 창 크기 계산의 `LayoutBoundsTest`, 그리고 오버레이 숨기기 단축키 설정 파싱의 `EngineConfigTest`). 일부는 실제 태블릿/K2er에서 받은 데이터나 실제 GitHub Releases API 응답 형식을 `app/src/test/resources/`나 테스트 코드 안에 샘플로 넣어두고 그걸로 검증해요.

프로젝트 루트의 `keystore/padmapper.jks`가 없으면, 로컬 빌드는 안드로이드 디버그 키스토어(`~/.android/debug.keystore`, 없으면 `keytool`로 직접 만들어도 돼요)로 자동 대체 서명돼요(개발용). 실제 배포용 키스토어를 쓰려면 개인 키스토어를 만들어 그 경로에 넣어주세요. 이 파일과 `*.jks`/`*.apk`/`*.aab`는 `.gitignore`로 제외되어 있어 저장소에는 올라가지 않아요.

## GitHub Actions 자동화

- **CI** (`.github/workflows/ci.yml`): `main`으로의 PR·푸시마다 `lintRelease` → `testReleaseUnitTest` → `assembleRelease`(APK 빌드 검증)를 자동 실행해요. 서명 시크릿이 없어도 디버그 키로 대체 서명되어 항상 빌드가 끝까지 통과해요.
- **릴리스** (`.github/workflows/release.yml`): 버전 기준은 `app/build.gradle.kts`의 `versionName`(= `vX.Y.Z` 태그)이에요. 워크플로는 버전을 계산하거나 올리지 않고, 자동 커밋도 남기지 않아요. PR이 `main`에 병합될 때 아래 중 **하나라도** 맞으면 자동으로 태그 → 고정 키 서명 빌드 → GitHub Release(APK + `.sha256`)를 한 번에 진행해요.
  1. PR 제목에 `[release]`가 있음 (대소문자 무관)
  2. `versionName`이 기존 최신 정식 태그(`vX.Y.Z`)보다 높음

  - **예외**: PR 제목에 `[no-release]` 또는 `[skip release]`가 있으면 버전이 올라가도 태그·Release를 건너뛰어요.
  - 같은 `vX.Y.Z` 태그가 이미 있거나 `versionName`이 최신 태그보다 낮으면 실패하지 않고 태그·Release만 건너뛰어요.
  - 그 밖의 병합(문서·CI 수정, 버전 변동 없음)은 CI 워크플로의 빌드·테스트만 돌아요.
  - Release 본문은 `CHANGELOG.md`의 해당 버전 절(`## X.Y.Z`)을 우선 사용해요(없으면 링크로 대신).
  - Actions 탭의 **Run workflow**(수동 실행)도 그대로 쓸 수 있어요(현재 `versionName`으로 릴리스, 같은 태그가 있으면 건너뜀).
  - `v1.8.0-rc.1`처럼 하이픈이 붙은 태그를 직접 푸시하면 프리릴리즈로만 올라가요(자가 업데이트 대상 아님).

  릴리스는 저장소 **Settings → Secrets and variables → Actions**의 고정 키로만 서명해요. 아래 시크릿이 하나라도 없거나 APK 서명 인증서가 키스토어와 다르면 **릴리스 잡이 실패하고 Release에 올리지 않아요**(CI 빌드 검증은 시크릿 없이 디버그 키로 계속 통과해요). **자동 업데이트가 서명 키 일관성에 의존하므로, 한 번 등록한 뒤로는 키를 바꾸지 마세요**:
  - `SIGNING_KEY_STORE_BASE64` — 키스토어 파일(.jks)을 `base64`로 인코딩한 값
  - `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`

  태그 푸시가 403으로 막히면 **Settings → Actions → General → Workflow permissions**가 *Read and write*인지, 태그 Ruleset에 GitHub Actions 예외가 있는지 확인하세요.

  **릴리스 절차**: PR 안에서 `versionName`/`versionCode`를 올리고 `CHANGELOG.md`에 `## X.Y.Z` 절을 추가한 뒤 병합하면 돼요(제목에 `[release]`를 붙여도 되고, 버전만 올려도 자동 발행). 버전은 올리지만 아직 발행하지 않으려면 제목에 `[no-release]`를 붙이세요.

## 패치 노트

자세한 버전별 변경 사항은 [CHANGELOG.md](CHANGELOG.md)를 참고하세요.
