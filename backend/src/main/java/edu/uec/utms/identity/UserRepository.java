package edu.uec.utms.identity;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("""
            SELECT DISTINCT u FROM User u
            LEFT JOIN FETCH u.roles r
            LEFT JOIN FETCH r.permissions
            WHERE LOWER(u.email) = LOWER(:email)
            """)
    Optional<User> findWithRolesByEmail(@Param("email") String email);

    @Query("""
            SELECT u FROM User u
            WHERE (LOWER(u.email) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%'))
                OR LOWER(u.displayName) LIKE LOWER(CONCAT('%', COALESCE(:q, ''), '%')))
            """)
    Page<User> search(@Param("q") String q, Pageable pageable);

    @Query("""
            SELECT DISTINCT u FROM User u
            LEFT JOIN FETCH u.roles r
            LEFT JOIN FETCH r.permissions
            WHERE u.id = :id
            """)
    Optional<User> findWithRolesById(@Param("id") UUID id);

    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email)")
    Optional<User> findByEmail(@Param("email") String email);

    boolean existsByEmailIgnoreCase(String email);

    @Query("SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.roles ORDER BY u.createdAt DESC")
    List<User> findAllWithRoles();
}
