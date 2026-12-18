# landing-vercel 검증 기록 (2026-12-18)

브랜치 `mission2/landing-vercel` (기준 main `63232df`). 시나리오: [landing-vercel.feature](landing-vercel.feature). 검사: `site/e2e/landing.e2e.mjs`(Playwright, `vercel.json` 헤더와 CSP를 그대로 적용한 로컬 서버).

## 사용자에게 보이는 변화
- `site/`를 v18 밝은 딥 퍼플로 새로 썼어요. 내용: 하는 일(집중 잠금, 숏폼 차단, 예약 잠금, 사용 목표와 까망이, 친구와 집중 시간, 긴급 해제 기본 3분, 전화·긴급전화·알람 항상 열림), 대상, 개인정보, 권한과 이유, Android 전용, 설치 4단계, Play 프로텍트, 예전 테스트판 먼저 지우기, FAQ.
- 다운로드 버튼(3개)이 GitHub Releases 대신 같은 주소의 `/DeepOff.apk`(`download` 속성)를 가리켜요.
- 페이지가 `/version.json`을 읽어 버전·크기·한국 시각 날짜·릴리스 노트·SHA-256(복사 버튼)을 보여 줘요. 없거나 깨지면 "최신 버전"으로 두고 버튼은 그대로예요.
- 앱 버전 64004/6.4.4-pro → **64005/6.4.5-pro** (요청대로).

## verify-gates (마지막 실행, 커밋 a6aaf8f)

```
verify-gates · 기준 63232df · 바뀐 파일 12개 (소스 1 · 테스트 3 · 화면 2 · 의존성 0)
✓ PASS  테스트 조작         skip/only · 단언 삭제 · 기대값 바꿈 · exit(0) 없음
✓ PASS  단위 테스트         통과
- SKIP  바뀐 줄 커버리지      --unit 명령은 커버리지를 못 재요 — --tests 로 node --test 파일을 주면 재요
✓ PASS  Gherkin 시나리오   시나리오 15개 · 테스트 연결 15개
✓ PASS  QA · e2e       cd site/e2e && npm test
✓ PASS  타입 검사          바뀐 줄의 확실한 오류 없음
✓ PASS  비밀 키           더한 줄에 키 · 비밀번호 없음
✓ PASS  접근성(axe)       심각 0 · 그 밖 0 (자동 검사는 문제의 절반쯤만 잡아요 — 키보드 · 화면 읽기는 직접)
! WARN  품질 지표          변경 8개 파일 · 1119줄 — 600줄 · 20파일을 넘어요. 나눌 수 있으면 나눠요 · 갈림길 많은 곳 1
        site/ui.js:69–115 갈림길 27 — 함수를 나누면 테스트하기 쉬워요

결과: FIX 0 · FLAKY 0 · TODO 0 · WARN 1 · PASS 7 · ACK 0 → 끝 코드 0 (모두 통과)
```

명령: `node ~/.claude/scripts/verify-gates.mjs --base 63232df --spec docs/specs/landing-vercel.feature --unit "<mission check command>" --e2e "cd site/e2e && npm test" --a11y-url http://127.0.0.1:8791/ --mutation off` (`NODE_PATH=site/e2e/node_modules`로 a11y 관문이 e2e의 playwright를 쓰게 했어요).
- 단위: 미션 check 명령(Gradle `testDebugUnitTest` + `compileDebugKotlin`) BUILD SUCCESSFUL, 379개 통과 · 0 실패 · 0 건너뜀.
- 커버리지 SKIP: JS는 브라우저에서만 도는 `site/ui.js` 하나라 e2e가 덮어요. 변이 테스트는 꺼 뒀어요(Kotlin 단위 테스트가 `ui.js`에 닿지 않아요).
- 품질 WARN: 줄 수의 절반쯤은 옛 페이지를 지운 줄이에요. `readVersion`의 갈림길은 version.json 필드마다 하나씩 하는 검사예요.

## 시나리오 → 테스트 (모두 `site/e2e/landing.e2e.mjs`, 같은 제목)

| 시나리오 | 결과 |
|---|---|
| 360·390·1280px 화면에서 가로 스크롤이 생기지 않아요 | PASS |
| 다운로드 버튼은 같은 주소의 /DeepOff.apk를 download 속성으로 받아요 | PASS (실제 내려받기, 파일 이름 `DeepOff.apk`) |
| version.json이 있으면 버전·크기·날짜·SHA-256을 보여 줘요 | PASS (`16:30Z` → KST `2026년 12월 19일`) |
| SHA-256 복사 버튼을 누르면 해시가 복사돼요 | PASS (클립보드 읽기) |
| version.json이 없어도 페이지와 다운로드 버튼은 그대로 써요 | PASS |
| version.json이 깨졌거나 이상한 값이어도 안전하게 보여 줘요 | PASS (JSON 아님 · 배열 · HTML 든 노트 · 잘못된 해시·크기·날짜) |
| 처음 온 사람이 알아야 할 내용이 모두 있어요 | PASS |
| 없는 기능은 적지 않아요 | PASS |
| 콘솔 오류와 CSP 위반이 하나도 없어요 | PASS (360·390·1280) |
| 외부 요청 없이 같은 주소의 파일만 불러요 | PASS |
| 접근성 검사(axe)에서 심각한 문제가 없어요 | PASS (390·1280, `~/.claude/scripts/a11y-axe.mjs`) |
| 움직임 줄이기를 켜면 애니메이션이 멈춰요 | PASS (대조군: 설정이 없으면 애니메이션과 눈동자가 움직여요) |
| vercel.json이 APK 내려받기와 보안 헤더를 정해요 | PASS |
| DeepOff.apk와 version.json은 git에 올리지 않아요 | PASS |
| 앱 버전은 6.4.5-pro(64005)예요 | PASS |

빨강 먼저: 옛 페이지에서 15개 중 11개가 실패했어요(다운로드 버튼 0개, version.json 표시 없음, vercel.json 없음, 버전 64004 등). 움직임 줄이기 테스트는 리뷰 뒤 강화했고, reduce CSS를 지우면 실패하는 것을 확인한 뒤 되돌렸어요.

기존 테스트: `PrivacyPermsTest`가 소개 페이지에 앱과 같은 공유 문장("친구가 있을 때만 닉네임·캐릭터·집중 시간·잠금 상태(연속 일수 포함)를 올려요")을 요구해서, 페이지가 그 문장을 그대로 써요. 테스트는 고치지 않았어요. `UpdatePolicyTest`의 64004/64005는 비교 규칙 예시라 앱 버전과 무관해서 그대로 뒀어요.

## 리뷰
- 독립 `/code-review`(새 서브에이전트, diff와 시나리오만 줌): 심각한 버그 없음. 고친 것: FAQ의 앱 안 업데이트 알림 약속 삭제(앱 업데이트는 아직 GitHub Releases를 읽어요), 개인정보에 아이디·캐릭터·프로필 사진 명시, 움직임 줄이기 테스트가 늘 통과하던 문제, 404 필터가 너무 넓던 문제, README 배포 명령에 파일 확인 추가, footer를 main 밖으로, 움직임 설정을 보는 중에 바꿔도 따름.
- `/simplify`(4개 관점): 쓰지 않는 토큰·가드·전역 내보내기 삭제, 테두리 규칙 중복 제거, 날짜 포맷 한 번에, 눈동자 rAF가 멈춰 있으면 쉬기, 2MB 글꼴 preload 제거, e2e에서 vercel.json 한 번만 읽고 모르는 source 형식은 실패, 고정 대기 삭제. 건너뛴 것: `node:test`로 옮기기(동작은 같고 차이가 작아요), 글꼴 서브셋(범위 밖), backdrop-filter 줄이기(모양이 바뀌어요), axe 대체 경로 삭제(다른 컴퓨터에서도 돌게 남겨요), axe 문맥의 `bypassCSP`(공용 도우미가 인라인 스크립트로 axe를 넣어서 필요해요).

## 본 화면
`site/e2e/shots/landing-360.png`, `landing-390.png`, `landing-1280.png`(git에는 올리지 않아요). 1280px 전체와 390px 첫 화면, 1280px 아래쪽(footer)을 직접 봤어요.

## 확인하지 못한 것
- 실제 Vercel에서의 헤더: Vercel 문서에 정적 파일의 `Content-Type`·`Content-Disposition` 덮어쓰기 예시가 없어요. README에 배포 뒤 `curl -sI` 확인 단계를 넣었어요. Vercel CLI가 `.gitignore`가 아니라 `.vercelignore`만 읽는다는 점은 설치된 CLI 소스(`getUserIgnore`)에서 확인했어요.
- 실제 삼성 기기에서 설치 흐름(출처를 알 수 없는 앱, Play 프로텍트 문구)은 보지 못했어요. 문구는 일반적인 One UI 표현이에요.
- 앱 안 업데이트는 여전히 GitHub Releases `releases/latest`를 읽어요. Vercel의 `/version.json`을 읽게 바꾸는 일은 이 노드 범위 밖이라 후속 작업으로 남겨요.
- 배포·GitHub 릴리스·Firebase는 건드리지 않았어요.
