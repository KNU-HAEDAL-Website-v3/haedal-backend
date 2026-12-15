package kr.haedal.website.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.haedal.website.user.entity.GlobalRole;
import kr.haedal.website.user.entity.ServiceId;
import kr.haedal.website.user.entity.ServiceRole;
import kr.haedal.website.user.entity.User;
import kr.haedal.website.user.entity.UserStatus;

import java.util.Map;

/**
 * 엔티티를 API에 직접 노출하지 않고 응답 전용 DTO로 감싼다.
 * 엔티티 필드가 늘어나도 API 계약이 저절로 바뀌지 않게 하는 격벽.
 * 본인 정보(/api/auth/me)와 운영진 이상이 보는 명부(MemberResponse)에 쓴다.
 * 학생에게 내려가는 타인 정보(분반 카드의 운영진 목록)는 이름만 담은 UserSummary 를 쓴다 - loginId·globalRole 비노출.
 */
public record UserResponse(
        Long id,
        String loginId,
        String name,
        GlobalRole globalRole,
        Map<ServiceId, ServiceRole> serviceRoles,
        @Schema(description = "PENDING = 승인 대기(운영진 승인 전 - 다른 API 는 403 USER_PENDING) / ACTIVE = 이용 가능") UserStatus status,
        @Schema(description = "프로필 사진 주소 - 홈페이지(구글) 프로필, 로그인 때 ID 토큰 picture 클레임으로 받음. 없으면 null (화면은 이름 첫 글자)") String avatarUrl
) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getLoginId(), user.getName(), user.getGlobalRole(), user.getServiceRoles(), user.getStatus(), user.getAvatarUrl());
    }
}
