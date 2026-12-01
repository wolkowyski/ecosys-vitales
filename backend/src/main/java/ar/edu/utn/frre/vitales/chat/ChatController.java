package ar.edu.utn.frre.vitales.chat;

import java.io.Serializable;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.UserNames;

/**
 * RU7 (RSW 1.7.1–1.7.3): group chats by area. Every user joins the general channel and the
 * channel of their area automatically; unread counts work as the "new message" notice.
 */
@RestController
@RequestMapping("/api/chat")
@PreAuthorize("hasAuthority('chat')")
public class ChatController {

    @Entity(name = "ChatMessage")
    @Table(name = "chat_message")
    public static class ChatMessage {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        private String channel;
        @Column(name = "author_id")
        private Long authorId;
        private String body;
        @Column(name = "sent_at")
        private Instant sentAt;

        protected ChatMessage() {
        }

        public ChatMessage(String channel, Long authorId, String body, Instant sentAt) {
            this.channel = channel;
            this.authorId = authorId;
            this.body = body;
            this.sentAt = sentAt;
        }

        public Long getId() { return id; }
        public String getChannel() { return channel; }
        public Long getAuthorId() { return authorId; }
        public String getBody() { return body; }
        public Instant getSentAt() { return sentAt; }
    }

    public static class ReadId implements Serializable {
        private Long userId;
        private String channel;

        public ReadId() {
        }

        public ReadId(Long userId, String channel) {
            this.userId = userId;
            this.channel = channel;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ReadId r && Objects.equals(userId, r.userId) && Objects.equals(channel, r.channel);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, channel);
        }
    }

    @Entity(name = "ChatRead")
    @Table(name = "chat_read")
    @IdClass(ReadId.class)
    public static class ChatRead {
        @Id
        @Column(name = "user_id")
        private Long userId;
        @Id
        private String channel;
        @Column(name = "last_read_id")
        private long lastReadId;

        protected ChatRead() {
        }

        public ChatRead(Long userId, String channel, long lastReadId) {
            this.userId = userId;
            this.channel = channel;
            this.lastReadId = lastReadId;
        }

        public long getLastReadId() { return lastReadId; }
        public void setLastReadId(long v) { this.lastReadId = v; }
    }

    public interface Messages extends JpaRepository<ChatMessage, Long> {
        List<ChatMessage> findByChannelOrderByIdDesc(String channel, org.springframework.data.domain.Pageable page);

        List<ChatMessage> findByChannelAndIdGreaterThanOrderByIdAsc(String channel, Long afterId);

        long countByChannelAndIdGreaterThanAndAuthorIdNot(String channel, Long afterId, Long authorId);

        @Query("select max(m.id) from ChatMessage m where m.channel = :channel")
        Long lastId(String channel);
    }

    public interface Reads extends JpaRepository<ChatRead, ReadId> {
    }

    public record Channel(String channel, String label, long unread, String lastMessage, Instant lastAt) {}
    public record MessageOut(Long id, String channel, String author, boolean mine, String body, Instant sentAt) {}
    public record MessageIn(@NotBlank @Size(max = 2000) String body) {}

    private static final Map<String, String> LABELS = Map.of("GENERAL", "General", "NURSING", "Enfermería",
            "KITCHEN", "Cocina", "ADMINISTRATION", "Administración y recepción");

    private final Messages messages;
    private final Reads reads;
    private final CurrentUser current;
    private final UserNames names;
    private final Clock clock;

    public ChatController(Messages messages, Reads reads, CurrentUser current, UserNames names, Clock clock) {
        this.messages = messages;
        this.reads = reads;
        this.current = current;
        this.names = names;
        this.clock = clock;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<Channel> channels() {
        AppUser user = current.get();
        return user.getRole().chatChannels().stream().map(ch -> {
            long lastRead = reads.findById(new ReadId(user.getId(), ch)).map(ChatRead::getLastReadId).orElse(0L);
            List<ChatMessage> last = messages.findByChannelOrderByIdDesc(ch, PageRequest.of(0, 1));
            return new Channel(ch, LABELS.get(ch), messages.countByChannelAndIdGreaterThanAndAuthorIdNot(ch, lastRead,
                    user.getId()), last.isEmpty() ? null : last.get(0).getBody(),
                    last.isEmpty() ? null : last.get(0).getSentAt());
        }).toList();
    }

    /** The last 100 messages (or the ones after {@code after}); opening the channel marks it as read. */
    @GetMapping("/{channel}")
    @Transactional
    public List<MessageOut> read(@PathVariable String channel, @RequestParam(required = false) Long after) {
        AppUser user = member(channel);
        List<ChatMessage> found = after == null
                ? messages.findByChannelOrderByIdDesc(channel, PageRequest.of(0, 100)).reversed()
                : messages.findByChannelAndIdGreaterThanOrderByIdAsc(channel, after);
        Long last = messages.lastId(channel);
        if (last != null) {
            ChatRead read = reads.findById(new ReadId(user.getId(), channel))
                    .orElseGet(() -> reads.save(new ChatRead(user.getId(), channel, 0)));
            read.setLastReadId(Math.max(read.getLastReadId(), last));
        }
        Map<Long, String> userNames = names.all();
        return found.stream().map(m -> new MessageOut(m.getId(), m.getChannel(), userNames.get(m.getAuthorId()),
                m.getAuthorId().equals(user.getId()), m.getBody(), m.getSentAt())).toList();
    }

    @PostMapping("/{channel}")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public MessageOut send(@PathVariable String channel, @Valid @RequestBody MessageIn body) {
        AppUser user = member(channel);
        ChatMessage m = messages.save(new ChatMessage(channel, user.getId(), body.body().trim(), clock.instant()));
        return new MessageOut(m.getId(), channel, user.getFullName(), true, m.getBody(), m.getSentAt());
    }

    private AppUser member(String channel) {
        AppUser user = current.get();
        if (!user.getRole().chatChannels().contains(channel)) {
            throw ApiException.forbidden("No participás de ese chat");
        }
        return user;
    }
}
