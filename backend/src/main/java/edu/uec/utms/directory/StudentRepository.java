package edu.uec.utms.directory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StudentRepository extends JpaRepository<Student, UUID> {

    boolean existsByStudentNumberIgnoreCase(String studentNumber);

    boolean existsByEmailIgnoreCase(String email);

    Optional<Student> findByUserId(UUID userId);

    @Query("""
            SELECT s FROM Student s JOIN FETCH s.faculty
            WHERE (LOWER(s.fullName) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(s.studentNumber) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(s.email) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            """)
    Page<Student> search(@Param("q") String q, Pageable pageable);

    @Query("SELECT s FROM Student s JOIN FETCH s.faculty WHERE s.id = :id")
    Optional<Student> findByIdWithFaculty(@Param("id") UUID id);
}
