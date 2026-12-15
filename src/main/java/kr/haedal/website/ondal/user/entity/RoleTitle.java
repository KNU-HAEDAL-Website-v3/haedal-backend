package kr.haedal.website.ondal.user.entity;
import kr.haedal.website.user.entity.User;
import kr.haedal.website.user.entity.GlobalRole;
import kr.haedal.website.user.entity.ServiceId;

import kr.haedal.website.ondal.enrollment.entity.EnrollmentRole;
import com.fasterxml.jackson.annotation.JsonValue; // Jackson 3 에서도 어노테이션 패키지는 com.fasterxml 유지

public enum RoleTitle {

    EXECUTIVE("해구르르"),
    SERVICE_ADMIN("관리자"),
    SERVICE_OPERATOR("서비스 운영자"),
    SUPER_ADMIN("최고 관리자"),
    UNAPPROVED("미승인"),
    OPERATOR("교육운영진"),
    MEMBER("일반 수강생");   // <- 이 명칭은 미확정. 바꾸려면 여기만 수정

    private final String label;

    RoleTitle(String label) {
        this.label = label;
    }

    /** JSON 으로는 명칭 문자열 그대로 나간다 (예: "해구르르") - 프론트에 enum 이름을 알릴 필요가 없다 */
    @JsonValue
    public String label() {
        return label;
    }

    /** 이 사람이 이 분반(또는 분반 무관 문맥이면 roleOrNull = null)에서 어떤 직책으로 보이는가 */
    public static RoleTitle of(User user, EnrollmentRole roleOrNull) {
        if (user.isPending()) return UNAPPROVED;
        if (user.isSuperAdmin()) return SUPER_ADMIN;
        if (user.getGlobalRole() == GlobalRole.EXECUTIVE) return EXECUTIVE;
        if (user.canAdminister(ServiceId.ONDAL)) return SERVICE_ADMIN;
        if (user.canOperate(ServiceId.ONDAL)) return SERVICE_OPERATOR;
        if (roleOrNull == EnrollmentRole.OPERATOR) {
            return OPERATOR;
        }
        return MEMBER;
    }
}
