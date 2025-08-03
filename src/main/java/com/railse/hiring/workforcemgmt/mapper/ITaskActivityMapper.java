package com.railse.hiring.workforcemgmt.mapper;

import com.railse.hiring.workforcemgmt.dto.TaskActivityDto;
import com.railse.hiring.workforcemgmt.model.TaskActivity;
import org.mapstruct.Mapper;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.factory.Mappers;

import java.util.List;

@Mapper(componentModel = "spring", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface ITaskActivityMapper {
    ITaskActivityMapper INSTANCE = Mappers.getMapper(ITaskActivityMapper.class);

    TaskActivityDto modelToDto(TaskActivity model);
    TaskActivity dtoToModel(TaskActivityDto dto);
    List<TaskActivityDto> modelListToDtoList(List<TaskActivity> models);
} 