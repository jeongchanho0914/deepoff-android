package pony.tothemoon.feature.setting

import android.app.admin.DeviceAdminReceiver

/**
 * 기기 관리자 리시버 (잠금 중 앱 강제 삭제 방지 전용 — uses-policies 비어 있음).
 */
class AdminReceiver : DeviceAdminReceiver()
