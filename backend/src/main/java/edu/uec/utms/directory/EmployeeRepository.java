package edu.uec.utms.directory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {

    boolean existsByEmployeeNumberIgnoreCase(String employeeNumber);

    boolean existsByEmailIgnoreCase(String email);

    Optional<Employee> findByUserId(UUID userId);

    @Query("""
            SELECT e FROM Employee e JOIN FETCH e.department
            WHERE (LOWER(e.fullName) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(e.employeeNumber) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(e.email) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            """)
    Page<Employee> search(@Param("q") String q, Pageable pageable);

    @Query("SELECT e FROM Employee e JOIN FETCH e.department WHERE e.id = :id")
    Optional<Employee> findByIdWithDepartment(@Param("id") UUID id);

    @Query("SELECT e FROM Employee e JOIN FETCH e.department WHERE e.active = TRUE AND e.transportEligible = TRUE AND LOWER(e.fullName) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))")
    java.util.List<Employee> searchEligible(@Param("q") String q);
}
