Feature: APK 직접 배포 — 설치처 무관 실행과 토큰 없는 공개 업데이트 채널

  Scenario: sideloadedInstallRunsWithoutInstallerCheck
    Given 앱이 Google Play가 아닌 곳(APK 직접 설치)에서 설치되었어요
    When 앱을 열어요
    Then 설치처를 확인하지 않아요 (라이선스 가드와 Play 라이선스 권한이 코드에 없어요)

  Scenario: updateAvailableOnlyWhenReleaseVersionIsHigherAndHasApk
    Given 설치된 versionCode가 64004예요
    When 릴리스의 versionCode가 더 높고 APK 주소가 있어요
    Then 업데이트가 있다고 판단해요
    And 같거나 낮거나 APK 주소가 비어 있으면 업데이트가 없다고 판단해요

  Scenario: apkAssetPrefersStableNameThenAnyHttpsApk
    Given 릴리스 에셋 목록에 DeepOff.apk와 다른 .apk가 함께 있어요
    When 설치 파일 에셋을 골라요
    Then DeepOff.apk를 먼저 고르고, 없으면 https 주소의 첫 .apk를 골라요
    And http 주소나 .apk가 아닌 에셋은 고르지 않아요

  Scenario: versionJsonAssetIsFoundCaseInsensitively
    Given 릴리스 에셋 목록에 Version.JSON이 있어요
    When 버전 정보 에셋을 골라요
    Then 그 에셋을 골라요

  Scenario: sha256MatchesWhenDeclaredHashEqualsDownloadedHash
    Given version.json의 sha256이나 GitHub 에셋 digest(sha256:...)가 있어요
    When 내려받은 파일의 해시와 비교해요
    Then 모두 일치하면 통과하고 하나라도 다르면 거부해요 (대소문자는 무시해요)

  Scenario: sha256IsSkippedWhenNoHashIsPublished
    Given 릴리스가 해시를 알려 주지 않아요
    When 내려받은 파일을 검사해요
    Then 해시 검사는 건너뛰고 서명 검사만 해요

  Scenario: malformedSha256IsRejectedNotIgnored
    Given 릴리스가 64자리 16진수가 아닌 해시를 알려 줘요
    When 내려받은 파일을 검사해요
    Then 거부해요

  Scenario: apkSignedWithSameCertificateIsTrusted
    Given 설치된 앱과 내려받은 APK의 서명 인증서 지문이 하나라도 같아요
    When 설치 전 서명 검사를 해요
    Then 신뢰해요

  Scenario: apkSignedWithDifferentOrMissingCertificateIsRejected
    Given 인증서 지문이 겹치지 않거나 어느 쪽이든 비어 있어요
    When 설치 전 서명 검사를 해요
    Then 신뢰하지 않아요

  Scenario: updateRequestsCarryNoAuthorizationHeader
    Given 업데이트 확인과 APK 다운로드를 해요
    When 요청 헤더를 만들어요
    Then Authorization 헤더와 토큰이 없어요 (BuildConfig에도 토큰이 없어요)
