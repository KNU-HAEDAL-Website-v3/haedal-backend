package kr.haedal.website.auth.dto;

/** Google 계정은 유지하고 서비스 세션만 종료한다. 기존 응답 필드는 null로 유지한다. */
public record LogoutResponse(String logoutUrl) {
}
