package io.nemesis.thread.retry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.function.Predicate;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.slf4j.Logger;

/**
 * RetryThreadPoolExecutor is a custom implementation of ThreadPoolExecutor which retries the failed
 * tasks. It also maintains the state of the tasks and the result of the tasks.
 *
 * @param <T> The type of the result of the task.
 * @author Adrij Shikhar
 */
public class RetryThreadPoolExecutor<T> extends ThreadPoolExecutor {
  private static final Logger logger =
      org.slf4j.LoggerFactory.getLogger(RetryThreadPoolExecutor.class);

  private final ConcurrentHashMap<String, NamedFutureTask.TaskState> tasksStates;
  private Map<String, NamedFutureTask<?>> namedFutureTaskMap;
  private Map<String, Integer> failedTaskListWithRetryCount;
  private final List<T> resultSet;
  private final int maxRetryCount;
  private final RetryThreadPoolMetricsManager metricsManager;
  private final Map<String, String> taskExceptions;
  private final List<List<Long>> timeBasedMetrics;
  private final RetryThreadPoolConfig config;

  private static final String METRIC_TS_IDENTIFIER = "ts";
  // These task state keys are used for flushing time based metrics to a csv file.
  private static final List<String> TIME_BASED_METRIC_KEYS =
      Arrays.asList(
          NamedFutureTask.TaskState.PENDING.getIdentifier(),
          NamedFutureTask.TaskState.NEW.getIdentifier(),
          NamedFutureTask.TaskState.COMPLETING.getIdentifier(),
          NamedFutureTask.TaskState.NORMAL.getIdentifier(),
          NamedFutureTask.TaskState.EXCEPTIONAL.getIdentifier(),
          NamedFutureTask.TaskState.CANCELLED.getIdentifier(),
          NamedFutureTask.TaskState.INTERRUPTING.getIdentifier(),
          NamedFutureTask.TaskState.INTERRUPTED.getIdentifier(),
          NamedFutureTask.TaskState.FAILED.getIdentifier(),
          METRIC_TS_IDENTIFIER);

  public RetryThreadPoolExecutor(RetryThreadPoolConfig config) {
    super(
        config.getCorePoolSize(),
        config.getMaximumPoolSize(),
        config.getKeepAliveTime(),
        config.getUnit(),
        config.getWorkQueue(),
        config.getThreadFactory(),
        config.getRejectedExecutionHandler());
    this.config = config;
    this.maxRetryCount = config.getMaxRetryCount();
    this.tasksStates = new ConcurrentHashMap<>();
    this.resultSet = new ArrayList<>();
    this.metricsManager = new RetryThreadPoolMetricsManager();
    this.taskExceptions = new HashMap<>();
    this.timeBasedMetrics = new ArrayList<>();
  }

  @Override
  protected void beforeExecute(Thread t, Runnable r) {
    super.beforeExecute(t, r);
    tasksStates.put(
        getTaskNameFromRunnable(r), NamedFutureTask.TaskState.fromValue(getStateFromTask(r)));
  }

  @Override
  protected void afterExecute(Runnable r, Throwable t) {
    super.afterExecute(r, t);
    String taskName = getTaskNameFromRunnable(r);
    tasksStates.put(taskName, NamedFutureTask.TaskState.fromValue(getStateFromTask(r)));
    if (t != null) {
      logger.error("Error occurred in task: {}, error: {}", taskName, t.getMessage());
    }
  }

  /**
   * @param r Runnable task
   * @return State of the task
   */
  public int getStateFromTask(Runnable r) {
    try {
      return (int) FieldUtils.readField(r, "state", true);
    } catch (IllegalAccessException e) {
      logger.error("Unable to read state from task");
    }
    return -1;
  }

  /**
   * @param r Runnable task
   * @return Task name
   */
  public String getTaskNameFromRunnable(Runnable r) {
    return ((NamedFutureTask<?>) r).getTaskName();
  }

  /**
   * @param namedFutureTaskMap Map of task name and task object.
   */
  public void setNamedFutureTaskMap(Map<String, NamedFutureTask<?>> namedFutureTaskMap) {
    this.namedFutureTaskMap = namedFutureTaskMap;
    this.failedTaskListWithRetryCount = new HashMap<>();
  }

  /** Main method to execute the tasks. */
  public void executeTasks() throws ExecutionException {
    logger.info("Starting execution of retryable tasks");
    try {
      // Start the timer for metrics
      metricsManager.startTimer();
      // Set initial state of all tasks to NEW
      setInitialTaskState();

      // update metrics
      updateMetrics();

      // We will keep checking if any task is unfinished or if any failed task is retried
      // maxRetryCount times
      while (shouldKeepRunning()) {
        // submit tasks equal to core pool size initially to thread pool
        submitTaskToThreadPool();

        // update metrics
        updateMetrics();

        // wait for config.getWaitTimeForTaskExecutionInMillis() second before checking again
        waitForTaskExecution();

        // update task states for exceptional tasks
        // reschedule them or mark them as failed if maxRetryCount is reached
        updateExceptionalTaskStates();

        // update metrics
        updateMetrics();
      }

      // Generate result set
      populateResultSet();

      // update metrics
      updateMetrics();

      // compute task exceptions
      computeTaskExceptions();

    } catch (InterruptedException e) {
      logger.error("Interrupted while waiting for the task execution", e);
      // Restore interrupted state...
      Thread.currentThread().interrupt();
    } catch (Exception e) {
      logger.error("Error occurred while executing tasks for RetryThreadPoolExecutor", e);
      throw new ExecutionException(
          "Error occurred while executing tasks for RetryThreadPoolExecutor", e);
    } finally {
      // Stop the timer for metrics
      long timeTaken = metricsManager.stopTimer();

      logger.info("Time taken to execute tasks: {} ms", timeTaken);
    }
  }

  /**
   * @return true if all tasks are finished or all failed tasks are retried maxRetryCount times and
   *     runTimeOutInMillis is not reached, false otherwise
   */
  private boolean shouldKeepRunning() {
    return (areTasksUnfinished() || !allFailedTasksRetried())
        && System.currentTimeMillis() - this.metricsManager.getTimerStartTs()
            <= this.config.getRunTimeOutInMillis();
  }

  /** Set initial state of all tasks to PENDING when execute method is called */
  private void setInitialTaskState() {
    for (Map.Entry<String, NamedFutureTask<?>> entry : this.namedFutureTaskMap.entrySet()) {
      this.tasksStates.put(entry.getKey(), NamedFutureTask.TaskState.PENDING);
    }
  }

  /** Submit tasks to the thread pool if they are in PENDING state */
  private void submitTaskToThreadPool() {
    for (Map.Entry<String, NamedFutureTask<?>> entry : this.namedFutureTaskMap.entrySet()) {
      if (NamedFutureTask.TaskState.isPending(this.tasksStates.get(entry.getKey()))) {
        // update task status to NEW
        this.tasksStates.put(entry.getKey(), NamedFutureTask.TaskState.NEW);
        execute(entry.getValue());
      }
    }
  }

  /**
   * Wait for {@link RetryThreadPoolConfig#getWaitTimeForTaskExecutionInMillis()} second before
   * checking again
   *
   * @throws InterruptedException if interrupted while waiting for task execution
   */
  private void waitForTaskExecution() throws InterruptedException {
    try {
      Thread.sleep(config.getWaitTimeForTaskExecutionInMillis());
    } catch (InterruptedException e) {
      logger.error("Error occurred while waiting for tasks to complete", e);
      Thread.currentThread().interrupt();
      throw new InterruptedException("Interrupted while waiting for tasks to complete");
    }
  }

  /**
   * @return true if any task is unfinished, ie, if any task is in PENDING, NEW, or COMPLETING state
   */
  private boolean areTasksUnfinished() {
    logger.info("Checking if any task is unfinished");
    return this.tasksStates.values().stream().anyMatch(NamedFutureTask.TaskState::isUnfinished);
  }

  /**
   * @return true if all failed tasks are retried maxRetryCount times or if any failed task finished
   *     successfully in consecutive retries
   */
  private boolean allFailedTasksRetried() {
    logger.info(
        "Checking if all failed tasks are retried or any failed task finished successfully");
    return this.tasksStates.entrySet().stream()
        .filter(entry -> NamedFutureTask.TaskState.isExceptional(entry.getValue()))
        .allMatch(
            entry ->
                this.failedTaskListWithRetryCount.getOrDefault(entry.getKey(), 0) >= maxRetryCount
                    || this.tasksStates.get(entry.getKey()) == NamedFutureTask.TaskState.NORMAL);
  }

  /** Update metrics for task states */
  private void updateMetrics() {
    Map<String, Long> metrics = new HashMap<>();
    for (NamedFutureTask.TaskState taskState : this.tasksStates.values()) {
      metrics.put(
          taskState.getIdentifier(), metrics.getOrDefault(taskState.getIdentifier(), 0L) + 1);
    }

    logger.info(
        "Unfinished tasks: {}",
        metrics.entrySet().stream()
            .filter(
                e ->
                    NamedFutureTask.TaskState.isUnfinished(
                        NamedFutureTask.TaskState.fromIdentifierOrName(e.getKey())))
            .mapToLong(Map.Entry::getValue)
            .sum());

    updateTimeBasedMetrics(metrics);
  }

  /**
   * Update time based metrics
   *
   * @param metrics Map of task state to count
   */
  private void updateTimeBasedMetrics(Map<String, Long> metrics) {
    // Here we maintain the change in metrics over time
    long currentTime = System.currentTimeMillis();
    metrics.put(METRIC_TS_IDENTIFIER, currentTime);

    List<Long> resultRow = new ArrayList<>();
    for (String stateKey : TIME_BASED_METRIC_KEYS) {
      resultRow.add(metrics.getOrDefault(stateKey, 0L));
    }

    this.timeBasedMetrics.add(resultRow);
  }

  /**
   * @return List of task names which are in exceptional state
   */
  private List<String> getExceptionalTaskNames() {
    return getTaskNamesWithFilter(NamedFutureTask.TaskState::isExceptional);
  }

  /**
   * @return List of task names which are successfully done
   */
  private List<String> getSuccessfullyDoneTaskNames() {
    return getTaskNamesWithFilter(NamedFutureTask.TaskState::isSuccessfullyDone);
  }

  /**
   * @return List of task names which are in FAILED state
   */
  private List<String> getFailedTaskNames() {
    return getTaskNamesWithFilter(NamedFutureTask.TaskState::isFailed);
  }

  /**
   * @param cb Callback to filter task names
   * @return List of task names filtered by the given callback
   */
  private List<String> getTaskNamesWithFilter(Predicate<NamedFutureTask.TaskState> cb) {
    return this.tasksStates.entrySet().stream()
        .filter(entry -> cb.test(entry.getValue()))
        .map(Map.Entry::getKey)
        .toList();
  }

  /** Compute task exceptions and store them in taskExceptions map for logging */
  private void computeTaskExceptions() {
    Map<String, String> innerTaskExceptions = new HashMap<>();
    List<String> failedTaskNames = getFailedTaskNames();

    for (String failedTaskName : failedTaskNames) {
      try {
        this.namedFutureTaskMap.get(failedTaskName).get();
      } catch (InterruptedException e) {
        logger.error("Interrupted while getting result from failed task {}", failedTaskName, e);
        // Restore interrupted state...
        Thread.currentThread().interrupt();
        String exceptionMessage = e.getMessage() == null ? e.toString() : e.getMessage();
        innerTaskExceptions.put(failedTaskName, exceptionMessage);
      } catch (ExecutionException | CancellationException e) {
        String exceptionMessage = e.getMessage() == null ? e.toString() : e.getMessage();
        innerTaskExceptions.put(failedTaskName, exceptionMessage);
      }
    }
    this.taskExceptions.putAll(innerTaskExceptions);
  }

  /** Populate result set with the results of successfully done tasks */
  private void populateResultSet() {
    logger.info("Checking for completed tasks");
    // check if any task is completed
    List<String> completedTasks = getSuccessfullyDoneTaskNames();

    logger.info("Completed tasks count: {}", completedTasks.size());
    // if any task is completed, add it to result set
    for (String taskName : completedTasks) {
      try {
        Object result = this.namedFutureTaskMap.get(taskName).get();
        if (result instanceof List r) {
          this.resultSet.addAll(r);
        } else {
          this.resultSet.add((T) result);
        }
      } catch (InterruptedException e) {
        logger.error("Interrupted while getting result from task {}", taskName, e);
        // Restore interrupted state...
        Thread.currentThread().interrupt();
      } catch (ExecutionException | CancellationException e) {
        logger.error("Error while getting result from a completed task {}", taskName, e);
        this.taskExceptions.put(taskName, e.getMessage());
      }
    }
  }

  /** Update task states for exceptional tasks */
  private void updateExceptionalTaskStates() {
    // retry failed tasks if retry count is less than max retry count
    for (String taskName : getExceptionalTaskNames()) {
      int retryCount = this.failedTaskListWithRetryCount.getOrDefault(taskName, 0);
      // update failedTaskStatus to retry in tasksStatus if retry count is less than max
      if (retryCount < maxRetryCount) {
        // update retry count for failed task
        retryCount = retryCount + 1;
        logger.info("Retrying task {} for {} time", taskName, retryCount);
        this.failedTaskListWithRetryCount.put(taskName, retryCount);
        // Reschedule task for retry
        this.tasksStates.put(taskName, NamedFutureTask.TaskState.PENDING);

      } else {
        logger.error("Task {} failed after {} retries", taskName, maxRetryCount);
        // update failedTaskStatus to failed in tasksStatus if
        // retry count is greater than max
        this.tasksStates.put(taskName, NamedFutureTask.TaskState.FAILED);
      }
    }
  }
}
