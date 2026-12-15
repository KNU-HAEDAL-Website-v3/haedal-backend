package kr.haedal.website.ondal.support;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import kr.haedal.website.ondal.cohort.entity.Cohort;
import kr.haedal.website.ondal.cohort.repository.CohortRepository;
import kr.haedal.website.ondal.enrollment.entity.Enrollment;
import kr.haedal.website.ondal.enrollment.repository.EnrollmentRepository;
import kr.haedal.website.ondal.enrollment.entity.EnrollmentRole;
import kr.haedal.website.user.entity.User;
import kr.haedal.website.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API 테스트의 공통 베이스. 각 슬라이스 테스트는 `extends ApiTestSupport` 한 줄로 시작한다.
 *
 * - @SpringBootTest + MockMvc: 실제 서블릿 스택(인터셉터·리졸버·예외 핸들러)을 다 태운다
 * - @ActiveProfiles("test"): local 프로필의 LocalDataSeeder 가 돌지 않는다. 픽스처는 각 테스트가 만든다
 * - MySQL 은 Testcontainers 로 1번 띄우고, 매 테스트 후 DatabaseCleaner 가 전부 비운다
 * - 인증/권한 상태는 LoginHelper 로 만든다 (login.admin(), login.member("x"))
 *
 * 이 파일과 support/ 의 나머지는 PM 담당 - 슬라이스 테스트를 쓰는 사람은 수정하지 않는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MySQLContainerConfig.class)
// 제출 파일은 build/ 아래로 - 모든 테스트 클래스가 같은 값이어야 스프링 컨텍스트 캐시가 유지된다 (@TempDir는 클래스마다 달라져 부적합)
// 채점 워커는 동기(호출 스레드) - 제출 직후 결과를 단언한다. 엔진은 test 기본 fake
@TestPropertySource(properties = {"haedal.upload.dir=build/test-uploads", "haedal.judge.async=false"})
public abstract class ApiTestSupport {

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;
    @Autowired protected LoginHelper login;
    @Autowired protected CohortRepository cohortRepository;
    @Autowired protected EnrollmentRepository enrollmentRepository;
    @Autowired protected UserRepository userRepository;
    @Autowired private DatabaseCleaner databaseCleaner;

    @AfterEach
    void cleanDatabase() {
        databaseCleaner.clean();
    }

    // ---- 자주 쓰는 픽스처 -------------------------------------------------------------

    /** 관리자 API 로 분반을 만들고 id 를 돌려준다 (운영진 loginId 는 선택) */
    protected long createCohort(String name, String... operatorLoginIds) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/cohorts")
                        .session(login.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "name", name,
                                "description", name + " 설명",
                                "operatorLoginIds", List.of(operatorLoginIds)))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    /** 수강생 배정 API(운영진 이상)로 소속시킨다 - admin 세션 사용. ACTIVE 분반에만 쓸 것(보관이면 409) */
    protected User enrollStudent(long cohortId, String loginId) throws Exception {
        mockMvc.perform(post("/api/cohorts/{id}/students", cohortId)
                        .session(login.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("loginIds", List.of(loginId)))))
                .andExpect(status().isOk());
        return login.memberUser(loginId);
    }

    /**
     * 문제 라이브러리에 문제를 하나 만든다 (V7).
     * 과제는 "문제를 분반에 배정한 것"이라 등록이 두 단계가 됐다 - 테스트 픽스처도 문제 -> 배정 순서를 그대로 따른다.
     */
    protected long createProblem(String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/problems")
                        .session(login.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("title", title, "description", title + " 설명"))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    /** 새 문제를 만들어 분반에 배정한다 - 과제 id 를 돌려준다 */
    protected long createAssignmentOf(long cohortId, String title, Integer sessionNo, java.time.Instant dueAt) throws Exception {
        long problemId = createProblem(title);
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("problemId", problemId);
        body.put("sessionNo", sessionNo);
        body.put("dueAt", dueAt.toString());
        MvcResult result = mockMvc.perform(post("/api/cohorts/{id}/assignments", cohortId)
                        .session(login.admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(result).get("id").asLong();
    }

    /** 관리자 API 로 보관 처리 */
    protected void archiveCohort(long cohortId) throws Exception {
        mockMvc.perform(post("/api/cohorts/{id}/archive", cohortId).session(login.admin()))
                .andExpect(status().isOk());
    }

    /** 관리자 API 로 보관 해제 */
    protected void restoreCohort(long cohortId) throws Exception {
        mockMvc.perform(post("/api/cohorts/{id}/restore", cohortId).session(login.admin()))
                .andExpect(status().isOk());
    }

    // ---- JSON 유틸 -----------------------------------------------------------------------

    protected String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    protected JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }
}
