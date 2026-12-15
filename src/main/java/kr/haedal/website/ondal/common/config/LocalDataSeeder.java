package kr.haedal.website.ondal.common.config;

import kr.haedal.website.ondal.assignment.entity.Assignment;
import kr.haedal.website.ondal.assignment.repository.AssignmentRepository;
import kr.haedal.website.ondal.cohort.entity.Cohort;
import kr.haedal.website.ondal.cohort.repository.CohortRepository;
import kr.haedal.website.ondal.enrollment.entity.Enrollment;
import kr.haedal.website.ondal.enrollment.repository.EnrollmentRepository;
import kr.haedal.website.ondal.enrollment.entity.EnrollmentRole;
import kr.haedal.website.ondal.attendance.entity.Attendance;
import kr.haedal.website.ondal.attendance.entity.AttendanceStatus;
import kr.haedal.website.ondal.attendance.entity.Session;
import kr.haedal.website.ondal.attendance.repository.AttendanceRepository;
import kr.haedal.website.ondal.attendance.repository.SessionRepository;
import kr.haedal.website.ondal.notice.entity.Notice;
import kr.haedal.website.ondal.notice.repository.NoticeRepository;
import kr.haedal.website.ondal.qna.entity.Answer;
import kr.haedal.website.ondal.qna.entity.Question;
import kr.haedal.website.ondal.qna.repository.AnswerRepository;
import kr.haedal.website.ondal.qna.repository.QuestionRepository;
import kr.haedal.website.ondal.submission.entity.Submission;
import kr.haedal.website.ondal.submission.entity.SubmissionType;
import kr.haedal.website.ondal.judge.dto.JudgeCaseResult;
import kr.haedal.website.ondal.judge.entity.JudgeResult;
import kr.haedal.website.ondal.judge.entity.TestCase;
import kr.haedal.website.ondal.judge.entity.Verdict;
import kr.haedal.website.ondal.judge.repository.JudgeResultRepository;
import kr.haedal.website.ondal.judge.repository.TestCaseRepository;
import kr.haedal.website.ondal.problem.entity.Problem;
import kr.haedal.website.ondal.problem.entity.Tag;
import kr.haedal.website.ondal.problem.repository.ProblemRepository;
import kr.haedal.website.ondal.problem.repository.TagRepository;
import kr.haedal.website.ondal.judge.service.JudgeAggregator;
import kr.haedal.website.ondal.submission.repository.SubmissionRepository;
import kr.haedal.website.user.entity.User;
import kr.haedal.website.user.repository.UserRepository;
import kr.haedal.website.user.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * local 프로필 전용 부트스트랩 - permissions.md 4절 "최초 관리자"의 개발 환경 버전 + 프론트 개발용 샘플 분반.
 * 운영 배포에서는 이 시더가 돌지 않으며, 실제 계정에 수동 SQL로 SUPER_ADMIN을 지정한다.
 * 테스트(@ActiveProfiles("test"))에서도 돌지 않는다 - 테스트 픽스처는 각 테스트가 직접 만든다.
 *
 * 만드는 계정: admin(EXECUTIVE) / operator1 / student1, student2, student3 (샘플 데이터 전용)
 * 만드는 분반: "2026-2 C언어"(ACTIVE: operator1 + student1~3), "2026-1 파이썬"(ARCHIVED: student1)
 * 만드는 과제: 진행 중 분반에 3개 - 1차시(마감 지남) · 2차시(마감 전) · 차시 없음 (FE가 그룹핑·정렬·D-day까지 바로 확인)
 *   문구는 자체 문제 서술 - Haedal은 자체 채점 OJ라 외부 사이트 풀이 지시를 쓰지 않는다 (docs/submission/design.md 결정 16)
 * 만드는 제출: 1차시 과제에 상태 4종 재현 - student1 제출(CODE) / student2 제출(추가)(CODE→LINK) / student3 지각(LINK), 2차시는 student1만 제출(나머지 미제출)
 *   (FILE 제출은 시딩하지 않는다 - 디스크 파일이 필요해 시더 부적합. CODE·LINK 제출만)
 * 만드는 질문: Q&A 게시판 2건 - student1·student2가 진행 중 분반에 작성 (목록 최신순·작성자 직책·수정/삭제 버튼 분기 확인용)
 */
@Component
@Profile("local")
public class LocalDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalDataSeeder.class);

    private final UserRepository userRepository;
    private final UserService userService;
    private final CohortRepository cohortRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final QuestionRepository questionRepository;
    private final NoticeRepository noticeRepository;
    private final SessionRepository sessionRepository;
    private final AttendanceRepository attendanceRepository;
    private final AnswerRepository answerRepository;
    private final TestCaseRepository testCaseRepository;
    private final JudgeResultRepository judgeResultRepository;
    private final JudgeAggregator judgeAggregator;
    private final ProblemRepository problemRepository;
    private final TagRepository tagRepository;

    public LocalDataSeeder(UserRepository userRepository,
                           UserService userService,
                           CohortRepository cohortRepository,
                           EnrollmentRepository enrollmentRepository,
                           AssignmentRepository assignmentRepository,
                           SubmissionRepository submissionRepository,
                           QuestionRepository questionRepository,
                           NoticeRepository noticeRepository,
                           SessionRepository sessionRepository,
                           AttendanceRepository attendanceRepository,
                           AnswerRepository answerRepository,
                           TestCaseRepository testCaseRepository,
                           JudgeResultRepository judgeResultRepository,
                           JudgeAggregator judgeAggregator,
                           ProblemRepository problemRepository,
                           TagRepository tagRepository) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.cohortRepository = cohortRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.questionRepository = questionRepository;
        this.noticeRepository = noticeRepository;
        this.sessionRepository = sessionRepository;
        this.attendanceRepository = attendanceRepository;
        this.answerRepository = answerRepository;
        this.testCaseRepository = testCaseRepository;
        this.judgeResultRepository = judgeResultRepository;
        this.judgeAggregator = judgeAggregator;
        this.problemRepository = problemRepository;
        this.tagRepository = tagRepository;
    }

    @Override
    public void run(String... args) {
        if (userRepository.findByLoginId("admin").isEmpty()) {
            userRepository.save(User.executive("admin", "관리자"));
            userRepository.save(User.maintainer("maintainer", "유지보수"));   // 온달 서비스 관리자
            log.info("[seed] local 관리자 계정 생성: loginId=admin");
        }
        if (userRepository.findByLoginId("newbie").isEmpty()) {
            // 승인 대기 화면·부원 관리(승인) 확인용 (docs 결정 10)
            userRepository.save(User.pending("newbie", "신입부원"));
        }
        if (cohortRepository.count() > 0) {
            return; // 이미 분반이 있으면 샘플을 다시 만들지 않는다
        }

        Cohort current = cohortRepository.save(Cohort.create("2026-2 C언어", "샘플 분반 (진행 중)"));
        enroll(current, "operator1", EnrollmentRole.OPERATOR);
        for (String loginId : List.of("student1", "student2", "student3")) {
            enroll(current, loginId, EnrollmentRole.STUDENT);
        }

        Cohort past = Cohort.create("2026-1 파이썬", "샘플 분반 (보관됨)");
        past.archive();
        cohortRepository.save(past);
        enroll(past, "student1", EnrollmentRole.STUDENT);

        Instant now = Instant.now();
        // V7: 문제를 먼저 만들고 분반에 배정한다. 태그도 같이 심어 HOJ 목록·필터를 바로 확인할 수 있게 한다
        Tag implementation = tagRepository.save(Tag.create("구현"));
        Tag arithmetic = tagRepository.save(Tag.create("사칙연산"));
        tagRepository.save(Tag.create("다이나믹 프로그래밍"));

        Problem sum = problemRepository.save(Problem.create(1000, "두 수의 합",
                "두 정수 A와 B를 한 줄에 공백으로 구분해 입력받아 A+B를 출력하는 프로그램을 작성해 제출하세요.", null, null, null));
        sum.replaceTags(List.of(implementation, arithmetic));
        Problem loops = problemRepository.save(Problem.create(1001, "조건문과 반복문",
                "정수 N을 입력받아 N단 구구단을 출력하는 문제와, 점수를 입력받아 등급(A~F)을 출력하는 문제를 풀어 제출하세요.", null, null, null));
        loops.replaceTags(List.of(implementation));
        Problem survey = problemRepository.save(Problem.create(1002, "설문 - 스터디 시간 조사",
                "차시와 무관한 공지형 과제입니다. 설문 링크를 확인하세요.", null, null, null));

        Assignment session1 = assignmentRepository.save(Assignment.create(current, sum, 1, now.minus(3, ChronoUnit.DAYS)));
        Assignment session2 = assignmentRepository.save(Assignment.create(current, loops, 2, now.plus(7, ChronoUnit.DAYS)));
        assignmentRepository.save(Assignment.create(current, survey, null, now.plus(14, ChronoUnit.DAYS)));

        seedSubmissions(session1, session2, now);
        seedJudge(session1, sum);
        seedQuestions(current);
        seedNotices(current);
        seedAttendance(current);

        log.info("[seed] 샘플 분반 생성: '{}'(ACTIVE, 과제 3개 + 제출 시나리오 4종 + 질문 2건 + 공지 2건 + 차시 2개/출석 5건), '{}'(ARCHIVED). 계정: operator1, student1~3",
                current.getName(), past.getName());
    }

    /** 1차시(마감 = now-3d) 기준 상태 4종 재현 - createAt으로 과거 제출 시각을 지정한다 (시더 전용 경로) */
    private void seedSubmissions(Assignment session1, Assignment session2, Instant now) {
        User student1 = userService.findOrCreateMember("student1");
        User student2 = userService.findOrCreateMember("student2");
        User student3 = userService.findOrCreateMember("student3");

        String sampleCode = "#include <stdio.h>\n\nint main(void) {\n    int a, b;\n    scanf(\"%d %d\", &a, &b);\n    printf(\"%d\\n\", a + b);\n    return 0;\n}\n";

        // student1: 마감 내 1회(CODE) → 제출(SUBMITTED). 운영진 코멘트 1건 - FE 가 코멘트 표시·수정 폼을 바로 확인 (FE mock 동일)
        Submission first = submissionRepository.save(Submission.createAt(session1, student1, SubmissionType.CODE, sampleCode, "C",
                null, now.minus(5, ChronoUnit.DAYS)));
        first.comment("입력 처리가 깔끔합니다. 변수명(a, b)만 조금 더 의미 있게 지어 보세요.", userService.findOrCreateMember("operator1"));
        submissionRepository.save(first);
        // student2: 마감 내(CODE) + 마감 후 재제출(LINK 다중) → 제출(추가)(SUBMITTED_EXTRA)
        submissionRepository.save(Submission.createAt(session1, student2, SubmissionType.CODE, sampleCode, "C",
                null, now.minus(4, ChronoUnit.DAYS)));
        submissionRepository.save(Submission.createAt(session1, student2, SubmissionType.LINK, null, null,
                List.of("https://github.com/example/aplusb", "https://aplusb.example.dev"),
                now.minus(1, ChronoUnit.DAYS)));
        // student3: 마감 후만(LINK) → 지각(LATE)
        submissionRepository.save(Submission.createAt(session1, student3, SubmissionType.LINK, null, null,
                List.of("https://github.com/example/late-submit"), now.minus(1, ChronoUnit.DAYS)));
        // 2차시(마감 전): student1만 제출 → 나머지는 미제출(NOT_SUBMITTED) 확인용
        submissionRepository.save(Submission.createAt(session2, student1, SubmissionType.CODE, sampleCode, "C",
                null, now.minus(1, ChronoUnit.HOURS)));
    }

    /**
     * 자동 채점 샘플 - 1차시(A+B)에 테스트케이스 3개(첫 번째 공개) + 코드 제출의 결과를 엔진 호출 없이 직접 저장:
     * 가장 먼저 낸 제출(student1) ACCEPTED 3/3, 나머지 코드 제출 WRONG_ANSWER 2/3. FE 가 판정 배지·결과 상세·현황판 판정 열을 바로 확인 (FE mock 동일)
     */
    private void seedJudge(Assignment session1, Problem problem) {
        testCaseRepository.save(TestCase.create(problem, 0, "1 2\n", "3\n", true));
        testCaseRepository.save(TestCase.create(problem, 1, "10 20\n", "30\n", false));
        testCaseRepository.save(TestCase.create(problem, 2, "-5 5\n", "0\n", false));
        List<Submission> codes = submissionRepository.findAllByAssignmentIdAndType(session1.getId(), SubmissionType.CODE).stream()
                .sorted(Comparator.comparing(Submission::getId))
                .toList();
        for (int i = 0; i < codes.size(); i++) {
            boolean accepted = i == 0;
            List<JudgeCaseResult> cases = List.of(
                    new JudgeCaseResult(0, Verdict.ACCEPTED, 2, 1536, "3\n", false),
                    new JudgeCaseResult(1, Verdict.ACCEPTED, 2, 1536, "30\n", false),
                    new JudgeCaseResult(2, accepted ? Verdict.ACCEPTED : Verdict.WRONG_ANSWER, 3, 1600, accepted ? "0\n" : "10\n", false));
            JudgeResult result = JudgeResult.pending(codes.get(i).getId(), problem.getId());
            result.markRunning();
            result.complete(accepted ? Verdict.ACCEPTED : Verdict.WRONG_ANSWER, accepted ? 3 : 2, 3, 3, 1600, null, judgeAggregator.toJson(cases));
            judgeResultRepository.save(result);
        }
    }

    /** Q&A 게시판 샘플 - 수강생 질문 2건. 답변(댓글)은 이 슬라이스 범위 밖이라 시딩하지 않는다 */
    private void seedQuestions(Cohort current) {
        User student1 = userService.findOrCreateMember("student1");
        User student2 = userService.findOrCreateMember("student2");
        Question first = questionRepository.save(Question.create(current, student1, "1차시 과제 입력 형식 질문",
                "A와 B가 한 줄에 공백으로 들어온다고 했는데, 줄바꿈으로 나뉘어 들어오는 경우도 처리해야 하나요?"));
        questionRepository.save(Question.create(current, student2, "제출 후 코드를 수정하면 어떻게 되나요?",
                "이미 제출한 과제의 코드를 고쳐 다시 제출하면 이전 제출은 사라지나요, 아니면 이력이 남나요?"));
        // 답변 1건(운영진) - FE 가 답변 목록·답변 수·버튼 분기를 바로 확인. FE mock 과 동일
        User operator1 = userService.findOrCreateMember("operator1");
        answerRepository.save(Answer.create(first, operator1,
                "scanf(\"%d %d\", &a, &b) 는 공백과 줄바꿈을 모두 구분자로 읽으니 따로 처리하지 않아도 됩니다."));
    }

    /** 전체 공지(관리자, 필독) 1건 + 분반 공지(operator1) 1건 - FE 가 필독 정렬·대상 표시·버튼 분기를 바로 확인. FE mock 데이터와 동일하게 유지 */
    private void seedNotices(Cohort current) {
        User admin = userRepository.findByLoginId("admin").orElseThrow();
        User operator1 = userService.findOrCreateMember("operator1");
        noticeRepository.save(Notice.global(admin, "2026-2 부트캠프 운영 안내",
                "과제는 마감 전까지 몇 번이든 다시 제출할 수 있습니다. 마감 후 제출은 지각으로 표시되며, 질문은 분반 Q&A 게시판을 이용해 주세요.", true));
        noticeRepository.save(Notice.forCohort(current, operator1, "2026-2 C언어 첫 모임 안내",
                "첫 모임은 개강 주 화요일 19:00 공대 4호관 실습실입니다. 노트북과 충전기를 가져오세요.", false));
    }

    /**
     * 차시 2개(1차시 10일 전, 2차시 3일 전) + 출석 5건 - 1차시 출석·지각·결석, 2차시 출석 2·student3 미확인.
     * FE 가 상태 배지 4종(미확인 포함)·출석률·요약을 바로 확인. FE mock 데이터와 동일하게 유지 (docs attendance/design.md 결정 13)
     */
    private void seedAttendance(Cohort current) {
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        Session session1 = sessionRepository.save(Session.create(current, 1, "입출력 연습", today.minusDays(10)));
        Session session2 = sessionRepository.save(Session.create(current, 2, "조건문과 반복문", today.minusDays(3)));
        User operator1 = userService.findOrCreateMember("operator1");
        User student1 = userService.findOrCreateMember("student1");
        User student2 = userService.findOrCreateMember("student2");
        User student3 = userService.findOrCreateMember("student3");
        attendanceRepository.save(Attendance.mark(session1, student1, AttendanceStatus.PRESENT, operator1));
        attendanceRepository.save(Attendance.mark(session1, student2, AttendanceStatus.LATE, operator1));
        attendanceRepository.save(Attendance.mark(session1, student3, AttendanceStatus.ABSENT, operator1));
        attendanceRepository.save(Attendance.mark(session2, student1, AttendanceStatus.PRESENT, operator1));
        attendanceRepository.save(Attendance.mark(session2, student2, AttendanceStatus.PRESENT, operator1));
    }

    private void enroll(Cohort cohort, String loginId, EnrollmentRole role) {
        User user = userService.findOrCreateMember(loginId);
        enrollmentRepository.save(Enrollment.create(cohort, user, role));
    }
}
