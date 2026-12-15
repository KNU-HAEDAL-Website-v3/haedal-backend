package kr.haedal.website.auth.oidc;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Google OAuth 웹 클라이언트. 비밀키는 서버에서만 사용한다. */
@ConfigurationProperties(prefix = "haedal.auth.oidc")
@Validated
public record OidcProperties(
        @NotBlank String issuer,
        @NotBlank String clientId,
        @NotBlank String clientSecret,
        @NotBlank String redirectUri,
        @NotBlank String frontendUrl,
        @DefaultValue Map<String, String> frontendUrls
) {

    /** 끝 슬래시를 뗀 issuer - Discovery 주소 조립과 iss 비교에 같은 형태를 쓴다 */
    public String normalizedIssuer() {
        return stripTrailingSlash(issuer);
    }

    /** 끝 슬래시를 뗀 기본 FE 주소 - 뒤에 "/login"·returnTo 를 붙일 때 "//" 가 되지 않게 */
    public String frontendBase() {
        return stripTrailingSlash(frontendUrl);
    }

    /** app 키에 등록된 FE 주소. 키가 null·미등록이면 기본 주소 - 모르는 값이 와도 안전하게 Haedal 로 */
    public String frontendBase(String app) {
        String mapped = app == null || frontendUrls == null ? null : frontendUrls.get(app);
        return mapped == null ? frontendBase() : stripTrailingSlash(mapped);
    }

    /** 설정에 등록된 app 키인가 - 아니면 null 로 눕혀 기본 FE 로 보낸다 */
    public String knownApp(String app) {
        return app != null && frontendUrls != null && frontendUrls.containsKey(app) ? app : null;
    }

    static String stripTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
