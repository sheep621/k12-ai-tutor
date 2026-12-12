package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.Resource;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 多模态学习资源表 Mapper
 * 列表查询用 XML 动态 SQL 更合适, 这里用脚本标签实现可选条件
 */
@Mapper
public interface ResourceMapper {

    /** 新增资源, 回填自增ID (subject 学科列一并写入) */
    @Insert("INSERT INTO resource(user_id, title, type, topic, subject, stage, textbook, chapter_id, source, content, url, cover_emoji) " +
            "VALUES(#{userId}, #{title}, #{type}, #{topic}, #{subject}, #{stage}, #{textbook}, #{chapterId}, #{source}, #{content}, #{url}, #{coverEmoji})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Resource resource);

    /** 按ID查询详情 */
    @Select("SELECT * FROM resource WHERE id = #{id}")
    Resource selectById(@Param("id") Long id);

    /** 将旧的搜索页地址升级为可直接播放的 B 站具体视频地址。 */
    @Update("UPDATE resource SET url = #{url} WHERE id = #{id}")
    int updateUrl(@Param("id") Long id, @Param("url") String url);

    @Update("UPDATE resource SET content = #{content} WHERE id = #{id}")
    int updateContent(@Param("id") Long id, @Param("content") String content);

    @Select("SELECT url FROM resource WHERE user_id = #{userId} AND stage = 2 AND type = 'video' AND url LIKE '%/video/BV%'")
    List<String> selectStage2VideoUrls(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM resource WHERE user_id = #{userId} AND id != #{id} AND url = #{url}")
    int countOtherResourcesWithUrl(@Param("userId") Long userId, @Param("id") Long id, @Param("url") String url);

    /**
     * 条件列表查询: 用户自己的资源和同教材范围内的内置资源。
     * 教材为空或仅有版本名的历史资源不会进入新的教材隔离视图。
     */
    @Select("<script>" +
            "SELECT * FROM resource WHERE (user_id = #{userId} OR user_id IS NULL)" +
            "<if test='type != null and type != \"\"'> AND type = #{type}</if>" +
            "<if test='stage != null'> AND stage = #{stage}</if>" +
            "<if test='subject != null and subject != \"\"'> AND subject = #{subject}</if>" +
            "<if test='textbook != null and textbook != \"\"'> AND textbook = #{textbook}</if>" +
            " ORDER BY created_at DESC" +
            "</script>")
    List<Resource> selectList(@Param("userId") Long userId,
                              @Param("type") String type,
                              @Param("stage") Integer stage,
                              @Param("subject") String subject,
                              @Param("textbook") String textbook);
}
