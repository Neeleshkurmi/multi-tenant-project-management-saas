package com.example.pms.task.exception;

public class TaskVersionConflictException extends RuntimeException {
    public TaskVersionConflictException() {
        super("This task changed since you loaded it. Reload the task and retry your update.");
    }
}
