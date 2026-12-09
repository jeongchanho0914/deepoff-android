/**
 * DeepOff 이메일 6자리 인증코드 발송용 Google Apps Script 웹앱
 *
 * [1분 배포 방법]
 * 1. https://script.google.com 접속 → '새 프로젝트' 클릭
 * 2. 이 파일 전체 내용을 붙여넣고 저장(Ctrl+S)
 * 3. 우측 상단 '배포' → '새 배포' → 유형: '웹 앱'
 *    - 다음 사용자 권한으로 실행: '나'
 *    - 액세스 권한이 있는 사용자: '모든 사용자'
 * 4. '배포' 클릭 후 생성된 웹 앱 URL (https://script.google.com/macros/s/.../exec) 복사해서 알려주세요!
 */

const API_SECRET = "YOUR_EMAIL_OTP_SECRET";

function doPost(e) {
  try {
    const body = JSON.parse(e.postData.contents || "{}");
    if (body.secret !== API_SECRET) {
      return jsonResponse({ ok: false, error: "unauthorized" });
    }
    const to = String(body.to || "").trim();
    const code = String(body.code || "").trim();
    const loginId = String(body.loginId || "회원").trim();

    if (!to || to.indexOf("@") === -1 || !/^\d{6}$/.test(code)) {
      return jsonResponse({ ok: false, error: "invalid_params" });
    }

    const subject = "[DeepOff] 이메일 인증번호: " + code;
    const htmlBody = buildDeepOffHtmlEmail(loginId, code);
    const plainBody = "DeepOff 이메일 인증번호는 " + code + " 입니다. (10분 이내 입력)";

    MailApp.sendEmail({
      to: to,
      subject: subject,
      body: plainBody,
      htmlBody: htmlBody,
      name: "DeepOff",
    });

    return jsonResponse({ ok: true });
  } catch (err) {
    return jsonResponse({ ok: false, error: String(err) });
  }
}

function buildDeepOffHtmlEmail(loginId, code) {
  const spacedCode = code.split("").join(" ");
  return `<!DOCTYPE html>
<html lang="ko">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
</head>
<body style="margin:0;padding:0;background-color:#090A0D;font-family:-apple-system,BlinkMacSystemFont,'Apple SD Gothic Neo','Malgun Gothic',sans-serif;">
  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background-color:#090A0D;padding:36px 16px;">
    <tr>
      <td align="center">
        <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="max-width:440px;background-color:#14161B;border-radius:20px;overflow:hidden;">
          <!-- Top Accent Bar -->
          <tr>
            <td style="height:4px;background-color:#FF6B00;font-size:0;line-height:0;">&nbsp;</td>
          </tr>
          <tr>
            <td style="padding:32px 28px 28px 28px;">
              <!-- Brand -->
              <table role="presentation" cellspacing="0" cellpadding="0" style="margin-bottom:22px;">
                <tr>
                  <td style="width:10px;height:10px;border-radius:999px;background-color:#FF6B00;"></td>
                  <td style="padding-left:8px;font-size:17px;font-weight:800;color:#F5F7FA;letter-spacing:-0.3px;">DeepOff</td>
                </tr>
              </table>

              <!-- Greeting -->
              <div style="font-size:21px;font-weight:700;color:#F5F7FA;letter-spacing:-0.4px;line-height:1.35;margin-bottom:10px;">
                이메일 인증번호를 확인해 주세요
              </div>
              <div style="font-size:14px;color:#949BA8;line-height:1.6;margin-bottom:24px;">
                안녕하세요, <strong style="color:#F5F7FA;">${escapeHtml(loginId)}</strong>님.<br/>
                아래 6자리 인증번호를 DeepOff 회원가입 화면에 입력하면 인증이 완료됩니다.
              </div>

              <!-- 6-Digit Code Box -->
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background-color:#1E2128;border-radius:14px;margin-bottom:22px;">
                <tr>
                  <td align="center" style="padding:22px 16px;">
                    <div style="font-size:11px;font-weight:600;color:#949BA8;letter-spacing:1.2px;margin-bottom:8px;">
                      인증번호 6자리
                    </div>
                    <div style="font-size:34px;font-weight:800;color:#FF6B00;letter-spacing:6px;font-variant-numeric:tabular-nums;">
                      ${code}
                    </div>
                  </td>
                </tr>
              </table>

              <!-- Notice -->
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background-color:#1A1D24;border-radius:12px;">
                <tr>
                  <td style="padding:12px 14px;font-size:12px;color:#949BA8;line-height:1.55;">
                    · 이 인증번호는 발송 후 <strong style="color:#F5F7FA;">10분간</strong> 유효합니다.<br/>
                    · 본인이 요청하지 않았다면 이 메일을 무시해 주세요.
                  </td>
                </tr>
              </table>
            </td>
          </tr>
          <tr>
            <td style="padding:16px 28px 22px 28px;border-top:1px solid #222630;font-size:11px;color:#5C6370;">
              DeepOff · 방해 없는 깊은 집중
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>`;
}

function escapeHtml(str) {
  return str
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function jsonResponse(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
