package ar.edu.utn.frre.vitales.chat;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.data.domain.Limit;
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

import ar.edu.utn.frre.vitales.chat.ChatEntities.ChatMessage;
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

    public record Channel(String channel, String label, long unread, String lastMessage, Instant lastAt) {}
    public record MessageOut(Long id, String channel, String author, boolean mine, String body, Instant sentAt) {}
    public record MessageIn(@NotBlank @Size(max = 2000) String body) {}

    private static final Map<String, String> LABELS = Map.of("GENERAL", "General", "NURSING", "Enfermería",
            "KITCHEN", "Cocina", "ADMINISTRATION", "Administración y recepción");

    private final ChatRepositories.Messages messages;
    private final ChatRepositories.Reads reads;
    private final CurrentUser current;
    private final UserNames names;
    private final Clock clock;

    public ChatController(ChatRepositories.Messages messages, ChatRepositories.Reads reads, CurrentUser current,
                          UserNames names, Clock clock) {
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
        return messages.summary(user.getId(), String.join(",", user.getRole().chatChannels())).stream()
                .map(c -> new Channel(c.getChannel(), LABELS.get(c.getChannel()), c.getUnread(), c.getLastMessage(),
                        c.getLastAt())).toList();
    }

    /** The last 100 messages (or the ones after {@code after}); opening the channel marks it as read. */
    @GetMapping("/{channel}")
    @Transactional
    public List<MessageOut> read(@PathVariable String channel, @RequestParam(required = false) Long after) {
        AppUser user = member(channel);
        List<ChatMessage> found = after == null
                ? messages.findByChannelOrderByIdDesc(channel, Limit.of(100)).reversed()
                : messages.findByChannelAndIdGreaterThanOrderByIdAsc(channel, after);
        if (!found.isEmpty()) {
            reads.markRead(user.getId(), channel, found.getLast().getId());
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
