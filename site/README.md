# DeepOff 소개 페이지와 배포 안내

`site/`는 빌드가 필요 없는 정적 페이지예요(`index.html`, `app.css`, `ui.js`, `fonts/`). 디자인은 승인된 v5b "유리 위의 버밀리언"(Ivory `#F4EDE8` · Black `#0B0501` · Vermillion `#FD340F`)이에요. 비용은 0원이에요. 유료 서비스는 쓰지 않아요.

## 미리 보기와 테스트

```sh
cd site && python3 -m http.server 8080      # http://localhost:8080
cd site/e2e && npm install && npm test      # Playwright: 390px·1280px 가로 넘침, 다운로드 링크, 콘솔 오류 0
```

`npm test`는 `site/e2e/shots/`에 스크린샷(`landing-390.png`, `landing-1280.png`)을 남겨요(git에는 올리지 않아요). Playwright 브라우저가 없으면 `npx playwright install chromium`을 먼저 실행하세요.

## GitHub Pages로 게시하기 (무료, 아직 켜지 않았어요)

운영자가 직접 한 번만 설정해요. 이 저장소는 공개라서 무료예요.

방법 A — 워크플로(권장, `/site`만 게시): 저장소 **Settings → Pages → Build and deployment → Source: GitHub Actions**를 고른 뒤 아래 파일을 `.github/workflows/pages.yml`로 추가해요.

```yaml
name: pages
on:
  push:
    branches: [main]
    paths: [site/**]
  workflow_dispatch:
permissions:
  contents: read
  pages: write
  id-token: write
concurrency: { group: pages, cancel-in-progress: true }
jobs:
  deploy:
    runs-on: ubuntu-latest
    environment: { name: github-pages, url: "${{ steps.d.outputs.page_url }}" }
    steps:
      - uses: actions/checkout@v4
      - uses: actions/upload-pages-artifact@v3
        with: { path: site }
      - id: d
        uses: actions/deploy-pages@v4
```

방법 B — 설정만: Pages의 Source를 "Deploy from a branch"로 두면 `/ (root)`와 `/docs`만 고를 수 있어서 `/site`는 직접 못 골라요. 이 경우 방법 A를 쓰거나 `site/` 내용을 `docs/`로 복사해야 해요. 방법 A를 권장해요.

게시 주소는 `https://jeongchanho0914.github.io/deepoff-android/`예요. `e2e/`는 같이 올라가도 해롭지 않지만, 원하면 워크플로에서 `rm -rf site/e2e` 후 올려요.

대안(역시 무료): Cloudflare Pages나 Firebase Hosting(Spark)에서 `site/` 폴더를 그대로 올려도 돼요.

## APK 릴리스 만들기 (운영자가 할 일)

앱은 토큰 없이 **공개 GitHub Releases**만 읽어요(`https://api.github.com/repos/jeongchanho0914/deepoff-android/releases/latest`). 소개 페이지의 다운로드 버튼은 `https://github.com/jeongchanho0914/deepoff-android/releases/latest/download/DeepOff.apk`를 가리키므로, 릴리스 에셋 이름이 정확히 **`DeepOff.apk`**여야 해요.

1. **릴리스 서명 키(keystore)는 내 컴퓨터에서 한 번만 만들고, 저장소에 절대 올리지 않아요.** 잃어버리면 기존 사용자는 업데이트할 수 없어요(서명이 달라지면 앱이 설치를 거부해요). 안전한 곳에 백업하세요.
   ```sh
   keytool -genkeypair -v -keystore ~/deepoff-release.jks -alias deepoff -keyalg RSA -keysize 4096 -validity 36500
   ```
   키 비밀번호는 저장소·`gradle.properties`(저장소 안)·CI 로그에 넣지 않아요. 서명은 `~/.gradle/gradle.properties` 같은 저장소 밖 설정이나 `apksigner`로 로컬에서 해요.
2. 릴리스 APK를 빌드하고 서명해요: `./gradlew :app:assembleRelease` 후 `apksigner sign --ks ~/deepoff-release.jks DeepOff.apk`(파일 이름을 `DeepOff.apk`로 맞춰요).
3. SHA-256을 구해요: `shasum -a 256 DeepOff.apk`.
4. `version.json`을 만들어요(앱이 읽는 필수 에셋이에요):
   ```json
   { "versionCode": 64005, "versionName": "6.4.5-pro", "sha256": "<위의 해시>", "releaseNotes": "변경 내용" }
   ```
   `versionCode`는 앱의 `versionCode`보다 커야 업데이트로 인식해요. `sha256`은 선택이지만 넣으면 앱이 내려받은 파일과 비교해요(GitHub이 에셋에 붙여 주는 `digest`도 함께 확인해요).
5. 태그를 만들고 릴리스에 `DeepOff.apk`와 `version.json`을 올려요(릴리스 본문에 SHA-256도 적어 주세요). 예: `gh release create v6.4.5 DeepOff.apk version.json --title "v6.4.5" --notes "SHA-256: <해시>"`.

앱은 다운로드한 APK가 같은 서명 인증서인지, 해시가 맞는지 확인한 뒤에만 설치해요. 이 앞의 기존 APK가 다른 키로 서명되어 있다면 처음 한 번은 사용자가 직접 지우고 새로 설치해야 해요.
