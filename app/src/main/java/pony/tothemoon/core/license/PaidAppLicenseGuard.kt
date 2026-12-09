package pony.tothemoon.core.license

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import pony.tothemoon.focusguard.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton

enum class LicenseStatus {
    VERIFIED_PAID_INSTALL,
    DEBUG_BYPASS,
    UNVERIFIED_INSTALLER,
}

/**
 * 1회 유료 설치(Google Play Paid App) 전용 라이선스 가드.
 * - 인앱 결제/구독/광고 SDK를 일절 포함하지 않고, Google Play 유료 구매 설치 여부만 확인합니다.
 * - Release 빌드에서는 Google Play Store(com.android.vending) 설치 출처를 검증하며,
 *   추후 Google Play Licensing(LVL) 서버 응답 검증을 연동할 수 있는 확장 지점을 제공합니다.
 */
@Singleton
class PaidAppLicenseGuard @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun checkStatus(): LicenseStatus {
        if (BuildConfig.DEBUG) {
            return LicenseStatus.DEBUG_BYPASS
        }
        val installerPackage = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()

        return if (installerPackage == "com.android.vending") {
            LicenseStatus.VERIFIED_PAID_INSTALL
        } else {
            LicenseStatus.UNVERIFIED_INSTALLER
        }
    }
}
