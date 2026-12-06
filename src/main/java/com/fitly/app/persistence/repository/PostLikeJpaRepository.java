package com.fitly.app.persistence.repository;

import com.fitly.app.persistence.entity.PostLikeEntity;
import com.fitly.app.persistence.entity.PostLikeId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data writes the SQL for these methods from their names. Likes are shown as "kudos". */
public interface PostLikeJpaRepository extends JpaRepository<PostLikeEntity, PostLikeId> {

    /** How many likes the post has. */
    long countByPostId(Long postId);

    /** How many kudos this user has given. Uses index ix_post_likes_user. */
    long countByUserId(Long userId);

    /** Who gave kudos to the post, newest first. */
    List<PostLikeEntity> findByPostIdOrderByCreatedAtDesc(Long postId);
}
