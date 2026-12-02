package com.example.pms.task.entity;

import com.example.pms.project.entity.Project;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaskWorkflowTest {
    @Test
    void taskStartsTodoAndSupportsReopenAndArchiveTransitions() {
        Task task = new Task("1", new Project("1", "Project"), "  Write tests  ", null, null);
        assertThat(task.getTitle()).isEqualTo("Write tests");
        assertThat(task.getStatus()).isEqualTo(TaskStatus.TODO);

        task.transitionTo(TaskStatus.IN_PROGRESS);
        task.transitionTo(TaskStatus.DONE);
        task.transitionTo(TaskStatus.TODO);
        task.transitionTo(TaskStatus.ARCHIVED);
        assertThat(task.getStatus()).isEqualTo(TaskStatus.ARCHIVED);
        assertThatThrownBy(() -> task.transitionTo(TaskStatus.TODO)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsSkippedAndRepeatedTransitions() {
        Task task = new Task("1", new Project("1", "Project"), "Task", null, null);
        assertThatThrownBy(() -> task.transitionTo(TaskStatus.DONE)).isInstanceOf(IllegalStateException.class);
        task.transitionTo(TaskStatus.IN_PROGRESS);
        assertThatThrownBy(() -> task.transitionTo(TaskStatus.IN_PROGRESS)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void taskMustHaveSameTenantAsProject() {
        assertThatThrownBy(() -> new Task("1", new Project("2", "Other"), "Task", null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void taskValidatesTitleAndDescriptionLengths() {
        assertThatThrownBy(() -> new Task("1", new Project("1", "Project"), " ", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Task("1", new Project("1", "Project"), "Task", "x".repeat(4001), null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
