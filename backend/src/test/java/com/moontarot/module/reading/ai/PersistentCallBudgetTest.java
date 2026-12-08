package com.moontarot.module.reading.ai;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PersistentCallBudgetTest {
    @TempDir Path directory;
    @Test void survivesReloadAndStopsAtFive() throws Exception {
        Path file = directory.resolve("budget");
        for (int i = 0; i < 5; i++) assertTrue(PersistentCallBudget.available(file, 5, true));
        assertFalse(PersistentCallBudget.available(Path.of(file.toString()), 5, true));
        assertEquals("5", Files.readString(file));
    }
    @Test void invalidFileFailsClosed() throws Exception {
        Path file = directory.resolve("budget");
        Files.writeString(file, "broken");
        assertThrows(java.io.IOException.class, () -> PersistentCallBudget.available(file, 5, true));
        assertEquals("broken", Files.readString(file));
    }
    @Test void concurrentReservationsCannotExceedBudget() throws Exception {
        Path file = directory.resolve("budget");
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var tasks = java.util.stream.IntStream.range(0, 32)
                    .<java.util.concurrent.Callable<Boolean>>mapToObj(i ->
                            () -> PersistentCallBudget.available(file, 5, true)).toList();
            int accepted = 0;
            for (var result : executor.invokeAll(tasks)) if (result.get()) accepted++;
            assertEquals(5, accepted);
            assertEquals("5", Files.readString(file));
        }
    }
}
