package com.taskcenter.service;

import com.taskcenter.dto.FocusTimerDto;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.FocusTimer;
import com.taskcenter.model.Task;
import com.taskcenter.model.TaskWorklog;
import com.taskcenter.model.User;
import com.taskcenter.repository.FocusTimerRepository;
import com.taskcenter.repository.TaskRepository;
import com.taskcenter.repository.TaskWorklogRepository;
import com.taskcenter.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class FocusTimerService {

    private final FocusTimerRepository focusTimerRepository;
    private final TaskRepository taskRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final Clock clock;

    private TaskWorklogRepository taskWorklogRepository;
    private XpService xpService;
    private UserRepository focusUsers;

    @Autowired(required = false)
    public void setFocusUsers(UserRepository focusUsers) { this.focusUsers = focusUsers; }

    private void lockFocusUser(User user) {
        if (focusUsers != null) {
            User locked = focusUsers.findForSecurityChange(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Foydalanuvchi topilmadi"));
            if (locked.isBlocked()) throw new com.taskcenter.exception.ForbiddenException("Hisob bloklangan");
        }
    }

    @Autowired(required = false)
    public void setXpService(XpService xpService) { this.xpService = xpService; }


    public FocusTimerService(
            FocusTimerRepository focusTimerRepository,
            TaskRepository taskRepository,
            WorkspaceAuthorizationService authorizationService,
            Clock clock) {
        this.focusTimerRepository = focusTimerRepository;
        this.taskRepository = taskRepository;
        this.authorizationService = authorizationService;
        this.clock = clock;
    }

    @Autowired(required = false)
    public void setTaskWorklogRepository(TaskWorklogRepository taskWorklogRepository) {
        this.taskWorklogRepository = taskWorklogRepository;
    }

    @Transactional(readOnly = true)
    public Optional<FocusTimerDto> getActiveTimer(User user) {
        if (user == null) return Optional.empty();
        return focusTimerRepository.findByUserIdAndIsActiveTrue(user.getId())
                .map(timer -> toDto(timer, editableTask(timer, user)));
    }

    @Transactional
    public FocusTimerDto startTimer(String taskId, Integer targetMinutes, User user) {
        if (user == null) {
            throw new BadRequestException("Foydalanuvchi aniqlanmadi");
        }

        // Serialize start/stop even when no active row exists yet.
        lockFocusUser(user);
        // Deactivate any existing active timers for this user
        focusTimerRepository.findActiveForUpdate(user.getId()).ifPresent(active -> {
            active.setIsActive(false);
            active.setEndedAt(LocalDateTime.now(clock));
            focusTimerRepository.save(active);
        });

        Task task = null;
        if (taskId != null && !taskId.isBlank()) {
            task = taskRepository.findById(taskId)
                    .orElseThrow(() -> new ResourceNotFoundException("Task topilmadi: " + taskId));
            authorizationService.checkCanEdit(task.getWorkspaceId(), user);
        }

        int target = (targetMinutes != null && targetMinutes > 0) ? targetMinutes : 25;

        FocusTimer timer = FocusTimer.builder()
                .id(UUID.randomUUID().toString())
                .userId(user.getId())
                .taskId(task != null ? task.getId() : null)
                .targetMinutes(target)
                .startedAt(LocalDateTime.now(clock))
                .isActive(true)
                .loggedHoursAdded(0.0)
                .build();

        FocusTimer saved = focusTimerRepository.save(timer);
        return toDto(saved, task);
    }

    @Transactional
    public FocusTimerDto stopTimer(User user) {
        if (user == null) {
            throw new BadRequestException("Foydalanuvchi aniqlanmadi");
        }

        lockFocusUser(user);
        FocusTimer timer = focusTimerRepository.findActiveForUpdate(user.getId())
                .orElseThrow(() -> new BadRequestException("Sizda faol Pomodoro taymeri mavjud emas"));

        LocalDateTime now = LocalDateTime.now(clock);
        long elapsedSec = Math.max(0, Duration.between(timer.getStartedAt(), now).getSeconds());
        double hours = Math.round((elapsedSec / 3600.0) * 100.0) / 100.0;

        Task task = null;
        if (timer.getTaskId() != null) {
            Optional<Task> taskOpt = Optional.ofNullable(editableTask(timer, user));
            if (taskOpt.isEmpty()) hours = 0;
            if (taskOpt.isPresent()) {
                task = taskOpt.get();
                if (hours > 0.0) {
                    task.setLoggedHours((task.getLoggedHours() != null ? task.getLoggedHours() : 0.0) + hours);
                    taskRepository.save(task);

                    if (taskWorklogRepository != null) {
                        TaskWorklog worklog = TaskWorklog.builder()
                                .id(UUID.randomUUID().toString())
                                .taskId(task.getId())
                                .workspaceId(task.getWorkspaceId())
                                .userId(user.getId())
                                .hours(hours)
                                .description("Pomodoro fokus seansi (" + Math.round(elapsedSec / 60.0) + " daqiqa)")
                                .workDate(LocalDate.now(clock))
                                .createdAt(now)
                                .build();
                        taskWorklogRepository.save(worklog);
                    }
                }
            }
        }

        timer.setIsActive(false);
        timer.setEndedAt(now);
        timer.setLoggedHoursAdded(hours);

        FocusTimer saved = focusTimerRepository.save(timer);
        // Server-owned, completed timer only; starts/replaced timers never award XP.
        if (xpService != null) xpService.recordFocusCompletion(saved, task != null);
        return toDto(saved, task);
    }

    private Task editableTask(FocusTimer timer, User user) {
        if (timer.getTaskId() == null) return null;
        try {
            return taskRepository.findById(timer.getTaskId())
                    .filter(task -> authorizationService.canEdit(task.getWorkspaceId(), user.getId())).orElse(null);
        } catch (ResourceNotFoundException deleted) {
            return null;
        }
    }

    private FocusTimerDto toDto(FocusTimer timer, Task task) {
        LocalDateTime now = LocalDateTime.now(clock);
        long elapsed = timer.getEndedAt() != null
                ? Duration.between(timer.getStartedAt(), timer.getEndedAt()).getSeconds()
                : Duration.between(timer.getStartedAt(), now).getSeconds();

        return FocusTimerDto.builder()
                .id(timer.getId())
                .taskId(task == null ? null : task.getId())
                .taskPublicId(task != null ? task.getPublicId() : null)
                .taskTitle(task != null ? task.getTitle() : null)
                .targetMinutes(timer.getTargetMinutes())
                .elapsedSeconds(Math.max(0, elapsed))
                .loggedHoursAdded(timer.getLoggedHoursAdded())
                .startedAt(timer.getStartedAt())
                .endedAt(timer.getEndedAt())
                .isActive(timer.getIsActive())
                .build();
    }
}
