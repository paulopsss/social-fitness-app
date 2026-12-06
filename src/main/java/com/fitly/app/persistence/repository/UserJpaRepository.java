package com.fitly.app.persistence.repository;

import com.fitly.app.persistence.entity.UserEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data writes the SQL for these methods from their names. */
public interface UserJpaRepository extends JpaRepository<UserEntity, Long> {

    /** The user with this email, or empty when there is none. */
    Optional<UserEntity> findByEmail(String email);

    /** True when a user with this email exists. */
    boolean existsByEmail(String email);

    /** People other than me whose email or display name contains the text, case ignored. */
    @Query("select u from UserEntity u where u.id <> :me and (lower(u.email) like concat('%', :q, '%') "
            + "or lower(u.displayName) like concat('%', :q, '%')) order by u.displayName, u.email")
    List<UserEntity> search(@Param("me") Long me, @Param("q") String lowerCaseText, Pageable page);
}
