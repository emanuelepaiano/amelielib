package com.emanuelepaiano.amelielib.model;

import com.emanuelepaiano.amelielib.agent.ChatMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.ArrayList;
import java.util.List;

/**
 * AG6 (TAG6.1): converte la lista dei messaggi della conversazione
 * ({@link ChatMessage}) in una colonna JSON TEXT — multi-DB compatibile
 * (H2/SQLite/PostgreSQL/MySQL).
 */
@Converter
public class ChatMessageListConverter implements AttributeConverter<List<ChatMessage>, String> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<ChatMessage>> LIST_TYPE = new TypeReference<>() {
    };

    @Override
    public String convertToDatabaseColumn(List<ChatMessage> attribute) {
        if (attribute == null) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(attribute);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Impossibile serializzare i messaggi della conversazione", e);
        }
    }

    @Override
    public List<ChatMessage> convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return new ArrayList<>(MAPPER.readValue(dbData, LIST_TYPE));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Messaggi della conversazione non validi", e);
        }
    }
}
