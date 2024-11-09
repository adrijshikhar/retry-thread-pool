package io.nemesis.thread.retry;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NamedFutureTaskTest {

  @Test
  void getTaskName() {
    NamedFutureTask<?> namedFutureTask = new NamedFutureTask<>(() -> null, "taskName");
    assertEquals(namedFutureTask.getTaskName(), "taskName");
  }
}
