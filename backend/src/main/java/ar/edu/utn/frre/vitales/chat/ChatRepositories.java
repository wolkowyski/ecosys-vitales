package ar.edu.utn.frre.vitales.chat;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.chat.ChatEntities.ChatMessage;
import ar.edu.utn.frre.vitales.chat.ChatEntities.ChatRead;
import ar.edu.utn.frre.vitales.chat.ChatEntities.ReadId;

public final class ChatRepositories {

    private ChatRepositories() {
    }

    public interface Messages extends JpaRepository<ChatMessage, Long> {
        /** A channel as one person sees it: the last message and how many of other people they have not read. */
        interface Summary {
            String getChannel();

            long getUnread();

            String getLastMessage();

            Instant getLastAt();
        }

        List<ChatMessage> findByChannelOrderByIdDesc(String channel, Limit limit);

        List<ChatMessage> findByChannelAndIdGreaterThanOrderByIdAsc(String channel, Long afterId);

        /** One index lookup per channel: this runs every half a minute for everybody who has the app open. */
        @Query(value = """
                select c.channel as "channel", u.total as "unread", l.body as "lastMessage", l.sent_at as "lastAt"
                from unnest(string_to_array(:channels, ',')) with ordinality as c (channel, position)
                left join chat_read r on r.channel = c.channel and r.user_id = :userId
                cross join lateral (select count(*) as total from chat_message m where m.channel = c.channel
                    and m.id > coalesce(r.last_read_id, 0) and m.author_id <> :userId) u
                left join lateral (select m.body, m.sent_at from chat_message m where m.channel = c.channel
                    order by m.id desc limit 1) l on true
                order by c.position""", nativeQuery = true)
        List<Summary> summary(Long userId, String channels);
    }

    public interface Reads extends JpaRepository<ChatRead, ReadId> {
        @Modifying
        @Query(value = """
                insert into chat_read (user_id, channel, last_read_id) values (:userId, :channel, :messageId)
                on conflict (user_id, channel) do update
                set last_read_id = greatest(chat_read.last_read_id, excluded.last_read_id)""", nativeQuery = true)
        void markRead(Long userId, String channel, Long messageId);
    }
}
