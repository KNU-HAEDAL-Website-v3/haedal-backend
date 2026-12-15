package kr.haedal.website.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.haedal.website.auth.authorization.ClubAdminOnly;
import kr.haedal.website.auth.LoginUser;
import kr.haedal.website.user.dto.RoleUpdateRequest;
import kr.haedal.website.user.dto.UserResponse;
import kr.haedal.website.user.entity.User;
import kr.haedal.website.user.entity.UserStatus;
import kr.haedal.website.user.service.UserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "홈페이지 회원 관리")
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "부원 목록 (임원진 또는 최고 관리자) - 승인 대기가 먼저, 그 다음 최근 생성순. status 로 거르기(PENDING/ACTIVE)")
    @ClubAdminOnly
    @GetMapping
    public List<UserResponse> list(@RequestParam(required = false) UserStatus status) {
        return userService.directory(status);
    }

    @Operation(summary = "승인 (임원진 또는 최고 관리자, 멱등) - 대기 중이면 ACTIVE 로. 이미 ACTIVE 면 그대로 200. 없는 사용자는 404")
    @ClubAdminOnly
    @PostMapping("/{userId}/approve")
    public UserResponse approve(@PathVariable Long userId) {
        return userService.approve(userId);
    }

    @Operation(summary = "최고 관리자가 다른 회원의 전역 역할과 서비스별 역할을 일괄 교체")
    @ClubAdminOnly(superAdminOnly = true)
    @PutMapping("/{userId}/roles")
    public UserResponse replaceRoles(@LoginUser User actor, @PathVariable Long userId,
                                     @Valid @RequestBody RoleUpdateRequest request) {
        return userService.replaceRoles(actor, userId, request);
    }
}
