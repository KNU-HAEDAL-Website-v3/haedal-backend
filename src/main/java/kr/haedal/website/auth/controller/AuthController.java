package kr.haedal.website.auth.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import kr.haedal.website.auth.LoginUser;
import kr.haedal.website.auth.authorization.LoginOnly;
import kr.haedal.website.auth.authorization.PendingAllowed;
import kr.haedal.website.auth.dto.LogoutResponse;
import kr.haedal.website.user.dto.UserResponse;
import kr.haedal.website.user.entity.User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "Google 로그인 및 해달 세션 관리")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** 프론트가 앱 시작 시 호출해서 로그인 상태·역할·승인 상태를 확인하는 API. 승인 대기 계정도 부를 수 있는 유일한 로그인 API (@PendingAllowed) */
    @Operation(summary = "내 정보 (로그인 상태·전역 역할·승인 상태 확인) - 승인 대기(PENDING) 계정도 호출 가능")
    @LoginOnly
    @PendingAllowed
    @GetMapping("/me")
    public UserResponse me(@LoginUser User user) {
        // 연관관계 없는 단일 엔티티라 컨트롤러에서 바로 DTO로 바꾼다 - auth만의 예외.
        // 도메인 슬라이스(cohort 등)는 서비스가 DTO를 돌려준다 (docs: cohort/design.md 4절).
        return UserResponse.from(user);
    }

    @Operation(summary = "해달 세션 종료")
    @PostMapping("/logout")
    public LogoutResponse logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return new LogoutResponse(null);
    }
}
