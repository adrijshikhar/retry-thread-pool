package io.github.adrijshikhar.retrypool;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ExceptionsTest {

  @Test
  void retryExhaustedCarriesTaskNameAttemptsAndCause() {
    var cause = new RuntimeException("boom");
    var e = new RetryExhaustedException("task-1", 4, cause);
    assertEquals("task-1", e.taskName());
    assertEquals(4, e.attempts());
    assertSame(cause, e.getCause());
    assertEquals("Task 'task-1' failed after 4 attempts", e.getMessage());
  }

  @Test
  void taskTimeoutCarriesMessage() {
    var e = new TaskTimeoutException("attempt 2 of task 'task-1' timed out after PT5S");
    assertEquals("attempt 2 of task 'task-1' timed out after PT5S", e.getMessage());
  }
}
