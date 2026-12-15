package kr.haedal.website.user.entity;

public enum UserStatus {
    PENDING,  // 승인 대기 - 첫 홈페이지(OIDC) 로그인으로 생긴 계정
    ACTIVE    // 이용 가능
}
