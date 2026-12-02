package com.example.pms.activity.service;

import com.example.pms.activity.entity.ActivityEvent;
import com.example.pms.activity.entity.ActivityType;
import com.example.pms.activity.repository.ActivityEventRepository;
import com.example.pms.project.entity.Project;
import com.example.pms.project.exception.ProjectNotFoundException;
import com.example.pms.project.repository.ProjectRepository;
import com.example.pms.project.entity.ProjectMemberRole;
import com.example.pms.project.services.ProjectAccessService;
import com.example.pms.task.entity.Task;
import com.example.pms.task.repository.TaskRepository;
import com.example.pms.user.entity.AppUser;
import com.example.pms.user.repository.AppUserRepository;
import com.example.pms.tenant.repository.TenantMembershipRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ActivityHistoryService {
    private static final int MAX_PAGE_SIZE = 100;
    private final ActivityEventRepository activityRepository;
    private final AppUserRepository userRepository;
    private final TenantMembershipRepository tenantMembershipRepository;
    private final ProjectRepository projectRepository;
    private final ProjectAccessService projectAccessService;
    private final TaskRepository taskRepository;

    @Transactional
    public void record(String tenantId, Long projectId, Task task, Long actorId, ActivityType type, String summary) {
        projectAccessService.activateTenant(tenantId);
        if (tenantMembershipRepository.findByUser_IdAndTenant_Id(actorId, Long.valueOf(tenantId)).isEmpty()) {
            throw new AccessDeniedException("Activity actor must belong to the selected organisation");
        }
        Project project = projectRepository.findById(projectId)
                .filter(p -> tenantId.equals(p.getTenantId()))
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
        if (task != null && (!tenantId.equals(task.getTenantId()) || !projectId.equals(task.getProject().getId()))) {
            throw new IllegalArgumentException("Activity task does not belong to the project");
        }
        AppUser actor = userRepository.findById(actorId).orElseThrow(() -> new IllegalArgumentException("Activity actor not found"));
        activityRepository.save(new ActivityEvent(tenantId, project, task, actor, type, summary));
    }

    @Transactional(readOnly = true)
    public Page<ActivityEvent> list(Long userId, String tenantId, Long projectId, Long taskId, int page, int size) {
        validatePage(page, size);
        projectAccessService.requireActiveProject(userId, tenantId, projectId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER, ProjectMemberRole.VIEWER);
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        if (taskId == null) return activityRepository.findAllByTenantIdAndProject_Id(tenantId, projectId, pageable);
        taskRepository.findByIdAndTenantIdAndProject_Id(taskId, tenantId, projectId)
                .orElseThrow(() -> new IllegalArgumentException("Task not found"));
        return activityRepository.findAllByTenantIdAndProject_IdAndTask_Id(tenantId, projectId, taskId, pageable);
    }

    private static void validatePage(int page, int size) {
        if (page < 0) throw new IllegalArgumentException("Page must be zero or greater");
        if (size < 1 || size > MAX_PAGE_SIZE) throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
    }
}
