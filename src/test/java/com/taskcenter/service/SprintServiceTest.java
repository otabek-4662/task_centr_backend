package com.taskcenter.service;

import com.taskcenter.dto.*;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.*;
import com.taskcenter.repository.ColumnRepository;
import com.taskcenter.repository.SprintRepository;
import com.taskcenter.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SprintServiceTest {

    @Mock
    private SprintRepository sprintRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private ColumnRepository columnRepository;
    @Mock
    private WorkspaceAuthorizationService authorizationService;
    @Mock
    private TaskActivityService activityService;
    @Mock
    private WebSocketNotifier webSocketNotifier;

    @InjectMocks
    private SprintService sprintService;

    private User user;
    private Sprint testSprint;

    @BeforeEach
    void setUp() {
        user = User.builder().id("u1").name("bek").role(User.Role.USER).build();
        testSprint = Sprint.builder()
                .id("sprint1")
                .workspaceId("ws1")
                .name("Sprint 1")
                .goal("Goal 1")
                .status(SprintStatus.PLANNED)
                .startDate(LocalDate.now())
                .endDate(LocalDate.now().plusWeeks(2))
                .build();
    }

    @Test
    void getSprints_usesAggregatedQuery_noNPlusOne() {
        org.mockito.Mockito.lenient().when(authorizationService.checkAccess("ws1", user)).thenReturn(new com.taskcenter.model.Workspace());
        when(sprintRepository.findByWorkspaceIdOrderByCreatedAtDesc("ws1")).thenReturn(List.of(testSprint));

        com.taskcenter.dto.SprintStatsProjection stats = mock(com.taskcenter.dto.SprintStatsProjection.class);
        when(stats.getSprintId()).thenReturn("sprint1");
        when(stats.getTaskCount()).thenReturn(3L);
        when(stats.getTotalStoryPoints()).thenReturn(13);

        when(taskRepository.findSprintStatsByWorkspaceId("ws1")).thenReturn(List.of(stats));

        List<SprintDto> result = sprintService.getSprints("ws1", null, user);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTaskCount()).isEqualTo(3L);
        assertThat(result.get(0).getTotalStoryPoints()).isEqualTo(13);
        verify(taskRepository).findSprintStatsByWorkspaceId("ws1");
        verify(taskRepository, never()).countBySprintId(any());
    }

    @Test
    void createSprint_success() {
        org.mockito.Mockito.lenient().when(authorizationService.checkCanEdit("ws1", user)).thenReturn(new com.taskcenter.model.Workspace());
        when(sprintRepository.save(any(Sprint.class))).thenAnswer(inv -> inv.getArgument(0));

        SprintCreateRequest req = new SprintCreateRequest();
        req.setName("Sprint Alpha");
        req.setGoal("Build MVP");
        req.setStartDate(LocalDate.now());
        req.setEndDate(LocalDate.now().plusWeeks(2));

        SprintDto result = sprintService.createSprint("ws1", req, user);

        assertThat(result.getName()).isEqualTo("Sprint Alpha");
        assertThat(result.getStatus()).isEqualTo(SprintStatus.PLANNED);
        assertThat(result.getTotalStoryPoints()).isEqualTo(0);
        verify(sprintRepository).save(any(Sprint.class));
    }

    @Test
    void createSprint_invalidDates_throws() {
        org.mockito.Mockito.lenient().when(authorizationService.checkCanEdit("ws1", user)).thenReturn(new com.taskcenter.model.Workspace());

        SprintCreateRequest req = new SprintCreateRequest();
        req.setName("Sprint Bad Dates");
        req.setStartDate(LocalDate.now().plusDays(5));
        req.setEndDate(LocalDate.now().plusDays(2)); // endDate is before startDate

        assertThatThrownBy(() -> sprintService.createSprint("ws1", req, user))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Tugash sanasi");
    }

    @Test
    void startSprint_success() {
        org.mockito.Mockito.lenient().when(authorizationService.checkCanEdit("ws1", user)).thenReturn(new com.taskcenter.model.Workspace());
        when(sprintRepository.findById("sprint1")).thenReturn(Optional.of(testSprint));
        when(sprintRepository.findByWorkspaceIdAndStatus("ws1", SprintStatus.ACTIVE)).thenReturn(Optional.empty());
        when(sprintRepository.save(any(Sprint.class))).thenAnswer(inv -> inv.getArgument(0));

        SprintDto result = sprintService.startSprint("ws1", "sprint1", user);

        assertThat(result.getStatus()).isEqualTo(SprintStatus.ACTIVE);
        verify(sprintRepository).save(testSprint);
    }

    @Test
    void startSprint_alreadyActiveSprintExists_throws() {
        org.mockito.Mockito.lenient().when(authorizationService.checkCanEdit("ws1", user)).thenReturn(new com.taskcenter.model.Workspace());
        when(sprintRepository.findById("sprint1")).thenReturn(Optional.of(testSprint));
        Sprint currentActive = Sprint.builder().id("sprint-active").name("Sprint 0").status(SprintStatus.ACTIVE).build();
        when(sprintRepository.findByWorkspaceIdAndStatus("ws1", SprintStatus.ACTIVE)).thenReturn(Optional.of(currentActive));

        assertThatThrownBy(() -> sprintService.startSprint("ws1", "sprint1", user))
                .isInstanceOf(com.taskcenter.exception.ConflictException.class)
                .hasMessageContaining("allaqachon faol sprint mavjud");
    }

    @Test
    void completeSprint_movesUndoneTasksToBacklog() {
        testSprint.setStatus(SprintStatus.ACTIVE);
        org.mockito.Mockito.lenient().when(authorizationService.checkCanEdit("ws1", user)).thenReturn(new com.taskcenter.model.Workspace());
        when(sprintRepository.findById("sprint1")).thenReturn(Optional.of(testSprint));

        BoardColumn colTodo = BoardColumn.builder().id("col-todo").title("To Do").order(1).build();
        BoardColumn colDone = BoardColumn.builder().id("col-done").title("Done").isDone(true).order(2).build();
        when(columnRepository.findByWorkspaceIdOrderByOrderAsc("ws1")).thenReturn(List.of(colTodo, colDone));

        Task taskDone = Task.builder().id("t1").title("Task 1").sprintId("sprint1").columnId("col-done").build();
        Task taskUndone = Task.builder().id("t2").title("Task 2").sprintId("sprint1").columnId("col-todo").build();

        when(taskRepository.findBySprintId("sprint1")).thenReturn(List.of(taskDone, taskUndone));
        when(sprintRepository.save(any(Sprint.class))).thenAnswer(inv -> inv.getArgument(0));

        SprintDto result = sprintService.completeSprint("ws1", "sprint1", null, user);

        assertThat(result.getStatus()).isEqualTo(SprintStatus.COMPLETED);
        assertThat(taskDone.getSprintId()).isEqualTo("sprint1"); // remains in sprint
        assertThat(taskUndone.getSprintId()).isNull(); // moved to backlog
        verify(taskRepository).saveAll(any());
    }

    @Test
    void addTasksToSprint_success() {
        org.mockito.Mockito.lenient().when(authorizationService.checkCanEdit("ws1", user)).thenReturn(new com.taskcenter.model.Workspace());
        when(sprintRepository.findById("sprint1")).thenReturn(Optional.of(testSprint));

        Task t1 = Task.builder().id("task1").workspaceId("ws1").sprintId(null).build();

        when(taskRepository.findAllById(List.of("task1"))).thenReturn(List.of(t1));

        when(taskRepository.findBySprintIdOrderByLexoRankAsc("sprint1")).thenReturn(List.of(t1));

        SprintTaskMoveRequest req = new SprintTaskMoveRequest();
        req.setTaskIds(List.of("task1"));

        List<TaskDto> result = sprintService.addTasksToSprint("ws1", "sprint1", req, user);

        assertThat(t1.getSprintId()).isEqualTo("sprint1");
        verify(taskRepository).saveAll(any());
        verify(activityService).logActivity(eq("task1"), eq(user), eq(TaskActivityType.SPRINT_ASSIGNED), eq("sprint"), isNull(), eq("Sprint 1"));
    }

    @Test
    void removeTaskFromSprint_success() {
        org.mockito.Mockito.lenient().when(authorizationService.checkCanEdit("ws1", user)).thenReturn(new com.taskcenter.model.Workspace());
        when(sprintRepository.findById("sprint1")).thenReturn(Optional.of(testSprint));

        Task t1 = Task.builder().id("task1").sprintId("sprint1").build();

        when(taskRepository.findById("task1")).thenReturn(Optional.of(t1));        org.mockito.Mockito.lenient().when(taskRepository.findWorkspaceIdById("task1")).thenReturn(Optional.ofNullable("ws1"));

        sprintService.removeTaskFromSprint("ws1", "sprint1", "task1", user);

        assertThat(t1.getSprintId()).isNull();
        verify(taskRepository).save(t1);
        verify(activityService).logActivity("task1", user, TaskActivityType.SPRINT_REMOVED, "sprint", "Sprint 1", "Backlog");
    }

    @Test
    void getBacklog_calculatesPointsAndPaginates() {
        org.mockito.Mockito.lenient().when(authorizationService.checkAccess("ws1", user)).thenReturn(new com.taskcenter.model.Workspace());

        Task bTask = Task.builder().id("bt1").title("Backlog task").storyPoints(5).build();
        Page<String> idPage = new PageImpl<>(List.of("bt1"));
        when(taskRepository.findBacklogTaskIds(eq("ws1"), any(Pageable.class))).thenReturn(idPage);
        when(taskRepository.findByIdIn(List.of("bt1"))).thenReturn(List.of(bTask));

        when(taskRepository.sumStoryPointsInBacklog("ws1")).thenReturn(5);

        BacklogDto backlog = sprintService.getBacklog("ws1", 0, 20, user);

        assertThat(backlog.getTotalTasks()).isEqualTo(1);
        assertThat(backlog.getTotalStoryPoints()).isEqualTo(5);
        assertThat(backlog.getTasks()).hasSize(1);
        assertThat(backlog.getTasks().get(0).getTitle()).isEqualTo("Backlog task");
    }

    @Test
    void completionCannotTargetTheSameSprint() {
        testSprint.setStatus(SprintStatus.ACTIVE);
        when(sprintRepository.findById("sprint1")).thenReturn(Optional.of(testSprint));
        var request = new com.taskcenter.dto.CompleteSprintRequest();
        request.setMoveToSprintId("sprint1");
        assertThatThrownBy(() -> sprintService.completeSprint("ws1", "sprint1", request, user))
                .isInstanceOf(com.taskcenter.exception.BadRequestException.class);
        assertThat(testSprint.getStatus()).isEqualTo(SprintStatus.ACTIVE);
    }

    @Test
    void lastColumnWithoutDoneFlagReturnsToBacklog() {
        testSprint.setStatus(SprintStatus.ACTIVE);
        when(sprintRepository.findById("sprint1")).thenReturn(Optional.of(testSprint));
        when(columnRepository.findByWorkspaceIdOrderByOrderAsc("ws1"))
                .thenReturn(List.of(BoardColumn.builder().id("last").title("Done").isDone(false).build()));
        var task = Task.builder().id("t1").sprintId("sprint1").columnId("last").build();
        when(taskRepository.findBySprintId("sprint1")).thenReturn(List.of(task));
        when(sprintRepository.save(any(Sprint.class))).thenAnswer(inv -> inv.getArgument(0));
        sprintService.completeSprint("ws1", "sprint1", null, user);
        assertThat(task.getSprintId()).isNull();
    }
}
