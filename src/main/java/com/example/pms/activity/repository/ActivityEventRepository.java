package com.example.pms.activity.repository;

import com.example.pms.activity.entity.ActivityEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityEventRepository extends JpaRepository<ActivityEvent, Long> {
    Page<ActivityEvent> findAllByTenantIdAndProject_Id(String tenantId, Long projectId, Pageable pageable);
    Page<ActivityEvent> findAllByTenantIdAndProject_IdAndTask_Id(String tenantId, Long projectId, Long taskId, Pageable pageable);
}
