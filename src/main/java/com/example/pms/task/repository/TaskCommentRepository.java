package com.example.pms.task.repository;

import com.example.pms.task.entity.TaskComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskCommentRepository extends JpaRepository<TaskComment, Long> {
    Page<TaskComment> findAllByTenantIdAndTask_Id(String tenantId, Long taskId, Pageable pageable);
}
