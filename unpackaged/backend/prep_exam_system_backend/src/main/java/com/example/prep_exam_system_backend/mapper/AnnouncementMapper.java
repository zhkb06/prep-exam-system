package com.example.prep_exam_system_backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.prep_exam_system_backend.entity.Announcement;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AnnouncementMapper extends BaseMapper<Announcement> {
}
