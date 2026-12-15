package kr.haedal.website.auth.service;

import kr.haedal.website.auth.oidc.DisplayName;
import kr.haedal.website.auth.oidc.OidcHttpClient;
import kr.haedal.website.auth.oidc.OidcLoginError;
import kr.haedal.website.auth.oidc.OidcLoginException;
import kr.haedal.website.auth.oidc.OidcProperties;
import kr.haedal.website.auth.oidc.OidcProvider;
import kr.haedal.website.auth.oidc.OidcProviderMetadata;
import kr.haedal.website.auth.oidc.PendingLogin;
import kr.haedal.website.auth.oidc.Pkce;
import kr.haedal.website.common.error.InvalidInputException;
import kr.haedal.website.user.entity.User;
import kr.haedal.website.user.service.UserService;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;

/** Google 인가 코드와 PKCE를 사용한다. 검증이 끝나면 토큰을 버리고 해달 세션만 발급한다. */
@Service
public class OidcAuthService {

    /** 로그인 시작 후 이 시간 안에 콜백이 와야 한다 - 홈페이지 로그인 화면에 오래 머문 뒤 돌아오면 다시 시작 */
    static final Duration PENDING_TTL = Duration.ofMinutes(10);
    /** returnTo 는 세션에 실리므로 길이를 제한한다 */
    static final int MAX_RETURN_TO_LENGTH = 512;
    private static final String SCOPE = "openid profile";

    private final OidcProperties properties;
    private final OidcProvider provider;
    private final OidcHttpClient httpClient;
    private final UserService userService;

    public OidcAuthService(OidcProperties properties, OidcProvider provider, OidcHttpClient httpClient, UserService userService) {
        this.properties = properties;
        this.provider = provider;
        this.httpClient = httpClient;
        this.userService = userService;
    }

    /** 로그인 시작 - 세션에 보관할 PendingLogin 과 사용자를 보낼 홈페이지 인증 페이지 주소. Discovery 실패 시 OIDC_UNAVAILABLE */
    public LoginStart beginLogin(String returnTo, String app) {
        OidcProviderMetadata metadata = provider.metadata();
        PendingLogin pending = new PendingLogin(
                Pkce.randomToken(), Pkce.randomToken(), Pkce.randomToken(), safeReturnTo(returnTo),
                properties.knownApp(app), Instant.now());
        URI authorizationUri = UriComponentsBuilder.fromUriString(metadata.authorizationEndpoint())
                .queryParam("response_type", "code")
                .queryParam("client_id", properties.clientId())
                .queryParam("redirect_uri", properties.redirectUri())
                .queryParam("scope", SCOPE)
                .queryParam("prompt", "select_account")
                .queryParam("state", pending.state())
                .queryParam("nonce", pending.nonce())
                .queryParam("code_challenge", Pkce.codeChallenge(pending.codeVerifier()))
                .queryParam("code_challenge_method", "S256")
                .encode()
                .build()
                .toUri();
        return new LoginStart(pending, authorizationUri);
    }

    /**
     * 콜백 처리. pending 은 컨트롤러가 세션에서 꺼내 지운 값(없으면 null).
     * 검사 순서: 진행 중인 로그인·state(위조·재사용·만료) → 홈페이지가 보낸 error(취소) → 코드 교환 → ID 토큰(서명·iss·aud·exp·nonce) → 계정 동기화
     */
    public LoginResult completeLogin(PendingLogin pending, String code, String state, String error) {
        if (pending == null || pending.isExpired(PENDING_TTL, Instant.now())) {
            throw new OidcLoginException(OidcLoginError.STATE_MISMATCH, "진행 중인 로그인이 없거나 만료됨");
        }
        if (!constantTimeEquals(state, pending.state())) {
            throw new OidcLoginException(OidcLoginError.STATE_MISMATCH, "state 불일치");
        }
        if (error != null && !error.isBlank()) {
            throw new OidcLoginException(OidcLoginError.ACCESS_DENIED, "홈페이지 응답 error=" + error);
        }
        if (code == null || code.isBlank()) {
            throw new OidcLoginException(OidcLoginError.TOKEN_EXCHANGE_FAILED, "code 없음");
        }

        String rawIdToken = httpClient.exchangeCode(provider.metadata().tokenEndpoint(), code, pending.codeVerifier());
        Jwt idToken = provider.decodeIdToken(rawIdToken);
        if (!constantTimeEquals(idToken.getClaimAsString("nonce"), pending.nonce())) {
            throw new OidcLoginException(OidcLoginError.INVALID_ID_TOKEN, "nonce 불일치");
        }
        String subject = idToken.getSubject();
        if (subject == null || subject.isBlank() || idToken.getExpiresAt() == null) {
            throw new OidcLoginException(OidcLoginError.INVALID_ID_TOKEN, "sub 또는 exp 누락");
        }
        String name = DisplayName.of(idToken.getClaimAsString("name"),
                idToken.getClaimAsString("given_name"), idToken.getClaimAsString("family_name"));
        String avatarUrl = idToken.getClaimAsString("picture");

        User user;
        try {
            user = userService.syncFromGoogle(subject, name, avatarUrl);
        } catch (InvalidInputException e) {
            throw new OidcLoginException(OidcLoginError.INVALID_ACCOUNT, e.getMessage(), e);
        }
        return new LoginResult(user, pending.returnTo());
    }

    /** 로그인 성공 후 돌아갈 FE 주소 - 오리진은 app 키로 설정에서 고르고, 경로는 사이트 내부(returnTo)만 허용 */
    public URI frontendUri(String returnTo, String app) {
        return UriComponentsBuilder.fromUriString(properties.frontendBase(app) + safeReturnTo(returnTo))
                .build()
                .encode()
                .toUri();
    }

    /** 로그인 실패 시 FE 로그인 화면 - 실패 이유는 쿼리 error(OidcLoginError 이름), 원래 목적지는 returnTo 로 넘겨 재시도 후 복귀 */
    public URI loginErrorUri(OidcLoginError error, String returnTo, String app) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(properties.frontendBase(app) + "/login")
                .queryParam("error", error.name());
        String safe = safeReturnTo(returnTo);
        if (!"/".equals(safe)) {
            builder.queryParam("returnTo", "{path}");
            return builder.encode().buildAndExpand(safe).toUri();
        }
        return builder.encode().build().toUri();
    }

    /**
     * 사이트 내부 경로만 허용 - 외부 주소로 튕기는 오픈 리다이렉트 방지. FE LoginPage.safeReturnTo 와 같은 규칙.
     * "/" 로 시작하되 "//"(프로토콜 상대 주소)·"/\" 는 거부, 너무 길면 거부.
     */
    static String safeReturnTo(String value) {
        if (value == null || value.isEmpty() || value.length() > MAX_RETURN_TO_LENGTH) {
            return "/";
        }
        if (!value.startsWith("/") || value.startsWith("//") || value.startsWith("/\\")) {
            return "/";
        }
        return value;
    }

    /** state·nonce 대조는 길이·내용에 따른 시간 차이가 없게 - 값이 한 번 쓰고 버리는 난수라 실익은 작지만 습관으로 */
    private static boolean constantTimeEquals(String actual, String expected) {
        if (actual == null || expected == null) {
            return false;
        }
        return MessageDigest.isEqual(actual.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }

    /** 로그인 시작 결과 - pending 은 세션에, authorizationUri 는 302 Location 으로 */
    public record LoginStart(PendingLogin pending, URI authorizationUri) {
    }

    /** 로그인 성공 결과 - returnTo 는 302 Location 으로 */
    public record LoginResult(User user, String returnTo) {
    }
}
