package com.example.pms.task.exception;

import org.springframework.http.HttpStatus;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

@RestControllerAdvice
public class TaskExceptionHandler {
    @ExceptionHandler({TaskVersionConflictException.class, ConcurrencyFailureException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse taskVersionConflict(RuntimeException exception) {
        String message = exception instanceof TaskVersionConflictException
                ? exception.getMessage()
                : "This task changed during your update. Reload the task and retry your update.";
        return new ErrorResponse("Task update conflict", List.of(message));
    }

    @ExceptionHandler(TaskNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse taskNotFound(TaskNotFoundException exception) {
        return new ErrorResponse("Task not found", List.of(exception.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse invalidTransition(IllegalStateException exception) {
        return new ErrorResponse("Invalid task state", List.of(exception.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse invalidTask(IllegalArgumentException exception) {
        return new ErrorResponse("Invalid task", List.of(exception.getMessage()));
    }

    public record ErrorResponse(String message, List<String> errors) { }
}
