package com.fitly.app.persistence.repository;

import com.fitly.app.persistence.entity.FriendshipEntity;
import com.fitly.app.persistence.entity.FriendshipStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data writes the SQL for these methods from their names. */
public interface FriendshipJpaRepository extends JpaRepository<FriendshipEntity, Long> {

    /** Friendships with this status where the user is on either side. */
    @Query("select f from FriendshipEntity f where f.status = :status "
            + "and (f.requester.id = :userId or f.addressee.id = :userId)")
    List<FriendshipEntity> findForUser(@Param("userId") Long userId, @Param("status") FriendshipStatus status);

    /** Every friendship row the user is part of, whatever its status. */
    @Query("select f from FriendshipEntity f where f.requester.id = :userId or f.addressee.id = :userId")
    List<FriendshipEntity> findAllForUser(@Param("userId") Long userId);

    /** Friend requests waiting for this user to answer. Uses index ix_friendships_addressee. */
    List<FriendshipEntity> findByAddresseeIdAndStatus(Long addresseeId, FriendshipStatus status);

    /** Requests this user sent that have this status. */
    List<FriendshipEntity> findByRequesterIdAndStatus(Long requesterId, FriendshipStatus status);

    /** The rows between two people, in either direction (normally zero or one). */
    @Query("select f from FriendshipEntity f where (f.requester.id = :a and f.addressee.id = :b) "
            + "or (f.requester.id = :b and f.addressee.id = :a)")
    List<FriendshipEntity> findBetween(@Param("a") Long a, @Param("b") Long b);

    /** True if a request exists in either direction, so A->B and B->A are never both stored. */
    boolean existsByRequesterIdAndAddresseeIdOrRequesterIdAndAddresseeId(Long a, Long b, Long b2, Long a2);
}
