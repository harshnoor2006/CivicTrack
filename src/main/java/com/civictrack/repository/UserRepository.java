package com.civictrack.repository;

import com.civictrack.domain.AppUser;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** Enabled users holding the given role (e.g. all active OFFICER accounts). */
    List<AppUser> findByRoleAndEnabledTrue(String role);

    /**
     * Filtered user list with optional role and free-text search on name/email.
     * Pass empty string ("") for role or query to skip that filter.
     */
    @Query("SELECT u FROM AppUser u " +
           "WHERE (:role = '' OR UPPER(u.role) = UPPER(:role)) " +
           "AND (:q = '' OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "              OR LOWER(u.email)    LIKE LOWER(CONCAT('%', :q, '%'))) " +
           "ORDER BY u.role ASC, u.fullName ASC")
    List<AppUser> searchUsers(@Param("role") String role, @Param("q") String q);

    /** Paged variant of {@link #searchUsers(String, String)} for lazy Grid loading. */
    @Query("SELECT u FROM AppUser u " +
           "WHERE (:role = '' OR UPPER(u.role) = UPPER(:role)) " +
           "AND (:q = '' OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "              OR LOWER(u.email)    LIKE LOWER(CONCAT('%', :q, '%'))) " +
           "ORDER BY u.role ASC, u.fullName ASC")
    List<AppUser> searchUsers(@Param("role") String role, @Param("q") String q, Pageable pageable);

    /** Count matching rows for {@link #searchUsers(String, String, Pageable)}. */
    @Query("SELECT COUNT(u) FROM AppUser u " +
           "WHERE (:role = '' OR UPPER(u.role) = UPPER(:role)) " +
           "AND (:q = '' OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "              OR LOWER(u.email)    LIKE LOWER(CONCAT('%', :q, '%')))")
    long countSearchUsers(@Param("role") String role, @Param("q") String q);
}
