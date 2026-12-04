package ca.banklite.service;

import ca.banklite.domain.IdempotencyRecord;
import ca.banklite.exception.BadRequestException;
import ca.banklite.exception.IdempotencyConflictException;
import ca.banklite.repository.IdempotencyRecordRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Makes money-moving POSTs safe to retry. The client sends an "Idempotency-Key" header (a UUID
 * generated once per form submission). If the same key arrives again - double-click, flaky Wi-Fi
 * retry - we return the ORIGINAL result instead of moving the money twice.
 */
@Service
public class IdempotencyService {

    private static final Pattern KEY_FORMAT = Pattern.compile("[A-Za-z0-9_-]{8,100}");

    private final IdempotencyRecordRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public IdempotencyService(IdempotencyRecordRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public record Result<T>(T body, boolean replayed) {}

    /**
     * Runs {@code action} at most once per (user, key). The action itself must call
     * {@link #remember} inside its own DB transaction so the money movement and the key are
     * committed together (all or nothing).
     */
    public <T> Result<T> execute(Long userId, String key, String operation, Object request, Class<T> responseType,
                                 Supplier<T> action) {
        if (key == null) {
            return new Result<>(action.get(), false);
        }
        validateKey(key);
        String hash = hash(operation, request);
        Optional<T> replay = findReplay(userId, key, hash, responseType);
        if (replay.isPresent()) {
            return new Result<>(replay.get(), true);
        }
        try {
            return new Result<>(action.get(), false);
        } catch (DataIntegrityViolationException race) {
            // Two identical requests ran at the same time. The DB unique constraint let only one
            // commit; this one rolled back completely. Answer with the winner's result.
            return findReplay(userId, key, hash, responseType)
                    .map(body -> new Result<>(body, true))
                    .orElseThrow(() -> race);
        }
    }

    /** Must run inside the caller's transaction (MANDATORY fails fast if someone forgets). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void remember(Long userId, String key, String operation, Object request, Object response) {
        if (key == null) {
            return;
        }
        // saveAndFlush sends the INSERT now, so a duplicate key fails inside this transaction
        // and rolls back the money movement with it.
        repository.saveAndFlush(new IdempotencyRecord(userId, key, hash(operation, request), toJson(response), clock.instant()));
    }

    private <T> Optional<T> findReplay(Long userId, String key, String hash, Class<T> type) {
        return repository.findByUserIdAndIdempotencyKey(userId, key).map(existing -> {
            if (!existing.getRequestHash().equals(hash)) {
                throw new IdempotencyConflictException();
            }
            return fromJson(existing.getResponseBody(), type);
        });
    }

    static void validateKey(String key) {
        if (!KEY_FORMAT.matcher(key).matches()) {
            throw new BadRequestException("Idempotency-Key must be 8-100 characters of letters, digits, '-' or '_'");
        }
    }

    /**
     * Fingerprint of WHAT was asked: the operation name plus the request body. (BUG-003: the
     * operation used to be missing, so a deposit and a withdrawal with identical bodies looked like
     * the same request and the withdrawal was "replayed" as the earlier deposit.)
     */
    String hash(String operation, Object request) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((operation + ":" + toJson(request)).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize idempotent response", e);
        }
    }

    private <T> T fromJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read stored idempotent response", e);
        }
    }
}
