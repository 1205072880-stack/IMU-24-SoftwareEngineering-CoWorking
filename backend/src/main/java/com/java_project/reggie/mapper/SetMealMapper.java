package com.java_project.reggie.mapper;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.java_project.reggie.entity.Setmeal;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SetMealMapper extends BaseMapper<Setmeal> {
    @org.apache.ibatis.annotations.Select("SELECT * FROM setmeal WHERE id=#{id} FOR UPDATE")
    Setmeal selectForUpdate(@org.apache.ibatis.annotations.Param("id") Long id);

}
