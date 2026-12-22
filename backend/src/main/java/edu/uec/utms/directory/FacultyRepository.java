package edu.uec.utms.directory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface FacultyRepository extends JpaRepository<Faculty, UUID> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<Faculty> findByCodeIgnoreCase(String code);

    @Query("""
            SELECT f FROM Faculty f
            WHERE (LOWER(f.name) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(f.code) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            """)
    Page<Faculty> search(@Param("q") String q, Pageable pageable);
}
