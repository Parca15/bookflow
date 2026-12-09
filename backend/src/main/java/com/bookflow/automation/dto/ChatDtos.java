package com.bookflow.automation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Mensajes del bot de WhatsApp por menús. */
public final class ChatDtos {

    private ChatDtos() {
    }

    /**
     * Mensaje entrante. {@code selectionId} es el id del botón o fila de lista que tocó
     * el cliente; si escribió texto, va en {@code text}.
     */
    public record ChatRequest(
        @NotBlank @Size(max = 30) String phone,
        @Size(max = 200) String name,
        @Size(max = 4096) String text,
        @Size(max = 200) String selectionId
    ) {
    }

    public record ChatReply(List<OutgoingMessage> messages) {
    }

    /**
     * Mensaje de salida. type = text | buttons (máx. 3) | list (máx. 10 filas).
     * n8n lo convierte al formato de la Cloud API de WhatsApp.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record OutgoingMessage(
        String type,
        String text,
        String buttonText,
        List<Option> options
    ) {
        public static OutgoingMessage text(String text) {
            return new OutgoingMessage("text", text, null, null);
        }

        public static OutgoingMessage buttons(String text, List<Option> options) {
            return new OutgoingMessage("buttons", text, null, options);
        }

        public static OutgoingMessage list(String text, String buttonText, List<Option> options) {
            return new OutgoingMessage("list", text, buttonText, options);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Option(String id, String title, String description) {
        public Option(String id, String title) {
            this(id, title, null);
        }
    }
}
