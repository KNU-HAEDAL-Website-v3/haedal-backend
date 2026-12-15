package kr.haedal.website.user;

import kr.haedal.website.ondal.support.ApiTestSupport;
import kr.haedal.website.user.entity.GlobalRole;
import kr.haedal.website.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoleManagementApiTest extends ApiTestSupport {
    private User superAdmin() {
        User root = User.member("root", "최고 관리자");
        root.replaceRoles(GlobalRole.SUPER_ADMIN, Map.of());
        return userRepository.save(root);
    }

    private ResultActions update(MockHttpSession actor, User target, String role,
                                 Map<String, String> services) throws Exception {
        return mockMvc.perform(put("/api/users/{id}/roles", target.getId()).session(actor)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("globalRole", role, "serviceRoles", services))));
    }

    @Test
    void serviceAccessChangesOnTheNextRequest() throws Exception {
        var root = login.as(superAdmin());
        var target = login.memberUser("target");
        var session = login.as(target);
        update(root, target, "MEMBER", Map.of("RENDAL", "SERVICE_ADMIN"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/ondal/users").session(session)).andExpect(status().isForbidden());

        update(root, target, "MEMBER", Map.of("ONDAL", "SERVICE_OPERATOR", "RENDAL", "SERVICE_ADMIN"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(jsonPath("$.serviceRoles.ONDAL").value("SERVICE_OPERATOR"))
                .andExpect(jsonPath("$.serviceRoles.RENDAL").value("SERVICE_ADMIN"));
        mockMvc.perform(get("/api/ondal/users").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/api/problems/import/github").session(session)).andExpect(status().isForbidden());

        update(root, target, "MEMBER", Map.of()).andExpect(status().isOk());
        mockMvc.perform(get("/api/ondal/users").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void onlySuperAdminCanChangeOtherApprovedAccounts() throws Exception {
        User root = superAdmin();
        User target = login.memberUser("target");
        for (var actor : java.util.List.of(login.admin(), login.maintainer(), login.as(target), login.as(root))) {
            update(actor, root, "MEMBER", Map.of()).andExpect(status().isForbidden());
        }
        var session = login.as(root);
        update(session, userRepository.save(User.pending("new", "신입")), "EXECUTIVE", Map.of())
                .andExpect(status().isBadRequest());
        update(session, target, "UNAPPROVED", Map.of()).andExpect(status().isBadRequest());
        update(session, target, "SUPER_ADMIN", Map.of()).andExpect(status().isOk());
        mockMvc.perform(get("/api/problems/import/github").session(login.as(target))).andExpect(status().isOk());
        mockMvc.perform(get("/api/problems/import/github").session(login.admin())).andExpect(status().isForbidden());
    }
}
