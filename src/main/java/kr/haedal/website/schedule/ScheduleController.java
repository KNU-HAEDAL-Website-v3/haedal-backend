package kr.haedal.website.schedule;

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

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/schedules")
@LoginOnly
public class ScheduleController {
    private static final String TIME = "([01][0-9]|2[0-3]):[0-5][0-9]";
    private final JdbcClient db;

    public ScheduleController(JdbcClient db) {
        this.db = db;
    }

    public record Draft(@NotBlank @Size(max = 120) String title,
                        @NotNull @Pattern(regexp = "track|camp|club|school|social") String category,
                        @NotNull LocalDate date, LocalDate through,
                        @Pattern(regexp = TIME) String start, @Pattern(regexp = TIME) String end,
                        @Size(max = 5000) String description) {
        void validate() {
            if (date.getYear() < 1000 || date.getYear() > 9999 ||
                    through != null && (through.isBefore(date) || through.getYear() > 9999)) {
                throw new InvalidInputException("시작일과 종료일을 확인해 주세요.");
            }
            if (end != null && (start == null || ((through == null || through.equals(date)) && end.compareTo(start) <= 0))) {
                throw new InvalidInputException("시작 시간과 종료 시간을 확인해 주세요.");
            }
        }
    }

    public record Event(String id, String title, String category, LocalDate date, LocalDate through,
                        String start, String end, String description, String author, boolean editable) {}

    private static final String EVENTS = """
            select s.*, u.name as author from schedules s join users u on u.id=s.author_id
            """;

    private boolean editable(User user, long owner) {
        return user.getId() == owner || user.canOperate(ServiceId.SCHEDULE);
    }

    private JdbcClient.MappedQuerySpec<Event> events(User user, JdbcClient.StatementSpec query) {
        return query.query((rs, row) -> new Event(rs.getString("id"), rs.getString("title"),
                rs.getString("category"), rs.getObject("start_date", LocalDate.class),
                rs.getObject("end_date", LocalDate.class), rs.getString("start_time"), rs.getString("end_time"),
                rs.getString("description"), rs.getString("author"), editable(user, rs.getLong("author_id"))));
    }

    @GetMapping({"", "/"})
    public List<Event> list(@LoginUser User user, @RequestParam(required = false) LocalDate from,
                            @RequestParam(required = false) LocalDate to) {
        if (from != null && to != null && to.isBefore(from)) throw new InvalidInputException("조회 기간을 확인해 주세요.");
        return events(user, db.sql(EVENTS + """
                where (:fromDate is null or coalesce(s.end_date,s.start_date)>=:fromDate)
                  and (:toDate is null or s.start_date<=:toDate)
                order by s.start_date,s.start_time,s.id
                """).param("fromDate", from).param("toDate", to)).list();
    }

    @GetMapping("/{id}")
    public Event get(@LoginUser User user, @PathVariable long id) {
        return events(user, db.sql(EVENTS + "where s.id=?").param(id)).optional()
                .orElseThrow(() -> new NotFoundException("일정을 찾을 수 없습니다."));
    }

    @PostMapping({"", "/"})
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Event create(@LoginUser User user, @Valid @RequestBody Draft draft) {
        draft.validate();
        var key = new GeneratedKeyHolder();
        db.sql("""
                insert into schedules(title,category,start_date,end_date,start_time,end_time,description,author_id)
                values (?,?,?,?,?,?,?,?)
                """).params(draft.title().strip(), draft.category(), draft.date(), draft.through(),
                        draft.start(), draft.end(), draft.description(), user.getId()).update(key);
        return get(user, key.getKey().longValue());
    }

    private void requireEditor(User user, long id) {
        long owner = db.sql("select author_id from schedules where id=? for update").param(id)
                .query(Long.class).optional().orElseThrow(() -> new NotFoundException("일정을 찾을 수 없습니다."));
        if (!editable(user, owner)) throw new ForbiddenException();
    }

    @PutMapping("/{id}")
    @Transactional
    public Event update(@LoginUser User user, @PathVariable long id, @Valid @RequestBody Draft draft) {
        draft.validate();
        requireEditor(user, id);
        db.sql("""
                update schedules set title=?,category=?,start_date=?,end_date=?,
                start_time=?,end_time=?,description=? where id=?
                """).params(draft.title().strip(), draft.category(), draft.date(), draft.through(),
                        draft.start(), draft.end(), draft.description(), id).update();
        return get(user, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@LoginUser User user, @PathVariable long id) {
        requireEditor(user, id);
        db.sql("delete from schedules where id=?").param(id).update();
    }
}
