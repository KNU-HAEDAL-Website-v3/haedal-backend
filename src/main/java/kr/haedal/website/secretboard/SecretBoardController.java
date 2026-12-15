package kr.haedal.website.secretboard;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kr.haedal.website.auth.LoginUser;
import kr.haedal.website.auth.authorization.LoginOnly;
import kr.haedal.website.common.error.*;
import kr.haedal.website.user.entity.ServiceId;
import kr.haedal.website.user.entity.User;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Instant;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/secretboard")
@LoginOnly
public class SecretBoardController {
    private static final Set<String> CATEGORIES = Set.of("자유", "제안", "질문");
    private final JdbcClient db;

    public SecretBoardController(JdbcClient db) {
        this.db = db;
    }

    public record Draft(@NotBlank @Size(max = 80) String title, @NotBlank @Size(max = 1000) String body,
                        @NotNull String category) {}
    public record Reply(@NotBlank @Size(max = 500) String body) {}
    public record Post(long id, String title, String body, String category, Instant created_at, long comment_count) {}
    public record Comment(long id, String body, Instant created_at) {}
    public record Page(List<Post> results, String next) {}

    private static final String POSTS = """
            select p.id, p.title, p.body, p.category, p.created_at,
                   (select count(*) from secret_comments c where c.post_id=p.id) as comment_count
            from secret_posts p
            """;

    @GetMapping({"", "/"})
    public Page list(@RequestParam(required = false) String category,
                     @RequestParam(required = false) Long cursor,
                     @RequestParam(name = "page_size", defaultValue = "20") int size) {
        if (size < 1 || size > 100 || (cursor != null && cursor < 1)
                || (category != null && !CATEGORIES.contains(category))) {
            throw new InvalidInputException("분류, 커서 또는 페이지 크기를 확인해 주세요.");
        }
        List<Post> posts = db.sql(POSTS + """
                where (:category is null or p.category=:category) and (:cursor is null or p.id<:cursor)
                order by p.id desc limit :limit
                """).param("category", category).param("cursor", cursor).param("limit", size + 1)
                .query(Post.class).list();
        if (posts.size() <= size) return new Page(posts, null);
        var next = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .queryParam("page_size", size).queryParam("cursor", posts.get(size - 1).id());
        if (category != null) next.queryParam("category", category);
        return new Page(posts.subList(0, size), next.build().encode().toUriString());
    }

    @GetMapping("/{id}")
    public Post get(@PathVariable long id) {
        return db.sql(POSTS + "where p.id=?").param(id).query(Post.class).optional()
                .orElseThrow(() -> new NotFoundException("게시글을 찾을 수 없습니다."));
    }

    @PostMapping({"", "/"})
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Post publish(@Valid @RequestBody Draft draft) {
        if (!CATEGORIES.contains(draft.category())) throw new InvalidInputException("잘못된 게시글 분류입니다.");
        var key = new GeneratedKeyHolder();
        db.sql("insert into secret_posts(title,body,category) values (?,?,?)")
                .params(draft.title().strip(), draft.body().strip(), draft.category()).update(key);
        return get(key.getKey().longValue());
    }

    private void requirePost(long id) {
        if (db.sql("select id from secret_posts where id=? for share").param(id).query(Long.class).optional().isEmpty()) {
            throw new NotFoundException("게시글을 찾을 수 없습니다.");
        }
    }

    @GetMapping({"/{id}/comments", "/{id}/comments/"})
    @Transactional
    public List<Comment> comments(@PathVariable long id) {
        requirePost(id);
        return db.sql("select id,body,created_at from secret_comments where post_id=? order by id")
                .param(id).query(Comment.class).list();
    }

    @PostMapping({"/{id}/comments", "/{id}/comments/"})
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Comment reply(@PathVariable long id, @Valid @RequestBody Reply reply) {
        requirePost(id);
        var key = new GeneratedKeyHolder();
        db.sql("insert into secret_comments(post_id,body) values (?,?)").params(id, reply.body().strip()).update(key);
        return db.sql("select id,body,created_at from secret_comments where id=?")
                .param(key.getKey()).query(Comment.class).single();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@LoginUser User user, @PathVariable long id) {
        if (!user.canOperate(ServiceId.SECRETBOARD)) throw new ForbiddenException();
        if (db.sql("delete from secret_posts where id=?").param(id).update() == 0)
            throw new NotFoundException("게시글을 찾을 수 없습니다.");
    }

    @DeleteMapping("/{id}/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@LoginUser User user, @PathVariable long id, @PathVariable long commentId) {
        if (!user.canOperate(ServiceId.SECRETBOARD)) throw new ForbiddenException();
        if (db.sql("delete from secret_comments where post_id=? and id=?").params(id, commentId).update() == 0)
            throw new NotFoundException("댓글을 찾을 수 없습니다.");
    }
}
