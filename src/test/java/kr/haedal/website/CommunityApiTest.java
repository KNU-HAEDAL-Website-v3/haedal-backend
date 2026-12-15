package kr.haedal.website;

import kr.haedal.website.ondal.support.ApiTestSupport;
import kr.haedal.website.user.entity.*;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CommunityApiTest extends ApiTestSupport {
    @Test
    void anonymousPostsAndComments() throws Exception {
        String path = "/api/secretboard/";
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        var member = login.member("writer");
        String draft = json(Map.of("title", "제목", "body", "본문", "category", "질문"));
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post(path).session(member).contentType("application/json").content(draft))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.author").doesNotExist())
                    .andExpect(jsonPath("$.created_at").isString());
        }
        var page = readJson(mockMvc.perform(get(path).session(member).param("page_size","1").param("category","질문"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.results.length()").value(1)).andReturn());
        long id = page.get("results").get(0).get("id").asLong();
        mockMvc.perform(get(java.net.URI.create(page.get("next").asString())).session(member))
                .andExpect(status().isOk()).andExpect(jsonPath("$.results.length()").value(1))
                .andExpect(jsonPath("$.next").doesNotExist());
        String comments = path + id + "/comments/";
        mockMvc.perform(post(comments).session(member).contentType("application/json").content(json(Map.of("body","댓글"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.authorId").doesNotExist());
        mockMvc.perform(get(comments).session(member)).andExpect(jsonPath("$[0].body").value("댓글"));
        mockMvc.perform(get(path + id).session(member)).andExpect(jsonPath("$.comment_count").value(1));
        mockMvc.perform(delete(path + id).session(member)).andExpect(status().isForbidden());
        User operator = login.memberUser("moderator");
        operator.replaceRoles(GlobalRole.MEMBER, Map.of(ServiceId.SECRETBOARD, ServiceRole.SERVICE_OPERATOR));
        mockMvc.perform(delete(path + id).session(login.as(userRepository.save(operator)))).andExpect(status().isNoContent());
        mockMvc.perform(get(comments).session(member)).andExpect(status().isNotFound());
    }

    @Test
    void overlappingScheduleAndOwnership() throws Exception {
        String path = "/api/schedules";
        var owner = login.member("owner");
        var other = login.member("other");
        String draft = json(Map.of("title","모임","category","social","date","2026-12-31","through","2027-01-02"));
        var event = readJson(mockMvc.perform(post(path).session(owner).contentType("application/json").content(draft))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.editable").value(true)).andReturn());
        String item = path + "/" + event.get("id").asString();
        mockMvc.perform(get(path).session(other).param("from","2027-01-01").param("to","2027-01-01"))
                .andExpect(jsonPath("$[0].editable").value(false));
        mockMvc.perform(put(item).session(other).contentType("application/json").content(draft))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(item).session(owner).contentType("application/json").content(draft.replace("2027","2025")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(item).session(owner).contentType("application/json").content(draft.replace("모임","변경")))
                .andExpect(jsonPath("$.title").value("변경"));
        mockMvc.perform(delete(item).session(owner)).andExpect(status().isNoContent());
        mockMvc.perform(get(item).session(owner)).andExpect(status().isNotFound());
    }

    @Test
    void validatesInputAndScopesOperatorAccess() throws Exception {
        var member = login.member("member");
        mockMvc.perform(get("/api/secretboard").session(member).param("page_size", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/secretboard").session(member).contentType("application/json")
                        .content(json(Map.of("title", "글", "body", "내용", "category", "기타"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/secretboard/1/comments/").session(member).contentType("application/json")
                        .content(json(Map.of("body", " "))))
                .andExpect(status().isBadRequest());

        String path = "/api/schedules";
        String draft = json(Map.of("title", "강연", "category", "club", "date", "2026-12-20",
                "start", "10:00", "end", "11:00"));
        mockMvc.perform(post(path).session(member).contentType("application/json").content(draft.replace("11:00", "09:00")))
                .andExpect(status().isBadRequest());
        var event = readJson(mockMvc.perform(post(path).session(member).contentType("application/json").content(draft))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.start").value("10:00")).andReturn());
        String item = path + "/" + event.get("id").asString();
        User operator = login.memberUser("operator");
        operator.replaceRoles(GlobalRole.MEMBER, Map.of(ServiceId.SECRETBOARD, ServiceRole.SERVICE_ADMIN));
        var session = login.as(userRepository.save(operator));
        mockMvc.perform(delete(item).session(session)).andExpect(status().isForbidden());
        operator.replaceRoles(GlobalRole.MEMBER, Map.of(ServiceId.SCHEDULE, ServiceRole.SERVICE_OPERATOR));
        userRepository.save(operator);
        mockMvc.perform(get(path).session(session)).andExpect(jsonPath("$[0].editable").value(true));
        mockMvc.perform(delete(item).session(session)).andExpect(status().isNoContent());
    }
}
