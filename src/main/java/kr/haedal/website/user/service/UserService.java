package kr.haedal.website.user.service;

import kr.haedal.website.common.error.ForbiddenException;
import kr.haedal.website.common.error.InvalidInputException;
import kr.haedal.website.common.error.NotFoundException;
import kr.haedal.website.user.dto.RoleUpdateRequest;
import kr.haedal.website.user.dto.UserResponse;
import kr.haedal.website.user.entity.User;
import kr.haedal.website.user.entity.UserStatus;
import kr.haedal.website.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@Transactional
public class UserService {

    /** users.login_id, users.name 컬럼 길이 (User 엔티티의 @Column(length = 50)) */
    public static final int MAX_LOGIN_ID_LENGTH = 50;
    public static final int MAX_NAME_LENGTH = 50;

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {

        this.userRepository = userRepository;
    }

    /**
     * loginId로 찾고, 없으면 MEMBER(ACTIVE)로 만든다.
     * 운영진/수강생 명부 선등록에 사용한다. Google 로그인과는 연결하지 않는다.
     * 이름은 loginId로 임시 채운다.
     * 승인 대기 없이 ACTIVE 인 이유: 운영진이 선등록해 확인이 끝난 계정이다.
     */
    public User findOrCreateMember(String loginId) {
        validateLoginId(loginId);
        return userRepository.findByLoginId(loginId)
                .orElseGet(() -> userRepository.save(User.member(loginId, loginId)));
    }

    /** 이름이나 기존 loginId로는 계정을 연결하지 않는다. 승인 상태와 권한은 유지한다. */
    public User syncFromGoogle(String subject, String nameOrNull, String avatarUrlOrNull) {
        if (subject == null || subject.isBlank() || subject.length() > 255) {
            throw new InvalidInputException("Google 계정 식별자가 올바르지 않습니다.");
        }
        String name = (nameOrNull == null || nameOrNull.isBlank()) ? "해달 회원" : nameOrNull.strip();
        if (name.length() > MAX_NAME_LENGTH) {
            name = name.substring(0, MAX_NAME_LENGTH);
        }
        String resolvedName = name;
        User user = userRepository.findByGoogleSub(subject)
                .orElseGet(() -> userRepository.save(User.googleMember(subject, resolvedName)));
        if (!name.equals(user.getName())) {
            user.rename(name);
        }
        String avatarUrl = safeAvatarUrl(avatarUrlOrNull);
        if (avatarUrl != null && !avatarUrl.equals(user.getAvatarUrl())) {
            user.updateAvatar(avatarUrl);
        }
        return user;
    }

    static final int MAX_AVATAR_URL_LENGTH = 500;

    static String safeAvatarUrl(String raw) {
        if (raw == null) {
            return null;
        }
        String url = raw.strip();
        if (url.isEmpty() || url.length() > MAX_AVATAR_URL_LENGTH || !url.startsWith("https://")) {
            return null;
        }
        return url;
    }

    /** 승인 (운영진 이상, 멱등) - 없는 사용자는 404 */
    public UserResponse approve(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("존재하지 않는 사용자입니다."));
        user.approve();
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> directory(UserStatus statusOrNull) {
        return userRepository.findAll().stream()
                .filter(u -> statusOrNull == null || u.getStatus() == statusOrNull)
                .sorted(Comparator.comparing((User u) -> u.getStatus() == UserStatus.PENDING ? 0 : 1)
                        .thenComparing(User::getCreatedAt, Comparator.reverseOrder())
                        .thenComparing(User::getId, Comparator.reverseOrder()))
                .map(UserResponse::from)
                .toList();
    }

    private static void validateLoginId(String loginId) {
        if (loginId == null || loginId.isBlank() || loginId.length() > MAX_LOGIN_ID_LENGTH) {
            // 경로 변수로 들어오는 loginId(운영진 지정 등)는 Bean Validation 을 거치지 않으므로 여기서 한 번 더 막는다 (DB 제약 위반 500 방지)
            throw new InvalidInputException("loginId: 1~" + MAX_LOGIN_ID_LENGTH + "자여야 합니다.");
        }
    }

    public UserResponse replaceRoles(User actor, Long userId, RoleUpdateRequest request) {
        if (!actor.isSuperAdmin() || actor.getId().equals(userId)) {
            throw new ForbiddenException();
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("존재하지 않는 사용자입니다."));
        user.replaceRoles(request.globalRole(), request.serviceRoles());
        return UserResponse.from(user);
    }
}
