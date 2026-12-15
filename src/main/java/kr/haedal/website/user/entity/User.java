package kr.haedal.website.user.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import kr.haedal.website.common.error.InvalidInputException;
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Google 계정은 고유한 sub로만 연결한다. loginId는 서비스 내부 식별자다. */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String loginId;

    @Column(name = "google_sub", unique = true, updatable = false, length = 255)
    private String googleSub;

    public static User googleMember(String subject, String name) {
        User user = pending("g_" + java.util.UUID.randomUUID(), name);
        user.googleSub = subject;
        return user;
    }

    @Column(nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING) // ORDINAL 금지 - enum 순서 바뀌면 데이터가 깨진다
    @Column(nullable = false, length = 20)
    private GlobalRole globalRole;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_service_roles", joinColumns = @JoinColumn(name = "user_id"))
    @MapKeyColumn(name = "service_id", length = 32)
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "service_role", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    @BatchSize(size = 64)
    private Map<ServiceId, ServiceRole> serviceRoles = new HashMap<>();

    /** 승인 상태 - PENDING(첫 홈페이지 로그인, 승인 대기) / ACTIVE. V8. 되돌림 없음 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt; // 저장은 UTC(Instant), 표시는 프론트에서 KST (docs 결정)

    /** 프로필 사진 주소 - 홈페이지(구글) 프로필, 로그인 때 ID 토큰 picture 클레임으로 받아 적는다. V12. null 이면 화면은 이름 첫 글자 (docs 결정 14) */
    @Column(length = 500)
    private String avatarUrl;

    protected User() {
        // JPA 스펙이 요구하는 기본 생성자. 외부에서 못 쓰게 protected.
    }

    private User(String loginId, String name, GlobalRole globalRole, UserStatus status) {
        this.loginId = loginId;
        this.name = name;
        this.globalRole = globalRole;
        this.status = status;
        this.createdAt = Instant.now();
    }

    /**
     * 일반 부원 생성 - 바로 이용 가능(ACTIVE). UserService.findOrCreateMember(운영진/수강생 배정 선등록)가 쓴다.
     * 운영진이 선등록한 계정이라 승인 절차가 필요 없다.
     */
    public static User member(String loginId, String name) {
        return new User(loginId, name, GlobalRole.MEMBER, UserStatus.ACTIVE);
    }

    /**
     * 승인 대기 부원 생성 - 실제 홈페이지(OIDC) 첫 로그인 전용 (UserService.syncFromGoogle).
     * 로그인만으로는 부원인지 알 수 없으므로 운영진 이상이 승인할 때까지 화면을 열지 않는다.
     */
    public static User pending(String loginId, String name) {
        return new User(loginId, name, GlobalRole.MEMBER, UserStatus.PENDING);
    }

    public static User executive(String loginId, String name) {
        return new User(loginId, name, GlobalRole.EXECUTIVE, UserStatus.ACTIVE);
    }

    public static User maintainer(String loginId, String name) {
        User user = member(loginId, name);
        user.serviceRoles.put(ServiceId.ONDAL, ServiceRole.SERVICE_ADMIN);
        return user;
    }

    public boolean isSuperAdmin() {
        return getGlobalRole() == GlobalRole.SUPER_ADMIN;
    }

    public boolean canAdminister(ServiceId service) {
        return isSuperAdmin() || (!isPending() && serviceRoles.get(service) == ServiceRole.SERVICE_ADMIN);
    }

    public boolean canManageMembers() {
        return isSuperAdmin() || getGlobalRole() == GlobalRole.EXECUTIVE;
    }

    public boolean canOperate(ServiceId service) {
        return isSuperAdmin() || (!isPending() && serviceRoles.containsKey(service));
    }

    public Map<ServiceId, ServiceRole> getServiceRoles() {
        return isPending() ? Map.of() : Map.copyOf(serviceRoles);
    }

    public void replaceRoles(GlobalRole role, Map<ServiceId, ServiceRole> roles) {
        if (isPending() || role == GlobalRole.UNAPPROVED || role == GlobalRole.ANONYMOUS) {
            throw new InvalidInputException("승인된 계정에만 역할을 지정할 수 있습니다.");
        }
        globalRole = role;
        serviceRoles.clear();
        serviceRoles.putAll(roles);
    }

    public boolean isPending() {
        return status == UserStatus.PENDING;
    }

    /** 홈페이지 회원 승인 */
    public void approve() {
        this.status = UserStatus.ACTIVE;
    }

    /** 홈페이지(신원의 원본)가 알려준 최신 이름으로 맞춘다 - 로그인 동기화(UserService.syncFromGoogle) 전용 */
    public void rename(String name) {
        this.name = name;
    }

    /** 홈페이지가 알려준 프로필 사진 주소로 맞춘다 - 로그인 동기화 전용. 클레임이 없으면 호출하지 않아 기존 값이 남는다 */
    public void updateAvatar(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public Long getId() { return id; }
    public String getLoginId() { return loginId; }
    public String getName() { return name; }
    public GlobalRole getGlobalRole() { return isPending() ? GlobalRole.UNAPPROVED : globalRole; }
    public UserStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public String getAvatarUrl() { return avatarUrl; }
}
