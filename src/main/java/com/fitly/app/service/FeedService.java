package com.fitly.app.service;

import com.fitly.app.persistence.entity.CommentEntity;
import com.fitly.app.persistence.entity.PostEntity;
import com.fitly.app.persistence.entity.PostLikeId;
import com.fitly.app.persistence.entity.UserEntity;
import com.fitly.app.persistence.entity.WorkoutEntity;
import com.fitly.app.persistence.repository.CommentJpaRepository;
import com.fitly.app.persistence.repository.PostJpaRepository;
import com.fitly.app.persistence.repository.PostLikeJpaRepository;
import com.fitly.app.persistence.repository.UserJpaRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The activity feed: your posts and your friends' posts, with kudos and comments. */
@Service
public class FeedService {

    private static final int FEED_SIZE = 50;
    private static final int MAX_POST = 1000;
    private static final int MAX_COMMENT = 500;
    private static final int PREVIEW = 60;

    /** The workout a post is about, if any. */
    public record WorkoutInfo(String type, int durationMinutes, int calories, LocalDate date, String notes) {
    }

    /** One comment under a post. canDelete: you wrote it, or it is on your post. */
    public record CommentView(Long id, String authorEmail, String authorName, String content,
                              LocalDateTime createdAt, boolean mine, boolean canDelete) {
    }

    /** One post as the feed shows it. likeCount and likedByMe are the kudos. */
    public record FeedItem(Long id, String authorEmail, String authorName, String content,
                           LocalDateTime createdAt, int likeCount, boolean likedByMe, boolean mine,
                           WorkoutInfo workout, List<String> kudosBy, List<CommentView> comments) {
    }

    /** Whose posts to show. */
    public enum Scope { ALL, FRIENDS, ME }

    private final UserJpaRepository users;
    private final FriendService friends;
    private final PostJpaRepository posts;
    private final PostLikeJpaRepository likes;
    private final PostLikeService likeService;
    private final CommentJpaRepository comments;
    private final NotificationService notifications;

    public FeedService(UserJpaRepository users, FriendService friends, PostJpaRepository posts,
                       PostLikeJpaRepository likes, PostLikeService likeService, CommentJpaRepository comments,
                       NotificationService notifications) {
        this.users = users;
        this.friends = friends;
        this.posts = posts;
        this.likes = likes;
        this.likeService = likeService;
        this.comments = comments;
        this.notifications = notifications;
    }

    /** The newest posts from this user and their friends. */
    @Transactional(readOnly = true)
    public List<FeedItem> feed(String email) {
        return feed(email, Scope.ALL);
    }

    /** The newest posts from the chosen people. */
    @Transactional(readOnly = true)
    public List<FeedItem> feed(String email, Scope scope) {
        UserEntity me = user(email);
        Set<Long> authors = visibleAuthorIds(email, me);
        if (scope == Scope.FRIENDS) {
            authors.remove(me.getId());
        } else if (scope == Scope.ME) {
            authors = Set.of(me.getId());
        }
        if (authors.isEmpty()) {
            return List.of();
        }
        return posts.findByUserIdInOrderByCreatedAtDescIdDesc(authors, PageRequest.of(0, FEED_SIZE))
                .stream()
                .map(post -> item(post, me))
                .toList();
    }

    /** Writes a status update that is not about a workout. */
    @Transactional
    public FeedItem createPost(String email, String content) {
        UserEntity me = user(email);
        PostEntity post = posts.save(new PostEntity(me, clean(content, MAX_POST, "Post")));
        return item(post, me);
    }

    /** Deletes one of your own posts. A workout stays when the post about it is deleted. */
    @Transactional
    public void deletePost(String email, Long postId) {
        PostEntity post = posts.findById(postId)
                .filter(p -> p.getUser().getEmail().equals(email))
                .orElseThrow(() -> new NotFoundException("Post not found"));
        posts.delete(post);
    }

    /** Gives kudos. @return true if the kudos was added, false if it was already there */
    @Transactional
    public boolean like(String email, Long postId) {
        UserEntity me = user(email);
        PostEntity post = requireVisible(email, me, postId);
        UserEntity author = post.getUser();
        if (author.getId().equals(me.getId())) {
            throw new IllegalArgumentException("You cannot give kudos to your own post");
        }
        String authorEmail = author.getEmail();
        String preview = preview(post.getContent());
        String myName = FriendService.name(me);
        boolean added = likeService.like(postId, me.getId());
        if (added) {
            notifications.notify(authorEmail, myName + " gave you kudos: " + preview, "feed");
        }
        return added;
    }

    /** Takes kudos back. @return true if a kudos was removed, false if there was none */
    @Transactional
    public boolean unlike(String email, Long postId) {
        UserEntity me = user(email);
        requireVisible(email, me, postId);
        return likeService.unlike(postId, me.getId());
    }

    /** Adds a comment to a post you can see, and tells the post's author. */
    @Transactional
    public CommentView addComment(String email, Long postId, String text) {
        UserEntity me = user(email);
        PostEntity post = requireVisible(email, me, postId);
        CommentEntity comment = comments.save(post.addComment(me, clean(text, MAX_COMMENT, "Comment")));
        UserEntity author = post.getUser();
        if (!author.getId().equals(me.getId())) {
            notifications.notify(author, FriendService.name(me) + " commented: " + preview(comment.getContent()),
                    "feed");
        }
        return comment(comment, me, post);
    }

    /** Deletes a comment you wrote, or any comment on your own post. */
    @Transactional
    public void deleteComment(String email, Long commentId) {
        CommentEntity comment = comments.findById(commentId)
                .filter(c -> c.getUser().getEmail().equals(email)
                        || c.getPost().getUser().getEmail().equals(email))
                .orElseThrow(() -> new NotFoundException("Comment not found"));
        comment.getPost().removeComment(comment);
    }

    private PostEntity requireVisible(String email, UserEntity me, Long postId) {
        PostEntity post = posts.findById(postId)
                .orElseThrow(() -> new NotFoundException("Post not found"));
        if (!visibleAuthorIds(email, me).contains(post.getUser().getId())) {
            throw new NotFoundException("Post not found");
        }
        return post;
    }

    private Set<Long> visibleAuthorIds(String email, UserEntity me) {
        Set<Long> ids = new HashSet<>();
        ids.add(me.getId());
        friends.friends(email).forEach(friend -> ids.add(friend.userId()));
        return ids;
    }

    private FeedItem item(PostEntity post, UserEntity me) {
        UserEntity author = post.getUser();
        boolean liked = likes.existsById(new PostLikeId(post.getId(), me.getId()));
        List<String> kudosBy = likes.findByPostIdOrderByCreatedAtDesc(post.getId()).stream()
                .map(like -> FriendService.name(like.getUser()))
                .toList();
        List<CommentView> commentViews = post.getComments().stream().map(c -> comment(c, me, post)).toList();
        return new FeedItem(post.getId(), author.getEmail(), author.getDisplayName(), post.getContent(),
                post.getCreatedAt(), post.getLikeCount(), liked, author.getId().equals(me.getId()),
                workout(post.getWorkout()), kudosBy, commentViews);
    }

    private static WorkoutInfo workout(WorkoutEntity w) {
        if (w == null) {
            return null;
        }
        return new WorkoutInfo(w.getWorkoutType().getName(), w.getDurationMinutes(), w.getCalories(),
                w.getWorkoutDate(), w.getNotes());
    }

    private static CommentView comment(CommentEntity c, UserEntity me, PostEntity post) {
        UserEntity author = c.getUser();
        boolean mine = author.getId().equals(me.getId());
        boolean onMyPost = post.getUser().getId().equals(me.getId());
        return new CommentView(c.getId(), author.getEmail(), author.getDisplayName(), c.getContent(),
                c.getCreatedAt(), mine, mine || onMyPost);
    }

    private static String clean(String text, int max, String what) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(what + " cannot be empty");
        }
        String stripped = text.strip();
        if (stripped.length() > max) {
            throw new IllegalArgumentException(what + " must be at most " + max + " characters");
        }
        return stripped;
    }

    private static String preview(String text) {
        return text.length() > PREVIEW ? text.substring(0, PREVIEW) + "…" : text;
    }

    private UserEntity user(String email) {
        return users.findByEmail(email).orElseThrow(() -> new NotFoundException("Unknown user"));
    }
}
