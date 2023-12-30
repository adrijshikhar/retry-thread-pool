package io.nemesis.thread.retry;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NamedFutureTaskTest {

  @Test
  void getTaskName() {
    NamedFutureTask<?> namedFutureTask = new NamedFutureTask<>(() -> null, "taskName");
    assertEquals(namedFutureTask.getTaskName(), "taskName");
  }
}
