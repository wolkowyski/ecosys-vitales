package ar.edu.utn.frre.vitales.chat;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Messages of the group chats and up to which one each person read. */
public final class ChatEntities {

    private ChatEntities() {
    }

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

    /** Written by {@link ChatRepositories.Reads#markRead}. */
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
    }

    public static class ReadId implements Serializable {
        private Long userId;
        private String channel;

        @Override
        public boolean equals(Object o) {
            return o instanceof ReadId r && Objects.equals(userId, r.userId) && Objects.equals(channel, r.channel);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, channel);
        }
    }
}
