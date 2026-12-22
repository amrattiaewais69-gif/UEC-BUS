package edu.uec.utms.directory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface DepartmentRepository extends JpaRepository<Department, UUID> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Department> findByCodeIgnoreCase(String code);

    @Query("""
            SELECT d FROM Department d
            WHERE (LOWER(d.name) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(d.code) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            """)
    Page<Department> search(@Param("q") String q, Pageable pageable);
}
