package com.railse.hiring.workforcemgmt.service.impl;


import com.railse.hiring.workforcemgmt.common.exception.ResourceNotFoundException;
import com.railse.hiring.workforcemgmt.dto.*;
import com.railse.hiring.workforcemgmt.mapper.*;
import com.railse.hiring.workforcemgmt.model.TaskManagement;
import com.railse.hiring.workforcemgmt.model.TaskComment;
import com.railse.hiring.workforcemgmt.model.TaskActivity;
import com.railse.hiring.workforcemgmt.model.enums.Priority;
import com.railse.hiring.workforcemgmt.model.enums.Task;
import com.railse.hiring.workforcemgmt.model.enums.TaskStatus;
import com.railse.hiring.workforcemgmt.repository.TaskRepository;
import com.railse.hiring.workforcemgmt.repository.TaskCommentRepository;
import com.railse.hiring.workforcemgmt.repository.TaskActivityRepository;
import com.railse.hiring.workforcemgmt.service.TaskManagementService;
import org.springframework.stereotype.Service;


import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;


@Service
public class TaskManagementServiceImpl implements TaskManagementService {


    private final TaskRepository taskRepository;
    private final TaskCommentRepository commentRepository;
    private final TaskActivityRepository activityRepository;
    private final ITaskManagementMapper taskMapper;
    private final ITaskCommentMapper commentMapper;
    private final ITaskActivityMapper activityMapper;


    public TaskManagementServiceImpl(TaskRepository taskRepository, 
                                   TaskCommentRepository commentRepository,
                                   TaskActivityRepository activityRepository,
                                   ITaskManagementMapper taskMapper,
                                   ITaskCommentMapper commentMapper,
                                   ITaskActivityMapper activityMapper) {
        this.taskRepository = taskRepository;
        this.commentRepository = commentRepository;
        this.activityRepository = activityRepository;
        this.taskMapper = taskMapper;
        this.commentMapper = commentMapper;
        this.activityMapper = activityMapper;
    }


    @Override
    public TaskManagementDto findTaskById(Long id) {
        TaskManagement task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found with id: " + id));
        return taskMapper.modelToDto(task);
    }


    @Override
    public List<TaskManagementDto> createTasks(TaskCreateRequest createRequest) {
        List<TaskManagement> createdTasks = new ArrayList<>();
        for (TaskCreateRequest.RequestItem item : createRequest.getRequests()) {
            TaskManagement newTask = new TaskManagement();
            newTask.setReferenceId(item.getReferenceId());
            newTask.setReferenceType(item.getReferenceType());
            newTask.setTask(item.getTask());
            newTask.setAssigneeId(item.getAssigneeId());
            newTask.setPriority(item.getPriority());
            newTask.setTaskDeadlineTime(item.getTaskDeadlineTime());
            newTask.setStatus(TaskStatus.ASSIGNED);
            newTask.setDescription("New task created.");
            newTask.setCreatedAt(System.currentTimeMillis()); // Set creation timestamp
            TaskManagement savedTask = taskRepository.save(newTask);
            createdTasks.add(savedTask);
            
            // Log activity for task creation
            logActivity(savedTask.getId(), item.getAssigneeId(), "TASK_CREATED", 
                       "Task created", null, item.getTask().toString(), "System");
        }
        return taskMapper.modelListToDtoList(createdTasks);
    }


    @Override
    public List<TaskManagementDto> updateTasks(UpdateTaskRequest updateRequest) {
        List<TaskManagement> updatedTasks = new ArrayList<>();
        for (UpdateTaskRequest.RequestItem item : updateRequest.getRequests()) {
            TaskManagement task = taskRepository.findById(item.getTaskId())
                    .orElseThrow(() -> new ResourceNotFoundException("Task not found with id: " + item.getTaskId()));


            if (item.getTaskStatus() != null) {
                String oldStatus = task.getStatus().toString();
                task.setStatus(item.getTaskStatus());
                logActivity(task.getId(), task.getAssigneeId(), "STATUS_CHANGED", 
                           "Task status changed", oldStatus, item.getTaskStatus().toString(), "System");
            }
            if (item.getDescription() != null) {
                String oldDescription = task.getDescription();
                task.setDescription(item.getDescription());
                logActivity(task.getId(), task.getAssigneeId(), "DESCRIPTION_CHANGED", 
                           "Task description updated", oldDescription, item.getDescription(), "System");
            }
            updatedTasks.add(taskRepository.save(task));
        }
        return taskMapper.modelListToDtoList(updatedTasks);
    }


    @Override
    public String assignByReference(AssignByReferenceRequest request) {
        List<Task> applicableTasks = Task.getTasksByReferenceType(request.getReferenceType());
        List<TaskManagement> existingTasks = taskRepository.findByReferenceIdAndReferenceType(request.getReferenceId(), request.getReferenceType());


        for (Task taskType : applicableTasks) {
            List<TaskManagement> tasksOfType = existingTasks.stream()
                    .filter(t -> t.getTask() == taskType && t.getStatus() != TaskStatus.COMPLETED)
                    .toList();


            // FIXED BUG #1: Assign one task and cancel the rest
            if (!tasksOfType.isEmpty()) {
                // Assign the first task to the new assignee
                TaskManagement taskToAssign = tasksOfType.get(0);
                taskToAssign.setAssigneeId(request.getAssigneeId());
                taskRepository.save(taskToAssign);

                // Cancel all other tasks of the same type
                for (int i = 1; i < tasksOfType.size(); i++) {
                    TaskManagement taskToCancel = tasksOfType.get(i);
                    taskToCancel.setStatus(TaskStatus.CANCELLED);
                    taskRepository.save(taskToCancel);
                }
            } else {
                // Create a new task if none exist
                TaskManagement newTask = new TaskManagement();
                newTask.setReferenceId(request.getReferenceId());
                newTask.setReferenceType(request.getReferenceType());
                newTask.setTask(taskType);
                newTask.setAssigneeId(request.getAssigneeId());
                newTask.setStatus(TaskStatus.ASSIGNED);
                newTask.setDescription("New task created for reference " + request.getReferenceId());
                newTask.setPriority(Priority.MEDIUM);
                newTask.setTaskDeadlineTime(System.currentTimeMillis() + 86400000); // 1 day from now
                newTask.setCreatedAt(System.currentTimeMillis()); // Set creation timestamp
                taskRepository.save(newTask);
            }
        }
        return "Tasks assigned successfully for reference " + request.getReferenceId();
    }


    @Override
    public List<TaskManagementDto> fetchTasksByDate(TaskFetchByDateRequest request) {
        List<TaskManagement> tasks = taskRepository.findByAssigneeIdIn(request.getAssigneeIds());


        // Enhanced Smart Daily View Logic
        List<TaskManagement> filteredTasks = tasks.stream()
                .filter(task -> task.getStatus() != TaskStatus.CANCELLED)
                .filter(task -> {
                    // Apply smart date range filtering
                    if (request.getStartDate() != null && request.getEndDate() != null) {
                        long taskCreatedAt = task.getCreatedAt() != null ? task.getCreatedAt() : task.getTaskDeadlineTime();
                        
                        // Include tasks that:
                        // 1. Started within the date range, OR
                        // 2. Started before the range but are still active (not completed)
                        boolean startedInRange = taskCreatedAt >= request.getStartDate() && taskCreatedAt <= request.getEndDate();
                        boolean startedBeforeButStillActive = taskCreatedAt < request.getStartDate() && 
                                                           task.getStatus() != TaskStatus.COMPLETED;
                        
                        return startedInRange || startedBeforeButStillActive;
                    }
                    return true;
                }).collect(Collectors.toList());


        return taskMapper.modelListToDtoList(filteredTasks);
    }

    // Feature 2: Priority Management Implementation
    @Override
    public TaskManagementDto updateTaskPriority(Long taskId, Priority priority) {
        TaskManagement task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found with id: " + taskId));
        
        String oldPriority = task.getPriority().toString();
        task.setPriority(priority);
        TaskManagement updatedTask = taskRepository.save(task);
        
        // Log activity for priority change
        logActivity(taskId, task.getAssigneeId(), "PRIORITY_CHANGED", 
                   "Task priority changed", oldPriority, priority.toString(), "System");
        
        return taskMapper.modelToDto(updatedTask);
    }

    @Override
    public List<TaskManagementDto> findTasksByPriority(Priority priority) {
        List<TaskManagement> tasks = taskRepository.findByPriority(priority);
        return taskMapper.modelListToDtoList(tasks);
    }

    // Feature 3: Task Comments & Activity History Implementation
    @Override
    public TaskDetailResponse getTaskDetail(Long taskId) {
        TaskManagement task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found with id: " + taskId));
        
        List<TaskComment> comments = commentRepository.findByTaskIdOrderByCreatedAtDesc(taskId);
        List<TaskActivity> activities = activityRepository.findByTaskIdOrderByCreatedAtDesc(taskId);
        
        TaskDetailResponse response = new TaskDetailResponse();
        response.setTask(taskMapper.modelToDto(task));
        response.setComments(commentMapper.modelListToDtoList(comments));
        response.setActivities(activityMapper.modelListToDtoList(activities));
        
        return response;
    }

    @Override
    public TaskCommentDto addComment(TaskCommentRequest request) {
        // Verify task exists
        taskRepository.findById(request.getTaskId())
                .orElseThrow(() -> new ResourceNotFoundException("Task not found with id: " + request.getTaskId()));
        
        TaskComment comment = new TaskComment();
        comment.setTaskId(request.getTaskId());
        comment.setUserId(request.getUserId());
        comment.setComment(request.getComment());
        comment.setUserName(request.getUserName());
        comment.setCreatedAt(System.currentTimeMillis());
        
        TaskComment savedComment = commentRepository.save(comment);
        
        // Log activity for comment addition
        logActivity(request.getTaskId(), request.getUserId(), "COMMENT_ADDED", 
                   "Comment added", null, request.getComment(), request.getUserName());
        
        return commentMapper.modelToDto(savedComment);
    }

    // Helper method to log activities
    private void logActivity(Long taskId, Long userId, String activityType, String description, 
                           String oldValue, String newValue, String userName) {
        TaskActivity activity = new TaskActivity();
        activity.setTaskId(taskId);
        activity.setUserId(userId);
        activity.setActivityType(activityType);
        activity.setDescription(description);
        activity.setOldValue(oldValue);
        activity.setNewValue(newValue);
        activity.setUserName(userName);
        activity.setCreatedAt(System.currentTimeMillis());
        
        activityRepository.save(activity);
    }
} 