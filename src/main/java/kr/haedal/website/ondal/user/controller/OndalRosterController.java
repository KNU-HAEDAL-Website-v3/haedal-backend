package kr.haedal.website.ondal.user.controller;

import kr.haedal.website.ondal.authorization.OperatorAnywhere;
import kr.haedal.website.ondal.enrollment.entity.Enrollment;
import kr.haedal.website.ondal.enrollment.repository.EnrollmentRepository;
import kr.haedal.website.ondal.user.dto.UserDirectoryEntry;
import kr.haedal.website.user.repository.UserRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@RestController
public class OndalRosterController {
    private final UserRepository users;
    private final EnrollmentRepository enrollments;

    public OndalRosterController(UserRepository users, EnrollmentRepository enrollments) {
        this.users = users;
        this.enrollments = enrollments;
    }

    @OperatorAnywhere
    @GetMapping("/api/ondal/users")
    @Transactional(readOnly = true)
    public List<UserDirectoryEntry> roster() {
        var byUser = enrollments.findAllWithCohort().stream()
                .collect(Collectors.groupingBy(e -> e.getUser().getId()));
        return users.findAll().stream().filter(user -> !user.isPending())
                .map(user -> UserDirectoryEntry.of(user, byUser.getOrDefault(user.getId(), List.of())))
                .toList();
    }
}
