package ca.banklite.unit;

import ca.banklite.domain.IdempotencyRecord;
import ca.banklite.exception.BadRequestException;
import ca.banklite.exception.IdempotencyConflictException;
import ca.banklite.repository.IdempotencyRecordRepository;
import ca.banklite.service.IdempotencyService;
import ca.banklite.support.TestData;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    record Req(long accountId, String amount) {}

    record Res(String reference) {}

    @Mock IdempotencyRecordRepository repository;
    IdempotencyService service;
    final AtomicInteger executions = new AtomicInteger();

    @BeforeEach
    void setUp() {
        service = new IdempotencyService(repository, new ObjectMapper().registerModule(new JavaTimeModule()), TestData.fixedClock());
    }

    private Res action() {
        executions.incrementAndGet();
        return new Res("ref-" + executions.get());
    }

    /** Stores a record exactly like the real code would, by capturing what remember() saves. */
    private IdempotencyRecord storedRecordFor(Req request, Res response) {
        service.remember(1L, "key-12345", "transfer", request, response);
        ArgumentCaptor<IdempotencyRecord> captor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        verify(repository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    @Test
    void withoutAKeyTheActionAlwaysRuns() {
        service.execute(1L, null, "transfer", new Req(1, "5"), Res.class, this::action);
        service.execute(1L, null, "transfer", new Req(1, "5"), Res.class, this::action);
        assertThat(executions).hasValue(2);
        verifyNoInteractions(repository);
    }

    @Test
    void firstRequestRunsTheAction() {
        var result = service.execute(1L, "key-12345", "transfer", new Req(1, "5"), Res.class, this::action);
        assertThat(result.replayed()).isFalse();
        assertThat(result.body().reference()).isEqualTo("ref-1");
    }

    @Test
    void sameKeyAndSameRequestReplaysTheOriginalResponseWithoutRunningAgain() {
        IdempotencyRecord stored = storedRecordFor(new Req(1, "5"), new Res("ref-original"));
        when(repository.findByUserIdAndIdempotencyKey(1L, "key-12345")).thenReturn(Optional.of(stored));

        var result = service.execute(1L, "key-12345", "transfer", new Req(1, "5"), Res.class, this::action);

        assertThat(result.replayed()).isTrue();
        assertThat(result.body().reference()).isEqualTo("ref-original");
        assertThat(executions).hasValue(0);
    }

    @Test
    void sameKeyWithADifferentRequestIsRejected() {
        IdempotencyRecord stored = storedRecordFor(new Req(1, "5"), new Res("ref-original"));
        when(repository.findByUserIdAndIdempotencyKey(1L, "key-12345")).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.execute(1L, "key-12345", "transfer", new Req(1, "500"), Res.class, this::action))
                .isInstanceOf(IdempotencyConflictException.class);
        assertThat(executions).hasValue(0);
    }

    @Test
    void concurrentDuplicateLosingTheRaceGetsTheWinnersResponse() {
        IdempotencyRecord winner = storedRecordFor(new Req(1, "5"), new Res("ref-winner"));
        when(repository.findByUserIdAndIdempotencyKey(1L, "key-12345"))
                .thenReturn(Optional.empty())       // nothing stored when we first look
                .thenReturn(Optional.of(winner));   // ...but the other request committed meanwhile

        var result = service.execute(1L, "key-12345", "transfer", new Req(1, "5"), Res.class, () -> {
            throw new DataIntegrityViolationException("duplicate key uk_idem_user_key");
        });

        assertThat(result.replayed()).isTrue();
        assertThat(result.body().reference()).isEqualTo("ref-winner");
    }

    @Test
    void sameKeyAndBodyForADifferentOperationIsRejected() { // BUG-003 regression
        IdempotencyRecord storedDeposit = storedRecordFor(new Req(1, "5"), new Res("ref-deposit")); // stored as "transfer"
        when(repository.findByUserIdAndIdempotencyKey(1L, "key-12345")).thenReturn(Optional.of(storedDeposit));

        assertThatThrownBy(() -> service.execute(1L, "key-12345", "withdraw", new Req(1, "5"), Res.class, this::action))
                .isInstanceOf(IdempotencyConflictException.class);
        assertThat(executions).hasValue(0);
    }

    @Test
    void integrityErrorUnrelatedToIdempotencyIsRethrown() {
        when(repository.findByUserIdAndIdempotencyKey(1L, "key-12345")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.execute(1L, "key-12345", "transfer", new Req(1, "5"), Res.class, () -> {
            throw new DataIntegrityViolationException("something else");
        })).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void malformedKeysAreRejected() {
        assertThatThrownBy(() -> service.execute(1L, "short", "transfer", new Req(1, "5"), Res.class, this::action))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.execute(1L, "has spaces in it", "transfer", new Req(1, "5"), Res.class, this::action))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rememberWithoutKeyStoresNothing() {
        service.remember(1L, null, "transfer", new Req(1, "5"), new Res("x"));
        verify(repository, never()).saveAndFlush(any());
    }
}
