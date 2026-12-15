package kr.haedal.website.ondal.cohort.repository;

import kr.haedal.website.ondal.cohort.entity.Cohort;
import kr.haedal.website.ondal.cohort.entity.CohortStatus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CohortRepository extends JpaRepository<Cohort, Long> {

    List<Cohort> findAllByStatusOrderByCreatedAtDesc(CohortStatus status);
}
