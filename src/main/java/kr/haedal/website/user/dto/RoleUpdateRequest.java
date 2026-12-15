package kr.haedal.website.user.dto;

import jakarta.validation.constraints.NotNull;
import kr.haedal.website.user.entity.GlobalRole;
import kr.haedal.website.user.entity.ServiceId;
import kr.haedal.website.user.entity.ServiceRole;

import java.util.Map;

public record RoleUpdateRequest(
        @NotNull GlobalRole globalRole,
        @NotNull Map<@NotNull ServiceId, @NotNull ServiceRole> serviceRoles
) {}
