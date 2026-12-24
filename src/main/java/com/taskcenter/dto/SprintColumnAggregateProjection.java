package com.taskcenter.dto;

public interface SprintColumnAggregateProjection {
    String getColumnId();
    Long getTaskCount();
    Long getStoryPoints();
}
