package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.LearningPath;
import com.edu.k12tutor.entity.PathNode;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 学习路径相关 Mapper (learning_path / path_node)
 */
@Mapper
public interface PathMapper {

    /** 新增路径, 回填自增ID (subject 学科列一并写入) */
    @Insert("INSERT INTO learning_path(user_id, goal, subject, stage, textbook, chapter_id, grade_no, term_name, unit_no, status) " +
            "VALUES(#{userId}, #{goal}, #{subject}, #{stage}, #{textbook}, #{chapterId}, #{gradeNo}, #{termName}, #{unitNo}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertPath(LearningPath path);

    /** 归档用户旧的 active 路径(生成新路径前调用) */
    @Update("UPDATE learning_path SET status = 'archived' WHERE user_id = #{userId} AND subject = #{subject} " +
            "AND textbook = #{textbook} AND status = 'active'")
    int archiveActive(@Param("userId") Long userId, @Param("subject") String subject, @Param("textbook") String textbook);

    @Update("UPDATE learning_path SET status = 'archived' WHERE user_id = #{userId} AND subject = #{subject} AND stage = #{stage} " +
            "AND textbook = #{textbook} AND status = 'active'")
    int archiveActiveByStage(@Param("userId") Long userId, @Param("subject") String subject,
                             @Param("stage") Integer stage, @Param("textbook") String textbook);

    /** 查询用户当前生效路径 */
    @Select("SELECT * FROM learning_path WHERE user_id = #{userId} AND subject = #{subject} AND textbook = #{textbook} AND status = 'active' " +
            "ORDER BY id DESC LIMIT 1")
    LearningPath selectActiveByUserId(@Param("userId") Long userId, @Param("subject") String subject,
                                      @Param("textbook") String textbook);

    @Select("SELECT * FROM learning_path WHERE user_id = #{userId} AND subject = #{subject} AND stage = #{stage} AND textbook = #{textbook} AND status = 'active' " +
            "ORDER BY id DESC LIMIT 1")
    LearningPath selectActiveByUserIdAndStage(@Param("userId") Long userId, @Param("subject") String subject,
                                              @Param("stage") Integer stage, @Param("textbook") String textbook);

    @Select("SELECT * FROM learning_path WHERE id = #{pathId}")
    LearningPath selectPathById(@Param("pathId") Long pathId);

    /** 新增路径节点 */
    @Insert("INSERT INTO path_node(path_id, seq, title, knowledge_point, resource_type, status) " +
            "VALUES(#{pathId}, #{seq}, #{title}, #{knowledgePoint}, #{resourceType}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertNode(PathNode node);

    /** 查询路径全部节点, 按关卡顺序 */
    @Select("SELECT * FROM path_node WHERE path_id = #{pathId} ORDER BY seq ASC")
    List<PathNode> selectNodesByPathId(@Param("pathId") Long pathId);

    /** 按节点ID查询节点 */
    @Select("SELECT * FROM path_node WHERE id = #{nodeId}")
    PathNode selectNodeById(@Param("nodeId") Long nodeId);

    /** 查询当前节点之前尚未完成的节点数, 用于保证闯关顺序 */
    @Select("SELECT COUNT(*) FROM path_node WHERE path_id = #{pathId} AND seq < #{seq} AND status <> 'done'")
    int countPreviousUndone(@Param("pathId") Long pathId, @Param("seq") Integer seq);

    /** 更新节点闯关状态 pending/doing/done */
    @Update("UPDATE path_node SET status = #{status} WHERE id = #{nodeId}")
    int updateNodeStatus(@Param("nodeId") Long nodeId, @Param("status") String status);

    /** 当前节点完成后自动解锁下一节点 */
    @Update("UPDATE path_node SET status = 'doing' WHERE path_id = #{pathId} AND seq = #{seq} AND status = 'pending'")
    int markNodeDoingBySeq(@Param("pathId") Long pathId, @Param("seq") Integer seq);
}
