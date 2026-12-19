# DeepOff 소개·다운로드 페이지 (Vercel)

`site/`는 빌드가 필요 없는 정적 페이지 하나예요(`index.html`, `app.css`, `ui.js`, `fonts/`). 처음 온 사람에게 DeepOff가 무엇인지 알려 주고, **같은 주소에서** APK(`/DeepOff.apk`)를 받게 해요. 디자인은 승인된 v18 "밝은 딥 퍼플"(Ivory `#F3ECFA` · Black `#070707` · Deep Purple `#370B7A` · Burnt Orange `#E46701`)이에요. 프레임워크·외부 요청이 없고 글꼴도 직접 내줘요. 비용은 0원이에요(Vercel Hobby 무료).

| 파일 | 하는 일 |
|---|---|
| `index.html` · `app.css` · `ui.js` · `fonts/` | 페이지. 인라인 스크립트·스타일이 없어요(CSP가 self만 허용) |
| `vercel.json` | `/DeepOff.apk`를 `application/vnd.android.package-archive` + `attachment; filename=DeepOff.apk`로, `/version.json`은 `no-cache`로 내주고, 모든 응답에 보안 헤더(nosniff, Referrer-Policy, self만 허용하는 CSP, frame 금지)를 붙여요 |
| `.vercelignore` | `e2e/`, `README.md`는 올리지 않아요. Vercel CLI는 `.gitignore`가 아니라 이 파일만 읽어요 |
| `DeepOff.apk`, `version.json` | 운영자 컴퓨터에서 만들어 이 폴더에 넣어요. **git에는 올리지 않아요**(`site/.gitignore`) |

페이지는 `/version.json`을 읽어 버전·크기·날짜·릴리스 노트·SHA-256(복사 버튼)을 보여 줘요. 파일이 없거나 깨져 있어도 페이지와 다운로드 버튼은 그대로 써요("최신 버전"으로 보여요).

```json
{ "versionCode": 64005, "versionName": "6.4.5-pro", "sha256": "<64자리 16진수>", "size": 23456789, "releasedAt": "2026-12-18T09:00:00Z", "releaseNotes": "변경 내용" }
```

`size`는 바이트, `releasedAt`은 ISO 8601이에요(페이지는 한국 시각 날짜로 보여 줘요). 잘못된 값(64자리 16진수가 아닌 해시 등)은 보여 주지 않아요.

## 미리 보기와 테스트

```sh
cd site && python3 -m http.server 8080      # http://localhost:8080 (헤더 없이 보기만)
cd site/e2e && npm install && npm test      # Playwright, vercel.json 헤더(CSP 포함)를 그대로 적용한 서버로 검사
```

`npm test`는 `docs/specs/landing-vercel.feature`의 시나리오마다 같은 이름의 검사를 돌려요: 360·390·1280px 가로 넘침, 같은 주소 `/DeepOff.apk` + `download` 속성, version.json 있을 때·없을 때·깨졌을 때, 복사 버튼, 콘솔 오류·CSP 위반 0, 외부 요청 0, axe 심각 0, 움직임 줄이기, vercel.json 헤더, git 무시, 앱 버전. 스크린샷은 `site/e2e/shots/`에 남아요(git에는 올리지 않아요). 브라우저가 없으면 `npx playwright install chromium-headless-shell`을 먼저 실행하세요.

## Vercel로 게시하기 (Conductor가 해요)

1. **빌드·서명은 운영자 컴퓨터에서 해요.** 아래 "APK 만들기"대로 서명한 `DeepOff.apk`와 `version.json`을 `site/`에 넣어요.
2. Conductor가 `site/`에서 올려요(처음 한 번은 `vercel link`로 프로젝트를 고르거나 만들어요):
   ```sh
   cd site && test -f DeepOff.apk && test -f version.json && vercel deploy --prod
   ```
   두 파일이 없으면 올리지 않아요(없이 올리면 버튼이 Vercel 404 페이지를 받아요). Hobby 요금제는 한 번에 올리는 파일 합계가 100MB까지예요. APK가 그보다 크면 올라가지 않아요.
3. 올린 뒤 헤더를 확인해요:
   ```sh
   curl -sI https://<주소>/DeepOff.apk | grep -i -E 'content-type|content-disposition'
   curl -sI https://<주소>/version.json | grep -i cache-control
   curl -s https://<주소>/version.json
   ```
   `application/vnd.android.package-archive`, `attachment; filename=DeepOff.apk`, `no-cache`가 보여야 해요. Vercel은 정적 파일을 배포마다 CDN에 캐시하므로, 새 APK는 항상 새 배포로 올려요.

## APK 만들기 (운영자 컴퓨터에서)

소개 페이지의 다운로드 버튼은 같은 주소의 `/DeepOff.apk`를 가리켜요. 파일 이름이 정확히 **`DeepOff.apk`**여야 해요.

1. **릴리스 서명 키(keystore)는 내 컴퓨터에서 한 번만 만들고, 저장소에 절대 올리지 않아요.** 잃어버리면 기존 사용자는 업데이트할 수 없어요(서명이 달라지면 앱이 설치를 거부해요). 안전한 곳에 백업하세요.
   ```sh
   keytool -genkeypair -v -keystore ~/deepoff-release.jks -alias deepoff -keyalg RSA -keysize 4096 -validity 36500
   ```
   키 비밀번호는 저장소·`gradle.properties`(저장소 안)·CI 로그에 넣지 않아요. 서명은 `~/.gradle/gradle.properties` 같은 저장소 밖 설정이나 `apksigner`로 로컬에서 해요.
2. 릴리스 APK를 빌드하고 서명해요: `./gradlew :app:assembleRelease` 후 `apksigner sign --ks ~/deepoff-release.jks DeepOff.apk`(파일 이름을 `DeepOff.apk`로 맞춰요).
3. SHA-256을 구해요: `shasum -a 256 DeepOff.apk`.
4. `site/version.json`을 만들어요(위의 형식). `size`는 `stat -f%z DeepOff.apk`(macOS), `releasedAt`은 `date -u +%Y-%m-%dT%H:%M:%SZ`로 구해요. `versionCode`는 앱의 `versionCode`(지금 64005)와 같게 적어요.
5. `DeepOff.apk`를 `site/`에 두고 위의 "Vercel로 게시하기"를 따라요. 이 페이지에는 GitHub 릴리스가 필요 없어요. 다만 앱 안의 업데이트 알림은 아직 GitHub Releases를 읽으므로, 앱 안 알림까지 원하면 같은 파일을 그쪽에도 올려야 해요(앱이 이 주소의 `/version.json`을 읽게 바꾸는 일은 따로 해요).

앱은 다운로드한 APK가 같은 서명 인증서인지, 해시가 맞는지 확인한 뒤에만 설치해요. 이 앞의 기존 APK가 다른 키로 서명되어 있다면 처음 한 번은 사용자가 직접 지우고 새로 설치해야 해요.
