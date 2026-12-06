package com.fitly.app.service;

import com.fitly.app.persistence.entity.FriendshipEntity;
import com.fitly.app.persistence.entity.FriendshipStatus;
import com.fitly.app.persistence.entity.UserEntity;
import com.fitly.app.persistence.repository.FriendshipJpaRepository;
import com.fitly.app.persistence.repository.UserJpaRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Friend requests and friendships (Use Case 3: Add Friend). */
@Service
public class FriendService {

    private static final int MIN_SEARCH = 2;
    private static final int SEARCH_RESULTS = 10;

    /** A person in someone's friend list. */
    public record FriendView(Long userId, String email, String displayName) {
    }

    /** A friend request waiting for an answer. */
    public record RequestView(Long id, String fromEmail, String fromName) {
    }

    /** A request this user sent that the other person has not answered yet. */
    public record SentView(Long id, String toEmail, String toName) {
    }

    /** How a search result relates to me: NONE, FRIEND, SENT (I asked) or RECEIVED (they asked). */
    public record PersonView(Long userId, String email, String displayName, String relation, Long requestId) {
    }

    /** What sending a request did: SENT, or ACCEPTED when the other person had already asked me. */
    public enum SendResult { SENT, ACCEPTED }

    private final UserJpaRepository users;
    private final FriendshipJpaRepository friendships;
    private final NotificationService notifications;

    public FriendService(UserJpaRepository users, FriendshipJpaRepository friendships,
                         NotificationService notifications) {
        this.users = users;
        this.friendships = friendships;
        this.notifications = notifications;
    }

    /**
     * Sends a request. Fails if the person does not exist, is yourself, or you are already
     * friends or already asked. If they had already asked you, their request is accepted.
     * A request that was declined earlier can be sent again.
     */
    @Transactional
    public SendResult sendRequest(String fromEmail, String toEmail) {
        UserEntity from = user(fromEmail);
        String target = AuthService.normalizeEmail(toEmail);
        if (from.getEmail().equals(target)) {
            throw new IllegalArgumentException("You cannot add yourself");
        }
        UserEntity to = users.findByEmail(target)
                .orElseThrow(() -> new NotFoundException("No user with that email"));
        for (FriendshipEntity existing : friendships.findBetween(from.getId(), to.getId())) {
            Optional<SendResult> handled = handleExisting(existing, from);
            if (handled.isPresent()) {
                return handled.get();
            }
        }
        friendships.save(new FriendshipEntity(from, to));
        notifications.notify(to, name(from) + " sent you a friend request", "friends");
        return SendResult.SENT;
    }

    private Optional<SendResult> handleExisting(FriendshipEntity existing, UserEntity from) {
        if (existing.getStatus() == FriendshipStatus.ACCEPTED) {
            throw new IllegalArgumentException("You are already friends");
        }
        if (existing.getStatus() == FriendshipStatus.DECLINED) {
            friendships.delete(existing);
            friendships.flush();
            return Optional.empty();
        }
        if (existing.getRequester().getId().equals(from.getId())) {
            throw new IllegalArgumentException("A request or friendship already exists");
        }
        existing.respond(true);
        notifications.notify(existing.getRequester(), name(from) + " accepted your friend request", "friends");
        return Optional.of(SendResult.ACCEPTED);
    }

    /** Requests other people sent to this user that nobody has answered yet. */
    @Transactional(readOnly = true)
    public List<RequestView> pendingRequests(String email) {
        return friendships.findByAddresseeIdAndStatus(user(email).getId(), FriendshipStatus.PENDING)
                .stream()
                .map(f -> new RequestView(f.getId(), f.getRequester().getEmail(),
                        f.getRequester().getDisplayName()))
                .toList();
    }

    /** Requests this user sent that are still waiting. */
    @Transactional(readOnly = true)
    public List<SentView> sentRequests(String email) {
        return friendships.findByRequesterIdAndStatus(user(email).getId(), FriendshipStatus.PENDING)
                .stream()
                .map(f -> new SentView(f.getId(), f.getAddressee().getEmail(), f.getAddressee().getDisplayName()))
                .toList();
    }

    /** Accepts or declines a request. Only the person it was sent to can answer, once. */
    @Transactional
    public void respond(String email, Long friendshipId, boolean accept) {
        FriendshipEntity friendship = friendships.findById(friendshipId)
                .filter(f -> f.getAddressee().getEmail().equals(email))
                .filter(f -> f.getStatus() == FriendshipStatus.PENDING)
                .orElseThrow(() -> new NotFoundException("Request not found"));
        friendship.respond(accept);
        if (accept) {
            notifications.notify(friendship.getRequester(),
                    name(friendship.getAddressee()) + " accepted your friend request", "friends");
        }
    }

    /** Takes back a request this user sent that has not been answered. */
    @Transactional
    public void cancelRequest(String email, Long friendshipId) {
        FriendshipEntity friendship = friendships.findById(friendshipId)
                .filter(f -> f.getRequester().getEmail().equals(email))
                .filter(f -> f.getStatus() == FriendshipStatus.PENDING)
                .orElseThrow(() -> new NotFoundException("Request not found"));
        friendships.delete(friendship);
    }

    /** Ends a friendship. Either friend can do it. */
    @Transactional
    public void removeFriend(String email, Long friendUserId) {
        UserEntity me = user(email);
        FriendshipEntity friendship = friendships.findBetween(me.getId(), friendUserId).stream()
                .filter(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Friend not found"));
        friendships.delete(friendship);
    }

    /** The people this user is friends with. */
    @Transactional(readOnly = true)
    public List<FriendView> friends(String email) {
        Long me = user(email).getId();
        return friendships.findForUser(me, FriendshipStatus.ACCEPTED).stream()
                .map(f -> f.getRequester().getId().equals(me) ? f.getAddressee() : f.getRequester())
                .map(u -> new FriendView(u.getId(), u.getEmail(), u.getDisplayName()))
                .toList();
    }

    /** Finds people by part of their name or email, and says how each one relates to me. */
    @Transactional(readOnly = true)
    public List<PersonView> search(String email, String text) {
        String query = text == null ? "" : text.strip().toLowerCase(Locale.ROOT).replaceAll("[%_]", "");
        if (query.length() < MIN_SEARCH) {
            throw new IllegalArgumentException("Type at least " + MIN_SEARCH + " characters to search");
        }
        UserEntity me = user(email);
        Map<Long, FriendshipEntity> byOther = new HashMap<>();
        for (FriendshipEntity f : friendships.findAllForUser(me.getId())) {
            if (f.getStatus() != FriendshipStatus.DECLINED) {
                byOther.put(other(f, me).getId(), f);
            }
        }
        return users.search(me.getId(), query, PageRequest.of(0, SEARCH_RESULTS)).stream()
                .map(u -> person(u, byOther.get(u.getId()), me))
                .toList();
    }

    private static PersonView person(UserEntity user, FriendshipEntity link, UserEntity me) {
        if (link == null) {
            return new PersonView(user.getId(), user.getEmail(), user.getDisplayName(), "NONE", null);
        }
        String relation;
        if (link.getStatus() == FriendshipStatus.ACCEPTED) {
            relation = "FRIEND";
        } else {
            relation = link.getRequester().getId().equals(me.getId()) ? "SENT" : "RECEIVED";
        }
        return new PersonView(user.getId(), user.getEmail(), user.getDisplayName(), relation, link.getId());
    }

    private static UserEntity other(FriendshipEntity f, UserEntity me) {
        return f.getRequester().getId().equals(me.getId()) ? f.getAddressee() : f.getRequester();
    }

    /** The name to show for a user: the display name, or the email when there is none. */
    static String name(UserEntity user) {
        return user.getDisplayName() == null ? user.getEmail() : user.getDisplayName();
    }

    private UserEntity user(String email) {
        return users.findByEmail(email).orElseThrow(() -> new NotFoundException("Unknown user"));
    }
}
