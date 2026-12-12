package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.JuniorSubjectState;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 小学低年级按学科隔离的状态持久化。 */
@Mapper
public interface JuniorStateMapper {
    @Select("SELECT * FROM junior_subject_state WHERE user_id=#{userId} AND subject=#{subject} AND stage=#{stage} AND textbook=#{textbook}")
    JuniorSubjectState select(@Param("userId") Long userId, @Param("subject") String subject,
                              @Param("stage") Integer stage, @Param("textbook") String textbook);

    @Insert("INSERT INTO junior_subject_state(user_id,subject,stage,textbook,onboarding_completed,profile_json,workflow_stage,workflow_message,chapter_seq,chapter_id,chapter_title,chapter_pinyin,chapter_card_json,path_id,resource_plan_json,resources_json,resource_history_json,progress_json,evaluation_json,updated_at) " +
            "VALUES(#{userId},#{subject},#{stage},#{textbook},#{onboardingCompleted},#{profileJson},#{workflowStage},#{workflowMessage},#{chapterSeq},#{chapterId},#{chapterTitle},#{chapterPinyin},#{chapterCardJson},#{pathId},#{resourcePlanJson},#{resourcesJson},#{resourceHistoryJson},#{progressJson},#{evaluationJson},NOW())")
    int insert(JuniorSubjectState state);

    @Update("UPDATE junior_subject_state SET stage=#{stage},textbook=#{textbook},onboarding_completed=#{onboardingCompleted},profile_json=#{profileJson},workflow_stage=#{workflowStage},workflow_message=#{workflowMessage},chapter_seq=#{chapterSeq},chapter_id=#{chapterId},chapter_title=#{chapterTitle},chapter_pinyin=#{chapterPinyin},chapter_card_json=#{chapterCardJson},path_id=#{pathId},resource_plan_json=#{resourcePlanJson},resources_json=#{resourcesJson},resource_history_json=#{resourceHistoryJson},progress_json=#{progressJson},evaluation_json=#{evaluationJson},updated_at=NOW() WHERE user_id=#{userId} AND subject=#{subject} AND stage=#{stage} AND textbook=#{textbook}")
    int update(JuniorSubjectState state);
}
