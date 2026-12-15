package kr.haedal.website.ondal.submission.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import kr.haedal.website.ondal.assignment.entity.Assignment;
import kr.haedal.website.ondal.problem.entity.Problem;
import kr.haedal.website.user.entity.User;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 제출 이력 - 재제출마다 행이 쌓인다(append-only). 수정·삭제 API 없음.
 * 형태는 3종 택1(type: CODE/FILE/LINK) - 형태별 필수 필드는 서비스가 강제한다 (docs/db/schema.md 결정 8).
 * 상태(미제출/제출/제출(추가)/지각)는 저장하지 않고 이력과 dueAt으로 계산한다 (SubmissionStatus).
 *
 * user를 Enrollment이 아니라 직접 참조하는 이유: 소속이 해제돼도 제출물은 남는다 (docs/db/schema.md).
 *
 * 제출 대상은 둘 중 정확히 하나다 (V7, CLAUDE.md 원칙 1 - 파이프라인은 하나):
 *   - assignment: 분반 과제에 낸 제출 - 마감·지각·코멘트가 있다
 *   - problem:    HOJ 에서 문제를 연습으로 푼 제출 - 마감도 코멘트도 없고 코드만 받는다
 * DB 의 chk_submissions_target 제약이 "정확히 하나"를 강제한다.
 */
@Entity
@Table(name = "submissions", indexes = {
        @Index(name = "idx_submissions_assignment_user", columnList = "assignment_id, user_id, submitted_at"),
        @Index(name = "idx_submissions_problem_user", columnList = "problem_id, user_id, submitted_at"),
        @Index(name = "idx_submissions_user", columnList = "user_id")
})
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 분반 과제 제출이면 값, HOJ 연습 제출이면 null */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id")
    private Assignment assignment;

    /** HOJ 연습 제출이면 값, 분반 과제 제출이면 null (과제 제출의 문제는 assignment.problem 으로 간다) */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_id")
    private Problem problem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 제출 형태 - 3종 택1. 응답 type 필드와 1:1 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SubmissionType type;

    /** CODE 전용 - 붙여넣은 코드 텍스트 */
    @Column(columnDefinition = "mediumtext")
    private String codeText;

    /** CODE 전용·필수 - 제출 언어(예: Python 3). 하이라이팅 표시 + 채점(P2) 언어 식별 */
    @Column(length = 30)
    private String language;

    /** FILE 전용 - 업로드한 zip의 원본 파일명 (다운로드 시 복원) */
    @Column(length = 255)
    private String fileName;

    /** FILE 전용 - 저장 키 submissions/{UUID}.zip. P1은 로컬 디스크, S3 전환 시에도 이 열엔 키만 */
    @Column(length = 500)
    private String storedPath;

    /** FILE 전용 - 크기(byte). 한도 10MB */
    private Long fileSize;

    /** LINK 전용 - URL 1~5개, position 순 (제출과 함께 저장·삭제되는 자식) */
    @OneToMany(mappedBy = "submission", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position asc")
    private List<SubmissionLink> links = new ArrayList<>();

    /** 제출 시각(UTC) = 서버 수신 시각. dueAt과 비교해 지각을 계산한다 - 지각 플래그 열 없음 */
    @Column(nullable = false, updatable = false)
    private Instant submittedAt;

    /**
     * 운영진 코멘트 - 제출 1건에 1개, 덮어쓰기(docs submission/design.md 결정 18). 점수는 없다(2026-09-14 PM 확정 - 결과는 채점 엔진이 말한다).
     * 세 열이 함께 null 이거나 함께 값이 있다. commentedBy 는 마지막으로 코멘트를 남긴(수정한) 운영진
     */
    @Column(name = "mentor_comment", columnDefinition = "mediumtext")
    private String mentorComment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commented_by")
    private User commentedBy;

    @Column(name = "commented_at")
    private Instant commentedAt;

    protected Submission() {
        // JPA 스펙이 요구하는 기본 생성자
    }

    private Submission(Assignment assignment, Problem problem, User user, SubmissionType type, String codeText, String language,
                       String fileName, String storedPath, Long fileSize, Instant submittedAt) {
        this.assignment = assignment;
        this.problem = problem;
        this.user = user;
        this.type = type;
        this.codeText = codeText;
        this.language = language;
        this.fileName = fileName;
        this.storedPath = storedPath;
        this.fileSize = fileSize;
        this.submittedAt = submittedAt;
    }

    /** 제출 시각 = 서버 수신 시각(마감 판정 기준 - 클라이언트 시계 불신) */
    public static Submission create(Assignment assignment, User user, SubmissionType type, String codeText,
                                    String language, String fileName, String storedPath, Long fileSize,
                                    List<String> linkUrls) {
        return build(assignment, null, user, type, codeText, language, fileName, storedPath, fileSize, linkUrls, Instant.now());
    }

    /** HOJ 연습 제출 - 코드만 받는다(마감·코멘트 없음). 채점은 과제 제출과 같은 파이프라인을 탄다 */
    public static Submission practice(Problem problem, User user, String codeText, String language) {
        return build(null, problem, user, SubmissionType.CODE, codeText, language, null, null, null, null, Instant.now());
    }

    /** 제출 시각을 지정하는 버전 - 시더가 과거 제출을 재현할 때만. 서비스 코드에서 호출 금지 */
    public static Submission createAt(Assignment assignment, User user, SubmissionType type, String codeText,
                                      String language, List<String> linkUrls, Instant submittedAt) {
        return build(assignment, null, user, type, codeText, language, null, null, null, linkUrls, submittedAt);
    }

    private static Submission build(Assignment assignment, Problem problem, User user, SubmissionType type, String codeText,
                                    String language, String fileName, String storedPath, Long fileSize,
                                    List<String> linkUrls, Instant submittedAt) {
        Submission submission = new Submission(assignment, problem, user, type, codeText, language, fileName, storedPath, fileSize, submittedAt);
        if (linkUrls != null) {
            for (int i = 0; i < linkUrls.size(); i++) {
                submission.links.add(SubmissionLink.of(submission, linkUrls.get(i), i + 1));
            }
        }
        return submission;
    }

    /** 코멘트 남기기·덮어쓰기 - 운영진 이상(권한은 컨트롤러 어노테이션이 보장) */
    public void comment(String content, User by) {
        this.mentorComment = content;
        this.commentedBy = by;
        this.commentedAt = Instant.now();
    }

    /** 코멘트 지우기 - 세 열을 함께 비운다 */
    public void clearComment() {
        this.mentorComment = null;
        this.commentedBy = null;
        this.commentedAt = null;
    }

    /** HOJ 연습 제출인가 - 마감·지각·코멘트·현황판에서 모두 빠진다 */
    public boolean isPractice() {
        return problem != null;
    }

    /**
     * 채점 기준이 되는 문제 - 과제 제출이면 배정된 문제, 연습 제출이면 푼 문제.
     * 지연 로딩 대상이라 트랜잭션 안에서 부른다.
     */
    public Problem targetProblem() {
        return assignment != null ? assignment.getProblem() : problem;
    }

    public boolean hasComment() {
        return mentorComment != null;
    }

    public boolean hasFile() {
        return storedPath != null;
    }

    /** position 순 URL 목록 - DTO 조립용. LINK 외 형태는 빈 배열 */
    public List<String> getLinkUrls() {
        return links.stream().map(SubmissionLink::getUrl).toList();
    }

    public Long getId() { return id; }
    public Assignment getAssignment() { return assignment; }
    public Problem getProblem() { return problem; }
    public User getUser() { return user; }
    public SubmissionType getType() { return type; }
    public String getCodeText() { return codeText; }
    public String getLanguage() { return language; }
    public String getFileName() { return fileName; }
    public String getStoredPath() { return storedPath; }
    public Long getFileSize() { return fileSize; }
    public List<SubmissionLink> getLinks() { return links; }
    public Instant getSubmittedAt() { return submittedAt; }
    public String getMentorComment() { return mentorComment; }
    public User getCommentedBy() { return commentedBy; }
    public Instant getCommentedAt() { return commentedAt; }
}
