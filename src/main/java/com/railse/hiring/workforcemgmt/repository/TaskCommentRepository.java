package com.railse.hiring.workforcemgmt.repository;

import com.railse.hiring.workforcemgmt.model.TaskComment;

import java.util.List;
import java.util.Optional;

public interface TaskCommentRepository {
    Optional<TaskComment> findById(Long id);
    TaskComment save(TaskComment comment);
    List<TaskComment> findByTaskIdOrderByCreatedAtDesc(Long taskId);
    void deleteById(Long id);
} 