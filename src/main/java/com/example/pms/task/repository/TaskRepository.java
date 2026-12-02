package com.example.pms.task.repository;

import com.example.pms.task.entity.Task;
import com.example.pms.task.entity.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long> {
    @Query("""
            select t from Task t
            where t.tenantId = :tenantId
              and t.project.id = :projectId
              and t.status <> :archived
              and (:status is null or t.status = :status)
              and (:assigneeId is null or t.assignee.id = :assigneeId)
              and (:search is null
                   or lower(t.title) like lower(concat('%', :search, '%'))
                   or lower(coalesce(t.description, '')) like lower(concat('%', :search, '%')))
            """)
    Page<Task> searchProjectTasks(@Param("tenantId") String tenantId,
                                  @Param("projectId") Long projectId,
                                  @Param("archived") TaskStatus archived,
                                  @Param("status") TaskStatus status,
                                  @Param("assigneeId") Long assigneeId,
                                  @Param("search") String search,
                                  Pageable pageable);

    Optional<Task> findByIdAndTenantIdAndProject_Id(Long id, String tenantId, Long projectId);

    Optional<Task> findByIdAndTenantId(Long id, String tenantId);
}
