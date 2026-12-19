# language: ko-en (scenario titles are Korean; each maps 1:1 to a test of the same title in site/e2e/landing.e2e.mjs)
Feature: DeepOff 소개·다운로드 페이지 (Vercel, 같은 주소에서 APK 받기)
  처음 온 사람이 DeepOff가 무엇인지 알고, 같은 주소에서 APK를 받아 설치할 수 있어요.
  페이지는 site/ 하나(index.html · app.css · ui.js · fonts/)이고 v18 밝은 딥 퍼플 모양이에요.
  운영자가 site/에 DeepOff.apk와 version.json을 넣고 `vercel deploy --prod`로 올려요.

  Background:
    Given site/를 vercel.json의 헤더(CSP 포함) 그대로 내주는 로컬 서버가 있어요
    And 운영자가 만든 version.json과 DeepOff.apk는 테스트마다 있거나 없어요

  Scenario: 360·390·1280px 화면에서 가로 스크롤이 생기지 않아요
    Given 화면 폭이 360px, 390px, 1280px이에요
    When 페이지를 끝까지 열어요
    Then 문서와 본문의 가로 폭이 화면 폭을 넘지 않아요

  Scenario: 다운로드 버튼은 같은 주소의 /DeepOff.apk를 download 속성으로 받아요
    Given DeepOff.apk가 있어요
    When 페이지의 모든 다운로드 버튼을 봐요
    Then 버튼의 주소는 같은 origin의 "/DeepOff.apk"이고 download 속성이 있어요
    And 첫 버튼을 누르면 "DeepOff.apk" 파일이 내려받아져요

  Scenario: version.json이 있으면 버전·크기·날짜·SHA-256을 보여 줘요
    Given version.json이 {versionName "6.4.5-pro", size 23456789, releasedAt "2026-12-18T16:30:00Z", sha256 64자리} 이에요
    When 페이지를 열어요
    Then "6.4.5-pro", "22.4MB", 한국 시각 날짜 "2026년 12월 19일", 그리고 SHA-256 전체가 보여요

  Scenario: SHA-256 복사 버튼을 누르면 해시가 복사돼요
    Given version.json에 sha256이 있어요
    When "복사" 버튼을 눌러요
    Then 클립보드에 그 해시가 들어가고 버튼이 "복사했어요"로 바뀌어요

  Scenario: version.json이 없어도 페이지와 다운로드 버튼은 그대로 써요
    Given version.json이 없어요 (404)
    When 페이지를 열어요
    Then 다운로드 버튼은 여전히 "/DeepOff.apk"를 가리키고
    And 버전 줄은 숨지 않고 "최신 버전"이라고 말하며, 콘솔 오류가 없어요

  Scenario: version.json이 깨졌거나 이상한 값이어도 안전하게 보여 줘요
    Given version.json이 JSON이 아니거나, sha256이 64자리 16진수가 아니거나, releaseNotes에 HTML이 들어 있어요
    When 페이지를 열어요
    Then 페이지는 깨지지 않고, 잘못된 해시는 보여 주지 않으며, releaseNotes의 HTML은 글자 그대로 보여요

  Scenario: 처음 온 사람이 알아야 할 내용이 모두 있어요
    When 페이지를 열어요
    Then 집중 잠금·숏폼 차단·예약 잠금·사용 목표와 까망이·친구와 집중 시간·긴급 해제 3분·전화와 알람이 항상 열린다는 설명이 있어요
    And 누구에게 맞는지, 개인정보(사용 기록은 기기 안, 친구가 있을 때만 닉네임·캐릭터·집중 시간·잠금 상태(연속 일수 포함)를 올림), 권한과 이유, Android 전용(iOS 없음)이 있어요
    And 설치 4단계, Play 프로텍트 경고, 예전 테스트판 먼저 지우기, FAQ(설치 경고·업데이트·지우기와 잠금 중 안전장치)가 있어요

  Scenario: 없는 기능은 적지 않아요
    When 페이지를 열어요
    Then 친구가 잠금을 풀어 주는 기능이나 GitHub Releases 다운로드 같은 지금 없는 내용은 보이지 않아요

  Scenario: 콘솔 오류와 CSP 위반이 하나도 없어요
    Given 서버가 vercel.json의 Content-Security-Policy를 보내요
    When 360·390·1280px에서 페이지를 열어요
    Then 콘솔 오류, 페이지 오류, 실패한 요청이 0개예요

  Scenario: 외부 요청 없이 같은 주소의 파일만 불러요
    When 페이지를 열어요
    Then 페이지가 보낸 요청은 모두 같은 origin이에요

  Scenario: 접근성 검사(axe)에서 심각한 문제가 없어요
    When 390px과 1280px에서 axe(WCAG 2.1 A·AA)를 돌려요
    Then serious·critical 위반이 0개예요

  Scenario: 움직임 줄이기를 켜면 애니메이션이 멈춰요
    Given 브라우저가 prefers-reduced-motion: reduce예요
    When 페이지를 열어요
    Then 돌고 있는 CSS 애니메이션이 없어요

  Scenario: vercel.json이 APK 내려받기와 보안 헤더를 정해요
    When site/vercel.json과 그 헤더로 내준 응답을 봐요
    Then /DeepOff.apk는 Content-Type application/vnd.android.package-archive와 Content-Disposition attachment; filename=DeepOff.apk예요
    And /version.json은 no-cache이고, 모든 응답에 nosniff·Referrer-Policy·self만 허용하는 CSP가 있어요

  Scenario: DeepOff.apk와 version.json은 git에 올리지 않아요
    When git check-ignore로 site/DeepOff.apk와 site/version.json을 봐요
    Then 둘 다 무시돼요

  Scenario: 앱 버전은 6.4.5-pro(64005)예요
    When app/build.gradle.kts를 봐요
    Then versionCode는 64005, versionName은 "6.4.5-pro"이고 site/README.md의 version.json 예시와 같아요
