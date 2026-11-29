package com.taskcenter.dto;

import com.taskcenter.model.Direction;
import com.taskcenter.model.Label;
import com.taskcenter.model.Task;
import lombok.Value;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

@Value
public class TaskCardDto {
    String id;
    String title;
    String lexoRank;
    List<String> labels;
    List<String> members;

    public static TaskCardDto fromEntity(Task task) {
        List<String> labels = Stream.concat(task.getDirections().stream().map(Direction::getName),
                        task.getLabels().stream().map(Label::getName))
                .filter(name -> name != null && !name.isBlank())
                .map(name -> name.trim().toLowerCase(Locale.ROOT))
                .distinct().sorted().toList();
        List<String> members = task.getAssignees().stream()
                .map(user -> user.getFullName() == null || user.getFullName().isBlank()
                        ? user.getName() : user.getFullName())
                .filter(name -> name != null && !name.isBlank()).sorted().toList();
        return new TaskCardDto(task.getId(), task.getTitle(), task.getLexoRank(), labels, members);
    }
}
