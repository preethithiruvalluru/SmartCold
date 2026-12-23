package com.smartcold.entity;

import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One question or one answer of the chatbot. */
@Entity
@Table(name = "chat_history")
@Getter
@Setter
public class ChatMessage {

    public enum Sender { USER, ASSISTANT }

    public enum Mode { GENERAL, MONITORING, EMERGENCY }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private String conversationId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Sender sender;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Mode mode;

    @Column(columnDefinition = "text")
    private String message;

    @Column(insertable = false, updatable = false)
    private Instant createdAt;

    private Instant clearedAt;
}
