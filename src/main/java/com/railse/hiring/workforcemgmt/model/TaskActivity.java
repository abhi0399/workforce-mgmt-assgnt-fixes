package com.railse.hiring.workforcemgmt.model;

import lombok.Data;

@Data
public class TaskActivity {
    private Long id;
    private Long taskId;
    private Long userId;
    private String activityType; // CREATED, STATUS_CHANGED, PRIORITY_CHANGED, ASSIGNED, etc.
    private String description;
    private String oldValue;
    private String newValue;
    private Long createdAt;
    private String userName; // For display purposes
} 