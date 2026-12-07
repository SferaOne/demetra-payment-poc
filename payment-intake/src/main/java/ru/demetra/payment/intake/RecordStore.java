package ru.demetra.payment.intake;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.*;

@Repository
public class RecordStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public RecordStore(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public Map<String, Object> insert(UUID id, UUID correlation, String status, JsonNode payload) {
        jdbc.update("INSERT INTO intake.records(id,correlation_id,status,payload) VALUES(?,?,?,?::jsonb)", id, correlation, status, payload.toString());
        return get(id);
    }

    public Map<String, Object> get(UUID id) {
        return jdbc.query("SELECT id,correlation_id,status,payload::text FROM intake.records WHERE id=?", rs -> {
            if (!rs.next())
                throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Record not found");
            try {
                return Map.of("id", rs.getObject(1, UUID.class), "correlationId", rs.getObject(2, UUID.class), "status", rs.getString(3), "payload", mapper.readTree(rs.getString(4)));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }, id);
    }

    public Map<String, Object> update(UUID id, String status, JsonNode payload) {
        int n = jdbc.update("UPDATE intake.records SET status=?,payload=?::jsonb,updated_at=now() WHERE id=?", status, payload.toString(), id);
        if (n == 0)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Record not found");
        return get(id);
    }
}
